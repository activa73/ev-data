package com.activa73.evdata.ui.dashboard

import com.activa73.evdata.domain.model.ChargingStatus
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
    val remaining = formatRemainingTime(snapshot?.details?.battery?.chargingRemainingTimeMin)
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
