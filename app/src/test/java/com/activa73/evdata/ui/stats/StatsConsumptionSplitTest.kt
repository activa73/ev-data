package com.activa73.evdata.ui.stats

import com.activa73.evdata.domain.usecase.DailyStats
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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

    @Test
    fun `power average is weighted by power distance and ignores empty days`() {
        val dayOne = DailyStats(
            date = LocalDate.of(2026, 12, 21),
            powerConsumptionKwh100Km = 10.0,
            powerDistanceKm = 10.0,
            powerTripCount = 1,
        )
        val dayTwo = DailyStats(
            date = LocalDate.of(2026, 12, 22),
            powerConsumptionKwh100Km = 20.0,
            powerDistanceKm = 30.0,
            powerTripCount = 1,
        )
        val emptyDay = DailyStats(date = LocalDate.of(2026, 12, 23))

        val average = powerConsumptionAverageKwh100Km(listOf(dayOne, dayTwo, emptyDay))

        assertEquals(17.5, average ?: 0.0, 1e-9)
        assertNull(powerConsumptionAverageKwh100Km(listOf(emptyDay)))
    }
}
