package com.r5companion.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.r5companion.data.local.entity.ChargeEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ChargeDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(charge: ChargeEntity)

    @Update
    suspend fun update(charge: ChargeEntity)

    @Query("SELECT * FROM charges ORDER BY startTime DESC")
    fun observeAll(): Flow<List<ChargeEntity>>
}
