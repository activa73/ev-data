package com.r5companion.data.repository

import android.util.Log
import com.r5companion.data.local.dao.ChargeDao
import com.r5companion.data.local.dao.TripDao
import com.r5companion.data.local.dao.TripPointDao
import com.r5companion.data.remote.supabase.SupabaseDataSource
import com.r5companion.data.remote.supabase.dto.parseRemoteInstant
import com.r5companion.data.remote.supabase.dto.toChargeDto
import com.r5companion.data.remote.supabase.dto.toEntity
import com.r5companion.data.remote.supabase.dto.toPointEntities
import com.r5companion.data.remote.supabase.dto.toRouteDto
import com.r5companion.data.remote.supabase.dto.toTripDto
import com.r5companion.domain.repository.ChargeRepository
import com.r5companion.domain.repository.SyncRepository
import com.r5companion.domain.repository.SyncStats
import com.r5companion.domain.repository.TripRepository
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.Clock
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
) : SyncRepository {

    private val syncMutex = Mutex()

    override suspend fun syncUnsynced(): Result<SyncStats> = syncMutex.withLock {
        runCatching {
            val userId = dataSource.currentAccountUserId()
            if (userId == null) {
                // Sans compte partagé connecté, l'app reste locale (offline-first).
                return@runCatching SyncStats(0, 0)
            }

            pullRemote(userId)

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

    private companion object {
        const val TAG = "SupabaseSync"
    }
}
