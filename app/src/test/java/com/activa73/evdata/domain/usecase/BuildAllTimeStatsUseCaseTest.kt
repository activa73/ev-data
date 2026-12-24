package com.activa73.evdata.domain.usecase

import com.activa73.evdata.domain.model.Charge
import com.activa73.evdata.domain.model.Trip
import com.activa73.evdata.domain.model.TripMetrics
import com.activa73.evdata.domain.model.TripSummary
import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId

class BuildAllTimeStatsUseCaseTest {

    private val useCase = BuildAllTimeStatsUseCase()
    private val utc = ZoneId.of("UTC")

    private fun trip(id: String, start: Instant, distanceKm: Double, energyKwh: Double) = Trip(
        summary = TripSummary(
            id = id,
            vehicleProfileId = "test",
            vehicleProfileName = "Test",
            batteryCapacityKwh = 52.0,
            startTime = start,
        ),
        metrics = TripMetrics(distanceKm = distanceKm, energyConsumedKwh = energyKwh),
    )

    private fun charge(id: String, start: Instant, energyKwh: Double, costEur: Double) = Charge(
        id = id,
        vehicleProfileId = "test",
        vehicleProfileName = "Test",
        batteryCapacityKwh = 52.0,
        startTime = start,
        energyAddedKwh = energyKwh,
        costEur = costEur,
    )

    @Test
    fun `builds a bar per year including gaps and current year`() {
        val now = Instant.parse("2026-12-23T12:00:00Z")
        val trips = listOf(
            trip("2024", Instant.parse("2024-05-01T10:00:00Z"), 20.0, 4.0),
            trip("2026", Instant.parse("2026-03-01T10:00:00Z"), 30.0, 6.0),
        )
        val charges = listOf(
            charge("2024-charge", Instant.parse("2024-05-01T20:00:00Z"), 10.0, 2.0),
            charge("2026-charge", Instant.parse("2026-03-01T20:00:00Z"), 12.0, 3.0),
        )

        val stats = useCase(trips, charges, now, utc)

        assertEquals(listOf(2024, 2025, 2026), stats.years.map { it.year })
        assertEquals(1, stats.years[0].tripCount)
        assertEquals(1, stats.years[0].chargeCount)
        assertEquals(2.0, stats.years[0].chargingCostEur, 1e-9)
        assertEquals(0, stats.years[1].tripCount)
        assertEquals(1, stats.years[2].tripCount)
        assertEquals(6.0, stats.years[2].energyConsumedKwh, 1e-9)
        assertEquals(3.0, stats.years[2].chargingCostEur, 1e-9)
    }

    @Test
    fun `uses current year when there is no history yet`() {
        val stats = useCase(
            emptyList(),
            emptyList(),
            Instant.parse("2026-12-23T12:00:00Z"),
            utc,
        )

        assertEquals(listOf(2026), stats.years.map { it.year })
        assertEquals(0, stats.years.single().chargeCount)
    }
}
