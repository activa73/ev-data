package com.activa73.evdata.ui.widget

import com.activa73.evdata.data.widget.WidgetTelemetry
import com.activa73.evdata.domain.model.ChargingStatus
import com.activa73.evdata.ui.common.formatShortDateTime
import com.activa73.evdata.ui.dashboard.formatChargingPower
import com.activa73.evdata.ui.dashboard.telemetrySourceLabel
import java.time.ZoneId
import java.util.Locale

internal fun widgetBatteryText(data: WidgetTelemetry): String =
    data.batteryPct?.let { "$it %" } ?: "—"

internal fun widgetRangeText(data: WidgetTelemetry): String =
    data.rangeKm?.let { "%.0f km".format(Locale.FRENCH, it) } ?: "—"

internal fun widgetStatusText(data: WidgetTelemetry, tripActive: Boolean): String = when {
    data.chargingStatus == ChargingStatus.CHARGING -> {
        val power = formatChargingPower(data.chargingPowerKw)
        if (power != null) "En charge · $power" else "En charge"
    }
    tripActive -> "En route"
    data.chargingStatus == ChargingStatus.COMPLETE -> "Charge terminée"
    data.plugStatus == 1 -> "Branché"
    data.chargingStatus == ChargingStatus.IDLE -> "Stationnée"
    else -> "—"
}

internal fun widgetFreshnessText(
    data: WidgetTelemetry,
    zoneId: ZoneId = ZoneId.systemDefault(),
): String? {
    val updatedAt = data.updatedAt ?: return null
    val source = telemetrySourceLabel(data.source)
    return "$source · ${formatShortDateTime(updatedAt, zoneId)}"
}
