package com.r5companion.ui.dashboard

import com.r5companion.domain.model.TelemetrySnapshot
import com.r5companion.domain.model.TelemetrySource
import kotlinx.datetime.Instant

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
