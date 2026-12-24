package com.activa73.evdata.domain.usecase

import com.activa73.evdata.domain.model.Charge
import com.activa73.evdata.domain.model.Trip
import com.activa73.evdata.domain.model.TripMetrics
import com.activa73.evdata.domain.model.TripSummary
import com.activa73.evdata.domain.model.UserSettings
import com.activa73.evdata.domain.model.VehicleProfilePreset
import com.activa73.evdata.domain.model.VehicleSpecs
import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class BuildPeriodComparisonUseCaseTest {

    private val useCase = BuildPeriodComparisonUseCase(BuildPeriodSummaryUseCase())
    private val zone = ZoneId.of("Europe/Paris")

    private val settings = UserSettings(
        activeProfile = VehicleSpecs(
            id = "test",
            name = "Test",
            preset = VehicleProfilePreset.CUSTOM,
            batteryCapacityKwh = 52.0,
            massKg = 1500.0,
            frontalAreaDrag = 0.68,
            rollingResistance = 0.011,
            maxTractionPowerKw = 110.0,
            maxRegenPowerKw = -65.0,
        ),
    )

    private fun trip(id: String, instant: String, distanceKm: Double) = Trip(
        summary = TripSummary(
            id = id,
            vehicleProfileId = "test",
            vehicleProfileName = "Test",
            batteryCapacityKwh = 52.0,
            startTime = Instant.parse(instant),
        ),
        metrics = TripMetrics(
            distanceKm = distanceKm,
            energyConsumedKwh = distanceKm / 5.0,
        ),
    )

    private fun charge(id: String, instant: String, costEur: Double) = Charge(
        id = id,
        vehicleProfileId = "test",
        vehicleProfileName = "Test",
        batteryCapacityKwh = 52.0,
        startTime = Instant.parse(instant),
        energyAddedKwh = 10.0,
        costEur = costEur,
    )

    @Test
    fun `current month compares to same elapsed days of previous month`() {
        val trips = listOf(
            trip("dec-10", "2026-12-10T09:00:00Z", 60.0),
            trip("dec-23", "2026-12-23T09:00:00Z", 40.0),
            trip("nov-10", "2026-11-10T09:00:00Z", 50.0),
            trip("nov-23", "2026-11-23T09:00:00Z", 30.0),
            trip("nov-25", "2026-11-25T09:00:00Z", 100.0),
        )
        val charges = listOf(
            charge("dec-c1", "2026-12-05T09:00:00Z", 10.0),
            charge("dec-c2", "2026-12-15T09:00:00Z", 20.0),
            charge("nov-c1", "2026-11-05T09:00:00Z", 10.0),
            charge("nov-c2", "2026-11-15T09:00:00Z", 10.0),
        )

        val comparison = useCase(
            trips = trips,
            charges = charges,
            period = Period.MOIS,
            settings = settings,
            referenceDate = LocalDate.of(2026, 12, 23),
            today = LocalDate.of(2026, 12, 23),
            zone = zone,
        )

        assertTrue(comparison.comparableToDate)
        assertTrue(comparison.hasPreviousData)
        assertEquals(100.0, comparison.current.distanceKm, 1e-9)
        assertEquals(80.0, comparison.previous!!.distanceKm, 1e-9)
        assertEquals(25.0, comparison.distanceKm.percentChange!!, 1e-9)
        assertEquals(0.0, comparison.tripCount.percentChange!!, 1e-9)
        assertEquals(0.0, comparison.consumptionKwh100Km.percentChange!!, 1e-9)
        assertEquals(50.0, comparison.electricityCostEur.percentChange!!, 1e-9)
    }

    @Test
    fun `past month compares full previous period`() {
        val trips = listOf(
            trip("nov-25", "2026-11-25T09:00:00Z", 50.0),
            trip("oct-31", "2026-10-31T09:00:00Z", 40.0),
            trip("sep-30", "2026-09-30T09:00:00Z", 80.0),
        )

        val comparison = useCase(
            trips = trips,
            charges = emptyList(),
            period = Period.MOIS,
            settings = settings,
            referenceDate = LocalDate.of(2026, 11, 15),
            today = LocalDate.of(2026, 12, 23),
            zone = zone,
        )

        assertFalse(comparison.comparableToDate)
        assertEquals(50.0, comparison.current.distanceKm, 1e-9)
        assertEquals(40.0, comparison.previous!!.distanceKm, 1e-9)
        assertEquals(25.0, comparison.distanceKm.percentChange!!, 1e-9)
    }

    @Test
    fun `current week compares same weekdays of previous week`() {
        val trips = listOf(
            trip("mon", "2026-12-21T09:00:00Z", 10.0),
            trip("wed", "2026-12-23T09:00:00Z", 10.0),
            trip("prev-mon", "2026-12-14T09:00:00Z", 15.0),
            trip("prev-wed", "2026-12-16T09:00:00Z", 5.0),
            trip("prev-thu", "2026-12-17T09:00:00Z", 100.0),
        )

        val comparison = useCase(
            trips = trips,
            charges = emptyList(),
            period = Period.SEMAINE,
            settings = settings,
            referenceDate = LocalDate.of(2026, 12, 23),
            today = LocalDate.of(2026, 12, 23),
            zone = zone,
        )

        assertTrue(comparison.comparableToDate)
        assertEquals(20.0, comparison.current.distanceKm, 1e-9)
        assertEquals(20.0, comparison.previous!!.distanceKm, 1e-9)
    }

    @Test
    fun `missing previous data yields null percentages`() {
        val comparison = useCase(
            trips = listOf(trip("dec", "2026-12-10T09:00:00Z", 10.0)),
            charges = emptyList(),
            period = Period.MOIS,
            settings = settings,
            referenceDate = LocalDate.of(2026, 12, 23),
            today = LocalDate.of(2026, 12, 23),
            zone = zone,
        )

        assertFalse(comparison.hasPreviousData)
        assertNull(comparison.distanceKm.previous)
        assertNull(comparison.distanceKm.percentChange)
        assertNull(comparison.electricityCostEur.previous)
        assertNull(comparison.electricityCostEur.percentChange)
    }

    @Test
    fun `total period has no previous comparison`() {
        val comparison = useCase(
            trips = listOf(
                trip("old", "2024-01-10T09:00:00Z", 10.0),
                trip("new", "2026-12-10T09:00:00Z", 20.0),
            ),
            charges = emptyList(),
            period = Period.TOUT,
            settings = settings,
            referenceDate = LocalDate.of(2026, 12, 23),
            today = LocalDate.of(2026, 12, 23),
            zone = zone,
        )

        assertFalse(comparison.comparableToDate)
        assertFalse(comparison.hasPreviousData)
        assertNull(comparison.previous)
        assertEquals(30.0, comparison.current.distanceKm, 1e-9)
        assertNull(comparison.distanceKm.percentChange)
    }
}
