package com.activa73.evdata.ui.common

import java.util.Locale
import kotlin.math.abs

internal const val MIN_CHART_VIEWPORT_SPAN = 0.01f

internal data class ChartViewport(
    val startFraction: Float = 0f,
    val endFraction: Float = 1f,
) {
    val span: Float
        get() = (endFraction - startFraction).coerceIn(MIN_CHART_VIEWPORT_SPAN, 1f)

    val isZoomed: Boolean
        get() = span < 0.999f
}

internal fun zoomChartViewport(
    viewport: ChartViewport,
    zoomFactor: Float,
    focusFraction: Float,
    minSpan: Float = MIN_CHART_VIEWPORT_SPAN,
): ChartViewport {
    if (!zoomFactor.isFinite() || zoomFactor <= 0f) return viewport
    val currentSpan = viewport.span.coerceIn(minSpan, 1f)
    val newSpan = (currentSpan / zoomFactor).coerceIn(minSpan, 1f)
    val focus = focusFraction.coerceIn(0f, 1f)
    val focusRatio = ((focus - viewport.startFraction) / currentSpan).coerceIn(0f, 1f)
    val newStart = (focus - focusRatio * newSpan).coerceIn(0f, 1f - newSpan)
    return ChartViewport(startFraction = newStart, endFraction = newStart + newSpan)
}

internal fun panChartViewport(
    viewport: ChartViewport,
    deltaFraction: Float,
): ChartViewport {
    val span = viewport.span.coerceIn(MIN_CHART_VIEWPORT_SPAN, 1f)
    if (span >= 1f) return ChartViewport()
    val start = (viewport.startFraction + deltaFraction).coerceIn(0f, 1f - span)
    return ChartViewport(startFraction = start, endFraction = start + span)
}

internal fun nearestChartPointIndex(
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

internal fun chartZoomLabel(viewport: ChartViewport): String? {
    if (!viewport.isZoomed) return null
    val zoom = 1f / viewport.span
    return if (zoom >= 10f) {
        String.format(Locale.FRENCH, "Zoom %.0f×", zoom)
    } else {
        String.format(Locale.FRENCH, "Zoom %.1f×", zoom)
    }
}
