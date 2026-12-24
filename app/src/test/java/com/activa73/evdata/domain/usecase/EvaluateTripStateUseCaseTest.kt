package com.activa73.evdata.domain.usecase

import com.activa73.evdata.domain.model.ChargingStatus
import com.activa73.evdata.domain.model.TelemetrySnapshot
import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EvaluateTripStateUseCaseTest {

    private val useCase = EvaluateTripStateUseCase()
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
    fun `moving vehicle without active trip starts a trip`() {
        val result = useCase(snapshot(speedKmh = 20.0), TripDetectionState(), activeTrip = false, idleTimeoutMs = 600_000L)

        assertTrue(result.moving)
        assertEquals(TripDetectionDecision.START, result.decision)
    }

    @Test
    fun `active trip while moving stays active`() {
        val state = TripDetectionState(lastMovingTimestampMs = baseMs)
        val result = useCase(snapshot(second = 3, speedKmh = 20.0), state, activeTrip = true, idleTimeoutMs = 600_000L)

        assertEquals(TripDetectionDecision.NONE, result.decision)
    }

    @Test
    fun `stationary vehicle triggers stop after idle timeout`() {
        val state = TripDetectionState(lastMovingTimestampMs = baseMs - 20 * 60_000L)
        val result = useCase(snapshot(speedKmh = 0.0), state, activeTrip = true, idleTimeoutMs = 600_000L)

        assertFalse(result.moving)
        assertEquals(TripDetectionDecision.STOP, result.decision)
    }

    @Test
    fun `manual recording is not stopped by stationary telemetry`() {
        val state = TripDetectionState(lastMovingTimestampMs = baseMs - 20 * 60_000L)
        val result = useCase(
            snapshot(speedKmh = 0.0),
            state,
            activeTrip = true,
            idleTimeoutMs = 600_000L,
            autoRecording = false,
        )

        assertFalse(result.moving)
        assertEquals(TripDetectionDecision.NONE, result.decision)
    }

    @Test
    fun `stationary vehicle keeps trip before idle timeout`() {
        val state = TripDetectionState(lastMovingTimestampMs = baseMs - 60_000L)
        val result = useCase(snapshot(speedKmh = 0.0), state, activeTrip = true, idleTimeoutMs = 600_000L)

        assertEquals(TripDetectionDecision.NONE, result.decision)
    }

    @Test
    fun `odometer increase is detected as movement`() {
        val state = TripDetectionState(lastOdometerKm = 12_480.0)
        val result = useCase(snapshot(second = 15, odometerKm = 12_481.0), state, activeTrip = false, idleTimeoutMs = 600_000L)

        assertTrue(result.moving)
        assertEquals(TripDetectionDecision.START, result.decision)
    }

    @Test
    fun `gps displacement is detected as movement`() {
        val state = TripDetectionState(lastLatitude = 48.8566, lastLongitude = 2.3522)
        val result = useCase(
            snapshot(second = 5, latitude = 48.8576, longitude = 2.3522),
            state,
            activeTrip = false,
            idleTimeoutMs = 600_000L,
        )

        assertTrue(result.moving)
        assertEquals(TripDetectionDecision.START, result.decision)
    }

    @Test
    fun `charging status blocks trip start`() {
        val result = useCase(
            snapshot(speedKmh = 20.0, chargingStatus = ChargingStatus.CHARGING),
            TripDetectionState(),
            activeTrip = false,
            idleTimeoutMs = 600_000L,
        )

        assertFalse(result.moving)
        assertEquals(TripDetectionDecision.NONE, result.decision)
    }
}
