package com.activa73.evdata.ui.stats

import org.junit.Assert.assertEquals
import org.junit.Test

class StatsChartAxisTest {

    @Test
    fun `axis max picks a readable upper bound`() {
        assertEquals(25.0, niceAxisMax(21.6), 1e-9)
        assertEquals(5.0, niceAxisMax(3.7), 1e-9)
        assertEquals(20.0, niceAxisMax(16.3), 1e-9)
        assertEquals(1.0, niceAxisMax(0.0), 1e-9)
    }

    @Test
    fun `bidirectional zero position is proportional to positive and negative spans`() {
        assertEquals(25f / 30f, bidirectionalZeroFraction(25.0, 5.0), 1e-6f)
        assertEquals(0.5f, bidirectionalZeroFraction(20.0, 20.0), 1e-6f)
        assertEquals(0.5f, bidirectionalZeroFraction(0.0, 0.0), 1e-6f)
    }
}
