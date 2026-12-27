package com.activa73.evdata.ui.stats

import org.junit.Assert.assertEquals
import org.junit.Test

class StatsConsumptionSplitTest {

    @Test
    fun `traction share is proportional to total consumption`() {
        assertEquals(
            11.4 / 16.3,
            tractionConsumptionShare(totalValue = 16.3, powerValue = 11.4).toDouble(),
            1e-6,
        )
    }

    @Test
    fun `traction share is capped at total when power exceeds it`() {
        assertEquals(
            1f,
            tractionConsumptionShare(totalValue = 10.0, powerValue = 15.0),
            0f,
        )
    }

    @Test
    fun `traction share is zero without usable power or total`() {
        assertEquals(0f, tractionConsumptionShare(totalValue = 15.0, powerValue = null), 0f)
        assertEquals(0f, tractionConsumptionShare(totalValue = 15.0, powerValue = 0.0), 0f)
        assertEquals(0f, tractionConsumptionShare(totalValue = 0.0, powerValue = 10.0), 0f)
    }
}
