package com.activa73.evdata.domain.repository

import com.activa73.evdata.domain.model.ChargeSample
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.Instant

interface ChargeSampleRepository {
    fun observeSamples(chargeId: String): Flow<List<ChargeSample>>

    /**
     * Enregistre un point de mesure. Avec [minIntervalMillis] > 0, ignore les points
     * trop rapprochés du dernier point connu (polling premier plan + worker).
     */
    suspend fun recordPoint(
        chargeId: String,
        timestamp: Instant,
        batteryPct: Int?,
        powerKw: Double?,
        minIntervalMillis: Long = 0L,
    )
}
