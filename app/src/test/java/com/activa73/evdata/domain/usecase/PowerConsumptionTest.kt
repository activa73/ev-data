package com.activa73.evdata.domain.usecase

import com.activa73.evdata.domain.model.Trip
import com.activa73.evdata.domain.model.TripMetrics
import com.activa73.evdata.domain.model.TripPoint
import com.activa73.evdata.domain.model.TripSummary
import com.activa73.evdata.domain.util.Geo
import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class PowerConsumptionTest {

    private fun point(
        sequence: Int,
        latitude: Double,
        powerKw: Double? = 10.0,
    ) = TripPoint(
        sequence = sequence,
        latitude = latitude,
        longitude = 6.0,
        speedKmh = 10.0,
        altitudeMeters = 500.0,
        powerKw = powerKw,
        timestamp = Instant.fromEpochMilliseconds(
            1_700_000_000_000L + sequence * 10_000L,
        ),
    )

    private fun trip(
        id: String,
        points: List<TripPoint>,
        start: String = "2026-12-23T09:00:00Z",
    ) = Trip(
        summary = TripSummary(
            id = id,
            vehicleProfileId = "test",
            vehicleProfileName = "Test",
            batteryCapacityKwh = 52.0,
            startTime = Instant.parse(start),
        ),
        metrics = TripMetrics(),
        points = points,
    )

    @Test
    fun `aggregates power consumption over powered trips only`() {
        val first = trip(
            id = "first",
            points = listOf(
                point(0, 45.0, 10.0),
                point(1, 45.001, 10.0),
            ),
        )
        val second = trip(
            id = "second",
            points = listOf(
                point(0, 45.01, 20.0),
                point(1, 45.011, 20.0),
                point(2, 45.012, null),
            ),
        )
        val withoutPower = trip(
            id = "without-power",
            points = listOf(
                point(0, 45.02, null),
                point(1, 45.021, null),
            ),
        )
        val empty = trip(id = "empty", points = emptyList())

        val summary = computePowerConsumption(listOf(first, second, withoutPower, empty))

        val distanceFirst = Geo.distanceMeters(45.0, 6.0, 45.001, 6.0) / 1_000.0
        val distanceSecond = Geo.distanceMeters(45.01, 6.0, 45.011, 6.0) / 1_000.0
        val expectedDistance = distanceFirst + distanceSecond
        val expectedEnergy = 10.0 * 10.0 / 3_600.0 + 20.0 * 10.0 / 3_600.0
        assertEquals(2, summary.poweredTripCount)
        assertEquals(expectedDistance, summary.distanceKm, 1e-9)
        assertEquals(expectedEnergy, summary.energyKwh, 1e-9)
        assertEquals(
            expectedEnergy / expectedDistance * 100.0,
            summary.consumptionKwh100Km ?: 0.0,
            1e-9,
        )
    }

    @Test
    fun `returns no consumption when no power is recorded`() {
        val summary = computePowerConsumption(
            listOf(
                trip(
                    id = "no-power",
                    points = listOf(point(0, 45.0, null), point(1, 45.001, null)),
                ),
            ),
        )

        assertEquals(0, summary.poweredTripCount)
        assertEquals(0.0, summary.distanceKm, 1e-9)
        assertNull(summary.consumptionKwh100Km)
    }

    @Test
    fun `availability requires at least two powered trips`() {
        assertFalse(isPowerConsumptionChartAvailable(0))
        assertFalse(isPowerConsumptionChartAvailable(1))
        assertTrue(isPowerConsumptionChartAvailable(2))
    }

    @Test
    fun `weekly stats bucket exposes power consumption`() {
        val trips = listOf(
            trip(
                id = "a",
                start = "2026-12-21T09:00:00Z",
                points = listOf(point(0, 45.0, 10.0), point(1, 45.001, 10.0)),
            ),
            trip(
                id = "b",
                start = "2026-12-22T09:00:00Z",
                points = listOf(point(0, 45.01, 10.0), point(1, 45.011, 10.0)),
            ),
        )

        val stats = BuildWeeklyStatsUseCase()(
            trips = trips,
            charges = emptyList(),
            now = Instant.parse("2026-12-23T12:00:00Z"),
            zone = ZoneId.of("UTC"),
        )

        val monday = stats.days.first { it.date.dayOfMonth == 21 }
        val tuesday = stats.days.first { it.date.dayOfMonth == 22 }
        assertNotNull(monday.powerConsumptionKwh100Km)
        assertEquals(1, monday.powerTripCount)
        assert(monday.powerDistanceKm > 0.0)
        assertEquals(1, tuesday.powerTripCount)
    }
}
