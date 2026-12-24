package com.activa73.evdata.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.activa73.evdata.data.local.entity.TripPointEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TripPointDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(point: TripPointEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(points: List<TripPointEntity>)

    @Query("SELECT * FROM trip_points WHERE tripId = :tripId ORDER BY sequence ASC")
    suspend fun findByTripId(tripId: String): List<TripPointEntity>

    @Query("SELECT COUNT(*) FROM trip_points WHERE tripId = :tripId")
    suspend fun countByTripId(tripId: String): Int

    @Query("SELECT * FROM trip_points WHERE tripId = :tripId ORDER BY sequence ASC")
    fun observeByTripId(tripId: String): Flow<List<TripPointEntity>>

    @Query("SELECT * FROM trip_points ORDER BY tripId ASC, sequence ASC")
    fun observeAll(): Flow<List<TripPointEntity>>

    @Query("DELETE FROM trip_points WHERE tripId = :tripId")
    suspend fun deleteByTripId(tripId: String)

    @Query("DELETE FROM trip_points")
    suspend fun deleteAll()
}
