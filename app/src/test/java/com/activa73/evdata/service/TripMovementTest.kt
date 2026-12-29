package com.activa73.evdata.service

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

    @Test
    fun `accepts first sample and tolerates slightly short gps interval`() {
        assertTrue(shouldSampleLocation(nowMs = 10_000L, lastSampleMs = 0L))
        assertTrue(shouldSampleLocation(nowMs = 12_900L, lastSampleMs = 10_000L))
        assertTrue(shouldSampleLocation(nowMs = 12_500L, lastSampleMs = 10_000L))
        assertFalse(shouldSampleLocation(nowMs = 12_400L, lastSampleMs = 10_000L))
    }

    @Test
    fun `discards only trips without any gps point`() {
        assertTrue(shouldDiscardEmptyTrip(0))
        assertFalse(shouldDiscardEmptyTrip(1))
        assertFalse(shouldDiscardEmptyTrip(12))
    }

    @Test
    fun `auto trace ignores walking below ten kmh without vehicle bluetooth`() {
        val decision = decideTraceRecording(
            autoStarted = true,
            gps = TripMovementAssessment(speedKmh = 5.0, moving = true),
            vehicleBluetoothConnected = false,
        )

        assertFalse(decision.recordTrace)
        assertFalse(decision.carMoving)
    }

    @Test
    fun `auto trace records low speed traffic with vehicle bluetooth connected`() {
        val decision = decideTraceRecording(
            autoStarted = true,
            gps = TripMovementAssessment(speedKmh = 5.0, moving = true),
            vehicleBluetoothConnected = true,
        )

        assertTrue(decision.recordTrace)
        assertTrue(decision.carMoving)
    }

    @Test
    fun `auto trace records driving above ten kmh without vehicle bluetooth`() {
        val decision = decideTraceRecording(
            autoStarted = true,
            gps = TripMovementAssessment(speedKmh = 20.0, moving = true),
            vehicleBluetoothConnected = false,
        )

        assertTrue(decision.recordTrace)
        assertTrue(decision.carMoving)
    }

    @Test
    fun `auto trace stops while stationary even with vehicle bluetooth connected`() {
        val decision = decideTraceRecording(
            autoStarted = true,
            gps = TripMovementAssessment(speedKmh = 0.0, moving = false),
            vehicleBluetoothConnected = true,
        )

        assertFalse(decision.recordTrace)
        assertFalse(decision.carMoving)
    }

    @Test
    fun `manual recording keeps existing gps behavior`() {
        val decision = decideTraceRecording(
            autoStarted = false,
            gps = TripMovementAssessment(speedKmh = 5.0, moving = true),
            vehicleBluetoothConnected = false,
        )

        assertTrue(decision.recordTrace)
    }

    @Test
    fun `effective idle timeout uses ten minute safety cap with vehicle bluetooth`() {
        assertEquals(10 * 60_000L, VEHICLE_BLUETOOTH_IDLE_TIMEOUT_MS)
        assertEquals(20_000L, BLUETOOTH_DISCONNECT_CONFIRM_MS)
        assertEquals(
            VEHICLE_BLUETOOTH_IDLE_TIMEOUT_MS,
            effectiveIdleTimeoutMs(
                configuredIdleTimeoutMs = 2 * 60_000L,
                vehicleBluetoothConnected = true,
            ),
        )
        assertEquals(
            VEHICLE_BLUETOOTH_IDLE_TIMEOUT_MS,
            effectiveIdleTimeoutMs(
                configuredIdleTimeoutMs = 30 * 60_000L,
                vehicleBluetoothConnected = true,
            ),
        )
        assertEquals(
            2 * 60_000L,
            effectiveIdleTimeoutMs(
                configuredIdleTimeoutMs = 2 * 60_000L,
                vehicleBluetoothConnected = false,
            ),
        )
    }
}
