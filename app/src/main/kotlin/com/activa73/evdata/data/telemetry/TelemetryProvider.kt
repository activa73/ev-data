package com.activa73.evdata.data.telemetry

import com.activa73.evdata.domain.model.TelemetryFetchMode
import com.activa73.evdata.domain.model.TelemetrySnapshot
import kotlinx.coroutines.flow.Flow

/** Source de télémétrie interchangeable (Mock / Kamereon / MQTT). */
interface TelemetryProvider {
    fun observeTelemetry(): Flow<TelemetrySnapshot>
    suspend fun currentTelemetry(mode: TelemetryFetchMode = TelemetryFetchMode.FULL): TelemetrySnapshot
}
