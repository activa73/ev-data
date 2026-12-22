package com.r5companion.ui.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.r5companion.domain.usecase.DailyStats
import com.r5companion.domain.usecase.WeeklyStats
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

enum class WeeklyMetric(val label: String, val unit: String?) {
    TRIPS("Nb trajets", null),
    DISTANCE("Distance", "km"),
    DURATION("Durée de conduite", "min"),
    AVG_CONSUMPTION("Conso moyenne", "kWh/100 km"),
    ENERGY_CONSUMED("Énergie consommée", "kWh"),
    ENERGY_CHARGED("Énergie rechargée", "kWh");

    fun value(day: DailyStats): Double? = when (this) {
        TRIPS -> day.tripCount.toDouble()
        DISTANCE -> day.distanceKm
        DURATION -> day.durationSec / 60.0
        AVG_CONSUMPTION -> day.consumptionKwh100Km
        ENERGY_CONSUMED -> day.energyConsumedKwh
        ENERGY_CHARGED -> day.chargedKwh
    }

    fun average(days: List<DailyStats>): Double {
        val values = days.mapNotNull { value(it) }
        return if (values.isEmpty()) 0.0 else values.average()
    }

    fun axisLabel(): String = unit?.let { "$label ($it)" } ?: label

    fun formatValue(value: Double): String = formatNumber(value)

    fun formatWithUnit(value: Double): String =
        unit?.let { "${formatNumber(value)} $it" } ?: formatNumber(value)

    private companion object {
        fun formatNumber(value: Double): String = when {
            value == 0.0 -> "0"
            value == value.toLong().toDouble() -> value.toLong().toString()
            kotlin.math.abs(value) >= 100.0 -> "%.0f".format(value)
            else -> "%.1f".format(value)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WeeklyStatsChart(
    stats: WeeklyStats,
    modifier: Modifier = Modifier,
) {
    var selectedMetric by remember { mutableStateOf(WeeklyMetric.TRIPS) }
    val values = stats.days.map { selectedMetric.value(it) ?: 0.0 }
    val average = selectedMetric.average(stats.days)
    val chartMax = niceAxisMax(values.maxOrNull() ?: 0.0)
    val colors = MaterialTheme.colorScheme
    val labelColor = colors.onSurfaceVariant

    Card(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Semaine en cours", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = selectedMetric.axisLabel(),
                    style = MaterialTheme.typography.bodySmall,
                    color = labelColor,
                )
            }

            WeeklyBarChart(
                values = values,
                average = average,
                chartMax = chartMax,
                metric = selectedMetric,
                barColor = colors.primary,
                averageColor = colors.error,
                gridColor = colors.outlineVariant,
                labelColor = labelColor,
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .width(18.dp)
                        .height(2.dp)
                        .background(colors.error),
                )
                Text(
                    text = "Moyenne : ${selectedMetric.formatWithUnit(average)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = labelColor,
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                WeeklyMetric.entries.forEach { metric ->
                    FilterChip(
                        selected = metric == selectedMetric,
                        onClick = { selectedMetric = metric },
                        label = { Text(metric.label) },
                    )
                }
            }
        }
    }
}

@Composable
private fun WeeklyBarChart(
    values: List<Double>,
    average: Double,
    chartMax: Double,
    metric: WeeklyMetric,
    barColor: Color,
    averageColor: Color,
    gridColor: Color,
    labelColor: Color,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().height(170.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Column(
                modifier = Modifier.fillMaxHeight().width(52.dp).padding(end = 6.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End,
            ) {
                listOf(chartMax, chartMax / 2.0, 0.0).forEach { axisValue ->
                    Text(
                        text = metric.formatValue(axisValue),
                        style = MaterialTheme.typography.labelSmall,
                        color = labelColor,
                        maxLines = 1,
                    )
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    repeat(3) { HorizontalDivider(color = gridColor) }
                }

                Row(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    values.forEach { value ->
                        val rawFraction = if (chartMax > 0.0) {
                            (value / chartMax).toFloat().coerceIn(0f, 1f)
                        } else {
                            0f
                        }
                        val fraction = if (value > 0.0) rawFraction.coerceAtLeast(0.03f) else 0f
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(fraction)
                                .background(
                                    color = if (value > 0.0) barColor else Color.Transparent,
                                    shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp),
                                ),
                        )
                    }
                }

                Canvas(modifier = Modifier.matchParentSize()) {
                    if (average > 0.0 && chartMax > 0.0) {
                        val ratio = (average / chartMax).toFloat().coerceIn(0f, 1f)
                        val y = size.height * (1f - ratio)
                        drawLine(
                            color = averageColor,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 2.dp.toPx(),
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 52.dp, top = 4.dp)
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            listOf("L", "M", "M", "J", "V", "S", "D").forEach { day ->
                Text(
                    text = day,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelMedium,
                    color = labelColor,
                )
            }
        }
    }
}

private fun niceAxisMax(value: Double): Double {
    if (value <= 0.0) return 1.0
    val exponent = floor(log10(value))
    val magnitude = 10.0.pow(exponent)
    val normalized = value / magnitude
    val nice = when {
        normalized <= 1.0 -> 1.0
        normalized <= 2.0 -> 2.0
        normalized <= 5.0 -> 5.0
        else -> 10.0
    }
    return nice * magnitude
}
