package com.r5companion.domain.repository

import com.r5companion.domain.model.Trip
import com.r5companion.domain.model.TripPoint
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.Instant

interface TripRepository {
    fun observeTrips(): Flow<List<Trip>>
    suspend fun insertTrip(trip: Trip)
    suspend fun insertPoint(tripId: String, point: TripPoint)
    suspend fun updateTrip(trip: Trip)
    suspend fun findTrip(id: String): Trip?
    suspend fun unsyncedTrips(): List<Trip>
    suspend fun findActiveTrip(): Trip?
    suspend fun closeOpenTrips(endTime: Instant)
    suspend fun markSynced(id: String)
    suspend fun deleteTrip(id: String)
}
