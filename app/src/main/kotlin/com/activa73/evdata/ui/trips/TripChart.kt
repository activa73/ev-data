package com.activa73.evdata.ui.trips

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.activa73.evdata.domain.model.TripPoint
import com.activa73.evdata.ui.common.ChartTooltipAnchor
import com.activa73.evdata.ui.common.ChartTooltipContent
import com.activa73.evdata.ui.common.ChartTooltipLine
import com.activa73.evdata.ui.common.chartSelectionAfterTap
import com.activa73.evdata.ui.common.drawChartTooltip
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

private val SpeedColor = Color(0xFF1E88E5)
private val PowerColor = Color(0xFFF57C00)
private val ElevationColor = Color(0xFF90A4AE)
private val SelectionColor = Color(0xFFC62828)

private val LeftAxisWidth = 42.dp
private val RightAxisWidth = 42.dp
private val TopPadding = 10.dp
private val BottomPadding = 22.dp

/**
 * Graphique sur mesure : distance en abscisse, profil d'altitude en fond,
 * vitesse (échelle gauche, km/h) et puissance (échelle droite, kW).
 * Le curseur reste synchronisé avec la carte : clic/glissement -> index sélectionné.
 */
@Composable
fun TripChart(
    points: List<TripPoint>,
    selectedIndex: Int?,
    onPointSelected: (Int?) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (points.isEmpty()) return

    val geometry = remember(points) { computeTripChartGeometry(points) }
    val viewportState = remember(points) { mutableStateOf(TripChartViewport()) }
    val speedScale = remember(points) {
        speedAxisScale(points.maxOfOrNull { it.speedKmh } ?: 0.0)
    }
    val powerScale = remember(points) {
        val powers = points.mapNotNull { it.powerKw }
        powerAxisScale(
            minPowerKw = powers.minOrNull() ?: 0.0,
            maxPowerKw = powers.maxOrNull() ?: 0.0,
        )
    }
    val altitudes = remember(points) { points.mapNotNull { it.altitudeMeters } }
    val altitudeMin = altitudes.minOrNull()
    val altitudeMax = altitudes.maxOrNull()
    val hasElevation = altitudeMin != null && altitudeMax != null && altitudeMax - altitudeMin > 0.5

    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val surfaceColor = MaterialTheme.colorScheme.surface
    val outlineColor = MaterialTheme.colorScheme.outlineVariant
    val gridColor = outlineColor.copy(alpha = 0.45f)
    val tooltipTitleStyle = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold)
    val tooltipTextStyle = MaterialTheme.typography.labelSmall
    val tooltipTextColor = MaterialTheme.colorScheme.onSurface
    val textMeasurer = rememberTextMeasurer()
    val currentSelectedIndex by rememberUpdatedState(selectedIndex)
    val currentOnPointSelected by rememberUpdatedState(onPointSelected)
    val density = LocalDensity.current
    val leftMarginPx = with(density) { LeftAxisWidth.toPx() }
    val rightMarginPx = with(density) { RightAxisWidth.toPx() }
    val topPaddingPx = with(density) { TopPadding.toPx() }
    val bottomPaddingPx = with(density) { BottomPadding.toPx() }
    val labelTextSizePx = with(density) { 10.sp.toPx() }
    val curveStrokePx = with(density) { 2.2.dp.toPx() }
    val cursorStrokePx = with(density) { 2.5.dp.toPx() }
    val dotRadiusPx = with(density) { 3.5.dp.toPx() }
    val labelGapPx = with(density) { 5.dp.toPx() }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .pointerInput(Unit) {
                detectTapGestures { currentOnPointSelected(null) }
            },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("━ Vitesse (km/h)", color = SpeedColor, style = MaterialTheme.typography.labelSmall)
            Text("━ Puissance (kW)", color = PowerColor, style = MaterialTheme.typography.labelSmall)
            if (hasElevation) {
                Text(
                    "Profil d'altitude",
                    color = labelColor,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(230.dp)
                .pointerInput(points.size, geometry, leftMarginPx, rightMarginPx) {
                    fun targetAt(x: Float, width: Float): Int? {
                        if (x < leftMarginPx || x > (width - rightMarginPx)) return null
                        val viewport = viewportState.value
                        return nearestTripPointIndex(
                            x = x,
                            width = width.toInt(),
                            leftMarginPx = leftMarginPx,
                            rightMarginPx = rightMarginPx,
                            fractions = geometry.xFractions,
                            viewStart = viewport.startFraction,
                            viewEnd = viewport.endFraction,
                        )
                    }

                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        val primaryId = down.id
                        var dragging = false
                        var transforming = false
                        var totalDx = 0f
                        var totalDy = 0f
                        var previousCentroidX = 0f
                        var previousDistance = 0f
                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) {
                                val change = event.changes
                                    .firstOrNull { it.id == primaryId }
                                    ?: event.changes.lastOrNull()
                                if (change != null) {
                                    change.consume()
                                    if (!transforming) {
                                        if (dragging) {
                                            currentOnPointSelected(null)
                                        } else {
                                            currentOnPointSelected(
                                                chartSelectionAfterTap(
                                                    current = currentSelectedIndex,
                                                    target = targetAt(
                                                        change.position.x,
                                                        size.width.toFloat(),
                                                    ),
                                                ),
                                            )
                                        }
                                    }
                                }
                                break
                            }
                            if (pressed.size >= 2) {
                                if (!transforming) {
                                    transforming = true
                                    dragging = false
                                    currentOnPointSelected(null)
                                }
                                val first = pressed[0]
                                val second = pressed[1]
                                val centroidX = (first.position.x + second.position.x) / 2f
                                val distance = pointerDistance(first.position, second.position)
                                if (previousDistance > 0f) {
                                    val plotWidth =
                                        (size.width - leftMarginPx - rightMarginPx).coerceAtLeast(1f)
                                    val currentViewport = viewportState.value
                                    val focusFraction =
                                        currentViewport.startFraction +
                                            ((centroidX - leftMarginPx) / plotWidth)
                                                .coerceIn(0f, 1f) * currentViewport.span
                                    val zoomFactor = (distance / previousDistance)
                                        .takeIf { it.isFinite() && it > 0f }
                                        ?: 1f
                                    val zoomed = zoomTripChartViewport(
                                        viewport = currentViewport,
                                        zoomFactor = zoomFactor,
                                        focusFraction = focusFraction,
                                    )
                                    val panDelta =
                                        -((centroidX - previousCentroidX) / plotWidth) * zoomed.span
                                    viewportState.value = panTripChartViewport(zoomed, panDelta)
                                }
                                previousCentroidX = centroidX
                                previousDistance = distance
                                event.changes.forEach { it.consume() }
                                continue
                            }
                            if (transforming) {
                                event.changes.forEach { it.consume() }
                                continue
                            }
                            val change = event.changes.firstOrNull { it.id == primaryId }
                                ?: event.changes.firstOrNull { it.pressed }
                                ?: continue
                            if (!change.pressed) {
                                change.consume()
                                continue
                            }
                            totalDx += change.positionChange().x
                            totalDy += change.positionChange().y
                            if (!dragging) {
                                val absDx = abs(totalDx)
                                val absDy = abs(totalDy)
                                if (absDx > viewConfiguration.touchSlop && absDx > absDy) {
                                    dragging = true
                                } else if (absDy > viewConfiguration.touchSlop && absDy > absDx) {
                                    break
                                }
                            }
                            if (dragging) {
                                change.consume()
                                currentOnPointSelected(
                                    targetAt(change.position.x, size.width.toFloat()),
                                )
                            }
                        }
                    }
                },
        ) {
            val plotLeft = leftMarginPx
            val plotRight = (size.width - rightMarginPx).coerceAtLeast(plotLeft + 1f)
            val plotTop = topPaddingPx
            val plotBottom = (size.height - bottomPaddingPx).coerceAtLeast(plotTop + 1f)
            val plotWidth = plotRight - plotLeft
            val plotHeight = plotBottom - plotTop
            val viewport = viewportState.value
            val viewStart = viewport.startFraction
            val viewSpan = viewport.span

            fun xAtFraction(fraction: Float): Float =
                plotLeft + ((fraction - viewStart) / viewSpan) * plotWidth

            fun xAt(index: Int): Float =
                xAtFraction(geometry.xFractions.getOrElse(index) { 0f })

            fun speedY(speedKmh: Double): Float {
                val ratio = ((speedKmh - speedScale.min) / (speedScale.max - speedScale.min))
                    .coerceIn(0.0, 1.0)
                return plotBottom - ratio.toFloat() * plotHeight
            }

            fun powerY(powerKw: Double): Float {
                val ratio = ((powerKw - powerScale.min) / (powerScale.max - powerScale.min))
                    .coerceIn(0.0, 1.0)
                return plotBottom - ratio.toFloat() * plotHeight
            }

            val leftPaint = Paint().apply {
                isAntiAlias = true
                textSize = labelTextSizePx
                color = labelColor.toArgb()
                textAlign = Paint.Align.RIGHT
            }
            val rightPaint = Paint().apply {
                isAntiAlias = true
                textSize = labelTextSizePx
                color = labelColor.toArgb()
                textAlign = Paint.Align.LEFT
            }
            val xPaint = Paint().apply {
                isAntiAlias = true
                textSize = labelTextSizePx
                color = labelColor.toArgb()
                textAlign = Paint.Align.CENTER
            }

            // Grille horizontale + échelles gauche (vitesse) et droite (puissance)
            val leftTicks = speedScale.ticks()
            val rightTicks = powerScale.ticks()
            rightTicks.forEach { tick ->
                val y = plotBottom - ((tick - powerScale.min) / (powerScale.max - powerScale.min))
                    .toFloat().coerceIn(0f, 1f) * plotHeight
                drawLine(
                    color = gridColor,
                    start = Offset(plotLeft, y),
                    end = Offset(plotRight, y),
                    strokeWidth = 1f,
                )
            }
            leftTicks.forEach { tick ->
                val y = speedY(tick)
                drawContext.canvas.nativeCanvas.drawText(
                    formatAxisTick(tick, speedScale.step),
                    plotLeft - labelGapPx,
                    y + labelTextSizePx * 0.35f,
                    leftPaint,
                )
            }
            rightTicks.forEach { tick ->
                val y = powerY(tick)
                drawContext.canvas.nativeCanvas.drawText(
                    formatAxisTick(tick, powerScale.step),
                    plotRight + labelGapPx,
                    y + labelTextSizePx * 0.35f,
                    rightPaint,
                )
            }
            drawLine(
                color = gridColor,
                start = Offset(plotLeft, plotBottom),
                end = Offset(plotRight, plotBottom),
                strokeWidth = 1.5f,
            )

            // Abscisse : distance sur la plage zoomée
            listOf(0f, 0.5f, 1f).forEach { fraction ->
                val x = plotLeft + fraction * plotWidth
                val dataFraction = viewStart + fraction * viewSpan
                val label = formatDistanceTick(
                    km = geometry.totalDistanceKm * dataFraction,
                    totalKm = geometry.totalDistanceKm,
                )
                drawContext.canvas.nativeCanvas.drawText(
                    label,
                    x,
                    plotBottom + labelTextSizePx * 1.55f,
                    xPaint,
                )
            }

            clipRect(left = plotLeft, top = plotTop, right = plotRight, bottom = plotBottom) {
                // Profil d'altitude en arrière-plan
                if (hasElevation && altitudeMin != null && altitudeMax != null && points.size > 1) {
                    val altRange = altitudeMax - altitudeMin
                    val profile = Path()
                    profile.moveTo(xAt(0), plotBottom)
                    points.forEachIndexed { index, point ->
                        val altitude = point.altitudeMeters ?: return@forEachIndexed
                        val ratio = ((altitude - altitudeMin) / altRange).coerceIn(0.0, 1.0)
                        val y = plotBottom - (0.12 + ratio * 0.72).toFloat() * plotHeight
                        if (index == 0) profile.lineTo(xAt(index), y) else profile.lineTo(xAt(index), y)
                    }
                    profile.lineTo(xAt(points.lastIndex), plotBottom)
                    profile.close()
                    drawPath(profile, color = ElevationColor.copy(alpha = 0.16f))
                }

                // Courbe puissance (échelle droite)
                val powerPath = Path()
                var powerStarted = false
                points.forEachIndexed { index, point ->
                    val power = point.powerKw
                    if (power == null) {
                        powerStarted = false
                        return@forEachIndexed
                    }
                    val x = xAt(index)
                    val y = powerY(power)
                    if (!powerStarted) {
                        powerPath.moveTo(x, y)
                        powerStarted = true
                    } else {
                        powerPath.lineTo(x, y)
                    }
                }
                if (points.any { it.powerKw != null }) {
                    drawPath(
                        path = powerPath,
                        color = PowerColor,
                        style = Stroke(
                            width = curveStrokePx,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        ),
                    )
                }

                // Courbe vitesse (échelle gauche)
                val speedPath = Path()
                points.forEachIndexed { index, point ->
                    val x = xAt(index)
                    val y = speedY(point.speedKmh)
                    if (index == 0) speedPath.moveTo(x, y) else speedPath.lineTo(x, y)
                }
                drawPath(
                    path = speedPath,
                    color = SpeedColor,
                    style = Stroke(
                        width = curveStrokePx,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
                )
            }

            // Curseur synchronisé avec la carte
            val index = selectedIndex
            if (index != null && index in points.indices) {
                val x = xAt(index)
                if (x >= plotLeft && x <= plotRight) {
                drawLine(
                    color = SelectionColor,
                    start = Offset(x, plotTop),
                    end = Offset(x, plotBottom),
                    strokeWidth = cursorStrokePx,
                )
                drawCircle(
                    color = SpeedColor,
                    radius = dotRadiusPx,
                    center = Offset(x, speedY(points[index].speedKmh)),
                )
                points[index].powerKw?.let { power ->
                    drawCircle(
                        color = PowerColor,
                        radius = dotRadiusPx,
                        center = Offset(x, powerY(power)),
                    )
                }

                val selected = points[index]
                drawChartTooltip(
                    content = ChartTooltipContent(
                        title = String.format(
                            Locale.FRENCH,
                            "Distance : %s",
                            formatDistanceTick(
                                geometry.distancesKm.getOrElse(index) { 0.0 },
                                geometry.totalDistanceKm,
                            ),
                        ),
                        lines = listOf(
                            ChartTooltipLine(
                                text = String.format(
                                    Locale.FRENCH,
                                    "Vitesse : %.1f km/h",
                                    selected.speedKmh,
                                ),
                                color = SpeedColor,
                            ),
                            ChartTooltipLine(
                                text = String.format(
                                    Locale.FRENCH,
                                    "Puissance : %s",
                                    selected.powerKw?.let { "%.1f kW".format(Locale.FRENCH, it) } ?: "—",
                                ),
                                color = PowerColor,
                            ),
                            ChartTooltipLine(
                                text = String.format(
                                    Locale.FRENCH,
                                    "Altitude : %s",
                                    selected.altitudeMeters?.let { "%.0f m".format(Locale.FRENCH, it) } ?: "—",
                                ),
                                color = labelColor,
                            ),
                        ),
                    ),
                    textMeasurer = textMeasurer,
                    titleStyle = tooltipTitleStyle,
                    lineStyle = tooltipTextStyle,
                    textColor = tooltipTextColor,
                    surfaceColor = surfaceColor,
                    outlineColor = outlineColor,
                    anchorX = x,
                    anchorMode = ChartTooltipAnchor.BESIDE,
                    minX = plotLeft + 2.dp.toPx(),
                    maxX = plotRight - 2.dp.toPx(),
                    topY = plotTop + 2.dp.toPx(),
                )
                }
            }
        }
    }
}

private fun pointerDistance(first: Offset, second: Offset): Float {
    val dx = first.x - second.x
    val dy = first.y - second.y
    return sqrt(dx * dx + dy * dy)
}
