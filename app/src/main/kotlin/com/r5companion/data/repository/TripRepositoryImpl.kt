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
        tripDao.insert(trip.toEntity())
    }

    override suspend fun insertPoint(tripId: String, point: TripPoint) {
        pointDao.insert(point.toEntity(tripId))
    }

    override suspend fun updateTrip(trip: Trip) {
        tripDao.update(trip.toEntity())
    }

    override suspend fun findTrip(id: String): Trip? =
        tripDao.findById(id)?.let { entity ->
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
        tripDao.deleteWithPoints(id)
    }
}
