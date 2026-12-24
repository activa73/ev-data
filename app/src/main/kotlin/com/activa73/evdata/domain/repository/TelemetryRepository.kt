package com.activa73.evdata.domain.repository

import com.activa73.evdata.domain.model.TelemetryFetchMode
import com.activa73.evdata.domain.model.TelemetrySnapshot
import kotlinx.coroutines.flow.Flow

interface TelemetryRepository {
    fun observeSnapshot(): Flow<TelemetrySnapshot>
    suspend fun snapshot(
        triggerChargeDetection: Boolean = true,
        mode: TelemetryFetchMode = TelemetryFetchMode.FULL,
    ): TelemetrySnapshot
}
