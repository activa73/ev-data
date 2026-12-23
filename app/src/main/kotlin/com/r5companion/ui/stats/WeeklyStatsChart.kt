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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.r5companion.domain.usecase.AllTimeStats
import com.r5companion.domain.usecase.MonthlyStats
import com.r5companion.domain.usecase.StatsBucket
import com.r5companion.domain.usecase.WeeklyStats
import com.r5companion.domain.usecase.YearlyStats
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

enum class StatsMetric(
    val label: String,
    val unit: String?,
    val isChargingMetric: Boolean = false,
) {
    TRIPS("Nb trajets", null),
    DISTANCE("Distance", "km"),
    DURATION("Durée de conduite", "min"),
    AVG_CONSUMPTION("Conso moyenne", "kWh/100 km"),
    ENERGY_CONSUMED("Énergie consommée", "kWh"),
    RECHARGE("Nb recharges", null, isChargingMetric = true),
    CHARGED_KWH("kWh rechargé", "kWh", isChargingMetric = true),
    ENERGY_CHARGED("Énergie régénérée", "kWh", isChargingMetric = true),
    COST("Coût", "€", isChargingMetric = true);

    fun value(bucket: StatsBucket): Double? = when (this) {
        TRIPS -> bucket.tripCount.toDouble()
        DISTANCE -> bucket.distanceKm
        DURATION -> bucket.durationSec / 60.0
        AVG_CONSUMPTION -> bucket.consumptionKwh100Km
        ENERGY_CONSUMED -> bucket.energyConsumedKwh
        ENERGY_CHARGED -> bucket.chargedKwh
        RECHARGE -> bucket.chargeCount.toDouble()
        CHARGED_KWH -> bucket.chargedKwh
        COST -> bucket.chargingCostEur
    }

    fun average(buckets: List<StatsBucket>): Double {
        val values = buckets.mapNotNull { value(it) }
        return if (values.isEmpty()) 0.0 else values.average()
    }

    fun axisLabel(): String = unit
        ?.takeIf { !label.contains(it, ignoreCase = true) }
        ?.let { "$label ($it)" }
        ?: label

    fun formatValue(value: Double): String = formatForUnit(value)

    fun formatWithUnit(value: Double): String =
        unit?.let { "${formatForUnit(value)} $it" } ?: formatForUnit(value)

    private fun formatForUnit(value: Double): String =
        if (unit == "€") "%.2f".format(value) else formatNumber(value)

    private companion object {
        fun formatNumber(value: Double): String = when {
            value == 0.0 -> "0"
            value == value.toLong().toDouble() -> value.toLong().toString()
            kotlin.math.abs(value) >= 100.0 -> "%.0f".format(value)
            else -> "%.1f".format(value)
        }
    }
}

@Composable
fun WeeklyStatsChart(
    stats: WeeklyStats,
    modifier: Modifier = Modifier,
) {
    DailyStatsChart(
        title = "Semaine",
        days = stats.days,
        dayLabels = listOf("L", "M", "M", "J", "V", "S", "D"),
        modifier = modifier,
    )
}

@Composable
fun MonthlyStatsChart(
    stats: MonthlyStats,
    modifier: Modifier = Modifier,
) {
    val lastIndex = stats.days.lastIndex
    val dayLabels = stats.days.mapIndexed { index, day ->
        val dayOfMonth = day.date.dayOfMonth
        val showLabel = index == 0 ||
            index == lastIndex ||
            (dayOfMonth % 5 == 0 && lastIndex - index >= 2)
        if (showLabel) dayOfMonth.toString() else ""
    }
    DailyStatsChart(
        title = "Mois",
        days = stats.days,
        dayLabels = dayLabels,
        modifier = modifier,
    )
}

@Composable
fun YearlyStatsChart(
    stats: YearlyStats,
    modifier: Modifier = Modifier,
) {
    val lastIndex = stats.weeks.lastIndex
    val weekLabels = stats.weeks.mapIndexed { index, week ->
        val weekNumber = week.weekNumber
        val showLabel = index == 0 ||
            index == lastIndex ||
            (weekNumber % 5 == 0 && lastIndex - index >= 2)
        if (showLabel) weekNumber.toString() else ""
    }
    DailyStatsChart(
        title = "Année",
        days = stats.weeks,
        dayLabels = weekLabels,
        modifier = modifier,
    )
}

@Composable
fun AllTimeStatsChart(
    stats: AllTimeStats,
    modifier: Modifier = Modifier,
) {
    val lastIndex = stats.years.lastIndex
    val yearLabels = stats.years.mapIndexed { index, item ->
        val showLabel = stats.years.size <= 10 ||
            index == 0 ||
            index == lastIndex ||
            (item.year % 5 == 0 && lastIndex - index >= 2)
        if (showLabel) item.year.toString() else ""
    }
    DailyStatsChart(
        title = "Total",
        days = stats.years,
        dayLabels = yearLabels,
        modifier = modifier,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DailyStatsChart(
    title: String,
    days: List<StatsBucket>,
    dayLabels: List<String>,
    modifier: Modifier = Modifier,
) {
    var selectedMetric by remember { mutableStateOf(StatsMetric.TRIPS) }
    val values = days.map { selectedMetric.value(it) ?: 0.0 }
    val average = selectedMetric.average(days)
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
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = selectedMetric.axisLabel(),
                    style = MaterialTheme.typography.bodySmall,
                    color = labelColor,
                )
            }

            DailyBarChart(
                values = values,
                average = average,
                chartMax = chartMax,
                metric = selectedMetric,
                dayLabels = dayLabels,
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

            val (drivingMetrics, chargingMetrics) = StatsMetric.entries.partition {
                !it.isChargingMetric
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                drivingMetrics.forEach { metric ->
                    FilterChip(
                        selected = metric == selectedMetric,
                        onClick = { selectedMetric = metric },
                        label = { Text(metric.label) },
                    )
                }
            }
            HorizontalDivider(color = colors.outlineVariant)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                chargingMetrics.forEach { metric ->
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
private fun DailyBarChart(
    values: List<Double>,
    average: Double,
    chartMax: Double,
    metric: StatsMetric,
    dayLabels: List<String>,
    barColor: Color,
    averageColor: Color,
    gridColor: Color,
    labelColor: Color,
) {
    val compact = values.size > 10
    val barSpacing = if (compact) 1.dp else 4.dp
    val labelStyle: TextStyle = if (compact) {
        MaterialTheme.typography.labelSmall
    } else {
        MaterialTheme.typography.labelMedium
    }
    val textMeasurer = rememberTextMeasurer()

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
                    horizontalArrangement = Arrangement.spacedBy(barSpacing),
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
                                    shape = RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp),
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

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 52.dp, top = 4.dp),
        ) {
            Canvas(modifier = Modifier.fillMaxWidth().height(22.dp)) {
                val horizontalPadding = 2.dp.toPx()
                val spacing = barSpacing.toPx()
                val count = dayLabels.size
                if (count == 0) return@Canvas
                val totalSpacing = spacing * (count - 1).coerceAtLeast(0)
                val slotWidth = (size.width - horizontalPadding * 2 - totalSpacing) / count
                dayLabels.forEachIndexed { index, label ->
                    if (label.isNotEmpty()) {
                        val measured = textMeasurer.measure(text = label, style = labelStyle)
                        val centerX = horizontalPadding +
                            index * (slotWidth + spacing) +
                            slotWidth / 2f
                        drawText(
                            textLayoutResult = measured,
                            color = labelColor,
                            topLeft = Offset(centerX - measured.size.width / 2f, 0f),
                        )
                    }
                }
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
