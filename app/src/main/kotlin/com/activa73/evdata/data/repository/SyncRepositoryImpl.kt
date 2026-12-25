package com.activa73.evdata.data.repository

import android.util.Log
import com.activa73.evdata.data.local.dao.ChargeDao
import com.activa73.evdata.data.local.dao.ChargeSampleDao
import com.activa73.evdata.data.local.dao.TripDao
import com.activa73.evdata.data.local.dao.TripPointDao
import com.activa73.evdata.data.local.entity.ChargeEntity
import com.activa73.evdata.data.local.entity.TripEntity
import com.activa73.evdata.data.mapper.toDomain
import com.activa73.evdata.data.mapper.toMetrics
import com.activa73.evdata.data.mapper.toSummary
import com.activa73.evdata.data.remote.supabase.SupabaseDataSource
import com.activa73.evdata.data.remote.supabase.dto.parseRemoteInstant
import com.activa73.evdata.data.remote.supabase.dto.toChargeDto
import com.activa73.evdata.data.remote.supabase.dto.toChargeSampleDto
import com.activa73.evdata.data.remote.supabase.dto.toEntity
import com.activa73.evdata.data.remote.supabase.dto.toPointEntities
import com.activa73.evdata.data.remote.supabase.dto.toRouteDto
import com.activa73.evdata.data.remote.supabase.dto.toTripDto
import com.activa73.evdata.domain.model.Charge
import com.activa73.evdata.domain.model.TelemetrySource
import com.activa73.evdata.domain.model.Trip
import com.activa73.evdata.domain.repository.ChargeRepository
import com.activa73.evdata.domain.repository.SettingsRepository
import com.activa73.evdata.domain.repository.SyncRepository
import com.activa73.evdata.domain.repository.SyncStats
import com.activa73.evdata.domain.repository.TripRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import javax.inject.Inject

/**
 * Synchronisation bidirectionnelle offline-first :
 * 1) pull cloud -> Room (fusion « dernière modification gagne »),
 * 2) push Room -> cloud des lignes locales modifiées,
 * 3) isSynced n'est levé qu'après acknowledgement cloud.
 */
class SyncRepositoryImpl @Inject constructor(
    private val dataSource: SupabaseDataSource,
    private val tripRepository: TripRepository,
    private val chargeRepository: ChargeRepository,
    private val tripDao: TripDao,
    private val tripPointDao: TripPointDao,
    private val chargeDao: ChargeDao,
    private val chargeSampleDao: ChargeSampleDao,
    private val settingsRepository: SettingsRepository,
    private val chargeCategoryResolver: ChargeCategoryResolver,
) : SyncRepository {

    private val syncMutex = Mutex()

    override suspend fun syncUnsynced(): Result<SyncStats> = syncMutex.withLock {
        runCatching {
            if (settingsRepository.settings.first().telemetrySource == TelemetrySource.MOCK) {
                Log.d(TAG, "Synchronisation ignorée : mode démo local (Mock)")
                return@runCatching SyncStats(0, 0)
            }
            val userId = dataSource.currentAccountUserId()
            val now = Clock.System.now()
            if (userId == null) {
                // Sans compte partagé connecté, l'app reste locale (offline-first).
                deduplicateLocal(now)
                chargeCategoryResolver.classifyExisting(now)
                return@runCatching SyncStats(0, 0)
            }

            pullRemote(userId)
            deduplicateLocal(now)
            chargeCategoryResolver.classifyExisting(now)
            runCatching { pullRemoteChargeSamples(userId) }.onFailure { error ->
                Log.w(TAG, "Points de charge non récupérés : ${error::class.simpleName}: ${error.message}")
            }

            val trips = tripRepository.unsyncedTrips()
            val charges = chargeRepository.unsyncedCharges()

            if (trips.isNotEmpty()) {
                dataSource.upsertTrips(trips.map { it.toTripDto(userId) })
                dataSource.upsertRoutes(trips.map { it.toRouteDto(userId) })
                trips.forEach { tripRepository.markSynced(it.summary.id) }
            }
            if (charges.isNotEmpty()) {
                dataSource.upsertCharges(charges.map { it.toChargeDto(userId) })
                charges.forEach { chargeRepository.markSynced(it.id) }
            }

            val samples = chargeSampleDao.findUnsynced()
            if (samples.isNotEmpty()) {
                runCatching {
                    dataSource.upsertChargeSamples(
                        samples.map { it.toDomain().toChargeSampleDto(userId) },
                    )
                    samples.forEach { sample ->
                        chargeSampleDao.markSynced(sample.chargeId, sample.timestamp)
                    }
                }.onFailure { error ->
                    Log.w(TAG, "Points de charge non envoyés : ${error::class.simpleName}: ${error.message}")
                }
            }

            SyncStats(trips.size, charges.size)
        }.onFailure { error ->
            Log.w(TAG, "Synchronisation échouée : ${error::class.simpleName}: ${error.message}", error)
        }
    }

    private suspend fun pullRemote(userId: String) {
        val remoteTrips = dataSource.fetchTrips(userId)
        val routesByTripId = dataSource.fetchRoutes(userId).associateBy { it.tripId }
        remoteTrips.forEach { dto ->
            val local = tripDao.findById(dto.id)
            val remoteUpdated = parseRemoteInstant(dto.updatedAt)
                ?: parseRemoteInstant(dto.createdAt)
                ?: Clock.System.now()
            if (!SyncMergePolicy.shouldApplyRemote(local?.updatedAt, remoteUpdated)) {
                return@forEach
            }
            val entity = dto.toEntity(local) ?: return@forEach
            tripDao.upsert(entity)
            routesByTripId[dto.id]?.let { route ->
                val points = route.toPointEntities()
                tripPointDao.deleteByTripId(dto.id)
                if (points.isNotEmpty()) tripPointDao.insertAll(points)
            }
        }

        dataSource.fetchCharges(userId).forEach { dto ->
            val local = chargeDao.findById(dto.id)
            val remoteUpdated = parseRemoteInstant(dto.updatedAt)
                ?: parseRemoteInstant(dto.createdAt)
                ?: Clock.System.now()
            if (!SyncMergePolicy.shouldApplyRemote(local?.updatedAt, remoteUpdated)) {
                return@forEach
            }
            val entity = dto.toEntity(local) ?: return@forEach
            chargeDao.upsert(entity)
        }
    }

    private suspend fun pullRemoteChargeSamples(userId: String) {
        val knownChargeIds = chargeDao.findAllNotDeleted().map { it.id }.toSet()
        val remoteSamples = dataSource.fetchChargeSamples(userId)
            .mapNotNull { it.toEntity() }
            .filter { it.chargeId in knownChargeIds }
        if (remoteSamples.isNotEmpty()) {
            chargeSampleDao.insertIfAbsent(remoteSamples)
        }
    }

    /**
     * Marque les doublons locaux/cloud (`duplicateOf`) en conservant la trace la plus complète.
     * Les petits changements sont ensuite poussés vers Supabase pour propager l'étiquette `duplicate_of`.
     */
    private suspend fun deduplicateLocal(now: Instant) {
        val tripCandidates = tripDao.findAllNotDeleted().map { entity ->
            TripCandidate(
                entity = entity,
                trip = Trip(
                    summary = entity.toSummary(),
                    metrics = entity.toMetrics(),
                    points = emptyList(),
                ),
                pointCount = tripPointDao.countByTripId(entity.id),
            )
        }
        clusterDuplicates(tripCandidates) { first, second ->
            DuplicateDetectionPolicy.areDuplicateTrips(
                aStart = first.trip.summary.startTime,
                aEnd = first.trip.summary.endTime,
                bStart = second.trip.summary.startTime,
                bEnd = second.trip.summary.endTime,
                aDistanceKm = first.trip.metrics.distanceKm,
                bDistanceKm = second.trip.metrics.distanceKm,
                aDurationSec = first.trip.metrics.durationSec,
                bDurationSec = second.trip.metrics.durationSec,
            )
        }.forEach { cluster ->
            if (cluster.size < 2) return@forEach
            val winner = cluster.reduce { best, candidate ->
                if (
                    DuplicateDetectionPolicy.compareTrips(
                        first = candidate.trip,
                        firstPoints = candidate.pointCount,
                        second = best.trip,
                        secondPoints = best.pointCount,
                    ) > 0
                ) {
                    candidate
                } else {
                    best
                }
            }
            cluster.forEach { candidate ->
                val target = if (candidate.entity.id == winner.entity.id) null else winner.entity.id
                if (candidate.entity.duplicateOf != target) {
                    tripDao.upsert(
                        candidate.entity.copy(
                            duplicateOf = target,
                            updatedAt = now,
                            isSynced = false,
                        ),
                    )
                }
            }
        }

        val chargeCandidates = chargeDao.findAllNotDeleted().map { entity ->
            ChargeCandidate(entity = entity, charge = entity.toDomain())
        }
        clusterDuplicates(chargeCandidates) { first, second ->
            DuplicateDetectionPolicy.areDuplicateCharges(
                aStart = first.charge.startTime,
                aEnd = first.charge.endTime,
                bStart = second.charge.startTime,
                bEnd = second.charge.endTime,
            )
        }.forEach { cluster ->
            if (cluster.size < 2) return@forEach
            val winner = cluster.reduce { best, candidate ->
                if (
                    DuplicateDetectionPolicy.compareCharges(
                        first = candidate.charge,
                        second = best.charge,
                    ) > 0
                ) {
                    candidate
                } else {
                    best
                }
            }
            cluster.forEach { candidate ->
                val target = if (candidate.entity.id == winner.entity.id) null else winner.entity.id
                if (candidate.entity.duplicateOf != target) {
                    chargeDao.upsert(
                        candidate.entity.copy(
                            duplicateOf = target,
                            updatedAt = now,
                            isSynced = false,
                        ),
                    )
                }
            }
        }
    }

    private fun <T> clusterDuplicates(
        items: List<T>,
        matches: (T, T) -> Boolean,
    ): List<List<T>> {
        if (items.isEmpty()) return emptyList()
        val parent = IntArray(items.size) { it }
        fun find(index: Int): Int {
            var root = index
            while (parent[root] != root) root = parent[root]
            var cursor = index
            while (parent[cursor] != cursor) {
                val next = parent[cursor]
                parent[cursor] = root
                cursor = next
            }
            return root
        }
        for (i in items.indices) {
            for (j in i + 1 until items.size) {
                if (matches(items[i], items[j])) {
                    val rootI = find(i)
                    val rootJ = find(j)
                    if (rootI != rootJ) parent[rootI] = rootJ
                }
            }
        }
        return items.indices.groupBy { find(it) }.values.map { indexes ->
            indexes.map { items[it] }
        }
    }

    private data class TripCandidate(
        val entity: TripEntity,
        val trip: Trip,
        val pointCount: Int,
    )

    private data class ChargeCandidate(
        val entity: ChargeEntity,
        val charge: Charge,
    )

    private companion object {
        const val TAG = "SupabaseSync"
    }
}
