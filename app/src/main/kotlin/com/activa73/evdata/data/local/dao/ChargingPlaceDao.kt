package com.activa73.evdata.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.activa73.evdata.data.local.entity.ChargingPlaceEntity

@Dao
interface ChargingPlaceDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(place: ChargingPlaceEntity)

    @Query("SELECT * FROM charging_places")
    suspend fun findAll(): List<ChargingPlaceEntity>

    @Query("UPDATE charging_places SET name = :name WHERE id = :id")
    suspend fun rename(id: String, name: String?)

    @Query("DELETE FROM charging_places")
    suspend fun deleteAll()
}
