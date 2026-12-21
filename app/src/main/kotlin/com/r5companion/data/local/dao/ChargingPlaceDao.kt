package com.r5companion.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.r5companion.data.local.entity.ChargingPlaceEntity
import com.r5companion.domain.model.ChargeLocation
import kotlinx.coroutines.flow.Flow

@Dao
interface ChargingPlaceDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(place: ChargingPlaceEntity)

    @Query("SELECT * FROM charging_places ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<ChargingPlaceEntity>>

    @Query("SELECT * FROM charging_places")
    suspend fun findAll(): List<ChargingPlaceEntity>

    @Query("UPDATE charging_places SET name = :name WHERE id = :id")
    suspend fun rename(id: String, name: String?)

    @Query("UPDATE charging_places SET locationType = :locationType WHERE id = :id")
    suspend fun updateType(id: String, locationType: ChargeLocation)
}
