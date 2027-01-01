package com.activa73.evdata.ui.dashboard

import com.activa73.evdata.domain.model.ChargingStatus
import com.activa73.evdata.domain.model.HvacStatus
import com.activa73.evdata.domain.model.ObdPlugType
import com.activa73.evdata.domain.model.TelemetrySnapshot
import com.activa73.evdata.domain.model.TelemetrySource
import com.activa73.evdata.ui.common.formatShortDateTime
import kotlinx.datetime.Instant
import java.time.Instant as JavaInstant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal fun telemetrySourceLabel(source: TelemetrySource?): String = when (source) {
    TelemetrySource.KAMEREON -> "Kamereon"
    TelemetrySource.MOCK -> "Mock (simulation)"
    TelemetrySource.MQTT -> "MQTT"
    TelemetrySource.OBD -> "OBD2"
    null -> "—"
}

/**
 * Dernière mise à jour réellement fournie par le véhicule.
 * En Kamereon, on prend l'horodatage le plus récent des endpoints disponibles ;
 * en Mock, on utilise l'horodatage du snapshot simulé.
 */
/** Heure du dernier appel réussi (poll ou actualisation manuelle). */
internal fun lastRefreshAt(snapshot: TelemetrySnapshot?): Instant? = snapshot?.timestamp

internal fun vehicleLastUpdateAt(snapshot: TelemetrySnapshot?): Instant? {
    if (snapshot == null) return null
    val details = snapshot.details
    val actualUpdate = listOfNotNull(
        details?.battery?.updatedAt,
        details?.cockpitUpdatedAt,
        details?.location?.updatedAt,
        details?.climate?.updatedAt,
    ).maxByOrNull { it.toEpochMilliseconds() }
    return if (snapshot.source == TelemetrySource.KAMEREON) {
        actualUpdate
    } else {
        actualUpdate ?: snapshot.timestamp
    }
}

/**
 * Ligne compacte : source · dernière donnée véhicule · dernière actualisation.
 * Ex. « Kamereon · 22/12/26 20:57 · 23/12/26 10:47 ».
 */
internal fun dashboardFreshnessLine(
    snapshot: TelemetrySnapshot?,
    zoneId: ZoneId = ZoneId.systemDefault(),
): String {
    val source = telemetrySourceLabel(snapshot?.source)
    val vehicleUpdate = vehicleLastUpdateAt(snapshot)
        ?.let { formatShortDateTime(it, zoneId) } ?: "—"
    val lastRefresh = lastRefreshAt(snapshot)
        ?.let { formatShortDateTime(it, zoneId) } ?: "—"
    return "$source · $vehicleUpdate · $lastRefresh"
}

internal fun isCharging(snapshot: TelemetrySnapshot?): Boolean =
    snapshot?.chargingStatus == ChargingStatus.CHARGING

/**
 * Statut lisible : Kamereon ne fournit qu'un état de charge, pas un état de conduite.
 * « En route » est donc dérivé du trajet actif (GPS), pas du statut de charge.
 */
internal fun vehicleStatusLabel(
    telemetry: TelemetrySnapshot?,
    tripActive: Boolean,
): String = when {
    telemetry?.chargingStatus == ChargingStatus.CHARGING -> "En charge"
    tripActive -> "En route"
    telemetry != null &&
        telemetry.source == TelemetrySource.OBD &&
        (telemetry.speedKmh ?: 0.0) > 0.0 -> "En route"
    telemetry == null -> "—"
    telemetry.chargingStatus == ChargingStatus.COMPLETE -> "Charge terminée"
    telemetry.chargingStatus == ChargingStatus.IDLE -> "Stationnée"
    else -> "Statut inconnu"
}

/** Ligne compacte affichée sous la barre, uniquement pendant la charge. */
internal fun chargingDetailsLine(
    snapshot: TelemetrySnapshot?,
    zoneId: ZoneId = ZoneId.systemDefault(),
): String? {
    if (!isCharging(snapshot)) return null
    val battery = snapshot?.details?.battery
    val remaining = formatRemainingTime(battery?.chargingRemainingTimeMin)?.let { value ->
        if (battery?.chargingRemainingTimeEstimated == true) "~$value" else value
    }
    val endTime = formatChargeEndTime(snapshot, zoneId)
    val power = formatChargingPower(snapshot?.chargingPowerKw)
    return "Temps restant : ${remaining ?: "—"} · Fin : ${endTime ?: "—"} · Puissance : ${power ?: "—"}"
}

/** Heure de fin estimée à partir de l'heure de la dernière donnée et du temps restant. */
internal fun formatChargeEndTime(
    snapshot: TelemetrySnapshot?,
    zoneId: ZoneId = ZoneId.systemDefault(),
): String? {
    val remainingMin = snapshot?.details?.battery?.chargingRemainingTimeMin ?: return null
    val timestamp = snapshot.timestamp ?: return null
    val end = JavaInstant.ofEpochMilli(timestamp.toEpochMilliseconds())
        .plusSeconds(remainingMin.coerceAtLeast(0) * 60L)
    val formatter = DateTimeFormatter.ofPattern("HH:mm", Locale.FRENCH)
    return end.atZone(zoneId).format(formatter)
}

internal fun formatRemainingTime(minutes: Int?): String? {
    if (minutes == null) return null
    if (minutes <= 0) return "0 min"
    val hours = minutes / 60
    val remainder = minutes % 60
    return when {
        hours > 0 && remainder > 0 -> "$hours h $remainder min"
        hours > 0 -> "$hours h"
        else -> "$remainder min"
    }
}

internal fun formatChargingPower(kw: Double?): String? {
    if (kw == null) return null
    val pattern = if (kw % 1.0 == 0.0) "%.0f" else "%.1f"
    return "${pattern.format(Locale.FRENCH, kw)} kW"
}

/** Ligne compacte : branchement et température batterie, selon les données disponibles. */
internal fun dashboardPlugAndBatteryLine(snapshot: TelemetrySnapshot?): String? {
    val battery = snapshot?.details?.battery ?: return null
    val plugLabel = battery.plugType
        ?.let(::obdPlugTypeLabel)
        ?: battery.plugStatus?.let(::plugStatusLabel)
    val parts = listOfNotNull(
        plugLabel?.let { label -> "Branchement : $label" },
        battery.temperatureC
            ?.let { temperature -> "Batterie : ${formatTemperatureCelsius(temperature)}" },
    )
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
}

/** Ligne compacte : température d'habitacle et état de climatisation. */
internal fun dashboardClimateLine(snapshot: TelemetrySnapshot?): String? {
    if (snapshot == null) return null
    val detailsClimate = snapshot.details?.climate
    val temperature = detailsClimate?.internalTemperatureC
    val status = detailsClimate?.status
        ?.takeIf { it != HvacStatus.UNKNOWN }
        ?: snapshot.hvacStatus
    val parts = listOfNotNull(
        temperature
            ?.let { value -> "Habitacle : ${formatTemperatureCelsius(value)}" },
        status
            .takeIf { it != HvacStatus.UNKNOWN }
            ?.let { value -> "Climatisation : ${hvacStatusLabel(value)}" },
    )
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
}

internal fun plugStatusLabel(status: Int): String = when (status) {
    0 -> "Débranché"
    1 -> "Branché"
    -1 -> "Erreur de prise"
    else -> "Code $status"
}

internal fun obdPlugTypeLabel(plugType: ObdPlugType?): String? = when (plugType) {
    ObdPlugType.NONE -> "Débranché"
    ObdPlugType.AC -> "Branché (AC)"
    ObdPlugType.DC -> "Branché (DC)"
    ObdPlugType.UNKNOWN, null -> null
}

internal fun hvacStatusLabel(status: HvacStatus): String = when (status) {
    HvacStatus.ON -> "Allumée"
    HvacStatus.OFF -> "Éteinte"
    HvacStatus.UNKNOWN -> "Inconnue"
}

private fun formatTemperatureCelsius(value: Double): String {
    val pattern = if (value % 1.0 == 0.0) "%.0f °C" else "%.1f °C"
    return pattern.format(Locale.FRENCH, value)
}
