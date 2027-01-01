package com.activa73.evdata.service

import com.activa73.evdata.domain.model.ObdTelemetry
import com.activa73.evdata.domain.model.TelemetrySnapshot
import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TripObdAggregatorTest {

    private fun snapshot(
        ms: Long,
        powerKw: Double? = null,
        speedKmh: Double? = null,
        odometerKm: Double? = null,
    ) = TelemetrySnapshot(
        timestamp = Instant.fromEpochMilliseconds(ms),
        obd = ObdTelemetry(
            updatedAt = Instant.fromEpochMilliseconds(ms),
            packPowerKw = powerKw,
            speedKmh = speedKmh,
            odometerKm = odometerKm,
        ),
    )

    @Test
    fun `integre l energie consommee et regeneree depuis la puissance`() {
        val aggregator = TripObdAggregator()
        aggregator.record(snapshot(0L, powerKw = 0.0))
        aggregator.record(snapshot(10_000L, powerKw = 10.0))
        aggregator.record(snapshot(20_000L, powerKw = 10.0))
        aggregator.record(snapshot(30_000L, powerKw = -20.0))

        assertTrue(aggregator.hasEnergyIntegration)
        assertEquals(5.0 * 10.0 / 3_600.0 + 10.0 * 10.0 / 3_600.0, aggregator.consumedEnergyKwh, 1e-9)
        assertEquals(5.0 * 10.0 / 3_600.0, aggregator.regeneratedEnergyKwh, 1e-9)
        assertEquals(4, aggregator.recordedSamples)
    }

    @Test
    fun `ignore les segments trop longs et les mesures sans puissance`() {
        val aggregator = TripObdAggregator()
        aggregator.record(snapshot(0L, powerKw = 10.0))
        aggregator.record(snapshot(300_000L, powerKw = 10.0))
        aggregator.record(snapshot(310_000L, powerKw = null))

        assertFalse(aggregator.hasEnergyIntegration)
        assertEquals(0.0, aggregator.consumedEnergyKwh, 0.0)
    }

    @Test
    fun `calcule vitesse moyenne max et derniere puissance fraiche`() {
        val aggregator = TripObdAggregator()
        aggregator.record(snapshot(0L, speedKmh = 20.0, powerKw = 5.0))
        aggregator.record(snapshot(10_000L, speedKmh = 60.0, powerKw = 15.0))

        assertEquals(40.0, aggregator.averageSpeedKmh!!, 1e-9)
        assertEquals(60.0, aggregator.maxSpeedKmh!!, 1e-9)
        assertEquals(15.0, aggregator.freshPowerKw(30_000L, 45_000L)!!, 1e-9)
        assertNull(aggregator.freshPowerKw(60_000L, 45_000L))
    }

    @Test
    fun `utilise le delta odometre seulement s il est coherent avec le gps`() {
        val aggregator = TripObdAggregator()
        aggregator.record(snapshot(0L, odometerKm = 1000.0))
        aggregator.record(snapshot(10_000L, odometerKm = 1005.2))

        assertEquals(5.2, aggregator.distanceKm(5.0), 1e-9)
        assertEquals(10.0, aggregator.distanceKm(10.0), 1e-9)
        assertEquals(5.2, aggregator.distanceKm(0.0), 1e-9)
    }
}
