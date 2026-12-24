package com.activa73.evdata.ui.trips

import com.activa73.evdata.domain.model.TripPoint
import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class TripChartMathTest {

    private fun point(
        sequence: Int,
        latitude: Double,
        longitude: Double,
        speedKmh: Double = 10.0,
        powerKw: Double? = null,
    ) = TripPoint(
        sequence = sequence,
        latitude = latitude,
        longitude = longitude,
        speedKmh = speedKmh,
        altitudeMeters = 500.0,
        powerKw = powerKw,
        timestamp = Instant.fromEpochMilliseconds(1_700_000_000_000L + sequence * 1_000L),
    )

    @Test
    fun `cumulative distance drives x fractions`() {
        val geometry = computeTripChartGeometry(
            listOf(
                point(0, 48.8566, 2.3522),
                point(1, 48.8576, 2.3522),
                point(2, 48.8586, 2.3522),
            ),
        )

        assert(geometry.totalDistanceKm > 0.2)
        assertEquals(0f, geometry.xFractions.first(), 1e-6f)
        assertEquals(1f, geometry.xFractions.last(), 1e-6f)
        assertEquals(0.5f, geometry.xFractions[1], 1e-3f)
    }

    @Test
    fun `zero distance trip spreads points evenly`() {
        val geometry = computeTripChartGeometry(
            listOf(
                point(0, 45.0, 6.0),
                point(1, 45.0, 6.0),
                point(2, 45.0, 6.0),
            ),
        )

        assertEquals(0.0, geometry.totalDistanceKm, 1e-9)
        assertEquals(listOf(0f, 0.5f, 1f), geometry.xFractions)
    }

    @Test
    fun `speed scale has a clean upper bound`() {
        val scale = speedAxisScale(6.4)

        assertEquals(0.0, scale.min, 1e-9)
        assertEquals(8.0, scale.max, 1e-9)
        assertEquals(2.0, scale.step, 1e-9)
        assertEquals(listOf(0.0, 2.0, 4.0, 6.0, 8.0), scale.ticks())
    }

    @Test
    fun `power scale includes zero and negative regeneration`() {
        val scale = powerAxisScale(-2.0, 10.0)

        assertEquals(-5.0, scale.min, 1e-9)
        assertEquals(10.0, scale.max, 1e-9)
        assertEquals(5.0, scale.step, 1e-9)
        assertEquals(listOf(-5.0, 0.0, 5.0, 10.0), scale.ticks())
    }

    @Test
    fun `distance labels switch to meters under one kilometer`() {
        assertEquals("50 m", formatDistanceTick(0.05, 0.1))
        assertEquals("1,2 km", formatDistanceTick(1.2, 2.4))
    }
}
