package com.activa73.evdata.ui.charges

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.activa73.evdata.domain.model.ChargeSample
import com.activa73.evdata.ui.common.ChartTooltipAnchor
import com.activa73.evdata.ui.common.ChartTooltipContent
import com.activa73.evdata.ui.common.ChartTooltipLine
import com.activa73.evdata.ui.common.ChartViewport
import com.activa73.evdata.ui.common.chartZoomLabel
import com.activa73.evdata.ui.common.detectChartSelectionAndZoomGesture
import com.activa73.evdata.ui.common.drawChartTooltip
import com.activa73.evdata.ui.common.nearestChartPointIndex
import com.activa73.evdata.ui.common.panChartViewport
import com.activa73.evdata.ui.common.zoomChartViewport
import com.activa73.evdata.ui.trips.formatAxisTick
import com.activa73.evdata.ui.trips.powerAxisScale
import kotlinx.datetime.Instant
import java.util.Locale
import kotlin.math.ceil

private val SocColor = Color(0xFF34A853)
private val PowerColor = Color(0xFFF57C00)
private val SelectionColor = Color(0xFFC62828)

private val LeftAxisWidth = 42.dp
private val RightAxisWidth = 42.dp
private val TopPadding = 10.dp
private val BottomPadding = 22.dp
private val SocTicks = listOf(0, 25, 50, 75, 100)
private val TimeFractions = listOf(0f, 0.25f, 0.5f, 0.75f, 1f)

/**
 * Graphique de charge : temps écoulé en abscisse, niveau de charge (%) en axe gauche,
 * puissance (kW) en axe droit optionnel. Même rendu et curseur que le graphique des trajets.
 */
@Composable
fun ChargeChart(
    samples: List<ChargeSample>,
    startTime: Instant,
    endTime: Instant?,
    startBatteryPct: Int?,
    endBatteryPct: Int?,
    targetSocPct: Int?,
    batteryCapacityKwh: Double,
    selectedIndex: Int?,
    onSelectedIndexChange: (Int?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val geometry = remember(samples, startTime, endTime, startBatteryPct, endBatteryPct) {
        computeChargeChartGeometry(
            samples = samples,
            startTime = startTime,
            endTime = endTime,
            startBatteryPct = startBatteryPct,
            endBatteryPct = endBatteryPct,
        )
    }
    if (!geometry.hasSocCurve) {
        Box(
            modifier = modifier.fillMaxWidth().height(120.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Historique insuffisant pour cette recharge.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    val points = geometry.points
    val powerValues = remember(points, batteryCapacityKwh) {
        computeChargePowerSeries(points, batteryCapacityKwh)
    }
    val hasPower = powerValues.any { it != null && it > 0.0 }
    val powerScale = remember(powerValues, hasPower) {
        if (hasPower) {
            val top = ceil((powerValues.filterNotNull().maxOrNull() ?: 1.0) * 1.1)
                .coerceAtLeast(1.0)
            powerAxisScale(0.0, top)
        } else {
            powerAxisScale(0.0, 10.0)
        }
    }
    val viewportState = remember(points) { mutableStateOf(ChartViewport()) }
    val viewport by viewportState
    val zoomLabel = chartZoomLabel(viewport)
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val surfaceColor = MaterialTheme.colorScheme.surface
    val outlineColor = MaterialTheme.colorScheme.outlineVariant
    val gridColor = outlineColor.copy(alpha = 0.45f)
    val tooltipTitleStyle = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold)
    val tooltipTextStyle = MaterialTheme.typography.labelSmall
    val tooltipTextColor = MaterialTheme.colorScheme.onSurface
    val textMeasurer = rememberTextMeasurer()
    val currentSelectedIndex by rememberUpdatedState(selectedIndex)
    val currentOnSelectedIndexChange by rememberUpdatedState(onSelectedIndexChange)
    val density = LocalDensity.current
    val rightMarginDp = RightAxisWidth
    val rightMarginPx = with(density) { rightMarginDp.toPx() }
    val leftMarginPx = with(density) { LeftAxisWidth.toPx() }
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
                detectTapGestures { currentOnSelectedIndexChange(null) }
            },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("━ Niveau de charge (%)", color = SocColor, style = MaterialTheme.typography.labelSmall)
            Text("━ Puissance (kW)", color = PowerColor, style = MaterialTheme.typography.labelSmall)
            if (targetSocPct != null) {
                Text(
                    "Cible $targetSocPct %",
                    color = labelColor,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
        if (zoomLabel != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = zoomLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = labelColor,
                )
                TextButton(
                    onClick = { viewportState.value = ChartViewport() },
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                ) {
                    Text(
                        text = "Réinitialiser",
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .pointerInput(points.size, geometry, leftMarginPx, rightMarginPx) {
                    fun targetAt(x: Float, width: Float): Int? {
                        if (x < leftMarginPx || x > (width - rightMarginPx)) return null
                        val currentViewport = viewportState.value
                        return nearestChartPointIndex(
                            x = x,
                            width = width.toInt(),
                            leftMarginPx = leftMarginPx,
                            rightMarginPx = rightMarginPx,
                            fractions = geometry.xFractions,
                            viewStart = currentViewport.startFraction,
                            viewEnd = currentViewport.endFraction,
                        )
                    }

                    detectChartSelectionAndZoomGesture(
                        currentSelection = { currentSelectedIndex },
                        onSelectionChange = { currentOnSelectedIndexChange(it) },
                        targetAt = { x, width -> targetAt(x, width) },
                        onTransformStart = { currentOnSelectedIndexChange(null) },
                        onTransform = { centroidX, distance, previousCentroidX,
                            previousDistance, width ->
                            if (previousDistance > 0f) {
                                val plotWidth =
                                    (width - leftMarginPx - rightMarginPx).coerceAtLeast(1f)
                                val currentViewport = viewportState.value
                                val focusFraction =
                                    currentViewport.startFraction +
                                        ((centroidX - leftMarginPx) / plotWidth)
                                            .coerceIn(0f, 1f) * currentViewport.span
                                val zoomFactor = (distance / previousDistance)
                                    .takeIf { it.isFinite() && it > 0f }
                                    ?: 1f
                                val zoomed = zoomChartViewport(
                                    viewport = currentViewport,
                                    zoomFactor = zoomFactor,
                                    focusFraction = focusFraction,
                                )
                                val panDelta =
                                    -((centroidX - previousCentroidX) / plotWidth) * zoomed.span
                                viewportState.value = panChartViewport(zoomed, panDelta)
                            }
                        },
                    )
                },
        ) {
            val plotLeft = leftMarginPx
            val plotRight = (size.width - rightMarginPx).coerceAtLeast(plotLeft + 1f)
            val plotTop = topPaddingPx
            val plotBottom = (size.height - bottomPaddingPx).coerceAtLeast(plotTop + 1f)
            val plotWidth = plotRight - plotLeft
            val plotHeight = plotBottom - plotTop
            val viewStart = viewport.startFraction
            val viewSpan = viewport.span

            fun xAtFraction(fraction: Float): Float =
                plotLeft + ((fraction - viewStart) / viewSpan) * plotWidth

            fun xAt(index: Int): Float =
                xAtFraction(geometry.xFractions.getOrElse(index) { 0f })

            fun socY(pct: Int): Float =
                plotBottom - (pct.coerceIn(0, 100) / 100f) * plotHeight

            fun powerY(kw: Double, scale: com.activa73.evdata.ui.trips.AxisScale): Float {
                val ratio = ((kw - scale.min) / (scale.max - scale.min)).coerceIn(0.0, 1.0)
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

            // Grille horizontale + graduations SOC à gauche et puissance à droite
            SocTicks.forEach { tick ->
                val y = socY(tick)
                drawLine(
                    color = gridColor,
                    start = Offset(plotLeft, y),
                    end = Offset(plotRight, y),
                    strokeWidth = 1f,
                )
                drawContext.canvas.nativeCanvas.drawText(
                    tick.toString(),
                    plotLeft - labelGapPx,
                    y + labelTextSizePx * 0.35f,
                    leftPaint,
                )
            }
            powerScale.ticks().forEach { tick ->
                val y = powerY(tick, powerScale)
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

            // Abscisse : temps écoulé sur la plage zoomée
            TimeFractions.forEach { fraction ->
                val x = plotLeft + fraction * plotWidth
                drawLine(
                    color = gridColor,
                    start = Offset(x, plotTop),
                    end = Offset(x, plotBottom),
                    strokeWidth = 1f,
                )
                val dataFraction = viewStart + fraction * viewSpan
                val label = formatChargeElapsed((geometry.totalDurationMs * dataFraction).toLong())
                xPaint.textAlign = when (fraction) {
                    0f -> Paint.Align.LEFT
                    1f -> Paint.Align.RIGHT
                    else -> Paint.Align.CENTER
                }
                drawContext.canvas.nativeCanvas.drawText(
                    label,
                    x.coerceIn(plotLeft, plotRight),
                    plotBottom + labelTextSizePx * 1.55f,
                    xPaint,
                )
            }

            // Repère de cible provisoire
            if (targetSocPct != null) {
                val targetY = socY(targetSocPct)
                drawLine(
                    color = labelColor.copy(alpha = 0.8f),
                    start = Offset(plotLeft, targetY),
                    end = Offset(plotRight, targetY),
                    strokeWidth = 1.5f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f),
                )
            }

            clipRect(left = plotLeft, top = plotTop, right = plotRight, bottom = plotBottom) {
                // Courbe puissance (axe droit)
                if (hasPower) {
                    val powerPath = Path()
                    var started = false
                    points.forEachIndexed { index, _ ->
                        val power = powerValues.getOrNull(index)
                        if (power == null) {
                            started = false
                            return@forEachIndexed
                        }
                        val x = xAt(index)
                        val y = powerY(power, powerScale)
                        if (!started) {
                            powerPath.moveTo(x, y)
                            started = true
                        } else {
                            powerPath.lineTo(x, y)
                        }
                    }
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

                // Courbe niveau de charge (axe gauche)
                val socPath = Path()
                var started = false
                points.forEachIndexed { index, point ->
                    val pct = point.batteryPct
                    if (pct == null) {
                        started = false
                        return@forEachIndexed
                    }
                    val x = xAt(index)
                    val y = socY(pct)
                    if (!started) {
                        socPath.moveTo(x, y)
                        started = true
                    } else {
                        socPath.lineTo(x, y)
                    }
                }
                drawPath(
                    path = socPath,
                    color = SocColor,
                    style = Stroke(
                        width = curveStrokePx,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
                )
            }

            // Curseur sélectionné
            val index = selectedIndex
            if (index != null && index in points.indices) {
                val point = points[index]
                val x = xAt(index)
                if (x >= plotLeft && x <= plotRight) {
                drawLine(
                    color = SelectionColor,
                    start = Offset(x, plotTop),
                    end = Offset(x, plotBottom),
                    strokeWidth = cursorStrokePx,
                )
                point.batteryPct?.let { pct ->
                    drawCircle(
                        color = SocColor,
                        radius = dotRadiusPx,
                        center = Offset(x, socY(pct)),
                    )
                }
                val pointPower = powerValues.getOrNull(index)
                if (hasPower && pointPower != null && pointPower > 0.0) {
                    drawCircle(
                        color = PowerColor,
                        radius = dotRadiusPx,
                        center = Offset(x, powerY(pointPower, powerScale)),
                    )
                }

                drawChartTooltip(
                    content = ChartTooltipContent(
                        title = "Temps : ${formatChargeElapsed(point.elapsedMs)}",
                        lines = buildList {
                            add(
                                ChartTooltipLine(
                                    text = "Niveau : ${point.batteryPct?.let { "$it %" } ?: "—"}",
                                    color = SocColor,
                                ),
                            )
                            add(
                                ChartTooltipLine(
                                    text = "Puissance : ${
                                        pointPower?.let { "%.1f kW".format(Locale.FRENCH, it) } ?: "—"
                                    }",
                                    color = PowerColor,
                                ),
                            )
                            if (targetSocPct != null) {
                                add(
                                    ChartTooltipLine(
                                        text = "Cible : $targetSocPct %",
                                        color = labelColor,
                                    ),
                                )
                            }
                        },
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
