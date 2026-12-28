package com.activa73.evdata.data.location

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMotionTest {

    @Test
    fun `moving gps speed requires car threshold`() {
        assertFalse(isPhoneGpsMoving(null))
        assertFalse(isPhoneGpsMoving(0.0))
        assertFalse(isPhoneGpsMoving(9.9))
        assertTrue(isPhoneGpsMoving(10.0))
        assertTrue(isPhoneGpsMoving(45.0))
    }

    @Test
    fun `location age rejects stale and negative ages`() {
        assertFalse(isPhoneLocationAgeAcceptable(-1L))
        assertTrue(isPhoneLocationAgeAcceptable(0L))
        assertTrue(isPhoneLocationAgeAcceptable(PHONE_LOCATION_MAX_AGE_MS))
        assertFalse(isPhoneLocationAgeAcceptable(PHONE_LOCATION_MAX_AGE_MS + 1L))
    }

    @Test
    fun `boot grace rejects samples right after startup`() {
        assertTrue(isBootGraceActive(0L))
        assertTrue(isBootGraceActive(PHONE_BOOT_GRACE_MS - 1L))
        assertFalse(isBootGraceActive(PHONE_BOOT_GRACE_MS))
        assertFalse(isBootGraceActive(-1L))
    }

    @Test
    fun `speed accuracy rejects unknown or poor precision`() {
        assertTrue(isPhoneSpeedAccuracyAcceptable(null))
        assertTrue(isPhoneSpeedAccuracyAcceptable(0f))
        assertTrue(isPhoneSpeedAccuracyAcceptable(PHONE_SPEED_ACCURACY_MAX_MPS))
        assertFalse(isPhoneSpeedAccuracyAcceptable(PHONE_SPEED_ACCURACY_MAX_MPS + 0.1f))
        assertFalse(isPhoneSpeedAccuracyAcceptable(-0.1f))
        assertFalse(isPhoneSpeedAccuracyAcceptable(Float.NaN))
    }

    @Test
    fun `confirms two fresh moving samples with coherent displacement`() {
        val first = sample(
            elapsedRealtimeNanos = 10_000_000_000L,
            latitude = 45.0,
            longitude = 5.0,
        )
        val second = sample(
            elapsedRealtimeNanos = 13_000_000_000L,
            latitude = 45.00017,
            longitude = 5.0,
        )

        assertTrue(isConfirmedPhoneMovement(first, second))
    }

    @Test
    fun `rejects movement when either sample is not moving`() {
        val first = sample(elapsedRealtimeNanos = 10_000_000_000L)
        val second = sample(elapsedRealtimeNanos = 13_000_000_000L, speedKmh = 5.0)
        assertFalse(isConfirmedPhoneMovement(first, second))
        assertFalse(isConfirmedPhoneMovement(second, first))
    }

    @Test
    fun `rejects movement when samples are too close in time`() {
        val first = sample(elapsedRealtimeNanos = 10_000_000_000L)
        val second = sample(elapsedRealtimeNanos = 10_500_000_000L, latitude = 45.00017)

        assertFalse(isConfirmedPhoneMovement(first, second))
    }

    @Test
    fun `rejects movement with stale or imprecise samples`() {
        val first = sample(elapsedRealtimeNanos = 10_000_000_000L, ageMs = 30_000L)
        val second = sample(elapsedRealtimeNanos = 13_000_000_000L, latitude = 45.00017)
        assertFalse(isConfirmedPhoneMovement(first, second))

        val imprecise = sample(
            elapsedRealtimeNanos = 13_000_000_000L,
            latitude = 45.00017,
            speedAccuracyMps = PHONE_SPEED_ACCURACY_MAX_MPS + 1f,
        )
        assertFalse(
            isConfirmedPhoneMovement(
                sample(elapsedRealtimeNanos = 10_000_000_000L),
                imprecise,
            ),
        )
    }

    @Test
    fun `rejects movement when gps position stays stationary`() {
        val first = sample(elapsedRealtimeNanos = 10_000_000_000L)
        val second = sample(elapsedRealtimeNanos = 13_000_000_000L)

        assertFalse(isConfirmedPhoneMovement(first, second))
    }

    @Test
    fun `rejects movement when displacement is much smaller than speed`() {
        val first = sample(elapsedRealtimeNanos = 10_000_000_000L)
        val second = sample(
            elapsedRealtimeNanos = 13_000_000_000L,
            latitude = 45.00003,
        )

        assertFalse(isConfirmedPhoneMovement(first, second))
    }

    @Test
    fun `accepts two fresh moving samples without coordinates`() {
        val first = sample(
            elapsedRealtimeNanos = 10_000_000_000L,
            latitude = null,
            longitude = null,
        )
        val second = sample(
            elapsedRealtimeNanos = 13_000_000_000L,
            latitude = null,
            longitude = null,
        )

        assertTrue(isConfirmedPhoneMovement(first, second))
    }

    private fun sample(
        elapsedRealtimeNanos: Long,
        speedKmh: Double = 20.0,
        ageMs: Long = 500L,
        latitude: Double? = 45.0,
        longitude: Double? = 5.0,
        speedAccuracyMps: Float? = 1.0f,
    ) = PhoneMotionSample(
        provider = "gps",
        speedKmh = speedKmh,
        speedAccuracyMps = speedAccuracyMps,
        accuracyMeters = 5f,
        latitude = latitude,
        longitude = longitude,
        ageMs = ageMs,
        elapsedRealtimeNanos = elapsedRealtimeNanos,
    )
}
