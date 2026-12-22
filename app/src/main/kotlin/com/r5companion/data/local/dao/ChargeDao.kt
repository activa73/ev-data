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

    @Query("SELECT * FROM charges WHERE endTime IS NULL LIMIT 1")
    suspend fun findActive(): ChargeEntity?

    @Query("SELECT * FROM charges WHERE isSynced = 0 ORDER BY startTime ASC")
    suspend fun findUnsynced(): List<ChargeEntity>

    @Query("UPDATE charges SET isSynced = 1 WHERE id = :id")
    suspend fun markSynced(id: String)

    @Query("DELETE FROM charges WHERE id = :id")
    suspend fun delete(id: String)
}
