package com.r5companion.data.telemetry

import com.r5companion.domain.model.TelemetryFetchMode
import com.r5companion.domain.model.TelemetrySnapshot
import kotlinx.coroutines.flow.Flow

/** Source de télémétrie interchangeable (Mock / Kamereon / MQTT). */
interface TelemetryProvider {
    fun observeTelemetry(): Flow<TelemetrySnapshot>
    suspend fun currentTelemetry(mode: TelemetryFetchMode = TelemetryFetchMode.FULL): TelemetrySnapshot
}
