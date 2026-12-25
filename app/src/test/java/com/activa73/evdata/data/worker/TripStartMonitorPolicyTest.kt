package com.activa73.evdata.data.worker

import com.activa73.evdata.domain.usecase.TripDetectionDecision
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
                decision = TripDetectionDecision.NONE,
                hasActiveTrip = false,
            ),
        )
    }

    @Test
    fun `retries after a start decision while no trip is active`() {
        assertTrue(
            shouldContinueTripStartMonitoring(
                startedAtMs = startedAt,
                nowMs = startedAt + 60_000L,
                decision = TripDetectionDecision.START,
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
                decision = TripDetectionDecision.NONE,
                hasActiveTrip = true,
            ),
        )
        assertFalse(
            shouldContinueTripStartMonitoring(
                startedAtMs = startedAt,
                nowMs = startedAt + 60_000L,
                decision = TripDetectionDecision.START,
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
                decision = TripDetectionDecision.NONE,
                hasActiveTrip = false,
            ),
        )
        assertTrue(
            shouldContinueTripStartMonitoring(
                startedAtMs = startedAt,
                nowMs = startedAt + TRIP_START_MONITOR_MAX_DURATION_MS - 1L,
                decision = TripDetectionDecision.NONE,
                hasActiveTrip = false,
            ),
        )
    }

    @Test
    fun `stops on a stop decision`() {
        assertFalse(
            shouldContinueTripStartMonitoring(
                startedAtMs = startedAt,
                nowMs = startedAt + 60_000L,
                decision = TripDetectionDecision.STOP,
                hasActiveTrip = true,
            ),
        )
    }
}
