package com.activa73.evdata.data.repository

import com.activa73.evdata.data.local.dao.ChargeSampleDao
import com.activa73.evdata.data.local.entity.ChargeSampleEntity
import com.activa73.evdata.data.mapper.toDomain
import com.activa73.evdata.domain.model.ChargeSample
import com.activa73.evdata.domain.repository.ChargeSampleRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.Instant
import javax.inject.Inject

class ChargeSampleRepositoryImpl @Inject constructor(
    private val dao: ChargeSampleDao,
) : ChargeSampleRepository {

    override fun observeSamples(chargeId: String): Flow<List<ChargeSample>> =
        dao.observeByChargeId(chargeId).map { samples -> samples.map { it.toDomain() } }

    override suspend fun recordPoint(
        chargeId: String,
        timestamp: Instant,
        batteryPct: Int?,
        powerKw: Double?,
        minIntervalMillis: Long,
    ) {
        if (batteryPct == null && powerKw == null) return
        if (minIntervalMillis > 0L) {
            val latest = dao.findLatest(chargeId)
            if (latest != null) {
                val elapsed = timestamp.toEpochMilliseconds() -
                    latest.timestamp.toEpochMilliseconds()
                if (elapsed <= 0L || elapsed < minIntervalMillis) return
            }
        }
        dao.upsert(
            ChargeSampleEntity(
                chargeId = chargeId,
                timestamp = timestamp,
                batteryPct = batteryPct,
                powerKw = powerKw,
                isSynced = false,
            ),
        )
    }
}
