package com.r5companion.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TripMovementTest {

    @Test
    fun `uses reported gps speed when available`() {
        val result = assessTripMovement(
            hasSpeed = true,
            speedMs = 10f,
            movedMeters = 0.0,
            elapsedMs = 3_000L,
        )

        assertEquals(36.0, result.speedKmh, 1e-9)
        assertTrue(result.moving)
    }

    @Test
    fun `derives speed from displacement when gps speed is missing`() {
        val result = assessTripMovement(
            hasSpeed = false,
            speedMs = 0f,
            movedMeters = 30.0,
            elapsedMs = 3_000L,
        )

        assertEquals(36.0, result.speedKmh, 1e-9)
        assertTrue(result.moving)
    }

    @Test
    fun `ignores small stationary gps drift`() {
        val result = assessTripMovement(
            hasSpeed = false,
            speedMs = 0f,
            movedMeters = 1.0,
            elapsedMs = 3_000L,
        )

        assertFalse(result.moving)
    }

    @Test
    fun `accepts movement by distance even with low reported speed`() {
        val result = assessTripMovement(
            hasSpeed = true,
            speedMs = 0.1f,
            movedMeters = 8.0,
            elapsedMs = 3_000L,
        )

        assertTrue(result.moving)
    }
}
