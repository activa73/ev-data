package com.activa73.evdata.data.repository

import androidx.room.withTransaction
import com.activa73.evdata.data.local.dao.TripDao
import com.activa73.evdata.data.local.dao.TripPointDao
import com.activa73.evdata.data.local.db.AppDatabase
import com.activa73.evdata.data.mapper.toDomain
import com.activa73.evdata.data.mapper.toEntity
import com.activa73.evdata.data.mapper.toMetrics
import com.activa73.evdata.data.mapper.toSummary
import com.activa73.evdata.domain.model.Trip
import com.activa73.evdata.domain.model.TripPoint
import com.activa73.evdata.domain.repository.TripRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import javax.inject.Inject

class TripRepositoryImpl @Inject constructor(
    private val tripDao: TripDao,
    private val pointDao: TripPointDao,
    private val database: AppDatabase,
) : TripRepository {

    override fun observeTrips(): Flow<List<Trip>> =
        combine(tripDao.observeAll(), pointDao.observeAll()) { entities, allPoints ->
            val pointsByTrip = allPoints.groupBy { it.tripId }
            entities.map { entity ->
                Trip(
                    summary = entity.toSummary(),
                    metrics = entity.toMetrics(),
                    points = pointsByTrip[entity.id].orEmpty()
                        .sortedBy { it.sequence }
                        .map { it.toDomain() },
                )
            }
        }

    override suspend fun insertTrip(trip: Trip) {
        val now = Clock.System.now()
        tripDao.insert(
            trip.copy(
                summary = trip.summary.copy(updatedAt = now, isSynced = false),
            ).toEntity(),
        )
    }

    override suspend fun insertPoint(tripId: String, point: TripPoint) {
        pointDao.insert(point.toEntity(tripId))
    }

    override suspend fun updateTrip(trip: Trip) {
        val now = Clock.System.now()
        tripDao.update(
            trip.copy(
                summary = trip.summary.copy(updatedAt = now, isSynced = false),
            ).toEntity(),
        )
    }

    override suspend fun findTrip(id: String): Trip? =
        tripDao.findById(id)
            ?.takeIf { it.deletedAt == null && it.duplicateOf == null }
            ?.let { entity ->
                Trip(
                    summary = entity.toSummary(),
                    metrics = entity.toMetrics(),
                    points = pointDao.findByTripId(entity.id).map { it.toDomain() },
                )
            }

    override suspend fun unsyncedTrips(): List<Trip> =
        tripDao.findUnsynced().map { entity ->
            Trip(
                summary = entity.toSummary(),
                metrics = entity.toMetrics(),
                points = pointDao.findByTripId(entity.id).map { it.toDomain() },
            )
        }

    override suspend fun findActiveTrip(): Trip? =
        tripDao.findActive()?.let { entity ->
            Trip(
                summary = entity.toSummary(),
                metrics = entity.toMetrics(),
                points = pointDao.findByTripId(entity.id).map { it.toDomain() },
            )
        }

    override suspend fun closeOpenTrips(endTime: Instant) {
        tripDao.closeOpenTrips(endTime)
    }

    override suspend fun markSynced(id: String) {
        tripDao.markSynced(id)
    }

    override suspend fun deleteTrip(id: String) {
        val now = Clock.System.now()
        tripDao.softDelete(id = id, deletedAt = now, updatedAt = now)
    }

    override suspend fun deleteTrips(ids: List<String>) {
        if (ids.isEmpty()) return
        val now = Clock.System.now()
        database.withTransaction {
            ids.forEach { id ->
                tripDao.softDelete(id = id, deletedAt = now, updatedAt = now)
            }
        }
    }

    override suspend fun discardEmptyActiveTrip(id: String) {
        val now = Clock.System.now()
        tripDao.softDeleteEmptyActive(id = id, deletedAt = now, updatedAt = now)
    }

    override suspend fun mergeTrips(mergedTrip: Trip, mergedAwayId: String) {
        val now = Clock.System.now()
        val keptEntity = mergedTrip.copy(
            summary = mergedTrip.summary.copy(
                updatedAt = now,
                isSynced = false,
                deletedAt = null,
                duplicateOf = null,
            ),
        ).toEntity()
        val mergedPoints = mergedTrip.points.map { it.toEntity(mergedTrip.summary.id) }
        database.withTransaction {
            tripDao.upsert(keptEntity)
            pointDao.deleteByTripId(mergedTrip.summary.id)
            if (mergedPoints.isNotEmpty()) pointDao.insertAll(mergedPoints)
            val updated = tripDao.softDeleteMerged(
                id = mergedAwayId,
                duplicateOf = mergedTrip.summary.id,
                deletedAt = now,
                updatedAt = now,
            )
            check(updated == 1) { "Trajet à fusionner introuvable." }
        }
    }
}
