package com.activa73.evdata.ui.trips

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.activa73.evdata.ui.common.formatDurationHhMm
import com.activa73.evdata.ui.common.formatShortDateTime
import com.activa73.evdata.ui.theme.R5Green
import com.activa73.evdata.ui.theme.R5Orange

@Composable
fun ConsumptionSparkline(
    series: ConsumptionSeries,
    referenceKwh100Km: Double?,
    modifier: Modifier = Modifier,
    height: Dp = 44.dp,
    contentDescription: String = "Courbe de consommation du trajet",
) {
    val values = series.valuesKwh100Km
    if (values.size < 2) return
    val fallbackColor = MaterialTheme.colorScheme.primary
    val referenceColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
    val sortedValues = remember(values) { values.sorted() }
    val lower = remember(sortedValues) {
        sortedValues[(sortedValues.size * 0.05).toInt().coerceIn(0, sortedValues.lastIndex)]
    }
    val upper = remember(sortedValues) {
        sortedValues[(sortedValues.size * 0.95).toInt().coerceIn(0, sortedValues.lastIndex)]
    }
    val minValue: Double
    val maxValue: Double
    if (upper - lower < 1e-6) {
        minValue = lower - 1.0
        maxValue = upper + 1.0
    } else {
        val padding = (upper - lower) * 0.1
        minValue = lower - padding
        maxValue = upper + padding
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .semantics { this.contentDescription = contentDescription },
    ) {
        val width = size.width
        val canvasHeight = size.height
        val verticalPadding = 4.dp.toPx()
        fun xOf(index: Int): Float =
            if (values.size <= 1) 0f else width * index / (values.size - 1)
        fun yOf(value: Double): Float {
            val clamped = value.coerceIn(minValue, maxValue)
            val fraction = ((clamped - minValue) / (maxValue - minValue)).toFloat()
            return canvasHeight - verticalPadding - fraction * (canvasHeight - 2 * verticalPadding)
        }

        if (referenceKwh100Km != null && referenceKwh100Km in minValue..maxValue) {
            val y = yOf(referenceKwh100Km)
            drawLine(
                color = referenceColor,
                start = Offset(0f, y),
                end = Offset(width, y),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(
                    floatArrayOf(4.dp.toPx(), 4.dp.toPx()),
                ),
            )
        }

        val strokeWidth = 2.dp.toPx()
        for (index in 0 until values.size - 1) {
            val startValue = values[index]
            val endValue = values[index + 1]
            val color = when {
                referenceKwh100Km == null -> fallbackColor
                (startValue + endValue) / 2.0 <= referenceKwh100Km -> R5Green
                else -> R5Orange
            }
            drawLine(
                color = color,
                start = Offset(xOf(index), yOf(startValue)),
                end = Offset(xOf(index + 1), yOf(endValue)),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
fun ConsumptionLegend(
    referenceKwh100Km: Double?,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LegendItem(color = R5Green, label = "sous la moyenne")
            LegendItem(color = R5Orange, label = "au-dessus")
        }
        if (referenceKwh100Km != null) {
            Text(
                text = "Moyenne habituelle : %.1f kWh/100 km".format(referenceKwh100Km),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun LegendItem(
    color: Color,
    label: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Canvas(modifier = Modifier.size(width = 16.dp, height = 4.dp)) {
            drawLine(
                color = color,
                start = Offset(0f, size.height / 2f),
                end = Offset(size.width, size.height / 2f),
                strokeWidth = size.height,
                cap = StrokeCap.Round,
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun SinceLastChargeCard(
    summary: SinceLastChargeSummary,
    referenceKwh100Km: Double?,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Depuis la recharge", style = MaterialTheme.typography.titleSmall)
            Text(
                text = "${summary.tripCount} trajet" +
                    (if (summary.tripCount > 1) "s" else "") +
                    " depuis le ${formatShortDateTime(summary.chargedAt)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            summary.series?.let { series ->
                ConsumptionSparkline(
                    series = series,
                    referenceKwh100Km = referenceKwh100Km,
                    height = 52.dp,
                    contentDescription = "Courbe de consommation depuis la recharge",
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SinceMetric(
                    label = "Conso moyenne",
                    value = summary.consumptionKwh100Km
                        ?.let { "%.1f kWh/100 km".format(it) } ?: "—",
                    modifier = Modifier.weight(1f),
                )
                SinceMetric(
                    label = "Distance",
                    value = "%.1f km".format(summary.distanceKm),
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SinceMetric(
                    label = "Énergie nette",
                    value = summary.energyKwh?.let { "%.1f kWh".format(it) } ?: "—",
                    modifier = Modifier.weight(1f),
                )
                SinceMetric(
                    label = "Durée",
                    value = formatDurationHhMm(summary.durationSec),
                    modifier = Modifier.weight(1f),
                )
            }
            if (summary.costEur > 0.0) {
                Text(
                    text = "Coût estimé : %.2f €".format(summary.costEur),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SinceMetric(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(text = value, style = MaterialTheme.typography.titleSmall)
    }
}
