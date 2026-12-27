package com.activa73.evdata.ui.charges

import com.activa73.evdata.domain.model.ChargeSample
import com.activa73.evdata.ui.common.nearestChartPointIndex
import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChargeChartMathTest {

    private val start = Instant.parse("2026-12-25T20:00:00Z")

    private fun sample(minutes: Long, batteryPct: Int?, powerKw: Double? = null) =
        ChargeSample(
            chargeId = "charge-1",
            timestamp = Instant.fromEpochMilliseconds(
                start.toEpochMilliseconds() + minutes * 60_000L,
            ),
            batteryPct = batteryPct,
            powerKw = powerKw,
        )

    @Test
    fun `construit une courbe du debut a la fin avec fractions temporelles`() {
        val geometry = computeChargeChartGeometry(
            samples = listOf(
                sample(60, 52, 7.4),
                sample(120, 70, 3.6),
            ),
            startTime = start,
            endTime = Instant.fromEpochMilliseconds(
                start.toEpochMilliseconds() + 180 * 60_000L,
            ),
            startBatteryPct = 31,
            endBatteryPct = 80,
        )
        assertEquals(4, geometry.points.size)
        assertEquals(listOf(31, 52, 70, 80), geometry.points.map { it.batteryPct })
        assertEquals(0f, geometry.xFractions.first(), 1e-6f)
        assertEquals(1f, geometry.xFractions.last(), 1e-6f)
        assertEquals(1f / 3f, geometry.xFractions[1], 1e-4f)
        assertEquals(2f / 3f, geometry.xFractions[2], 1e-4f)
        assertEquals(180 * 60_000L, geometry.totalDurationMs)
        assertTrue(geometry.hasSocCurve)
    }

    @Test
    fun `charge en cours utilise le dernier point comme duree totale`() {
        val geometry = computeChargeChartGeometry(
            samples = listOf(sample(45, 54, 7.2)),
            startTime = start,
            endTime = null,
            startBatteryPct = 31,
            endBatteryPct = null,
        )
        assertEquals(2, geometry.points.size)
        assertEquals(45 * 60_000L, geometry.totalDurationMs)
        assertEquals(1f, geometry.xFractions.last(), 1e-6f)
        assertTrue(geometry.hasSocCurve)
    }

    @Test
    fun `un seul point ne produit pas de courbe`() {
        val geometry = computeChargeChartGeometry(
            samples = emptyList(),
            startTime = start,
            endTime = null,
            startBatteryPct = 31,
            endBatteryPct = null,
        )
        assertEquals(1, geometry.points.size)
        assertFalse(geometry.hasSocCurve)
    }

    @Test
    fun `fusionne les points au meme horodatage`() {
        val geometry = computeChargeChartGeometry(
            samples = listOf(
                sample(0, 60, 7.0),
            ),
            startTime = start,
            endTime = Instant.fromEpochMilliseconds(start.toEpochMilliseconds() + 60 * 60_000L),
            startBatteryPct = 60,
            endBatteryPct = 60,
        )
        assertEquals(2, geometry.points.size)
        assertEquals(60, geometry.points.first().batteryPct)
        assertEquals(7.0, geometry.points.first().powerKw)
        assertEquals(60, geometry.points.last().batteryPct)
    }

    @Test
    fun `selectionne le point le plus proche du toucher`() {
        val fractions = listOf(0f, 0.5f, 1f)
        val index = nearestChartPointIndex(
            x = 600f,
            width = 1000,
            leftMarginPx = 100f,
            rightMarginPx = 100f,
            fractions = fractions,
        )
        assertEquals(1, index)
        assertEquals(
            2,
            nearestChartPointIndex(
                x = 1000f,
                width = 1000,
                leftMarginPx = 100f,
                rightMarginPx = 100f,
                fractions = fractions,
                viewStart = 0.5f,
                viewEnd = 1f,
            ),
        )
    }

    @Test
    fun `estime la puissance a partir de la progression du SOC`() {
        val points = listOf(
            ChargeChartPoint(elapsedMs = 0L, batteryPct = 50, powerKw = null),
            ChargeChartPoint(elapsedMs = 30 * 60_000L, batteryPct = 52, powerKw = null),
        )
        val powers = computeChargePowerSeries(points, batteryCapacityKwh = 52.0)
        assertEquals(2, powers.size)
        // 2 % de 52 kWh = 1.04 kWh sur 0.5 h => 2.08 kW
        assertEquals(2.08, powers[0]!!, 1e-9)
        assertEquals(2.08, powers[1]!!, 1e-9)
    }

    @Test
    fun `garde la puissance API quand elle est fournie`() {
        val points = listOf(
            ChargeChartPoint(elapsedMs = 0L, batteryPct = 50, powerKw = 7.4),
            ChargeChartPoint(elapsedMs = 60_000L, batteryPct = 50, powerKw = 7.4),
        )
        val powers = computeChargePowerSeries(points, batteryCapacityKwh = 52.0)
        assertEquals(listOf(7.4, 7.4), powers)
    }
}
