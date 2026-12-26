package com.activa73.evdata.service

internal const val MIN_MOVING_SPEED_KMH = 1.0
internal const val MIN_MOVEMENT_DISTANCE_M = 3.0
internal const val SAMPLE_INTERVAL_TOLERANCE_MS = 2_500L
internal const val GPS_ONLY_TRACE_MIN_SPEED_KMH = 10.0
internal const val VEHICLE_BLUETOOTH_IDLE_TIMEOUT_MS = 30 * 60_000L
internal const val BLUETOOTH_DISCONNECT_CONFIRM_MS = 60_000L

internal data class TripMovementAssessment(
    val speedKmh: Double,
    val moving: Boolean,
)

internal data class TraceDecision(
    val carMoving: Boolean,
    val recordTrace: Boolean,
)

/**
 * Détermine si le véhicule bouge à partir de la vitesse GPS ou, si elle est absente,
 * de la distance parcourue depuis le dernier point GPS.
 */
internal fun assessTripMovement(
    hasSpeed: Boolean,
    speedMs: Float,
    movedMeters: Double,
    elapsedMs: Long,
): TripMovementAssessment {
    val reportedSpeedKmh = if (hasSpeed && speedMs >= 0f) speedMs * 3.6 else null
    val derivedSpeedKmh = if (elapsedMs > 0L) {
        movedMeters / (elapsedMs / 1_000.0) * 3.6
    } else {
        null
    }
    val speedKmh = reportedSpeedKmh?.takeIf { it > 0.0 } ?: derivedSpeedKmh ?: 0.0
    val moving = if (reportedSpeedKmh != null) {
        reportedSpeedKmh >= MIN_MOVING_SPEED_KMH || movedMeters >= MIN_MOVEMENT_DISTANCE_M
    } else {
        movedMeters >= MIN_MOVEMENT_DISTANCE_M
    }
    return TripMovementAssessment(speedKmh = speedKmh, moving = moving)
}

/**
 * Décide si la trace GPS doit être enregistrée, uniquement à partir du GPS.
 * En auto hors Bluetooth véhicule, un seuil de 10 km/h ignore la marche.
 * Bluetooth véhicule connecté, le moindre mouvement GPS réel est conservé
 * pour enregistrer les embouteillages et la circulation lente.
 */
internal fun decideTraceRecording(
    autoStarted: Boolean,
    gps: TripMovementAssessment,
    vehicleBluetoothConnected: Boolean,
): TraceDecision {
    if (!autoStarted) {
        return TraceDecision(carMoving = gps.moving, recordTrace = gps.moving)
    }
    val driving = if (vehicleBluetoothConnected) {
        gps.moving
    } else {
        gps.moving && gps.speedKmh >= GPS_ONLY_TRACE_MIN_SPEED_KMH
    }
    return TraceDecision(carMoving = driving, recordTrace = driving)
}

/**
 * Délai d'immobilité avant arrêt automatique : le délai configuré hors Bluetooth,
 * et un plafond de sécurité de 30 min quand le Bluetooth véhicule reste connecté.
 */
internal fun effectiveIdleTimeoutMs(
    configuredIdleTimeoutMs: Long,
    vehicleBluetoothConnected: Boolean,
): Long = if (vehicleBluetoothConnected) {
    VEHICLE_BLUETOOTH_IDLE_TIMEOUT_MS
} else {
    configuredIdleTimeoutMs
}

internal fun shouldSampleLocation(nowMs: Long, lastSampleMs: Long): Boolean =
    lastSampleMs <= 0L || nowMs - lastSampleMs >= SAMPLE_INTERVAL_TOLERANCE_MS

/** Un trajet sans aucun point GPS n'est jamais conservé dans l'historique. */
internal fun shouldDiscardEmptyTrip(pointCount: Int): Boolean = pointCount <= 0
