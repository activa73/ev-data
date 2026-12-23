package com.r5companion.ui.trips

import com.r5companion.domain.model.Trip
import com.r5companion.domain.model.TripMetrics
import com.r5companion.domain.model.TripSummary
import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TripEnergyBreakdownTest {

    private fun trip(
        distanceKm: Double = 20.0,
        startBatteryPct: Int? = 80,
        endBatteryPct: Int? = 70,
        energyConsumedKwh: Double = 10.0,
        regeneratedKwh: Double = 1.5,
        consumptionKwh100Km: Double? = 26.0,
        capacityKwh: Double = 52.0,
    ) = Trip(
        summary = TripSummary(
            id = "trip",
            vehicleProfileId = "test",
            vehicleProfileName = "Test",
            batteryCapacityKwh = capacityKwh,
            startTime = Instant.parse("2026-12-23T08:00:00Z"),
            endTime = Instant.parse("2026-12-23T08:30:00Z"),
            startBatteryPct = startBatteryPct,
            endBatteryPct = endBatteryPct,
        ),
        metrics = TripMetrics(
            distanceKm = distanceKm,
            energyConsumedKwh = energyConsumedKwh,
            regeneratedKwh = regeneratedKwh,
            consumptionKwh100Km = consumptionKwh100Km,
        ),
    )

    @Test
    fun `uses battery net energy and estimated regen when calibration applies`() {
        val result = computeTripEnergyBreakdown(trip())

        assertEquals(5.2, result.netKwh!!, 1e-9)
        assertEquals(1.5, result.recoveredKwh!!, 1e-9)
        assertEquals(6.7, result.tractionKwh!!, 1e-9)
        assertEquals(1.5 / 6.7 * 100.0, result.recoveredSharePct!!, 1e-9)
    }

    @Test
    fun `falls back to calibrated consumption when calibration is not applicable`() {
        val result = computeTripEnergyBreakdown(
            trip(
                distanceKm = 4.0,
                consumptionKwh100Km = 25.0,
            ),
        )

        assertEquals(1.0, result.netKwh!!, 1e-9)
        assertEquals(2.5, result.tractionKwh!!, 1e-9)
        assertEquals(1.5 / 2.5 * 100.0, result.recoveredSharePct!!, 1e-9)
    }

    @Test
    fun `falls back to model net when consumption is missing`() {
        val result = computeTripEnergyBreakdown(
            trip(
                distanceKm = 2.0,
                startBatteryPct = null,
                endBatteryPct = null,
                energyConsumedKwh = 4.0,
                regeneratedKwh = 1.0,
                consumptionKwh100Km = null,
            ),
        )

        assertEquals(3.0, result.netKwh!!, 1e-9)
        assertEquals(4.0, result.tractionKwh!!, 1e-9)
        assertEquals(25.0, result.recoveredSharePct!!, 1e-9)
    }

    @Test
    fun `missing regen displays null values for recovered data`() {
        val result = computeTripEnergyBreakdown(trip(regeneratedKwh = 0.0))

        assertEquals(5.2, result.netKwh!!, 1e-9)
        assertNull(result.recoveredKwh)
        assertNull(result.tractionKwh)
        assertNull(result.recoveredSharePct)
    }

    @Test
    fun `no energy data returns null values`() {
        val result = computeTripEnergyBreakdown(
            trip(
                distanceKm = 0.0,
                startBatteryPct = null,
                endBatteryPct = null,
                energyConsumedKwh = 0.0,
                regeneratedKwh = 0.0,
                consumptionKwh100Km = null,
            ),
        )

        assertNull(result.netKwh)
        assertNull(result.recoveredKwh)
        assertNull(result.tractionKwh)
        assertNull(result.recoveredSharePct)
    }
}
