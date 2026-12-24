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
import org.junit.Test
import java.time.ZoneId

class BuildPeriodSummaryUseCaseTest {

    private val useCase = BuildPeriodSummaryUseCase()
    private val now = Instant.fromEpochMilliseconds(1_700_000_000_000L)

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
        thermalConsumptionL100 = 6.0,
        thermalFuelEurPerL = 1.80,
    )

    private fun trip(
        ageDays: Long,
        distanceKm: Double,
        estimatedCostEur: Double? = null,
    ) = Trip(
        summary = TripSummary(
            id = "trip-$ageDays-$distanceKm-$estimatedCostEur",
            vehicleProfileId = "test",
            vehicleProfileName = "Test",
            batteryCapacityKwh = 52.0,
            startTime = Instant.fromEpochMilliseconds(
                now.toEpochMilliseconds() - ageDays * 86_400_000L,
            ),
        ),
        metrics = TripMetrics(
            distanceKm = distanceKm,
            energyConsumedKwh = distanceKm / 10.0,
            regeneratedKwh = distanceKm / 100.0,
            estimatedCostEur = estimatedCostEur,
        ),
    )

    @Test
    fun `thermal comparator uses configured fuel consumption and price`() {
        val customSettings = settings.copy(
            thermalConsumptionL100 = 5.0,
            thermalFuelEurPerL = 2.0,
        )

        val summary = useCase(
            listOf(trip(1, 100.0)),
            emptyList(),
            Period.MOIS,
            customSettings,
            now,
        )

        assertEquals(10.0, summary.thermalCostEur, 1e-9)
    }

    @Test
    fun `month filter excludes older trips`() {
        val trips = listOf(trip(1, 100.0), trip(40, 500.0))

        val summary = useCase(trips, emptyList(), Period.MOIS, settings, now)

        assertEquals(1, summary.tripCount)
        assertEquals(100.0, summary.distanceKm, 1e-9)
        assertEquals(10.0, summary.energyConsumedKwh, 1e-9)
        assertEquals(1.0, summary.regeneratedKwh, 1e-9)
        assertEquals(9.0, summary.netEnergyKwh, 1e-9)
        assertEquals(9.0, summary.consumptionKwh100Km ?: 0.0, 1e-9)
    }

    @Test
    fun `thermal comparator computes net savings`() {
        val charge = Charge(
            id = "charge",
            vehicleProfileId = "test",
            vehicleProfileName = "Test",
            batteryCapacityKwh = 52.0,
            startTime = now,
            energyAddedKwh = 10.0,
            costEur = 2.0,
        )

        val summary = useCase(listOf(trip(1, 100.0)), listOf(charge), Period.MOIS, settings, now)

        assertEquals(10.8, summary.thermalCostEur, 1e-9)
        assertEquals(1, summary.chargeCount)
        assertEquals(2.0, summary.electricityCostEur, 1e-9)
        assertEquals(8.8, summary.savingsEur, 1e-9)
    }

    @Test
    fun `week summary starts on monday of current week`() {
        val now = Instant.parse("2026-12-23T11:00:00Z")
        val zone = ZoneId.of("Europe/Paris")
        val monday = Trip(
            summary = TripSummary(
                id = "monday",
                vehicleProfileId = "test",
                vehicleProfileName = "Test",
                batteryCapacityKwh = 52.0,
                startTime = Instant.parse("2026-12-21T09:00:00Z"),
            ),
            metrics = TripMetrics(distanceKm = 10.0, energyConsumedKwh = 2.0),
        )
        val previousSunday = Trip(
            summary = TripSummary(
                id = "sunday",
                vehicleProfileId = "test",
                vehicleProfileName = "Test",
                batteryCapacityKwh = 52.0,
                startTime = Instant.parse("2026-12-20T09:00:00Z"),
            ),
            metrics = TripMetrics(distanceKm = 100.0, energyConsumedKwh = 15.0),
        )

        val summary = useCase(
            listOf(monday, previousSunday),
            emptyList(),
            Period.SEMAINE,
            settings,
            now,
            zone,
        )

        assertEquals(1, summary.tripCount)
        assertEquals(10.0, summary.distanceKm, 1e-9)
    }

    @Test
    fun `month summary starts on first day of current month`() {
        val now = Instant.parse("2026-12-23T11:00:00Z")
        val zone = ZoneId.of("Europe/Paris")
        val december = Trip(
            summary = TripSummary(
                id = "december",
                vehicleProfileId = "test",
                vehicleProfileName = "Test",
                batteryCapacityKwh = 52.0,
                startTime = Instant.parse("2026-12-01T09:00:00Z"),
            ),
            metrics = TripMetrics(distanceKm = 10.0, energyConsumedKwh = 2.0),
        )
        val november = Trip(
            summary = TripSummary(
                id = "november",
                vehicleProfileId = "test",
                vehicleProfileName = "Test",
                batteryCapacityKwh = 52.0,
                startTime = Instant.parse("2026-11-30T09:00:00Z"),
            ),
            metrics = TripMetrics(distanceKm = 100.0, energyConsumedKwh = 15.0),
        )

        val summary = useCase(
            listOf(december, november),
            emptyList(),
            Period.MOIS,
            settings,
            now,
            zone,
        )

        assertEquals(1, summary.tripCount)
        assertEquals(10.0, summary.distanceKm, 1e-9)
    }

    @Test
    fun `year summary starts on first day of current year`() {
        val now = Instant.parse("2026-12-23T11:00:00Z")
        val zone = ZoneId.of("Europe/Paris")
        val currentYear = Trip(
            summary = TripSummary(
                id = "current-year",
                vehicleProfileId = "test",
                vehicleProfileName = "Test",
                batteryCapacityKwh = 52.0,
                startTime = Instant.parse("2026-01-01T09:00:00Z"),
            ),
            metrics = TripMetrics(distanceKm = 10.0, energyConsumedKwh = 2.0),
        )
        val previousYear = Trip(
            summary = TripSummary(
                id = "previous-year",
                vehicleProfileId = "test",
                vehicleProfileName = "Test",
                batteryCapacityKwh = 52.0,
                startTime = Instant.parse("2025-12-31T09:00:00Z"),
            ),
            metrics = TripMetrics(distanceKm = 100.0, energyConsumedKwh = 15.0),
        )

        val summary = useCase(
            listOf(currentYear, previousYear),
            emptyList(),
            Period.ANNEE,
            settings,
            now,
            zone,
        )

        assertEquals(1, summary.tripCount)
        assertEquals(10.0, summary.distanceKm, 1e-9)
    }

    @Test
    fun `week summary is bounded between its first and next monday`() {
        val reference = Instant.parse("2026-12-23T11:00:00Z")
        val zone = ZoneId.of("Europe/Paris")
        fun tripOn(id: String, instant: String) = Trip(
            summary = TripSummary(
                id = id,
                vehicleProfileId = "test",
                vehicleProfileName = "Test",
                batteryCapacityKwh = 52.0,
                startTime = Instant.parse(instant),
            ),
            metrics = TripMetrics(distanceKm = 10.0, energyConsumedKwh = 2.0),
        )
        val trips = listOf(
            tripOn("previous-week", "2026-12-20T09:00:00Z"),
            tripOn("selected-week", "2026-12-23T09:00:00Z"),
            tripOn("next-week", "2026-12-28T09:00:00Z"),
        )

        val summary = useCase(trips, emptyList(), Period.SEMAINE, settings, reference, zone)

        assertEquals(1, summary.tripCount)
        assertEquals(10.0, summary.distanceKm, 1e-9)
    }

    @Test
    fun `average charge cost ignores null costs`() {
        val charges = listOf(
            Charge(
                id = "known-1",
                vehicleProfileId = "test",
                vehicleProfileName = "Test",
                batteryCapacityKwh = 52.0,
                startTime = now,
                energyAddedKwh = 10.0,
                costEur = 2.0,
            ),
            Charge(
                id = "unknown",
                vehicleProfileId = "test",
                vehicleProfileName = "Test",
                batteryCapacityKwh = 52.0,
                startTime = now,
                energyAddedKwh = 10.0,
                costEur = null,
            ),
            Charge(
                id = "known-2",
                vehicleProfileId = "test",
                vehicleProfileName = "Test",
                batteryCapacityKwh = 52.0,
                startTime = now,
                energyAddedKwh = 10.0,
                costEur = 4.0,
            ),
        )

        val summary = useCase(emptyList(), charges, Period.MOIS, settings, now)

        assertEquals(3, summary.chargeCount)
        assertEquals(6.0, summary.electricityCostEur, 1e-9)
        assertEquals(3.0, summary.averageChargeCostEur!!, 1e-9)
    }

    @Test
    fun `average charge cost is null without known cost`() {
        val charge = Charge(
            id = "unknown",
            vehicleProfileId = "test",
            vehicleProfileName = "Test",
            batteryCapacityKwh = 52.0,
            startTime = now,
            energyAddedKwh = 10.0,
            costEur = null,
        )

        val summary = useCase(emptyList(), listOf(charge), Period.MOIS, settings, now)

        assertEquals(null, summary.averageChargeCostEur)
    }

    @Test
    fun `cost per 100 km uses trip estimated costs and total distance`() {
        val trips = listOf(
            trip(1, 50.0, estimatedCostEur = 1.5),
            trip(2, 50.0, estimatedCostEur = 2.5),
            trip(3, 50.0, estimatedCostEur = null),
        )

        val summary = useCase(trips, emptyList(), Period.MOIS, settings, now)

        assertEquals(4.0 / 150.0 * 100.0, summary.costPer100KmEur!!, 1e-9)
        assertEquals(13.5, summary.netEnergyKwh, 1e-9)
    }

    @Test
    fun `cost per 100 km is null without distance`() {
        val summary = useCase(emptyList(), emptyList(), Period.MOIS, settings, now)

        assertEquals(null, summary.costPer100KmEur)
        assertEquals(0.0, summary.netEnergyKwh, 1e-9)
    }

    @Test
    fun `all period includes old trips`() {
        val summary = useCase(listOf(trip(400, 50.0)), emptyList(), Period.TOUT, settings, now)

        assertEquals(1, summary.tripCount)
        assertEquals(50.0, summary.distanceKm, 1e-9)
    }
}
