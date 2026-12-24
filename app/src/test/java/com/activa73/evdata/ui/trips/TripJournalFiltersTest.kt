package com.activa73.evdata.ui.trips

import com.activa73.evdata.domain.model.Trip
import com.activa73.evdata.domain.model.TripMetrics
import com.activa73.evdata.domain.model.TripSummary
import com.activa73.evdata.domain.usecase.Period
import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId

class TripJournalFiltersTest {

    private val zone = ZoneId.of("UTC")
    private val now = Instant.parse("2026-12-23T11:00:00Z")

    private fun item(
        id: String,
        start: String,
        category: String,
        distanceKm: Double,
        durationSec: Long,
        costEur: Double?,
        energyKwh: Double = 0.0,
    ) = TripItem(
        trip = Trip(
            summary = TripSummary(
                id = id,
                vehicleProfileId = "profile",
                vehicleProfileName = "R5",
                batteryCapacityKwh = 52.0,
                startTime = Instant.parse(start),
                category = category,
            ),
            metrics = TripMetrics(
                distanceKm = distanceKm,
                durationSec = durationSec,
                energyConsumedKwh = energyKwh,
                estimatedCostEur = costEur,
            ),
        ),
        startAddress = "Départ",
        endAddress = "Arrivée",
    )

    private val mondayPerso = item("monday", "2026-12-21T09:00:00Z", "PERSO", 10.0, 1200, 1.5, 2.0)
    private val wednesdayPro = item("wednesday", "2026-12-23T08:00:00Z", "PRO", 20.0, 1800, 2.5, 3.0)
    private val previousSunday = item("sunday", "2026-12-20T09:00:00Z", "PERSO", 100.0, 3600, 5.0, 15.0)
    private val novemberPro = item("november", "2026-11-10T09:00:00Z", "PRO", 50.0, 2400, null, 10.0)

    @Test
    fun `filters trips by calendar week and category`() {
        val items = listOf(mondayPerso, wednesdayPro, previousSunday, novemberPro)

        assertEquals(
            listOf("monday"),
            filterTripItems(items, Period.SEMAINE, TripCategoryFilter.PERSO, now, zone)
                .map { it.trip.summary.id },
        )
        assertEquals(
            listOf("wednesday"),
            filterTripItems(items, Period.SEMAINE, TripCategoryFilter.PRO, now, zone)
                .map { it.trip.summary.id },
        )
    }

    @Test
    fun `month filter keeps current month and total keeps everything`() {
        val items = listOf(mondayPerso, wednesdayPro, previousSunday, novemberPro)

        assertEquals(
            listOf("monday", "wednesday", "sunday"),
            filterTripItems(items, Period.MOIS, TripCategoryFilter.TOUS, now, zone)
                .map { it.trip.summary.id },
        )
        assertEquals(
            4,
            filterTripItems(items, Period.TOUT, TripCategoryFilter.TOUS, now, zone).size,
        )
    }

    @Test
    fun `totals sum distance duration and cost`() {
        val totals = tripJournalTotals(listOf(mondayPerso, wednesdayPro, novemberPro))

        assertEquals(3, totals.tripCount)
        assertEquals(80.0, totals.distanceKm, 1e-9)
        assertEquals(5400L, totals.durationSec)
        assertEquals(15.0 / 80.0 * 100.0, totals.consumptionKwh100Km ?: 0.0, 1e-9)
        assertEquals(4.0, totals.costEur, 1e-9)
    }

    @Test
    fun `weighted consumption is null without distance`() {
        val zeroTrip = item("zero", "2026-12-23T08:00:00Z", "PERSO", 0.0, 0, null, 0.0)

        val totals = tripJournalTotals(listOf(zeroTrip))

        assertEquals(null, totals.consumptionKwh100Km)
    }

    @Test
    fun `totals use canonical net energy for calibrated and uncalibrated trips`() {
        val calibrated = TripItem(
            trip = Trip(
                summary = TripSummary(
                    id = "calibrated",
                    vehicleProfileId = "profile",
                    vehicleProfileName = "R5",
                    batteryCapacityKwh = 52.0,
                    startTime = Instant.parse("2026-12-23T08:00:00Z"),
                    endTime = Instant.parse("2026-12-23T08:30:00Z"),
                    startBatteryPct = 80,
                    endBatteryPct = 70,
                ),
                metrics = TripMetrics(
                    distanceKm = 20.0,
                    durationSec = 1800,
                    energyConsumedKwh = 10.0,
                    regeneratedKwh = 1.5,
                    consumptionKwh100Km = 26.0,
                ),
            ),
            startAddress = "Départ",
            endAddress = "Arrivée",
        )
        val uncalibrated = item(
            id = "short",
            start = "2026-12-23T09:00:00Z",
            category = "PERSO",
            distanceKm = 5.0,
            durationSec = 600,
            costEur = null,
            energyKwh = 1.24,
        ).let { original ->
            original.copy(
                trip = original.trip.copy(
                    metrics = original.trip.metrics.copy(
                        regeneratedKwh = 0.1,
                        consumptionKwh100Km = 24.8,
                    ),
                ),
            )
        }

        val totals = tripJournalTotals(listOf(calibrated, uncalibrated))

        val expectedNet = 5.2 + 1.14
        assertEquals(expectedNet / 25.0 * 100.0, totals.consumptionKwh100Km ?: 0.0, 1e-9)
    }

    @Test
    fun `totals clamp negative energy and cost to zero`() {
        val negativeTrip = item(
            id = "negative",
            start = "2026-12-23T08:00:00Z",
            category = "PERSO",
            distanceKm = 1.0,
            durationSec = 60,
            costEur = -0.5,
            energyKwh = -0.2,
        )

        val totals = tripJournalTotals(listOf(negativeTrip))

        assertEquals(0.0, totals.consumptionKwh100Km ?: -1.0, 1e-9)
        assertEquals(0.0, totals.costEur, 1e-9)
    }
}
