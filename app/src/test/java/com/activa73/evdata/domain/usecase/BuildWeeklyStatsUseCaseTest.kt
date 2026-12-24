package com.activa73.evdata.domain.usecase

import com.activa73.evdata.domain.model.Charge
import com.activa73.evdata.domain.model.Trip
import com.activa73.evdata.domain.model.TripMetrics
import com.activa73.evdata.domain.model.TripSummary
import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class BuildWeeklyStatsUseCaseTest {

    private val useCase = BuildWeeklyStatsUseCase()
    private val paris = ZoneId.of("Europe/Paris")
    private val now = Instant.parse("2026-12-23T11:00:00Z")

    private fun trip(
        id: String,
        start: Instant,
        distanceKm: Double,
        energyKwh: Double,
        durationSec: Long,
        regeneratedKwh: Double = 0.0,
    ) = Trip(
        summary = TripSummary(
            id = id,
            vehicleProfileId = "test",
            vehicleProfileName = "Test",
            batteryCapacityKwh = 52.0,
            startTime = start,
        ),
        metrics = TripMetrics(
            distanceKm = distanceKm,
            energyConsumedKwh = energyKwh,
            regeneratedKwh = regeneratedKwh,
            durationSec = durationSec,
        ),
    )

    private fun charge(id: String, start: Instant, energyKwh: Double, costEur: Double? = null) = Charge(
        id = id,
        vehicleProfileId = "test",
        vehicleProfileName = "Test",
        batteryCapacityKwh = 52.0,
        startTime = start,
        energyAddedKwh = energyKwh,
        costEur = costEur,
    )

    @Test
    fun `buckets trips and charges from monday to sunday`() {
        val trips = listOf(
            trip("mon-1", Instant.parse("2026-12-21T09:00:00Z"), 20.0, 3.0, 1200L, 0.4),
            trip("mon-2", Instant.parse("2026-12-21T17:00:00Z"), 5.0, 1.0, 300L, 0.2),
            trip("tue", Instant.parse("2026-12-22T08:00:00Z"), 30.0, 6.0, 1800L),
            trip("prev-sun", Instant.parse("2026-12-20T09:00:00Z"), 99.0, 15.0, 3600L),
        )
        val charges = listOf(
            charge("mon-charge", Instant.parse("2026-12-21T12:00:00Z"), 5.0, 1.25),
            charge("tue-charge", Instant.parse("2026-12-22T20:00:00Z"), 2.0, 0.75),
            charge("prev-sun-charge", Instant.parse("2026-12-20T12:00:00Z"), 8.0),
        )

        val stats = useCase(trips, charges, now, paris)

        assertEquals(7, stats.days.size)
        assertEquals(LocalDate.of(2026, 12, 21), stats.days[0].date)
        assertEquals(LocalDate.of(2026, 12, 27), stats.days[6].date)

        val monday = stats.days[0]
        assertEquals(2, monday.tripCount)
        assertEquals(25.0, monday.distanceKm, 1e-9)
        assertEquals(1500L, monday.durationSec)
        assertEquals(4.0, monday.energyConsumedKwh, 1e-9)
        assertEquals(0.6, monday.regeneratedKwh, 1e-9)
        assertEquals(13.6, monday.consumptionKwh100Km ?: 0.0, 1e-9)
        assertEquals(5.0, monday.chargedKwh, 1e-9)
        assertEquals(1, monday.chargeCount)
        assertEquals(1.25, monday.chargingCostEur, 1e-9)

        val tuesday = stats.days[1]
        assertEquals(1, tuesday.tripCount)
        assertEquals(30.0, tuesday.distanceKm, 1e-9)
        assertEquals(20.0, tuesday.consumptionKwh100Km ?: 0.0, 1e-9)
        assertEquals(2.0, tuesday.chargedKwh, 1e-9)
        assertEquals(1, tuesday.chargeCount)
        assertEquals(0.75, tuesday.chargingCostEur, 1e-9)

        assertNull(stats.days[2].consumptionKwh100Km)
        assertEquals(0, stats.days[2].tripCount)
    }

    @Test
    fun `groups trips by local date in the given timezone`() {
        val lateSundayUtc = Instant.parse("2026-12-20T23:30:00Z")
        val trips = listOf(trip("local-monday", lateSundayUtc, 10.0, 2.0, 600L))

        val parisStats = useCase(trips, emptyList(), now, paris)
        val utcStats = useCase(trips, emptyList(), now, ZoneId.of("UTC"))

        assertEquals(1, parisStats.days[0].tripCount)
        assertEquals(0, utcStats.days.sumOf { it.tripCount })
    }
}
