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

    @Test
    fun `zoom keeps the focused fraction under the pinch`() {
        val zoomed = zoomTripChartViewport(
            viewport = TripChartViewport(),
            zoomFactor = 2f,
            focusFraction = 0.5f,
        )

        assertEquals(0.25f, zoomed.startFraction, 1e-6f)
        assertEquals(0.75f, zoomed.endFraction, 1e-6f)

        val offCenter = zoomTripChartViewport(
            viewport = TripChartViewport(),
            zoomFactor = 2f,
            focusFraction = 0.1f,
        )
        assertEquals(0.05f, offCenter.startFraction, 1e-6f)
        assertEquals(0.55f, offCenter.endFraction, 1e-6f)
    }

    @Test
    fun `zoom clamps span and returns to full view when zooming out`() {
        val maxZoom = zoomTripChartViewport(
            viewport = TripChartViewport(),
            zoomFactor = 10_000f,
            focusFraction = 0.5f,
        )
        assertEquals(MIN_TRIP_CHART_VIEWPORT_SPAN, maxZoom.span, 1e-6f)

        val full = zoomTripChartViewport(
            viewport = TripChartViewport(0.25f, 0.75f),
            zoomFactor = 0.5f,
            focusFraction = 0.75f,
        )
        assertEquals(0f, full.startFraction, 1e-6f)
        assertEquals(1f, full.endFraction, 1e-6f)
    }

    @Test
    fun `pan shifts the viewport and stays inside the full range`() {
        val panned = panTripChartViewport(TripChartViewport(0.25f, 0.75f), 0.1f)
        assertEquals(0.35f, panned.startFraction, 1e-6f)
        assertEquals(0.85f, panned.endFraction, 1e-6f)

        val clampedRight = panTripChartViewport(TripChartViewport(0.25f, 0.75f), 1f)
        assertEquals(0.5f, clampedRight.startFraction, 1e-6f)
        assertEquals(1f, clampedRight.endFraction, 1e-6f)

        val clampedLeft = panTripChartViewport(TripChartViewport(0.25f, 0.75f), -1f)
        assertEquals(0f, clampedLeft.startFraction, 1e-6f)
        assertEquals(0.5f, clampedLeft.endFraction, 1e-6f)

        assertEquals(
            TripChartViewport(),
            panTripChartViewport(TripChartViewport(), 0.5f),
        )
    }

    @Test
    fun `nearest point uses the zoomed viewport and ignores offscreen points`() {
        val fractions = listOf(0f, 0.25f, 0.5f, 0.75f, 1f)
        assertEquals(
            2,
            nearestTripPointIndex(
                x = 100f,
                width = 100,
                leftMarginPx = 0f,
                rightMarginPx = 0f,
                fractions = fractions,
                viewStart = 0.4f,
                viewEnd = 0.6f,
            ),
        )
        assertEquals(
            3,
            nearestTripPointIndex(
                x = 100f,
                width = 100,
                leftMarginPx = 0f,
                rightMarginPx = 0f,
                fractions = fractions,
                viewStart = 0.5f,
                viewEnd = 0.8f,
            ),
        )
        assertEquals(
            null,
            nearestTripPointIndex(
                x = 50f,
                width = 100,
                leftMarginPx = 0f,
                rightMarginPx = 0f,
                fractions = listOf(0f, 1f),
                viewStart = 0.4f,
                viewEnd = 0.6f,
            ),
        )
    }
}
