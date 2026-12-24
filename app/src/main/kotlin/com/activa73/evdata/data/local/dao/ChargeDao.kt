package com.activa73.evdata.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import com.activa73.evdata.data.local.entity.ChargeEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.Instant

@Dao
interface ChargeDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(charge: ChargeEntity)

    @Update
    suspend fun update(charge: ChargeEntity)

    @Upsert
    suspend fun upsert(charge: ChargeEntity)

    @Query("SELECT * FROM charges WHERE deletedAt IS NULL AND duplicateOf IS NULL ORDER BY startTime DESC")
    fun observeAll(): Flow<List<ChargeEntity>>

    @Query("SELECT * FROM charges WHERE id = :id LIMIT 1")
    fun observeById(id: String): Flow<ChargeEntity?>

    @Query("SELECT * FROM charges WHERE id = :id LIMIT 1")
    suspend fun findById(id: String): ChargeEntity?

    @Query("SELECT * FROM charges WHERE endTime IS NULL AND deletedAt IS NULL AND duplicateOf IS NULL LIMIT 1")
    suspend fun findActive(): ChargeEntity?

    @Query("SELECT * FROM charges WHERE isSynced = 0 ORDER BY startTime ASC")
    suspend fun findUnsynced(): List<ChargeEntity>

    @Query("SELECT * FROM charges WHERE deletedAt IS NULL ORDER BY startTime ASC")
    suspend fun findAllNotDeleted(): List<ChargeEntity>

    @Query("UPDATE charges SET isSynced = 1 WHERE id = :id")
    suspend fun markSynced(id: String)

    @Query("UPDATE charges SET deletedAt = :deletedAt, updatedAt = :updatedAt, isSynced = 0 WHERE id = :id")
    suspend fun softDelete(id: String, deletedAt: Instant, updatedAt: Instant)

    @Query("DELETE FROM charges WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM charges")
    suspend fun deleteAll()
}
