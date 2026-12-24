package com.r5companion.data.repository

import com.r5companion.data.local.dao.TripDao
import com.r5companion.data.local.dao.TripPointDao
import com.r5companion.data.mapper.toDomain
import com.r5companion.data.mapper.toEntity
import com.r5companion.data.mapper.toMetrics
import com.r5companion.data.mapper.toSummary
import com.r5companion.domain.model.Trip
import com.r5companion.domain.model.TripPoint
import com.r5companion.domain.repository.TripRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import javax.inject.Inject

class TripRepositoryImpl @Inject constructor(
    private val tripDao: TripDao,
    private val pointDao: TripPointDao,
) : TripRepository {

    override fun observeTrips(): Flow<List<Trip>> =
        tripDao.observeAll().map { entities ->
            entities.map { entity ->
                Trip(
                    summary = entity.toSummary(),
                    metrics = entity.toMetrics(),
                    points = pointDao.findByTripId(entity.id).map { it.toDomain() },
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
}
