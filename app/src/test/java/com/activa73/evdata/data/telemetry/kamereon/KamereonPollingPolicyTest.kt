package com.activa73.evdata.data.telemetry.kamereon

import com.activa73.evdata.domain.model.ChargingStatus
import com.activa73.evdata.domain.model.TelemetryFetchMode
import com.activa73.evdata.domain.model.TelemetrySnapshot
import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KamereonPollingPolicyTest {

    private val baseMs = 1_700_000_000_000L

    private fun snapshot(
        chargingStatus: ChargingStatus = ChargingStatus.IDLE,
        chargingPowerKw: Double? = null,
        speedKmh: Double? = null,
        odometerKm: Double? = null,
        latitude: Double? = null,
        longitude: Double? = null,
    ) = TelemetrySnapshot(
        timestamp = Instant.fromEpochMilliseconds(baseMs),
        chargingStatus = chargingStatus,
        chargingPowerKw = chargingPowerKw,
        speedKmh = speedKmh,
        odometerKm = odometerKm,
        latitude = latitude,
        longitude = longitude,
    )

    @Test
    fun `interval is ten minutes idle one minute charging and thirty seconds active`() {
        val policy = KamereonPollingPolicy()

        assertEquals(600_000L, policy.nextDelayMs(baseMs, charging = false, active = false))
        assertEquals(60_000L, policy.nextDelayMs(baseMs, charging = true, active = false))
        assertEquals(30_000L, policy.nextDelayMs(baseMs, charging = false, active = true))
        assertEquals(60_000L, policy.nextDelayMs(baseMs, charging = true, active = true))
    }

    @Test
    fun `rate limit remaining is exposed and clears after backoff`() {
        val policy = KamereonPollingPolicy()

        policy.onRateLimited(baseMs, retryAfterMs = 120_000L)
        assertEquals(120_000L, policy.rateLimitRemainingMs(baseMs))
        assertEquals(60_000L, policy.rateLimitRemainingMs(baseMs + 60_000L))
        assertEquals(0L, policy.rateLimitRemainingMs(baseMs + 120_000L))
    }

    @Test
    fun `rate limit applies exponential backoff and resets on success`() {
        val policy = KamereonPollingPolicy()
        var now = baseMs

        policy.onRateLimited(now)
        assertEquals(60_000L, policy.nextDelayMs(now, charging = false, active = false))
        now += 60_000L
        policy.onRateLimited(now)
        assertEquals(120_000L, policy.nextDelayMs(now, charging = false, active = true))
        now += 120_000L
        policy.onRateLimited(now)
        assertEquals(240_000L, policy.nextDelayMs(now, charging = true, active = false))

        policy.onSuccess()
        assertEquals(600_000L, policy.nextDelayMs(now, charging = false, active = false))
    }

    @Test
    fun `retry after header is honored and capped`() {
        val policy = KamereonPollingPolicy()

        policy.onRateLimited(baseMs, retryAfterMs = 300_000L)
        assertEquals(300_000L, policy.nextDelayMs(baseMs, charging = false, active = true))

        policy.onRateLimited(baseMs, retryAfterMs = 24 * 3_600_000L)
        assertEquals(KamereonPollingPolicy.MAX_RATE_LIMIT_BACKOFF_MS, policy.nextDelayMs(baseMs, charging = false, active = false))
    }

    @Test
    fun `parses retry after seconds and ignores invalid values`() {
        assertEquals(120_000L, parseRetryAfterMs("120"))
        assertEquals(0L, parseRetryAfterMs("0"))
        assertEquals(null, parseRetryAfterMs("nope"))
        assertEquals(null, parseRetryAfterMs(null))
    }

    @Test
    fun `fetch mode uses lightweight for trips battery only for charging and full otherwise`() {
        assertEquals(
            TelemetryFetchMode.LIGHTWEIGHT,
            selectTelemetryFetchMode(activeTrip = true, charging = true),
        )
        assertEquals(
            TelemetryFetchMode.BATTERY_ONLY,
            selectTelemetryFetchMode(activeTrip = false, charging = true),
        )
        assertEquals(
            TelemetryFetchMode.FULL,
            selectTelemetryFetchMode(activeTrip = false, charging = false),
        )
    }

    @Test
    fun `vehicle is charging when charging status or power is positive`() {
        assertTrue(isVehicleCharging(snapshot(chargingStatus = ChargingStatus.CHARGING)))
        assertTrue(isVehicleCharging(snapshot(chargingPowerKw = 7.0)))
        assertFalse(isVehicleCharging(snapshot()))
    }

    @Test
    fun `vehicle is active when trip active or moving`() {
        assertTrue(isVehicleActive(snapshot(speedKmh = 1.0), null, false))
        assertTrue(isVehicleActive(snapshot(), null, true))
        assertFalse(isVehicleActive(snapshot(), null, false))
    }

    @Test
    fun `vehicle is active when odometer or gps moved since previous poll`() {
        val before = snapshot(odometerKm = 1_000.0, latitude = 48.8566, longitude = 2.3522)

        assertTrue(isVehicleActive(snapshot(odometerKm = 1_001.0), before, false))
        assertTrue(isVehicleActive(snapshot(latitude = 48.8576, longitude = 2.3522), before, false))
        assertFalse(isVehicleActive(snapshot(odometerKm = 1_001.0), null, false))
    }
}
