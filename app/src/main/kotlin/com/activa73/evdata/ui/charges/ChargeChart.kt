package com.activa73.evdata.ui.charges

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.activa73.evdata.domain.model.ChargeSample
import com.activa73.evdata.ui.trips.AxisScale
import com.activa73.evdata.ui.trips.formatAxisTick
import kotlinx.datetime.Instant
import java.util.Locale

private val SocColor = Color(0xFF34A853)
private val EnergyColor = Color(0xFFF57C00)
private val SelectionColor = Color(0xFFC62828)

private val LeftAxisWidth = 42.dp
private val RightAxisWidth = 42.dp
private val TopPadding = 10.dp
private val BottomPadding = 22.dp
private val SocTicks = listOf(0, 25, 50, 75, 100)
private val TimeFractions = listOf(0f, 0.25f, 0.5f, 0.75f, 1f)

/**
 * Graphique de charge : temps écoulé en abscisse, niveau de charge (%) en axe gauche,
 * énergie ajoutée cumulée (kWh) en axe droit. Même rendu/curseur que le graphique des trajets.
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
    val energyValues = remember(points, startBatteryPct, batteryCapacityKwh) {
        points.mapNotNull { point ->
            cumulativeEnergyKwh(startBatteryPct, point.batteryPct, batteryCapacityKwh)
        }
    }
    val targetEnergyKwh = remember(startBatteryPct, targetSocPct, batteryCapacityKwh) {
        cumulativeEnergyKwh(startBatteryPct, targetSocPct, batteryCapacityKwh)
    }
    val hasEnergy = energyValues.isNotEmpty() && batteryCapacityKwh > 0.0
    val energyScale = remember(energyValues, targetEnergyKwh, hasEnergy) {
        if (!hasEnergy) {
            null
        } else {
            val maxEnergy = maxOf(
                energyValues.maxOrNull() ?: 0.0,
                targetEnergyKwh ?: 0.0,
            )
            chargeEnergyAxisScale(maxEnergy)
        }
    }
    var selectedIndex by remember(points.size) { mutableStateOf<Int?>(null) }

    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val surfaceColor = MaterialTheme.colorScheme.surface
    val outlineColor = MaterialTheme.colorScheme.outlineVariant
    val gridColor = outlineColor.copy(alpha = 0.45f)
    val density = LocalDensity.current
    val rightMarginDp = if (hasEnergy) RightAxisWidth else 12.dp
    val rightMarginPx = with(density) { rightMarginDp.toPx() }
    val leftMarginPx = with(density) { LeftAxisWidth.toPx() }
    val topPaddingPx = with(density) { TopPadding.toPx() }
    val bottomPaddingPx = with(density) { BottomPadding.toPx() }
    val labelTextSizePx = with(density) { 10.sp.toPx() }
    val tooltipLineHeightPx = with(density) { 13.sp.toPx() }
    val curveStrokePx = with(density) { 2.2.dp.toPx() }
    val cursorStrokePx = with(density) { 2.5.dp.toPx() }
    val dotRadiusPx = with(density) { 3.5.dp.toPx() }
    val labelGapPx = with(density) { 5.dp.toPx() }
    val tooltipPaddingPx = with(density) { 6.dp.toPx() }
    val tooltipCornerPx = with(density) { 6.dp.toPx() }
    val tooltipOffsetPx = with(density) { 8.dp.toPx() }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("━ Niveau de charge (%)", color = SocColor, style = MaterialTheme.typography.labelSmall)
            if (hasEnergy) {
                Text("━ Énergie ajoutée (kWh)", color = EnergyColor, style = MaterialTheme.typography.labelSmall)
            }
            if (targetSocPct != null) {
                Text(
                    "Cible $targetSocPct %",
                    color = labelColor,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .pointerInput(points.size, geometry, leftMarginPx, rightMarginPx) {
                    detectTapGestures { offset ->
                        selectedIndex = nearestChargePointIndex(
                            x = offset.x,
                            width = size.width,
                            leftMarginPx = leftMarginPx,
                            rightMarginPx = rightMarginPx,
                            fractions = geometry.xFractions,
                        )
                    }
                }
                .pointerInput(points.size, geometry, leftMarginPx, rightMarginPx) {
                    detectDragGestures { change, _ ->
                        selectedIndex = nearestChargePointIndex(
                            x = change.position.x,
                            width = size.width,
                            leftMarginPx = leftMarginPx,
                            rightMarginPx = rightMarginPx,
                            fractions = geometry.xFractions,
                        )
                    }
                },
        ) {
            val plotLeft = leftMarginPx
            val plotRight = (size.width - rightMarginPx).coerceAtLeast(plotLeft + 1f)
            val plotTop = topPaddingPx
            val plotBottom = (size.height - bottomPaddingPx).coerceAtLeast(plotTop + 1f)
            val plotWidth = plotRight - plotLeft
            val plotHeight = plotBottom - plotTop

            fun xAt(index: Int): Float =
                plotLeft + geometry.xFractions.getOrElse(index) { 0f } * plotWidth

            fun socY(pct: Int): Float =
                plotBottom - (pct.coerceIn(0, 100) / 100f) * plotHeight

            fun energyY(kwh: Double, scale: AxisScale): Float {
                val ratio = ((kwh - scale.min) / (scale.max - scale.min)).coerceIn(0.0, 1.0)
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

            // Grille horizontale + graduations SOC à gauche et énergie à droite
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
            energyScale?.let { scale ->
                scale.ticks().forEach { tick ->
                    val y = energyY(tick, scale)
                    drawContext.canvas.nativeCanvas.drawText(
                        formatAxisTick(tick, scale.step),
                        plotRight + labelGapPx,
                        y + labelTextSizePx * 0.35f,
                        rightPaint,
                    )
                }
            }
            drawLine(
                color = gridColor,
                start = Offset(plotLeft, plotBottom),
                end = Offset(plotRight, plotBottom),
                strokeWidth = 1.5f,
            )

            // Abscisse : temps écoulé
            TimeFractions.forEach { fraction ->
                val x = plotLeft + fraction * plotWidth
                drawLine(
                    color = gridColor.copy(alpha = 0.25f),
                    start = Offset(x, plotTop),
                    end = Offset(x, plotBottom),
                    strokeWidth = 1f,
                )
                val label = formatChargeElapsed((geometry.totalDurationMs * fraction).toLong())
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

            // Courbe énergie ajoutée (axe droit, kWh)
            if (hasEnergy && energyScale != null) {
                val energyPath = Path()
                var started = false
                points.forEachIndexed { index, point ->
                    val energy = cumulativeEnergyKwh(startBatteryPct, point.batteryPct, batteryCapacityKwh)
                    if (energy == null) {
                        started = false
                        return@forEachIndexed
                    }
                    val x = xAt(index)
                    val y = energyY(energy, energyScale)
                    if (!started) {
                        energyPath.moveTo(x, y)
                        started = true
                    } else {
                        energyPath.lineTo(x, y)
                    }
                }
                drawPath(
                    path = energyPath,
                    color = EnergyColor,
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

            // Curseur sélectionné
            val index = selectedIndex
            if (index != null && index in points.indices) {
                val point = points[index]
                val x = xAt(index)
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
                val pointEnergy = cumulativeEnergyKwh(startBatteryPct, point.batteryPct, batteryCapacityKwh)
                if (hasEnergy && energyScale != null && pointEnergy != null) {
                    drawCircle(
                        color = EnergyColor,
                        radius = dotRadiusPx,
                        center = Offset(x, energyY(pointEnergy, energyScale)),
                    )
                }

                val lines = buildList {
                    add("Temps : ${formatChargeElapsed(point.elapsedMs)}" to labelColor)
                    add("Niveau : ${point.batteryPct?.let { "$it %" } ?: "—"}" to SocColor)
                    add(
                        "Énergie : ${
                            pointEnergy?.let { "%.1f kWh".format(Locale.FRENCH, it) } ?: "—"
                        }" to EnergyColor,
                    )
                    if (targetSocPct != null) {
                        add("Cible : $targetSocPct %" to labelColor)
                    }
                }
                val tooltipPaint = Paint().apply {
                    isAntiAlias = true
                    textSize = labelTextSizePx
                    textAlign = Paint.Align.LEFT
                }
                val textWidth = lines.maxOf { (text, _) ->
                    tooltipPaint.color = labelColor.toArgb()
                    tooltipPaint.measureText(text)
                }
                val tooltipWidth = textWidth + tooltipPaddingPx * 2f
                val tooltipHeight = tooltipLineHeightPx * lines.size + tooltipPaddingPx * 2f
                val preferredX = if (x + tooltipOffsetPx + tooltipWidth <= plotRight) {
                    x + tooltipOffsetPx
                } else {
                    x - tooltipOffsetPx - tooltipWidth
                }
                val tooltipX = preferredX.coerceIn(
                    plotLeft + 2.dp.toPx(),
                    (plotRight - tooltipWidth - 2.dp.toPx()).coerceAtLeast(plotLeft + 2.dp.toPx()),
                )
                val tooltipY = plotTop + 2.dp.toPx()
                drawRoundRect(
                    color = surfaceColor.copy(alpha = 0.94f),
                    topLeft = Offset(tooltipX, tooltipY),
                    size = Size(tooltipWidth, tooltipHeight),
                    cornerRadius = CornerRadius(tooltipCornerPx, tooltipCornerPx),
                )
                drawRoundRect(
                    color = outlineColor,
                    topLeft = Offset(tooltipX, tooltipY),
                    size = Size(tooltipWidth, tooltipHeight),
                    cornerRadius = CornerRadius(tooltipCornerPx, tooltipCornerPx),
                    style = Stroke(width = 1.dp.toPx()),
                )
                lines.forEachIndexed { lineIndex, (text, color) ->
                    tooltipPaint.color = color.toArgb()
                    val baseline = tooltipY + tooltipPaddingPx +
                        tooltipLineHeightPx * lineIndex + labelTextSizePx
                    drawContext.canvas.nativeCanvas.drawText(
                        text,
                        tooltipX + tooltipPaddingPx,
                        baseline,
                        tooltipPaint,
                    )
                }
            }
        }
    }
}
