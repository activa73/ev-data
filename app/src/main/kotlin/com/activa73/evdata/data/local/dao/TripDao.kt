package com.activa73.evdata.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import com.activa73.evdata.data.local.entity.TripEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.Instant

@Dao
interface TripDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(trip: TripEntity)

    @Update
    suspend fun update(trip: TripEntity)

    @Upsert
    suspend fun upsert(trip: TripEntity)

    @Query("SELECT * FROM trips WHERE deletedAt IS NULL AND duplicateOf IS NULL ORDER BY startTime DESC")
    fun observeAll(): Flow<List<TripEntity>>

    @Query("SELECT * FROM trips WHERE id = :id LIMIT 1")
    suspend fun findById(id: String): TripEntity?

    @Query("SELECT * FROM trips WHERE isSynced = 0 ORDER BY startTime ASC")
    suspend fun findUnsynced(): List<TripEntity>

    @Query("SELECT * FROM trips WHERE deletedAt IS NULL ORDER BY startTime ASC")
    suspend fun findAllNotDeleted(): List<TripEntity>

    @Query("SELECT * FROM trips WHERE endTime IS NULL AND deletedAt IS NULL AND duplicateOf IS NULL ORDER BY startTime DESC LIMIT 1")
    suspend fun findActive(): TripEntity?

    @Query("UPDATE trips SET endTime = :endTime WHERE endTime IS NULL")
    suspend fun closeOpenTrips(endTime: Instant)

    @Query("UPDATE trips SET isSynced = 1 WHERE id = :id")
    suspend fun markSynced(id: String)

    @Query(
        "UPDATE trips SET deletedAt = :deletedAt, updatedAt = :updatedAt, isSynced = 0 " +
            "WHERE id = :id AND endTime IS NOT NULL",
    )
    suspend fun softDelete(id: String, deletedAt: Instant, updatedAt: Instant)

    @Query(
        "UPDATE trips SET deletedAt = :deletedAt, updatedAt = :updatedAt, isSynced = 0 " +
            "WHERE id = :id AND endTime IS NULL AND NOT EXISTS " +
            "(SELECT 1 FROM trip_points WHERE tripId = :id)",
    )
    suspend fun softDeleteEmptyActive(
        id: String,
        deletedAt: Instant,
        updatedAt: Instant,
    )

    @Query(
        "UPDATE trips SET deletedAt = :deletedAt, duplicateOf = :duplicateOf, " +
            "updatedAt = :updatedAt, isSynced = 0 WHERE id = :id",
    )
    suspend fun softDeleteMerged(
        id: String,
        duplicateOf: String,
        deletedAt: Instant,
        updatedAt: Instant,
    ): Int

    @Query("DELETE FROM trips WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM trips")
    suspend fun deleteAll()

    @Query("DELETE FROM trip_points WHERE tripId = :id")
    suspend fun deletePointsByTripId(id: String)

    @Transaction
    suspend fun deleteWithPoints(id: String) {
        deletePointsByTripId(id)
        delete(id)
    }
}
