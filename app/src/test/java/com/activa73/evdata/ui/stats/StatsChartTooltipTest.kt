package com.activa73.evdata.ui.stats

import com.activa73.evdata.domain.usecase.DailyStats
import com.activa73.evdata.domain.usecase.WeeklyPeriodStats
import com.activa73.evdata.domain.usecase.YearPeriodStats
import com.activa73.evdata.ui.common.chartSelectionAfterTap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class StatsChartTooltipTest {

    private val day = DailyStats(
        date = LocalDate.of(2026, 12, 23),
        tripCount = 5,
        distanceKm = 12.0,
        energyConsumedKwh = 12.0,
        regeneratedKwh = 2.0,
        consumptionKwh100Km = 20.0,
        powerConsumptionKwh100Km = 15.0,
    )

    @Test
    fun `bar index follows bar slots and clamps to chart bounds`() {
        assertEquals(0, statsBarIndexAt(10f, 100f, 5, 2f, 4f))
        assertEquals(2, statsBarIndexAt(50f, 100f, 5, 2f, 4f))
        assertEquals(4, statsBarIndexAt(99f, 100f, 5, 2f, 4f))
        assertNull(statsBarIndexAt(10f, 100f, 0, 2f, 4f))
        assertNull(statsBarIndexAt(10f, 0f, 5, 2f, 4f))
    }

    @Test
    fun `tooltip shows bucket label and metric value`() {
        val lines = statsTooltipLines(day, StatsMetric.DISTANCE)

        assertEquals(2, lines.size)
        assertTrue(lines.first().contains("23"))
        assertEquals("Distance : 12 km", lines[1])
    }

    @Test
    fun `tooltip shows gross and regenerated energy`() {
        val lines = statsTooltipLines(day, StatsMetric.ENERGY)

        assertEquals(3, lines.size)
        assertEquals("Énergie brute : 12 kWh", lines[1])
        assertEquals("Énergie récupérée : 2 kWh", lines[2])
    }

    @Test
    fun `tooltip adds estimated traction consumption when available`() {
        val lines = statsTooltipLines(
            bucket = day,
            metric = StatsMetric.AVG_CONSUMPTION,
            powerValue = 15.0,
        )

        assertEquals(3, lines.size)
        assertEquals("Consommation : 20 kWh/100 km", lines[1])
        assertEquals("Traction estimée : 15 kWh/100 km", lines[2])
    }

    @Test
    fun `tap toggles active bar and clears on empty area`() {
        assertEquals(2, chartSelectionAfterTap(current = null, target = 2))
        assertEquals(2, chartSelectionAfterTap(current = 1, target = 2))
        assertNull(chartSelectionAfterTap(current = 2, target = 2))
        assertNull(chartSelectionAfterTap(current = 2, target = null))
    }

    @Test
    fun `tooltip labels week and year buckets`() {
        assertEquals(
            "Semaine 52",
            statsTooltipTitle(WeeklyPeriodStats(weekNumber = 52)),
        )
        assertEquals(
            "Année 2026",
            statsTooltipTitle(YearPeriodStats(year = 2026)),
        )
    }
}
