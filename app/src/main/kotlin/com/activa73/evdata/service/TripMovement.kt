package com.activa73.evdata.service

internal const val MIN_MOVING_SPEED_KMH = 1.0
internal const val MIN_MOVEMENT_DISTANCE_M = 3.0
internal const val SAMPLE_INTERVAL_TOLERANCE_MS = 2_500L

internal data class TripMovementAssessment(
    val speedKmh: Double,
    val moving: Boolean,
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

internal fun shouldSampleLocation(nowMs: Long, lastSampleMs: Long): Boolean =
    lastSampleMs <= 0L || nowMs - lastSampleMs >= SAMPLE_INTERVAL_TOLERANCE_MS

/** Un trajet sans aucun point GPS n'est jamais conservé dans l'historique. */
internal fun shouldDiscardEmptyTrip(pointCount: Int): Boolean = pointCount <= 0
