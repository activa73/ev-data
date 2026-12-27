package com.activa73.evdata.ui.common

import org.junit.Assert.assertEquals
import org.junit.Test

class ChartTooltipTest {

    @Test
    fun `centered tooltip stays inside chart bounds`() {
        assertEquals(
            450f,
            chartTooltipX(
                anchorX = 500f,
                anchorMode = ChartTooltipAnchor.CENTERED,
                tooltipWidth = 100f,
                minX = 2f,
                maxX = 998f,
                offsetPx = 8f,
            ),
            0.001f,
        )
        assertEquals(
            2f,
            chartTooltipX(
                anchorX = 10f,
                anchorMode = ChartTooltipAnchor.CENTERED,
                tooltipWidth = 100f,
                minX = 2f,
                maxX = 998f,
                offsetPx = 8f,
            ),
            0.001f,
        )
        assertEquals(
            898f,
            chartTooltipX(
                anchorX = 995f,
                anchorMode = ChartTooltipAnchor.CENTERED,
                tooltipWidth = 100f,
                minX = 2f,
                maxX = 998f,
                offsetPx = 8f,
            ),
            0.001f,
        )
    }

    @Test
    fun `beside tooltip switches side near the right edge`() {
        assertEquals(
            108f,
            chartTooltipX(
                anchorX = 100f,
                anchorMode = ChartTooltipAnchor.BESIDE,
                tooltipWidth = 100f,
                minX = 20f,
                maxX = 1000f,
                offsetPx = 8f,
            ),
            0.001f,
        )
        assertEquals(
            842f,
            chartTooltipX(
                anchorX = 950f,
                anchorMode = ChartTooltipAnchor.BESIDE,
                tooltipWidth = 100f,
                minX = 20f,
                maxX = 1000f,
                offsetPx = 8f,
            ),
            0.001f,
        )
    }

    @Test
    fun `beside tooltip is clamped inside chart bounds`() {
        assertEquals(
            20f,
            chartTooltipX(
                anchorX = 0f,
                anchorMode = ChartTooltipAnchor.BESIDE,
                tooltipWidth = 100f,
                minX = 20f,
                maxX = 1000f,
                offsetPx = 8f,
            ),
            0.001f,
        )
        assertEquals(
            892f,
            chartTooltipX(
                anchorX = 1000f,
                anchorMode = ChartTooltipAnchor.BESIDE,
                tooltipWidth = 100f,
                minX = 20f,
                maxX = 1000f,
                offsetPx = 8f,
            ),
            0.001f,
        )
    }
}
