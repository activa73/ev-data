package com.activa73.evdata.ui.stats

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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.activa73.evdata.domain.usecase.AllTimeStats
import com.activa73.evdata.domain.usecase.MIN_POWER_TRIPS_FOR_CONSUMPTION_CHART
import com.activa73.evdata.domain.usecase.MonthlyStats
import com.activa73.evdata.domain.usecase.StatsBucket
import com.activa73.evdata.domain.usecase.WeeklyStats
import com.activa73.evdata.domain.usecase.YearlyStats
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

enum class StatsMetric(
    val label: String,
    val unit: String?,
    val isChargingMetric: Boolean = false,
    val isBidirectional: Boolean = false,
) {
    TRIPS("Nb trajets", null),
    DISTANCE("Distance", "km"),
    DURATION("Durée", "min"),
    AVG_CONSUMPTION("Consommation", "kWh/100 km"),
    ENERGY("Énergie brute / récupérée", "kWh", isBidirectional = true),
    RECHARGE("Nb recharges", null, isChargingMetric = true),
    CHARGED_KWH("Énergie rechargée", "kWh", isChargingMetric = true),
    COST("Coût", "€", isChargingMetric = true);

    fun positiveValue(bucket: StatsBucket): Double? = when (this) {
        TRIPS -> bucket.tripCount.toDouble()
        DISTANCE -> bucket.distanceKm
        DURATION -> bucket.durationSec / 60.0
        AVG_CONSUMPTION -> bucket.consumptionKwh100Km
        ENERGY -> bucket.energyConsumedKwh
        RECHARGE -> bucket.chargeCount.toDouble()
        CHARGED_KWH -> bucket.chargedKwh
        COST -> bucket.chargingCostEur
    }

    fun negativeValue(bucket: StatsBucket): Double? = when (this) {
        ENERGY -> bucket.regeneratedKwh
        else -> null
    }

    fun showsAverage(): Boolean = this != TRIPS && this != RECHARGE

    private fun activeBuckets(buckets: List<StatsBucket>): List<StatsBucket> =
        if (isChargingMetric) {
            buckets.filter { it.chargeCount > 0 }
        } else {
            buckets.filter { it.tripCount > 0 }
        }

    fun averagePositive(buckets: List<StatsBucket>): Double {
        if (this == AVG_CONSUMPTION) {
            val weightedBuckets = buckets.filter {
                it.distanceKm > 0.0 && it.consumptionKwh100Km != null
            }
            val totalDistanceKm = weightedBuckets.sumOf { it.distanceKm }
            if (totalDistanceKm <= 0.0) return 0.0
            val weightedEnergy = weightedBuckets.sumOf {
                (it.consumptionKwh100Km ?: 0.0) * it.distanceKm
            }
            return weightedEnergy / totalDistanceKm
        }
        val values = activeBuckets(buckets).mapNotNull { positiveValue(it) }
        return if (values.isEmpty()) 0.0 else values.average()
    }

    fun averageNegative(buckets: List<StatsBucket>): Double {
        val values = activeBuckets(buckets).mapNotNull { negativeValue(it) }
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
    val positiveValues = days.map { selectedMetric.positiveValue(it) ?: 0.0 }
    val negativeValues = days.map { selectedMetric.negativeValue(it) ?: 0.0 }
    val showPowerSplit = selectedMetric == StatsMetric.AVG_CONSUMPTION &&
        days.sumOf { it.powerTripCount } >= MIN_POWER_TRIPS_FOR_CONSUMPTION_CHART &&
        days.any { it.powerConsumptionKwh100Km != null }
    val powerValues = if (showPowerSplit) {
        days.map { it.powerConsumptionKwh100Km }
    } else {
        emptyList()
    }
    val averagePositive = selectedMetric.averagePositive(days)
    val averageNegative = selectedMetric.averageNegative(days)
    val showAverage = selectedMetric.showsAverage()
    val chartMax = niceAxisMax(
        if (selectedMetric.isBidirectional) {
            maxOf(positiveValues.maxOrNull() ?: 0.0, negativeValues.maxOrNull() ?: 0.0)
        } else {
            positiveValues.maxOrNull() ?: 0.0
        },
    )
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
                positiveValues = positiveValues,
                negativeValues = negativeValues,
                averagePositive = averagePositive,
                averageNegative = averageNegative,
                chartMax = chartMax,
                metric = selectedMetric,
                dayLabels = dayLabels,
                barColor = colors.primary,
                averageColor = colors.error,
                gridColor = colors.outlineVariant,
                labelColor = labelColor,
                powerValues = powerValues,
                showAverage = showAverage,
            )

            if (showPowerSplit) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(18.dp)
                                .height(10.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .drawBehind { drawTractionHatch(colors.primary) },
                        )
                        Text(
                            text = "Traction (powerKw)",
                            style = MaterialTheme.typography.bodySmall,
                            color = labelColor,
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(18.dp)
                                .height(10.dp)
                                .background(
                                    color = colors.primary,
                                    shape = RoundedCornerShape(2.dp),
                                ),
                        )
                        Text(
                            text = "Total",
                            style = MaterialTheme.typography.bodySmall,
                            color = labelColor,
                        )
                    }
                }
            }

            if (showAverage) {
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
                        text = if (selectedMetric.isBidirectional) {
                            "Moyenne : ${selectedMetric.formatWithUnit(averagePositive)} / " +
                                selectedMetric.formatWithUnit(-averageNegative)
                        } else {
                            "Moyenne : ${selectedMetric.formatWithUnit(averagePositive)}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = labelColor,
                    )
                }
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
    positiveValues: List<Double>,
    negativeValues: List<Double>,
    averagePositive: Double,
    averageNegative: Double,
    chartMax: Double,
    metric: StatsMetric,
    dayLabels: List<String>,
    barColor: Color,
    averageColor: Color,
    gridColor: Color,
    labelColor: Color,
    powerValues: List<Double?> = emptyList(),
    showAverage: Boolean = true,
) {
    val compact = positiveValues.size > 10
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
                val axisValues = if (metric.isBidirectional) {
                    listOf("+${metric.formatValue(chartMax)}", "0", metric.formatValue(-chartMax))
                } else {
                    listOf(chartMax, chartMax / 2.0, 0.0).map { metric.formatValue(it) }
                }
                axisValues.forEach { axisText ->
                    Text(
                        text = axisText,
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

                if (metric.isBidirectional) {
                    Row(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(barSpacing),
                    ) {
                        positiveValues.forEachIndexed { index, positive ->
                            val negative = negativeValues.getOrElse(index) { 0.0 }
                            val positiveFraction = if (positive > 0.0 && chartMax > 0.0) {
                                (positive / chartMax).toFloat().coerceIn(0f, 1f).coerceAtLeast(0.03f)
                            } else {
                                0f
                            }
                            val negativeFraction = if (negative > 0.0 && chartMax > 0.0) {
                                (negative / chartMax).toFloat().coerceIn(0f, 1f).coerceAtLeast(0.03f)
                            } else {
                                0f
                            }
                            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                Box(
                                    modifier = Modifier.weight(1f).fillMaxWidth(),
                                    contentAlignment = Alignment.BottomCenter,
                                ) {
                                    if (positiveFraction > 0f) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .fillMaxHeight(positiveFraction)
                                                .background(
                                                    color = barColor,
                                                    shape = RoundedCornerShape(
                                                        topStart = 2.dp,
                                                        topEnd = 2.dp,
                                                    ),
                                                ),
                                        )
                                    }
                                }
                                Box(
                                    modifier = Modifier.weight(1f).fillMaxWidth(),
                                    contentAlignment = Alignment.TopCenter,
                                ) {
                                    if (negativeFraction > 0f) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .fillMaxHeight(negativeFraction)
                                                .background(
                                                    color = barColor.copy(alpha = 0.75f),
                                                    shape = RoundedCornerShape(
                                                        bottomStart = 2.dp,
                                                        bottomEnd = 2.dp,
                                                    ),
                                                ),
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(barSpacing),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        positiveValues.forEachIndexed { index, value ->
                            val rawFraction = if (chartMax > 0.0) {
                                (value / chartMax).toFloat().coerceIn(0f, 1f)
                            } else {
                                0f
                            }
                            val fraction = if (value > 0.0) rawFraction.coerceAtLeast(0.03f) else 0f
                            if (fraction <= 0f) {
                                Box(modifier = Modifier.weight(1f))
                            } else {
                                val tractionShare = tractionConsumptionShare(
                                    totalValue = value,
                                    powerValue = powerValues.getOrNull(index),
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight(fraction)
                                        .clip(RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp)),
                                ) {
                                    val upperFraction = 1f - tractionShare
                                    if (upperFraction > 0f) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopCenter)
                                                .fillMaxWidth()
                                                .fillMaxHeight(upperFraction)
                                                .background(barColor),
                                        )
                                    }
                                    if (tractionShare > 0f) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomCenter)
                                                .fillMaxWidth()
                                                .fillMaxHeight(tractionShare)
                                                .drawBehind { drawTractionHatch(barColor) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Canvas(modifier = Modifier.matchParentSize()) {
                    if (showAverage && chartMax > 0.0) {
                        if (metric.isBidirectional) {
                            if (averagePositive > 0.0) {
                                val ratio = (averagePositive / chartMax).toFloat().coerceIn(0f, 1f)
                                val y = size.height * (0.5f - ratio * 0.5f)
                                drawLine(
                                    color = averageColor,
                                    start = Offset(0f, y),
                                    end = Offset(size.width, y),
                                    strokeWidth = 2.dp.toPx(),
                                )
                            }
                            if (averageNegative > 0.0) {
                                val ratio = (averageNegative / chartMax).toFloat().coerceIn(0f, 1f)
                                val y = size.height * (0.5f + ratio * 0.5f)
                                drawLine(
                                    color = averageColor,
                                    start = Offset(0f, y),
                                    end = Offset(size.width, y),
                                    strokeWidth = 2.dp.toPx(),
                                )
                            }
                        } else if (averagePositive > 0.0) {
                            val ratio = (averagePositive / chartMax).toFloat().coerceIn(0f, 1f)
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

internal fun tractionConsumptionShare(totalValue: Double, powerValue: Double?): Float {
    if (!totalValue.isFinite() || totalValue <= 0.0) return 0f
    val power = powerValue?.takeIf { it.isFinite() && it > 0.0 } ?: return 0f
    return (minOf(power, totalValue) / totalValue).toFloat().coerceIn(0f, 1f)
}

private fun DrawScope.drawTractionHatch(barColor: Color) {
    clipRect {
        drawRect(color = barColor.copy(alpha = 0.18f))
        val spacing = 4.dp.toPx()
        val stroke = 1.dp.toPx()
        var x = -size.height
        while (x < size.width) {
            drawLine(
                color = barColor,
                start = Offset(x, size.height),
                end = Offset(x + size.height, 0f),
                strokeWidth = stroke,
            )
            x += spacing
        }
    }
}

internal fun niceAxisMax(value: Double): Double {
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
