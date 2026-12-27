package com.activa73.evdata.ui.stats

import com.activa73.evdata.domain.usecase.DailyStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class StatsMetricTest {

    private val bucket = DailyStats(
        date = LocalDate.of(2026, 12, 23),
        tripCount = 1,
        energyConsumedKwh = 12.5,
        regeneratedKwh = 1.8,
        chargeCount = 1,
        chargedKwh = 3.5,
        chargingCostEur = 2.4,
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

    @Test
    fun `consumption average is weighted by distance`() {
        val shortTripDay = DailyStats(
            date = LocalDate.of(2026, 12, 21),
            distanceKm = 10.0,
            energyConsumedKwh = 1.0,
            consumptionKwh100Km = 10.0,
        )
        val longTripDay = DailyStats(
            date = LocalDate.of(2026, 12, 22),
            distanceKm = 50.0,
            energyConsumedKwh = 10.0,
            consumptionKwh100Km = 20.0,
        )
        val emptyDay = DailyStats(date = LocalDate.of(2026, 12, 23))

        val average = StatsMetric.AVG_CONSUMPTION.averagePositive(
            listOf(shortTripDay, longTripDay, emptyDay),
        )

        assertEquals(11.0 / 60.0 * 100.0, average, 1e-9)
    }

    @Test
    fun `averages ignore buckets without activity`() {
        val dayOne = DailyStats(
            date = LocalDate.of(2026, 12, 21),
            tripCount = 1,
            distanceKm = 10.0,
            durationSec = 600L,
            energyConsumedKwh = 2.0,
            regeneratedKwh = 0.2,
            chargeCount = 1,
            chargedKwh = 5.0,
            chargingCostEur = 1.0,
        )
        val dayTwo = DailyStats(
            date = LocalDate.of(2026, 12, 22),
            tripCount = 1,
            distanceKm = 30.0,
            durationSec = 1_800L,
            energyConsumedKwh = 6.0,
            regeneratedKwh = 0.6,
            chargeCount = 1,
            chargedKwh = 15.0,
            chargingCostEur = 3.0,
        )
        val emptyDay = DailyStats(date = LocalDate.of(2026, 12, 23))
        val buckets = listOf(dayOne, dayTwo, emptyDay)

        assertEquals(20.0, StatsMetric.DISTANCE.averagePositive(buckets), 1e-9)
        assertEquals(20.0, StatsMetric.DURATION.averagePositive(buckets), 1e-9)
        assertEquals(4.0, StatsMetric.ENERGY.averagePositive(buckets), 1e-9)
        assertEquals(0.4, StatsMetric.ENERGY.averageNegative(buckets), 1e-9)
        assertEquals(10.0, StatsMetric.CHARGED_KWH.averagePositive(buckets), 1e-9)
        assertEquals(2.0, StatsMetric.COST.averagePositive(buckets), 1e-9)
    }

    @Test
    fun `trip and charge counts do not show an average`() {
        assertEquals(false, StatsMetric.TRIPS.showsAverage())
        assertEquals(false, StatsMetric.RECHARGE.showsAverage())
        assertEquals(true, StatsMetric.DISTANCE.showsAverage())
        assertEquals(true, StatsMetric.CHARGED_KWH.showsAverage())
    }
}
