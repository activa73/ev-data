package com.activa73.evdata.ui.charges

import com.activa73.evdata.domain.model.ChargeSample
import com.activa73.evdata.ui.common.formatDurationHhMm
import com.activa73.evdata.ui.trips.AxisScale
import com.activa73.evdata.ui.trips.powerAxisScale
import kotlinx.datetime.Instant
import kotlin.math.abs

internal data class ChargeChartPoint(
    val elapsedMs: Long,
    val batteryPct: Int?,
    val powerKw: Double?,
)

internal data class ChargeChartGeometry(
    val points: List<ChargeChartPoint>,
    val xFractions: List<Float>,
    val totalDurationMs: Long,
) {
    val hasSocCurve: Boolean
        get() = points.count { it.batteryPct != null } >= 2
}

internal fun computeChargeChartGeometry(
    samples: List<ChargeSample>,
    startTime: Instant,
    endTime: Instant?,
    startBatteryPct: Int?,
    endBatteryPct: Int?,
): ChargeChartGeometry {
    val startMs = startTime.toEpochMilliseconds()
    val endMs = endTime?.toEpochMilliseconds()
    data class RawEvent(val ms: Long, val batteryPct: Int?, val powerKw: Double?)

    val events = mutableListOf<RawEvent>()
    if (startBatteryPct != null) events.add(RawEvent(startMs, startBatteryPct, null))
    samples.forEach { sample ->
        val ms = sample.timestamp.toEpochMilliseconds()
        if (ms < startMs) return@forEach
        if (endMs != null && ms > endMs) return@forEach
        events.add(RawEvent(ms, sample.batteryPct, sample.powerKw))
    }
    if (endMs != null && endBatteryPct != null) {
        events.add(RawEvent(endMs, endBatteryPct, null))
    }
    if (events.isEmpty()) {
        return ChargeChartGeometry(emptyList(), emptyList(), 0L)
    }

    val merged = mutableListOf<RawEvent>()
    events.sortedBy { it.ms }.forEach { event ->
        val last = merged.lastOrNull()
        if (last != null && last.ms == event.ms) {
            merged[merged.lastIndex] = RawEvent(
                ms = event.ms,
                batteryPct = event.batteryPct ?: last.batteryPct,
                powerKw = event.powerKw ?: last.powerKw,
            )
        } else {
            merged.add(event)
        }
    }

    val lastMs = merged.last().ms
    val totalDurationMs = when {
        endMs != null -> (endMs - startMs).coerceAtLeast(1L)
        lastMs > startMs -> lastMs - startMs
        else -> 1L
    }
    val points = merged.map { event ->
        ChargeChartPoint(
            elapsedMs = (event.ms - startMs).coerceIn(0L, totalDurationMs),
            batteryPct = event.batteryPct,
            powerKw = event.powerKw,
        )
    }
    val fractions = points.map { point ->
        (point.elapsedMs.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f)
    }
    return ChargeChartGeometry(
        points = points,
        xFractions = fractions,
        totalDurationMs = totalDurationMs,
    )
}

internal fun nearestChargePointIndex(
    x: Float,
    width: Int,
    leftMarginPx: Float,
    rightMarginPx: Float,
    fractions: List<Float>,
): Int {
    if (fractions.isEmpty()) return 0
    val plotWidth = (width - leftMarginPx - rightMarginPx).coerceAtLeast(1f)
    val fraction = ((x - leftMarginPx) / plotWidth).coerceIn(0f, 1f)
    return fractions.indices.minByOrNull { index -> abs(fractions[index] - fraction) } ?: 0
}

internal fun formatChargeElapsed(elapsedMs: Long): String =
    formatDurationHhMm(elapsedMs.coerceAtLeast(0L) / 1_000L)

internal fun cumulativeEnergyKwh(
    startBatteryPct: Int?,
    batteryPct: Int?,
    batteryCapacityKwh: Double,
): Double? {
    if (startBatteryPct == null || batteryPct == null || batteryCapacityKwh <= 0.0) return null
    return ((batteryPct - startBatteryPct).coerceAtLeast(0) / 100.0) * batteryCapacityKwh
}

internal fun chargeEnergyAxisScale(maxEnergyKwh: Double): AxisScale =
    powerAxisScale(0.0, maxEnergyKwh.coerceAtLeast(1.0))
