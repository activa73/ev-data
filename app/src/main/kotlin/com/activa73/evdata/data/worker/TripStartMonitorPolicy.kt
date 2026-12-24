package com.activa73.evdata.data.worker

import com.activa73.evdata.domain.usecase.TripDetectionDecision

internal const val TRIP_START_MONITOR_FIRST_DELAY_SECONDS = 20L
internal const val TRIP_START_MONITOR_INTERVAL_SECONDS = 60L
internal const val TRIP_START_MONITOR_MAX_DURATION_MS = 15 * 60_000L

internal fun shouldContinueTripStartMonitoring(
    startedAtMs: Long,
    nowMs: Long,
    decision: TripDetectionDecision,
    hasActiveTrip: Boolean,
): Boolean = when {
    hasActiveTrip -> false
    decision != TripDetectionDecision.NONE -> false
    nowMs - startedAtMs >= TRIP_START_MONITOR_MAX_DURATION_MS -> false
    else -> true
}
