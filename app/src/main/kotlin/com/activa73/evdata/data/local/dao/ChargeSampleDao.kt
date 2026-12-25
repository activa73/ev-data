package com.activa73.evdata.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.activa73.evdata.data.local.entity.ChargeSampleEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.Instant

@Dao
interface ChargeSampleDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(sample: ChargeSampleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(samples: List<ChargeSampleEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(samples: List<ChargeSampleEntity>)

    @Query("SELECT * FROM charge_samples WHERE chargeId = :chargeId ORDER BY timestamp ASC")
    fun observeByChargeId(chargeId: String): Flow<List<ChargeSampleEntity>>

    @Query("SELECT * FROM charge_samples WHERE chargeId = :chargeId ORDER BY timestamp ASC")
    suspend fun findByChargeId(chargeId: String): List<ChargeSampleEntity>

    @Query("SELECT * FROM charge_samples WHERE chargeId = :chargeId ORDER BY timestamp DESC LIMIT 1")
    suspend fun findLatest(chargeId: String): ChargeSampleEntity?

    @Query("SELECT * FROM charge_samples ORDER BY chargeId ASC, timestamp ASC")
    suspend fun findAll(): List<ChargeSampleEntity>

    @Query("SELECT * FROM charge_samples WHERE isSynced = 0 ORDER BY timestamp ASC")
    suspend fun findUnsynced(): List<ChargeSampleEntity>

    @Query("UPDATE charge_samples SET isSynced = 1 WHERE chargeId = :chargeId AND timestamp = :timestamp")
    suspend fun markSynced(chargeId: String, timestamp: Instant)

    @Query("DELETE FROM charge_samples WHERE chargeId = :chargeId")
    suspend fun deleteByChargeId(chargeId: String)

    @Query("DELETE FROM charge_samples")
    suspend fun deleteAll()
}
