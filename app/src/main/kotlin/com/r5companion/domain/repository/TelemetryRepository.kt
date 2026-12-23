package com.r5companion.domain.repository

import com.r5companion.domain.model.TelemetryFetchMode
import com.r5companion.domain.model.TelemetrySnapshot
import kotlinx.coroutines.flow.Flow

interface TelemetryRepository {
    fun observeSnapshot(): Flow<TelemetrySnapshot>
    suspend fun snapshot(
        triggerChargeDetection: Boolean = true,
        mode: TelemetryFetchMode = TelemetryFetchMode.FULL,
    ): TelemetrySnapshot
}
