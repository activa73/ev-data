package com.activa73.evdata.ui.charges

import com.activa73.evdata.domain.model.ChargeSample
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
        val index = nearestChargePointIndex(
            x = 600f,
            width = 1000,
            leftMarginPx = 100f,
            rightMarginPx = 100f,
            fractions = fractions,
        )
        assertEquals(1, index)
    }

    @Test
    fun `formate le temps ecoule en heures et minutes`() {
        assertEquals("00:00", formatChargeElapsed(0L))
        assertEquals("01:30", formatChargeElapsed(90 * 60_000L))
    }

    @Test
    fun `calcule l energie ajoutee cumulee depuis le SOC de depart`() {
        assertEquals(
            13.0,
            cumulativeEnergyKwh(startBatteryPct = 31, batteryPct = 56, batteryCapacityKwh = 52.0)!!,
            1e-9,
        )
        assertEquals(
            0.0,
            cumulativeEnergyKwh(startBatteryPct = 50, batteryPct = 40, batteryCapacityKwh = 52.0)!!,
            1e-9,
        )
        assertEquals(null, cumulativeEnergyKwh(startBatteryPct = null, batteryPct = 56, batteryCapacityKwh = 52.0))
    }

    @Test
    fun `echelle energie couvre la cible avec des graduations propres`() {
        val scale = chargeEnergyAxisScale(25.5)
        assertTrue(scale.max >= 25.5)
        assertEquals(0.0, scale.min, 1e-9)
    }
}
