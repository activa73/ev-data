package com.activa73.evdata.domain.usecase

import com.activa73.evdata.domain.model.Charge
import com.activa73.evdata.domain.model.Trip
import com.activa73.evdata.domain.model.TripMetrics
import com.activa73.evdata.domain.model.TripSummary
import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId

class BuildYearlyStatsUseCaseTest {

    private val useCase = BuildYearlyStatsUseCase()
    private val utc = ZoneId.of("UTC")

    private fun trip(id: String, start: Instant, distanceKm: Double, energyKwh: Double) = Trip(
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
            durationSec = 600L,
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
    fun `year length follows 52 or 53 iso weeks`() {
        assertEquals(
            53,
            useCase(emptyList(), emptyList(), Instant.parse("2026-12-23T12:00:00Z"), utc).weeks.size,
        )
        assertEquals(
            52,
            useCase(emptyList(), emptyList(), Instant.parse("2025-12-23T12:00:00Z"), utc).weeks.size,
        )
    }

    @Test
    fun `buckets trips and charges by iso week number`() {
        val now = Instant.parse("2026-12-23T12:00:00Z")
        val trips = listOf(
            trip("week-1", Instant.parse("2026-01-01T09:00:00Z"), 20.0, 4.0),
            trip("week-52", Instant.parse("2026-12-21T09:00:00Z"), 10.0, 1.5),
            trip("week-52b", Instant.parse("2026-12-22T09:00:00Z"), 10.0, 2.5),
            trip("previous-year", Instant.parse("2025-12-20T09:00:00Z"), 99.0, 15.0),
        )
        val charges = listOf(
            charge("week-5-charge", Instant.parse("2026-01-30T20:00:00Z"), 6.0),
            charge("week-52-charge", Instant.parse("2026-12-21T20:00:00Z"), 4.0, 2.50),
            charge("previous-year-charge", Instant.parse("2025-12-20T20:00:00Z"), 9.0),
        )

        val stats = useCase(trips, charges, now, utc)

        assertEquals(53, stats.weeks.size)
        assertEquals(1, stats.weeks[0].tripCount)
        assertEquals(20.0, stats.weeks[0].distanceKm, 1e-9)
        assertEquals(20.0, stats.weeks[0].consumptionKwh100Km ?: 0.0, 1e-9)
        assertEquals(6.0, stats.weeks[4].chargedKwh, 1e-9)
        assertEquals(2, stats.weeks[51].tripCount)
        assertEquals(20.0, stats.weeks[51].distanceKm, 1e-9)
        assertEquals(20.0, stats.weeks[51].consumptionKwh100Km ?: 0.0, 1e-9)
        assertEquals(4.0, stats.weeks[51].chargedKwh, 1e-9)
        assertEquals(1, stats.weeks[51].chargeCount)
        assertEquals(2.50, stats.weeks[51].chargingCostEur, 1e-9)
        assertNull(stats.weeks[1].consumptionKwh100Km)
        assertEquals(0, stats.weeks[1].tripCount)
    }

    @Test
    fun `week buckets use local timezone and iso year`() {
        val now = Instant.parse("2026-12-23T12:00:00Z")
        val trips = listOf(trip("week-one", Instant.parse("2025-12-28T23:30:00Z"), 5.0, 1.0))

        val parisStats = useCase(trips, emptyList(), now, ZoneId.of("Europe/Paris"))
        val utcStats = useCase(trips, emptyList(), now, utc)

        assertEquals(1, parisStats.weeks[0].tripCount)
        assertEquals(0, utcStats.weeks.sumOf { it.tripCount })
    }
}
