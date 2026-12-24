package com.activa73.evdata.service

import com.activa73.evdata.domain.model.ChargingStatus
import com.activa73.evdata.domain.model.TelemetrySnapshot
import kotlinx.datetime.Instant
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VehicleMotionTest {

    private val baseMs = 1_700_000_000_000L

    private fun snapshot(
        second: Long = 0,
        speedKmh: Double? = null,
        odometerKm: Double? = null,
        latitude: Double? = null,
        longitude: Double? = null,
        chargingStatus: ChargingStatus = ChargingStatus.IDLE,
    ) = TelemetrySnapshot(
        timestamp = Instant.fromEpochMilliseconds(baseMs + second * 1_000L),
        speedKmh = speedKmh,
        odometerKm = odometerKm,
        latitude = latitude,
        longitude = longitude,
        chargingStatus = chargingStatus,
    )

    @Test
    fun `first telemetry snapshot establishes baseline without movement decision`() {
        val update = trackVehicleMotion(
            state = VehicleMotionTrackerState(),
            snapshot = snapshot(odometerKm = 1_000.0, latitude = 48.85, longitude = 2.35),
            nowMs = baseMs,
        )

        assertNull(update.moving)
        assertNull(update.updatedAtMs)
        assertTrue(update.state.lastOdometerKm == 1_000.0)
    }

    @Test
    fun `odometer increase marks vehicle moving and stationary marks stopped`() {
        val baseline = trackVehicleMotion(
            state = VehicleMotionTrackerState(),
            snapshot = snapshot(odometerKm = 1_000.0, latitude = 48.85, longitude = 2.35),
            nowMs = baseMs,
        ).state

        val moving = trackVehicleMotion(
            state = baseline,
            snapshot = snapshot(second = 30, odometerKm = 1_000.04, latitude = 48.85, longitude = 2.35),
            nowMs = baseMs + 30_000L,
        )
        assertTrue(moving.moving == true)
        assertTrue(moving.updatedAtMs == baseMs + 30_000L)

        val stopped = trackVehicleMotion(
            state = moving.state,
            snapshot = snapshot(second = 60, odometerKm = 1_000.04, latitude = 48.85, longitude = 2.35),
            nowMs = baseMs + 60_000L,
        )
        assertFalse(stopped.moving == true)
    }

    @Test
    fun `charging always reports not moving`() {
        val baseline = trackVehicleMotion(
            state = VehicleMotionTrackerState(),
            snapshot = snapshot(odometerKm = 1_000.0),
            nowMs = baseMs,
        ).state

        val update = trackVehicleMotion(
            state = baseline,
            snapshot = snapshot(
                second = 30,
                odometerKm = 1_001.0,
                chargingStatus = ChargingStatus.CHARGING,
            ),
            nowMs = baseMs + 30_000L,
        )

        assertFalse(update.moving == true)
    }

    @Test
    fun `bluetooth disconnect freezes trace even if telemetry says moving`() {
        val decision = decideTraceRecording(
            autoStarted = true,
            bluetoothDisconnected = true,
            gps = TripMovementAssessment(speedKmh = 50.0, moving = true),
            telemetryMoving = true,
            telemetryAgeMs = 1_000L,
        )

        assertFalse(decision.recordTrace)
        assertFalse(decision.carMoving)
    }

    @Test
    fun `stationary vehicle telemetry ignores walking phone gps`() {
        val decision = decideTraceRecording(
            autoStarted = true,
            bluetoothDisconnected = false,
            gps = TripMovementAssessment(speedKmh = 5.0, moving = true),
            telemetryMoving = false,
            telemetryAgeMs = 10_000L,
        )

        assertFalse(decision.recordTrace)
    }

    @Test
    fun `moving vehicle telemetry allows slow maneuvers`() {
        val decision = decideTraceRecording(
            autoStarted = true,
            bluetoothDisconnected = false,
            gps = TripMovementAssessment(speedKmh = 5.0, moving = true),
            telemetryMoving = true,
            telemetryAgeMs = 10_000L,
        )

        assertTrue(decision.recordTrace)
    }

    @Test
    fun `stale telemetry falls back to car speed threshold and ignores walking`() {
        val walking = decideTraceRecording(
            autoStarted = true,
            bluetoothDisconnected = false,
            gps = TripMovementAssessment(speedKmh = 5.0, moving = true),
            telemetryMoving = null,
            telemetryAgeMs = null,
        )
        val driving = decideTraceRecording(
            autoStarted = true,
            bluetoothDisconnected = false,
            gps = TripMovementAssessment(speedKmh = 20.0, moving = true),
            telemetryMoving = null,
            telemetryAgeMs = null,
        )
        val oldTelemetry = decideTraceRecording(
            autoStarted = true,
            bluetoothDisconnected = false,
            gps = TripMovementAssessment(speedKmh = 20.0, moving = true),
            telemetryMoving = false,
            telemetryAgeMs = TELEMETRY_MOTION_FRESH_MS + 1_000L,
        )

        assertFalse(walking.recordTrace)
        assertTrue(driving.recordTrace)
        assertTrue(oldTelemetry.recordTrace)
    }

    @Test
    fun `manual recording keeps existing gps behavior`() {
        val decision = decideTraceRecording(
            autoStarted = false,
            bluetoothDisconnected = true,
            gps = TripMovementAssessment(speedKmh = 5.0, moving = true),
            telemetryMoving = false,
            telemetryAgeMs = 1_000L,
        )

        assertTrue(decision.recordTrace)
    }
}
