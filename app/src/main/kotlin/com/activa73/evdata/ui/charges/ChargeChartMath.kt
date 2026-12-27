package com.activa73.evdata.ui.charges

import com.activa73.evdata.domain.model.ChargeSample
import com.activa73.evdata.ui.common.formatDurationHhMm
import com.activa73.evdata.ui.common.nearestChartPointIndex
import kotlinx.datetime.Instant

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
    viewStart: Float = 0f,
    viewEnd: Float = 1f,
): Int? = nearestChartPointIndex(
    x = x,
    width = width,
    leftMarginPx = leftMarginPx,
    rightMarginPx = rightMarginPx,
    fractions = fractions,
    viewStart = viewStart,
    viewEnd = viewEnd,
)

internal fun formatChargeElapsed(elapsedMs: Long): String =
    formatDurationHhMm(elapsedMs.coerceAtLeast(0L) / 1_000L)

/**
 * Série de puissance pour le graphique : utilise la puissance API quand elle est positive,
 * sinon l'estime à partir de la progression du SOC sur une fenêtre glissante.
 */
internal fun computeChargePowerSeries(
    points: List<ChargeChartPoint>,
    batteryCapacityKwh: Double,
    windowMs: Long = DEFAULT_POWER_WINDOW_MS,
): List<Double?> {
    if (points.isEmpty()) return emptyList()
    if (batteryCapacityKwh <= 0.0) return points.map { it.powerKw }
    return points.indices.map { index ->
        val apiPower = points[index].powerKw
        if (apiPower != null && apiPower > 0.0) {
            apiPower
        } else {
            derivedPowerAt(points, index, batteryCapacityKwh, windowMs)
        }
    }
}

private fun derivedPowerAt(
    points: List<ChargeChartPoint>,
    index: Int,
    batteryCapacityKwh: Double,
    windowMs: Long,
): Double? {
    val centerMs = points[index].elapsedMs
    var from = points.indexOfFirst { it.elapsedMs >= centerMs - windowMs }
        .coerceAtLeast(0)
    var to = points.indexOfLast { it.elapsedMs <= centerMs + windowMs }
        .coerceAtLeast(index)
    if (from == to) {
        if (index > 0) {
            from = index - 1
        } else if (index < points.lastIndex) {
            to = index + 1
        }
    }
    val range = points.subList(from, to + 1)
    val first = range.firstOrNull { it.batteryPct != null } ?: return null
    val last = range.lastOrNull { it.batteryPct != null } ?: return null
    val durationMs = last.elapsedMs - first.elapsedMs
    if (durationMs <= 0L) return null
    val deltaEnergyKwh = ((last.batteryPct!! - first.batteryPct!!).coerceAtLeast(0) / 100.0) *
        batteryCapacityKwh
    if (deltaEnergyKwh <= 0.0) return null
    return deltaEnergyKwh / (durationMs / 3_600_000.0)
}

internal const val DEFAULT_POWER_WINDOW_MS = 20 * 60_000L
