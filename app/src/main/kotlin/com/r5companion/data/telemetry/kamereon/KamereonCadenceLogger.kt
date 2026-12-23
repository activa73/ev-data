package com.r5companion.data.telemetry.kamereon

import android.content.Context
import android.util.Log
import com.r5companion.domain.model.BatteryTelemetry
import com.r5companion.domain.model.LocationTelemetry
import com.r5companion.domain.model.TelemetryFetchMode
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
