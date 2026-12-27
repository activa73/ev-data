package com.activa73.evdata.ui.trips

import com.activa73.evdata.domain.model.TripPoint
import com.activa73.evdata.domain.util.Geo
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

internal data class TripChartGeometry(
    val distancesKm: List<Double>,
    val xFractions: List<Float>,
    val totalDistanceKm: Double,
)

internal const val MIN_TRIP_CHART_VIEWPORT_SPAN = 0.01f

internal data class TripChartViewport(
    val startFraction: Float = 0f,
    val endFraction: Float = 1f,
) {
    val span: Float
        get() = (endFraction - startFraction).coerceIn(MIN_TRIP_CHART_VIEWPORT_SPAN, 1f)

    val isZoomed: Boolean
        get() = span < 0.999f
}

internal fun zoomTripChartViewport(
    viewport: TripChartViewport,
    zoomFactor: Float,
    focusFraction: Float,
    minSpan: Float = MIN_TRIP_CHART_VIEWPORT_SPAN,
): TripChartViewport {
    if (!zoomFactor.isFinite() || zoomFactor <= 0f) return viewport
    val currentSpan = viewport.span.coerceIn(minSpan, 1f)
    val newSpan = (currentSpan / zoomFactor).coerceIn(minSpan, 1f)
    val focus = focusFraction.coerceIn(0f, 1f)
    val focusRatio = ((focus - viewport.startFraction) / currentSpan).coerceIn(0f, 1f)
    val newStart = (focus - focusRatio * newSpan).coerceIn(0f, 1f - newSpan)
    return TripChartViewport(startFraction = newStart, endFraction = newStart + newSpan)
}

internal fun panTripChartViewport(
    viewport: TripChartViewport,
    deltaFraction: Float,
): TripChartViewport {
    val span = viewport.span.coerceIn(MIN_TRIP_CHART_VIEWPORT_SPAN, 1f)
    if (span >= 1f) return TripChartViewport()
    val start = (viewport.startFraction + deltaFraction).coerceIn(0f, 1f - span)
    return TripChartViewport(startFraction = start, endFraction = start + span)
}

internal fun nearestTripPointIndex(
    x: Float,
    width: Int,
    leftMarginPx: Float,
    rightMarginPx: Float,
    fractions: List<Float>,
    viewStart: Float = 0f,
    viewEnd: Float = 1f,
): Int? {
    if (fractions.isEmpty()) return null
    val plotWidth = (width - leftMarginPx - rightMarginPx).coerceAtLeast(1f)
    val screenFraction = ((x - leftMarginPx) / plotWidth).coerceIn(0f, 1f)
    val dataFraction = viewStart + screenFraction * (viewEnd - viewStart).coerceAtLeast(1e-6f)
    val visible = fractions.indices.filter { index ->
        fractions[index] >= viewStart && fractions[index] <= viewEnd
    }
    if (visible.isEmpty()) return null
    return visible.minByOrNull { index -> abs(fractions[index] - dataFraction) }
}

internal data class AxisScale(
    val min: Double,
    val max: Double,
    val step: Double,
) {
    fun ticks(): List<Double> {
        if (step <= 0.0 || max < min) return listOf(min)
        val count = ((max - min) / step).roundToInt().coerceAtLeast(1)
        return (0..count).map { index -> min + index * step }
    }
}

internal fun computeTripChartGeometry(points: List<TripPoint>): TripChartGeometry {
    if (points.isEmpty()) return TripChartGeometry(emptyList(), emptyList(), 0.0)
    val cumulative = DoubleArray(points.size)
    var total = 0.0
    for (index in 1 until points.size) {
        val previous = points[index - 1]
        val current = points[index]
        total += Geo.distanceMeters(
            previous.latitude,
            previous.longitude,
            current.latitude,
            current.longitude,
        ) / 1_000.0
        cumulative[index] = total
    }
    val fractions = if (total > 0.0) {
        cumulative.map { (it / total).toFloat() }
    } else if (points.size > 1) {
        List(points.size) { index -> index / (points.size - 1).toFloat() }
    } else {
        listOf(0f)
    }
    return TripChartGeometry(
        distancesKm = cumulative.toList(),
        xFractions = fractions,
        totalDistanceKm = total,
    )
}

internal fun speedAxisScale(maxSpeedKmh: Double): AxisScale {
    val targetMax = max(maxSpeedKmh.coerceAtLeast(0.0), 1.0)
    val step = niceStep(targetMax / 4.0)
    val top = ceil(targetMax / step) * step
    return AxisScale(min = 0.0, max = top, step = step)
}

internal fun powerAxisScale(minPowerKw: Double, maxPowerKw: Double): AxisScale {
    var low = min(minPowerKw, 0.0)
    var high = max(maxPowerKw, 0.0)
    if (high - low < 1e-6) {
        low = -1.0
        high = 1.0
    }
    val step = niceStep((high - low) / 4.0)
    low = floor(low / step) * step
    high = ceil(high / step) * step
    return AxisScale(min = low, max = high, step = step)
}

internal fun formatDistanceTick(km: Double, totalKm: Double): String =
    if (totalKm < 1.0) {
        "${(km * 1_000.0).roundToInt()} m"
    } else {
        String.format(Locale.FRENCH, "%.1f km", km)
    }

internal fun formatAxisTick(value: Double, step: Double): String =
    if (abs(step) < 1.0) {
        String.format(Locale.FRENCH, "%.1f", value)
    } else {
        String.format(Locale.FRENCH, "%.0f", value)
    }

private fun niceStep(rawStep: Double): Double {
    if (rawStep <= 0.0) return 1.0
    val exponent = floor(log10(rawStep))
    val fraction = rawStep / 10.0.pow(exponent)
    val niceFraction = when {
        fraction <= 1.0 -> 1.0
        fraction <= 2.0 -> 2.0
        fraction <= 5.0 -> 5.0
        else -> 10.0
    }
    return niceFraction * 10.0.pow(exponent)
}
