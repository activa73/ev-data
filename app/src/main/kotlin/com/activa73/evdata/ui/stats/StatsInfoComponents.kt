package com.activa73.evdata.ui.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp

internal enum class StatsInfoIconKind {
    TRIPS,
    DISTANCE,
    DURATION,
    CONSUMPTION,
    ENERGY,
    CHARGES,
    CHARGED_KWH,
    REGENERATED,
    COST,
    THERMAL,
    SAVINGS,
}

@Composable
internal fun StatsInfoRow(
    kind: StatsInfoIconKind,
    text: String,
    modifier: Modifier = Modifier,
    textStyle: TextStyle = MaterialTheme.typography.bodyMedium,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        StatsInfoIcon(kind)
        Text(
            text = text,
            style = textStyle,
        )
    }
}

@Composable
private fun StatsInfoIcon(kind: StatsInfoIconKind) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    val description = when (kind) {
        StatsInfoIconKind.TRIPS -> "Nombre de trajets"
        StatsInfoIconKind.DISTANCE -> "Distance"
        StatsInfoIconKind.DURATION -> "Durée"
        StatsInfoIconKind.CONSUMPTION -> "Consommation"
        StatsInfoIconKind.ENERGY -> "Énergie consommée"
        StatsInfoIconKind.CHARGES -> "Nombre de recharges"
        StatsInfoIconKind.CHARGED_KWH -> "Énergie rechargée"
        StatsInfoIconKind.REGENERATED -> "Énergie récupérée"
        StatsInfoIconKind.COST -> "Coût"
        StatsInfoIconKind.THERMAL -> "Coût essence équivalent"
        StatsInfoIconKind.SAVINGS -> "Économie nette"
    }
    if (kind == StatsInfoIconKind.COST) {
        Box(
            modifier = Modifier
                .size(16.dp)
                .semantics { contentDescription = description },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "€",
                style = MaterialTheme.typography.labelMedium,
                color = color,
            )
        }
        return
    }
    Canvas(
        modifier = Modifier
            .size(16.dp)
            .semantics { contentDescription = description },
    ) {
        val stroke = 1.6.dp.toPx()
        val strokeStyle = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (kind) {
            StatsInfoIconKind.TRIPS -> {
                val body = Path().apply {
                    moveTo(2.dp.toPx(), 11.dp.toPx())
                    lineTo(2.dp.toPx(), 8.dp.toPx())
                    lineTo(4.dp.toPx(), 8.dp.toPx())
                    lineTo(5.5.dp.toPx(), 4.5.dp.toPx())
                    lineTo(10.5.dp.toPx(), 4.5.dp.toPx())
                    lineTo(12.dp.toPx(), 8.dp.toPx())
                    lineTo(14.dp.toPx(), 8.dp.toPx())
                    lineTo(14.dp.toPx(), 11.dp.toPx())
                }
                drawPath(path = body, color = color, style = strokeStyle)
                drawCircle(color = color, radius = 1.5.dp.toPx(), center = Offset(5.dp.toPx(), 11.5.dp.toPx()))
                drawCircle(color = color, radius = 1.5.dp.toPx(), center = Offset(11.dp.toPx(), 11.5.dp.toPx()))
            }
            StatsInfoIconKind.DISTANCE -> {
                val path = Path().apply {
                    moveTo(3.dp.toPx(), 13.dp.toPx())
                    cubicTo(
                        3.dp.toPx(),
                        7.dp.toPx(),
                        13.dp.toPx(),
                        9.dp.toPx(),
                        13.dp.toPx(),
                        3.dp.toPx(),
                    )
                }
                drawPath(path = path, color = color, style = strokeStyle)
                drawCircle(color = color, radius = 1.8.dp.toPx(), center = Offset(3.dp.toPx(), 13.dp.toPx()))
                drawCircle(color = color, radius = 1.8.dp.toPx(), center = Offset(13.dp.toPx(), 3.dp.toPx()))
            }
            StatsInfoIconKind.DURATION -> {
                val center = Offset(8.dp.toPx(), 8.dp.toPx())
                drawCircle(
                    color = color,
                    radius = 6.dp.toPx(),
                    center = center,
                    style = Stroke(width = stroke),
                )
                drawLine(
                    color = color,
                    start = center,
                    end = Offset(8.dp.toPx(), 4.5.dp.toPx()),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = color,
                    start = center,
                    end = Offset(11.dp.toPx(), 8.5.dp.toPx()),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
            }
            StatsInfoIconKind.CONSUMPTION -> {
                val bolt = Path().apply {
                    moveTo(9.dp.toPx(), 1.dp.toPx())
                    lineTo(3.dp.toPx(), 9.dp.toPx())
                    lineTo(7.dp.toPx(), 9.dp.toPx())
                    lineTo(6.dp.toPx(), 15.dp.toPx())
                    lineTo(13.dp.toPx(), 6.dp.toPx())
                    lineTo(9.dp.toPx(), 6.dp.toPx())
                    close()
                }
                drawPath(path = bolt, color = color)
            }
            StatsInfoIconKind.ENERGY -> {
                drawRoundRect(
                    color = color,
                    topLeft = Offset(1.5.dp.toPx(), 4.5.dp.toPx()),
                    size = Size(11.dp.toPx(), 7.dp.toPx()),
                    cornerRadius = CornerRadius(1.5.dp.toPx()),
                    style = Stroke(width = stroke),
                )
                drawRoundRect(
                    color = color.copy(alpha = 0.65f),
                    topLeft = Offset(3.2.dp.toPx(), 6.2.dp.toPx()),
                    size = Size(7.6.dp.toPx(), 3.6.dp.toPx()),
                    cornerRadius = CornerRadius(0.8.dp.toPx()),
                )
                drawLine(
                    color = color,
                    start = Offset(13.5.dp.toPx(), 6.5.dp.toPx()),
                    end = Offset(13.5.dp.toPx(), 9.5.dp.toPx()),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
            }
            StatsInfoIconKind.CHARGES -> {
                drawLine(
                    color = color,
                    start = Offset(6.dp.toPx(), 1.5.dp.toPx()),
                    end = Offset(6.dp.toPx(), 5.dp.toPx()),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = color,
                    start = Offset(10.dp.toPx(), 1.5.dp.toPx()),
                    end = Offset(10.dp.toPx(), 5.dp.toPx()),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
                drawRoundRect(
                    color = color,
                    topLeft = Offset(4.dp.toPx(), 5.dp.toPx()),
                    size = Size(8.dp.toPx(), 5.dp.toPx()),
                    cornerRadius = CornerRadius(1.5.dp.toPx()),
                    style = Stroke(width = stroke),
                )
                drawLine(
                    color = color,
                    start = Offset(8.dp.toPx(), 10.dp.toPx()),
                    end = Offset(8.dp.toPx(), 14.5.dp.toPx()),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
            }
            StatsInfoIconKind.CHARGED_KWH -> {
                drawRoundRect(
                    color = color,
                    topLeft = Offset(1.5.dp.toPx(), 4.5.dp.toPx()),
                    size = Size(11.dp.toPx(), 7.dp.toPx()),
                    cornerRadius = CornerRadius(1.5.dp.toPx()),
                    style = Stroke(width = stroke),
                )
                drawLine(
                    color = color,
                    start = Offset(13.5.dp.toPx(), 6.5.dp.toPx()),
                    end = Offset(13.5.dp.toPx(), 9.5.dp.toPx()),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
                val bolt = Path().apply {
                    moveTo(7.5.dp.toPx(), 5.2.dp.toPx())
                    lineTo(4.8.dp.toPx(), 8.2.dp.toPx())
                    lineTo(6.6.dp.toPx(), 8.2.dp.toPx())
                    lineTo(6.1.dp.toPx(), 10.8.dp.toPx())
                    lineTo(9.2.dp.toPx(), 7.6.dp.toPx())
                    lineTo(7.3.dp.toPx(), 7.6.dp.toPx())
                    close()
                }
                drawPath(path = bolt, color = color)
            }
            StatsInfoIconKind.REGENERATED -> {
                drawArc(
                    color = color,
                    startAngle = 30f,
                    sweepAngle = 130f,
                    useCenter = false,
                    topLeft = Offset(2.5.dp.toPx(), 2.5.dp.toPx()),
                    size = Size(11.dp.toPx(), 11.dp.toPx()),
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
                drawArc(
                    color = color,
                    startAngle = 210f,
                    sweepAngle = 130f,
                    useCenter = false,
                    topLeft = Offset(2.5.dp.toPx(), 2.5.dp.toPx()),
                    size = Size(11.dp.toPx(), 11.dp.toPx()),
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
                val arrowTop = Path().apply {
                    moveTo(11.5.dp.toPx(), 3.dp.toPx())
                    lineTo(13.5.dp.toPx(), 5.2.dp.toPx())
                    lineTo(10.8.dp.toPx(), 5.8.dp.toPx())
                }
                drawPath(path = arrowTop, color = color, style = strokeStyle)
                val arrowBottom = Path().apply {
                    moveTo(4.5.dp.toPx(), 13.dp.toPx())
                    lineTo(2.5.dp.toPx(), 10.8.dp.toPx())
                    lineTo(5.2.dp.toPx(), 10.2.dp.toPx())
                }
                drawPath(path = arrowBottom, color = color, style = strokeStyle)
            }
            StatsInfoIconKind.THERMAL -> {
                drawRoundRect(
                    color = color,
                    topLeft = Offset(3.dp.toPx(), 3.dp.toPx()),
                    size = Size(7.dp.toPx(), 11.dp.toPx()),
                    cornerRadius = CornerRadius(1.2.dp.toPx()),
                    style = Stroke(width = stroke),
                )
                drawRoundRect(
                    color = color,
                    topLeft = Offset(5.dp.toPx(), 5.dp.toPx()),
                    size = Size(3.dp.toPx(), 2.2.dp.toPx()),
                    cornerRadius = CornerRadius(0.6.dp.toPx()),
                    style = Stroke(width = stroke),
                )
                val hose = Path().apply {
                    moveTo(10.dp.toPx(), 7.dp.toPx())
                    cubicTo(
                        13.5.dp.toPx(),
                        7.dp.toPx(),
                        13.5.dp.toPx(),
                        11.dp.toPx(),
                        12.dp.toPx(),
                        12.5.dp.toPx(),
                    )
                }
                drawPath(path = hose, color = color, style = strokeStyle)
                drawLine(
                    color = color,
                    start = Offset(11.dp.toPx(), 12.5.dp.toPx()),
                    end = Offset(13.2.dp.toPx(), 12.5.dp.toPx()),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
            }
            StatsInfoIconKind.SAVINGS -> {
                drawCircle(
                    color = color,
                    radius = 4.5.dp.toPx(),
                    center = Offset(6.5.dp.toPx(), 6.5.dp.toPx()),
                    style = Stroke(width = stroke),
                )
                drawLine(
                    color = color,
                    start = Offset(6.5.dp.toPx(), 4.6.dp.toPx()),
                    end = Offset(6.5.dp.toPx(), 8.4.dp.toPx()),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
                drawArc(
                    color = color,
                    startAngle = 100f,
                    sweepAngle = 170f,
                    useCenter = false,
                    topLeft = Offset(4.6.dp.toPx(), 4.6.dp.toPx()),
                    size = Size(3.8.dp.toPx(), 3.8.dp.toPx()),
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
                drawCircle(
                    color = color,
                    radius = 3.dp.toPx(),
                    center = Offset(11.dp.toPx(), 11.dp.toPx()),
                    style = Stroke(width = stroke),
                )
            }
            StatsInfoIconKind.COST -> Unit
        }
    }
}
