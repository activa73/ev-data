package com.activa73.evdata.data.worker

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TripStartMonitorPolicyTest {

    private val startedAt = 1_700_000_000_000L

    @Test
    fun `continues while no trip is active and within duration cap`() {
        assertTrue(
            shouldContinueTripStartMonitoring(
                startedAtMs = startedAt,
                nowMs = startedAt + 60_000L,
                hasActiveTrip = false,
            ),
        )
    }

    @Test
    fun `stops as soon as a trip is active`() {
        assertFalse(
            shouldContinueTripStartMonitoring(
                startedAtMs = startedAt,
                nowMs = startedAt + 60_000L,
                hasActiveTrip = true,
            ),
        )
    }

    @Test
    fun `stops at the end of the bounded observation window`() {
        assertFalse(
            shouldContinueTripStartMonitoring(
                startedAtMs = startedAt,
                nowMs = startedAt + TRIP_START_MONITOR_MAX_DURATION_MS,
                hasActiveTrip = false,
            ),
        )
        assertTrue(
            shouldContinueTripStartMonitoring(
                startedAtMs = startedAt,
                nowMs = startedAt + TRIP_START_MONITOR_MAX_DURATION_MS - 1L,
                hasActiveTrip = false,
            ),
        )
    }
}
