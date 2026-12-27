package com.activa73.evdata.ui.trips

import com.activa73.evdata.domain.model.Charge
import com.activa73.evdata.domain.model.Trip
import com.activa73.evdata.domain.model.TripMetrics
import com.activa73.evdata.domain.model.TripPoint
import com.activa73.evdata.domain.model.TripSummary
import com.activa73.evdata.domain.usecase.ConsumptionSegment
import com.activa73.evdata.domain.usecase.consumptionSegments
import com.activa73.evdata.domain.util.Geo
import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class TripConsumptionMathTest {

    private fun point(
        sequence: Int,
        latitude: Double,
        powerKw: Double? = 10.0,
        speedKmh: Double = 10.0,
    ) = TripPoint(
        sequence = sequence,
        latitude = latitude,
        longitude = 6.0,
        speedKmh = speedKmh,
        altitudeMeters = 500.0,
        powerKw = powerKw,
        timestamp = Instant.fromEpochMilliseconds(
            1_700_000_000_000L + sequence * 10_000L,
        ),
    )

    private fun trip(
        id: String,
        start: String,
        end: String?,
        distanceKm: Double = 0.0,
        durationSec: Long = 0L,
        energyKwh: Double = 0.0,
        costEur: Double? = null,
        profileId: String = "profile",
        points: List<TripPoint> = emptyList(),
    ): Trip = Trip(
        summary = TripSummary(
            id = id,
            vehicleProfileId = profileId,
            vehicleProfileName = "R5",
            batteryCapacityKwh = 52.0,
            startTime = Instant.parse(start),
            endTime = end?.let { Instant.parse(it) },
        ),
        metrics = TripMetrics(
            distanceKm = distanceKm,
            durationSec = durationSec,
            energyConsumedKwh = energyKwh,
            estimatedCostEur = costEur,
        ),
        points = points,
    )

    private fun item(trip: Trip) = TripItem(
        trip = trip,
        startAddress = "Départ",
        endAddress = "Arrivée",
    )

    private fun charge(
        id: String,
        start: String,
        end: String?,
        profileId: String = "profile",
    ) = Charge(
        id = id,
        vehicleProfileId = profileId,
        vehicleProfileName = "R5",
        batteryCapacityKwh = 52.0,
        startTime = Instant.parse(start),
        endTime = end?.let { Instant.parse(it) },
    )

    @Test
    fun `segments integrate average power over distance`() {
        val points = listOf(
            point(0, 45.0, powerKw = 10.0),
            point(1, 45.001, powerKw = 10.0),
            point(2, 45.002, powerKw = null),
        )

        val segments = consumptionSegments(points)

        assertEquals(1, segments.size)
        val expectedDistance = Geo.distanceMeters(45.0, 6.0, 45.001, 6.0) / 1_000.0
        assertEquals(expectedDistance, segments[0].distanceKm, 1e-9)
        assertEquals(10.0 * 10.0 / 3600.0, segments[0].energyKwh, 1e-9)
    }

    @Test
    fun `series downsamples with distance-weighted consumption`() {
        val series = buildConsumptionSeries(
            segments = listOf(
                ConsumptionSegment(distanceKm = 1.0, energyKwh = 0.1),
                ConsumptionSegment(distanceKm = 1.0, energyKwh = 0.2),
                ConsumptionSegment(distanceKm = 1.0, energyKwh = 0.3),
                ConsumptionSegment(distanceKm = 1.0, energyKwh = 0.4),
            ),
            maxPoints = 2,
        )

        assertNotNull(series)
        val values = series!!.valuesKwh100Km
        assertEquals(2, values.size)
        assertEquals(15.0, values[0], 1e-9)
        assertEquals(35.0, values[1], 1e-9)
    }

    @Test
    fun `series is unavailable without enough powered segments`() {
        assertNull(
            computeConsumptionSeries(
                listOf(
                    point(0, 45.0, powerKw = null),
                    point(1, 45.001, powerKw = null),
                ),
            ),
        )
        assertNull(
            computeConsumptionSeries(
                listOf(
                    point(0, 45.0, powerKw = 10.0),
                    point(1, 45.001, powerKw = 10.0),
                ),
            ),
        )
    }

    @Test
    fun `reference consumption uses completed trips weighted by distance`() {
        val first = trip(
            id = "first",
            start = "2026-12-20T08:00:00Z",
            end = "2026-12-20T08:30:00Z",
            distanceKm = 10.0,
            energyKwh = 2.0,
        )
        val second = trip(
            id = "second",
            start = "2026-12-20T09:00:00Z",
            end = "2026-12-20T09:30:00Z",
            distanceKm = 30.0,
            energyKwh = 3.0,
        )
        val active = trip(
            id = "active",
            start = "2026-12-20T10:00:00Z",
            end = null,
            distanceKm = 50.0,
            energyKwh = 5.0,
        )

        val reference = computeReferenceConsumptionKwh100Km(listOf(first, second, active))

        assertEquals(12.5, reference ?: 0.0, 1e-9)
    }

    @Test
    fun `since last charge aggregates only finalized trips after charge`() {
        val olderCharge = charge(
            id = "old",
            start = "2026-12-20T08:00:00Z",
            end = "2026-12-20T09:00:00Z",
            profileId = "",
        )
        val latestCharge = charge(
            id = "latest",
            start = "2026-12-20T10:00:00Z",
            end = "2026-12-20T11:00:00Z",
            profileId = "",
        )
        val beforeCharge = trip(
            id = "before",
            start = "2026-12-20T09:10:00Z",
            end = "2026-12-20T09:40:00Z",
            distanceKm = 10.0,
            energyKwh = 2.0,
        )
        val included = trip(
            id = "included",
            start = "2026-12-20T11:10:00Z",
            end = "2026-12-20T11:40:00Z",
            distanceKm = 10.0,
            durationSec = 1_800,
            energyKwh = 2.0,
            costEur = 1.0,
            points = listOf(
                point(0, 45.0),
                point(1, 45.001),
                point(2, 45.002),
            ),
        )
        val secondIncluded = trip(
            id = "secondIncluded",
            start = "2026-12-20T12:00:00Z",
            end = "2026-12-20T12:20:00Z",
            distanceKm = 20.0,
            durationSec = 1_200,
            energyKwh = 3.0,
            costEur = 2.0,
        )
        val active = trip(
            id = "active",
            start = "2026-12-20T12:30:00Z",
            end = null,
            distanceKm = 5.0,
            energyKwh = 1.0,
        )

        val summary = computeSinceLastCharge(
            items = listOf(
                item(beforeCharge),
                item(included),
                item(secondIncluded),
                item(active),
            ),
            charges = listOf(olderCharge, latestCharge),
        )

        assertNotNull(summary)
        summary!!
        assertEquals(2, summary.tripCount)
        assertEquals(30.0, summary.distanceKm, 1e-9)
        assertEquals(3_000L, summary.durationSec)
        assertEquals(5.0, summary.energyKwh ?: 0.0, 1e-9)
        assertEquals(5.0 / 30.0 * 100.0, summary.consumptionKwh100Km ?: 0.0, 1e-9)
        assertEquals(Instant.parse("2026-12-20T11:00:00Z"), summary.chargedAt)
        assertNotNull(summary.series)
    }

    @Test
    fun `since last charge is hidden while latest charge is active without trips`() {
        val activeCharge = charge(
            id = "active-charge",
            start = "2026-12-20T13:00:00Z",
            end = null,
        )
        val earlierCharge = charge(
            id = "earlier",
            start = "2026-12-20T10:00:00Z",
            end = "2026-12-20T11:00:00Z",
        )
        val tripAfterEarlier = trip(
            id = "trip",
            start = "2026-12-20T11:10:00Z",
            end = "2026-12-20T11:40:00Z",
            distanceKm = 10.0,
            energyKwh = 2.0,
        )

        val summary = computeSinceLastCharge(
            items = listOf(item(tripAfterEarlier)),
            charges = listOf(earlierCharge, activeCharge),
        )

        assertNull(summary)
    }
}
