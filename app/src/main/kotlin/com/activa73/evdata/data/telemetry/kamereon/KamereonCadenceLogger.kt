package com.activa73.evdata.data.telemetry.kamereon

import android.content.Context
import android.util.Log
import com.activa73.evdata.domain.model.BatteryTelemetry
import com.activa73.evdata.domain.model.LocationTelemetry
import com.activa73.evdata.domain.model.TelemetryFetchMode
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import java.io.File

internal fun logKamereonCadence(
    appContext: Context,
    mode: TelemetryFetchMode,
    batteryTelemetry: BatteryTelemetry?,
    locationTelemetry: LocationTelemetry?,
    cockpitUpdatedAt: Instant?,
    durationMs: Long,
) {
    val modeLabel = when (mode) {
        TelemetryFetchMode.FULL -> "full"
        TelemetryFetchMode.LIGHTWEIGHT -> "light"
        TelemetryFetchMode.BATTERY_ONLY -> "battery"
    }
    val line = "cadence mode=$modeLabel durationMs=$durationMs" +
        " batteryPct=${batteryTelemetry?.levelPct ?: "-"}" +
        " batteryUpdatedAt=${batteryTelemetry?.updatedAt ?: "-"}" +
        " chargingStatusUpdatedAt=${batteryTelemetry?.chargingStatusUpdatedAt ?: "-"}" +
        " cockpitUpdatedAt=${cockpitUpdatedAt ?: "-"}" +
        " locationUpdatedAt=${locationTelemetry?.updatedAt ?: "-"}"
    Log.d("KamereonTelemetry", line)
    runCatching {
        val file = File(appContext.filesDir, "kamereon_cadence.log")
        if (file.exists() && file.length() > MAX_CADENCE_LOG_BYTES) file.delete()
        file.appendText("${Clock.System.now()} $line\n")
    }
}

private const val MAX_CADENCE_LOG_BYTES = 100_000L
