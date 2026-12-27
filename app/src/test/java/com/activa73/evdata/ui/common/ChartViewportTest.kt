package com.activa73.evdata.ui.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChartViewportTest {

    @Test
    fun `zoom keeps the focused fraction under the pinch`() {
        val zoomed = zoomChartViewport(
            viewport = ChartViewport(),
            zoomFactor = 2f,
            focusFraction = 0.5f,
        )

        assertEquals(0.25f, zoomed.startFraction, 1e-6f)
        assertEquals(0.75f, zoomed.endFraction, 1e-6f)

        val offCenter = zoomChartViewport(
            viewport = ChartViewport(),
            zoomFactor = 2f,
            focusFraction = 0.1f,
        )
        assertEquals(0.05f, offCenter.startFraction, 1e-6f)
        assertEquals(0.55f, offCenter.endFraction, 1e-6f)
    }

    @Test
    fun `zoom clamps span and returns to full view when zooming out`() {
        val maxZoom = zoomChartViewport(
            viewport = ChartViewport(),
            zoomFactor = 10_000f,
            focusFraction = 0.5f,
        )
        assertEquals(MIN_CHART_VIEWPORT_SPAN, maxZoom.span, 1e-6f)

        val full = zoomChartViewport(
            viewport = ChartViewport(0.25f, 0.75f),
            zoomFactor = 0.5f,
            focusFraction = 0.75f,
        )
        assertEquals(0f, full.startFraction, 1e-6f)
        assertEquals(1f, full.endFraction, 1e-6f)
    }

    @Test
    fun `pan shifts the viewport and stays inside the full range`() {
        val panned = panChartViewport(ChartViewport(0.25f, 0.75f), 0.1f)
        assertEquals(0.35f, panned.startFraction, 1e-6f)
        assertEquals(0.85f, panned.endFraction, 1e-6f)

        val clampedRight = panChartViewport(ChartViewport(0.25f, 0.75f), 1f)
        assertEquals(0.5f, clampedRight.startFraction, 1e-6f)
        assertEquals(1f, clampedRight.endFraction, 1e-6f)

        val clampedLeft = panChartViewport(ChartViewport(0.25f, 0.75f), -1f)
        assertEquals(0f, clampedLeft.startFraction, 1e-6f)
        assertEquals(0.5f, clampedLeft.endFraction, 1e-6f)

        assertEquals(
            ChartViewport(),
            panChartViewport(ChartViewport(), 0.5f),
        )
    }

    @Test
    fun `nearest point uses the zoomed viewport and ignores offscreen points`() {
        val fractions = listOf(0f, 0.25f, 0.5f, 0.75f, 1f)
        assertEquals(
            2,
            nearestChartPointIndex(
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
            nearestChartPointIndex(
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
            nearestChartPointIndex(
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

    @Test
    fun `zoom label is hidden at full view and shows the factor when zoomed`() {
        assertNull(chartZoomLabel(ChartViewport()))
        assertEquals("Zoom 2,0×", chartZoomLabel(ChartViewport(0.25f, 0.75f)))
        assertEquals("Zoom 100×", chartZoomLabel(ChartViewport(0f, 0.01f)))
    }
}
