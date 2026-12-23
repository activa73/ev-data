package com.r5companion.ui.stats

import com.r5companion.domain.usecase.DailyStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class StatsMetricTest {

    private val bucket = DailyStats(
        date = LocalDate.of(2026, 12, 23),
        energyConsumedKwh = 12.5,
        regeneratedKwh = 1.8,
        chargedKwh = 3.5,
    )

    @Test
    fun `energy metric maps consumption positive and regeneration negative`() {
        assertEquals(12.5, StatsMetric.ENERGY.positiveValue(bucket) ?: 0.0, 1e-9)
        assertEquals(1.8, StatsMetric.ENERGY.negativeValue(bucket) ?: 0.0, 1e-9)
        assertEquals(12.5, StatsMetric.ENERGY.averagePositive(listOf(bucket)), 1e-9)
        assertEquals(1.8, StatsMetric.ENERGY.averageNegative(listOf(bucket)), 1e-9)
    }

    @Test
    fun `other metrics have no negative value`() {
        assertNull(StatsMetric.TRIPS.negativeValue(bucket))
        assertEquals(0.0, StatsMetric.TRIPS.averageNegative(listOf(bucket)), 1e-9)
    }
}
