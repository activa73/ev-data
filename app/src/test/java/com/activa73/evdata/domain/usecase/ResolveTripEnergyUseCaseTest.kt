package com.activa73.evdata.domain.usecase

import com.activa73.evdata.domain.model.Trip
import com.activa73.evdata.domain.model.TripMetrics
import com.activa73.evdata.domain.model.TripSummary
import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ResolveTripEnergyUseCaseTest {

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
    fun `calibrated trip uses stored consumption for net and cost consistency`() {
        val energy = resolveTripEnergy(trip())

        assertTrue(energy.batteryCalibrated)
        assertEquals(5.2, energy.netKwh!!, 1e-9)
        assertEquals(1.5, energy.recoveredKwh!!, 1e-9)
        assertEquals(6.7, energy.grossTractionKwh!!, 1e-9)
        assertEquals(26.0, energy.consumptionKwh100Km!!, 1e-9)
        assertEquals(1.5 / 6.7 * 100.0, energy.recoveredSharePct!!, 1e-9)
    }

    @Test
    fun `uncalibrated trip subtracts regen from model traction`() {
        val energy = resolveTripEnergy(
            trip(
                distanceKm = 4.0,
                energyConsumedKwh = 1.0,
                regeneratedKwh = 0.1,
                consumptionKwh100Km = 25.0,
            ),
        )

        assertFalse(energy.batteryCalibrated)
        assertEquals(0.9, energy.netKwh!!, 1e-9)
        assertEquals(1.0, energy.grossTractionKwh!!, 1e-9)
        assertEquals(22.5, energy.consumptionKwh100Km!!, 1e-9)
        assertEquals(10.0, energy.recoveredSharePct!!, 1e-9)
    }

    @Test
    fun `old trip with unknown regen keeps net equal to gross`() {
        val energy = resolveTripEnergy(
            trip(
                distanceKm = 20.0,
                startBatteryPct = null,
                endBatteryPct = null,
                energyConsumedKwh = 4.0,
                regeneratedKwh = 0.0,
                consumptionKwh100Km = 20.0,
            ),
        )

        assertEquals(4.0, energy.netKwh!!, 1e-9)
        assertNull(energy.recoveredKwh)
        assertEquals(4.0, energy.grossTractionKwh!!, 1e-9)
        assertEquals(20.0, energy.consumptionKwh100Km!!, 1e-9)
        assertNull(energy.recoveredSharePct)
    }

    @Test
    fun `missing consumption falls back to clamped battery calibration`() {
        val energy = resolveTripEnergy(
            trip(
                distanceKm = 20.0,
                energyConsumedKwh = 1.0,
                regeneratedKwh = 0.0,
                consumptionKwh100Km = null,
            ),
        )

        assertTrue(energy.batteryCalibrated)
        assertEquals(1.8, energy.netKwh!!, 1e-9)
        assertEquals(9.0, energy.consumptionKwh100Km!!, 1e-9)
    }

    @Test
    fun `no energy data returns null values`() {
        val energy = resolveTripEnergy(
            trip(
                distanceKm = 0.0,
                startBatteryPct = null,
                endBatteryPct = null,
                energyConsumedKwh = 0.0,
                regeneratedKwh = 0.0,
                consumptionKwh100Km = null,
            ),
        )

        assertNull(energy.netKwh)
        assertNull(energy.recoveredKwh)
        assertNull(energy.grossTractionKwh)
        assertNull(energy.consumptionKwh100Km)
        assertNull(energy.recoveredSharePct)
    }
}
