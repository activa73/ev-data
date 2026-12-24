package com.activa73.evdata.domain.usecase

import com.activa73.evdata.domain.model.Charge
import com.activa73.evdata.domain.model.Trip
import com.activa73.evdata.domain.model.TripMetrics
import com.activa73.evdata.domain.model.TripSummary
import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId

class BuildMonthlyStatsUseCaseTest {

    private val useCase = BuildMonthlyStatsUseCase()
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

    private fun charge(id: String, start: Instant, energyKwh: Double) = Charge(
        id = id,
        vehicleProfileId = "test",
        vehicleProfileName = "Test",
        batteryCapacityKwh = 52.0,
        startTime = start,
        energyAddedKwh = energyKwh,
    )

    @Test
    fun `month length follows february april and december`() {
        assertEquals(
            28,
            useCase(emptyList(), emptyList(), Instant.parse("2026-02-15T12:00:00Z"), utc).days.size,
        )
        assertEquals(
            30,
            useCase(emptyList(), emptyList(), Instant.parse("2026-04-10T12:00:00Z"), utc).days.size,
        )
        assertEquals(
            31,
            useCase(emptyList(), emptyList(), Instant.parse("2026-12-23T12:00:00Z"), utc).days.size,
        )
    }

    @Test
    fun `buckets trips and charges by day of month`() {
        val now = Instant.parse("2026-12-23T12:00:00Z")
        val trips = listOf(
            trip("dec-1", Instant.parse("2026-12-01T08:00:00Z"), 20.0, 4.0),
            trip("dec-23", Instant.parse("2026-12-23T09:00:00Z"), 10.0, 1.5),
            trip("nov-30", Instant.parse("2026-11-30T09:00:00Z"), 99.0, 15.0),
        )
        val charges = listOf(
            charge("dec-5-charge", Instant.parse("2026-12-05T20:00:00Z"), 6.0),
            charge("nov-charge", Instant.parse("2026-11-29T20:00:00Z"), 9.0),
        )

        val stats = useCase(trips, charges, now, utc)

        assertEquals(31, stats.days.size)
        assertEquals(1, stats.days[0].tripCount)
        assertEquals(20.0, stats.days[0].distanceKm, 1e-9)
        assertEquals(20.0, stats.days[0].consumptionKwh100Km ?: 0.0, 1e-9)
        assertEquals(6.0, stats.days[4].chargedKwh, 1e-9)
        assertEquals(1, stats.days[22].tripCount)
        assertEquals(1.5, stats.days[22].energyConsumedKwh, 1e-9)
        assertEquals(0, stats.days[1].tripCount)
    }

    @Test
    fun `month buckets use local timezone`() {
        val now = Instant.parse("2026-12-23T12:00:00Z")
        val trips = listOf(trip("boundary", Instant.parse("2026-11-30T23:30:00Z"), 5.0, 1.0))

        val parisStats = useCase(trips, emptyList(), now, ZoneId.of("Europe/Paris"))
        val utcStats = useCase(trips, emptyList(), now, utc)

        assertEquals(1, parisStats.days[0].tripCount)
        assertEquals(0, utcStats.days.sumOf { it.tripCount })
    }
}
