package com.activa73.evdata.ui.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.activa73.evdata.domain.usecase.AllTimeStats
import com.activa73.evdata.domain.usecase.DailyStats
import com.activa73.evdata.domain.usecase.MIN_POWER_TRIPS_FOR_CONSUMPTION_CHART
import com.activa73.evdata.domain.usecase.MonthlyStats
import com.activa73.evdata.domain.usecase.StatsBucket
import com.activa73.evdata.domain.usecase.WeeklyPeriodStats
import com.activa73.evdata.domain.usecase.WeeklyStats
import com.activa73.evdata.domain.usecase.YearPeriodStats
import com.activa73.evdata.domain.usecase.YearlyStats
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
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
    selectedMetric: StatsMetric,
    onMetricSelected: (StatsMetric) -> Unit,
    selectedBarIndex: Int?,
    onBarSelected: (Int?) -> Unit,
    modifier: Modifier = Modifier,
) {
    DailyStatsChart(
        title = "Semaine",
        days = stats.days,
        dayLabels = listOf("L", "M", "M", "J", "V", "S", "D"),
        selectedMetric = selectedMetric,
        onMetricSelected = onMetricSelected,
        selectedBarIndex = selectedBarIndex,
        onBarSelected = onBarSelected,
        modifier = modifier,
    )
}

@Composable
fun MonthlyStatsChart(
    stats: MonthlyStats,
    selectedMetric: StatsMetric,
    onMetricSelected: (StatsMetric) -> Unit,
    selectedBarIndex: Int?,
    onBarSelected: (Int?) -> Unit,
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
        selectedMetric = selectedMetric,
        onMetricSelected = onMetricSelected,
        selectedBarIndex = selectedBarIndex,
        onBarSelected = onBarSelected,
        modifier = modifier,
    )
}

@Composable
fun YearlyStatsChart(
    stats: YearlyStats,
    selectedMetric: StatsMetric,
    onMetricSelected: (StatsMetric) -> Unit,
    selectedBarIndex: Int?,
    onBarSelected: (Int?) -> Unit,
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
        selectedMetric = selectedMetric,
        onMetricSelected = onMetricSelected,
        selectedBarIndex = selectedBarIndex,
        onBarSelected = onBarSelected,
        modifier = modifier,
    )
}

@Composable
fun AllTimeStatsChart(
    stats: AllTimeStats,
    selectedMetric: StatsMetric,
    onMetricSelected: (StatsMetric) -> Unit,
    selectedBarIndex: Int?,
    onBarSelected: (Int?) -> Unit,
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
        selectedMetric = selectedMetric,
        onMetricSelected = onMetricSelected,
        selectedBarIndex = selectedBarIndex,
        onBarSelected = onBarSelected,
        modifier = modifier,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DailyStatsChart(
    title: String,
    days: List<StatsBucket>,
    dayLabels: List<String>,
    selectedMetric: StatsMetric,
    onMetricSelected: (StatsMetric) -> Unit,
    selectedBarIndex: Int?,
    onBarSelected: (Int?) -> Unit,
    modifier: Modifier = Modifier,
) {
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
    val powerAverage = if (showPowerSplit) {
        powerConsumptionAverageKwh100Km(days)
    } else {
        null
    }
    val averagePositive = selectedMetric.averagePositive(days)
    val averageNegative = selectedMetric.averageNegative(days)
    val showAverage = selectedMetric.showsAverage()
    val positiveChartMax = niceAxisMax(positiveValues.maxOrNull() ?: 0.0)
    val negativeChartMax = if (selectedMetric.isBidirectional) {
        niceAxisMax(negativeValues.maxOrNull() ?: 0.0)
    } else {
        positiveChartMax
    }
    val colors = MaterialTheme.colorScheme
    val labelColor = colors.onSurfaceVariant
    val currentOnBarSelected by rememberUpdatedState(onBarSelected)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .pointerInput(Unit) {
                detectTapGestures { currentOnBarSelected(null) }
            },
    ) {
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
                positiveChartMax = positiveChartMax,
                negativeChartMax = negativeChartMax,
                metric = selectedMetric,
                buckets = days,
                dayLabels = dayLabels,
                barColor = colors.primary,
                averageColor = colors.error,
                gridColor = colors.outlineVariant,
                labelColor = labelColor,
                selectedIndex = selectedBarIndex,
                onSelectedIndexChange = onBarSelected,
                powerValues = powerValues,
                powerAverage = powerAverage,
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
                            text = "Traction estimée",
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
                    if (powerAverage != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(18.dp)
                                    .height(2.dp)
                                    .drawBehind { drawTractionHatch(colors.error) },
                            )
                            Text(
                                text = "Moyenne traction estimée : " +
                                    selectedMetric.formatWithUnit(powerAverage),
                                style = MaterialTheme.typography.bodySmall,
                                color = labelColor,
                            )
                        }
                    }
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
                        onClick = { onMetricSelected(metric) },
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
                        onClick = { onMetricSelected(metric) },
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
    positiveChartMax: Double,
    negativeChartMax: Double,
    metric: StatsMetric,
    buckets: List<StatsBucket>,
    dayLabels: List<String>,
    barColor: Color,
    averageColor: Color,
    gridColor: Color,
    labelColor: Color,
    selectedIndex: Int?,
    onSelectedIndexChange: (Int?) -> Unit,
    powerValues: List<Double?> = emptyList(),
    powerAverage: Double? = null,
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
    val axisLabelStyle = MaterialTheme.typography.labelSmall
    val tooltipTitleStyle = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold)
    val tooltipTextStyle = MaterialTheme.typography.labelSmall
    val surfaceColor = MaterialTheme.colorScheme.surface
    val outlineColor = MaterialTheme.colorScheme.outlineVariant
    val tooltipTextColor = MaterialTheme.colorScheme.onSurface
    val currentSelectedIndex by rememberUpdatedState(selectedIndex)
    val currentOnSelectedIndexChange by rememberUpdatedState(onSelectedIndexChange)
    val zeroFraction = if (metric.isBidirectional) {
        bidirectionalZeroFraction(positiveChartMax, negativeChartMax)
    } else {
        0.5f
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().height(170.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            if (metric.isBidirectional) {
                Box(
                    modifier = Modifier.fillMaxHeight().width(52.dp).padding(end = 6.dp),
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val labels = listOf(
                            "+${metric.formatValue(positiveChartMax)}" to 0f,
                            "0" to zeroFraction,
                            metric.formatValue(-negativeChartMax) to 1f,
                        )
                        labels.forEach { (text, fraction) ->
                            val measured = textMeasurer.measure(
                                text = text,
                                style = axisLabelStyle,
                            )
                            val maxY = (size.height - measured.size.height).coerceAtLeast(0f)
                            val y = when (fraction) {
                                0f -> 0f
                                1f -> maxY
                                else -> (size.height * fraction - measured.size.height / 2f)
                                    .coerceIn(0f, maxY)
                            }
                            drawText(
                                textLayoutResult = measured,
                                color = labelColor,
                                topLeft = Offset(size.width - measured.size.width, y),
                            )
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxHeight().width(52.dp).padding(end = 6.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.End,
                ) {
                    val axisValues = listOf(positiveChartMax, positiveChartMax / 2.0, 0.0)
                        .map { metric.formatValue(it) }
                    axisValues.forEach { axisText ->
                        Text(
                            text = axisText,
                            style = axisLabelStyle,
                            color = labelColor,
                            maxLines = 1,
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .pointerInput(positiveValues, negativeValues, barSpacing) {
                        val horizontalPaddingPx = 2.dp.toPx()
                        val spacingPx = barSpacing.toPx()
                        fun hasData(index: Int): Boolean =
                            positiveValues.getOrElse(index) { 0.0 } > 0.0 ||
                                negativeValues.getOrElse(index) { 0.0 } > 0.0
                        fun targetAt(x: Float): Int? = statsBarIndexAt(
                            x = x,
                            width = size.width.toFloat(),
                            count = positiveValues.size,
                            horizontalPaddingPx = horizontalPaddingPx,
                            spacingPx = spacingPx,
                        )?.takeIf(::hasData)

                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            val pointerId = down.id
                            var dragging = false
                            var totalDx = 0f
                            var totalDy = 0f
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes
                                    .firstOrNull { it.id == pointerId }
                                    ?: break
                                if (!change.pressed) {
                                    change.consume()
                                    if (dragging) {
                                        currentOnSelectedIndexChange(null)
                                    } else {
                                        currentOnSelectedIndexChange(
                                            statsBarSelectionAfterTap(
                                                currentSelectedIndex,
                                                targetAt(change.position.x),
                                            ),
                                        )
                                    }
                                    break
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
                                    currentOnSelectedIndexChange(targetAt(change.position.x))
                                }
                            }
                        }
                    },
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val ys = if (metric.isBidirectional) {
                        listOf(
                            0f,
                            size.height * zeroFraction,
                            size.height,
                        )
                    } else {
                        listOf(0f, size.height / 2f, size.height)
                    }
                    ys.forEach { y ->
                        drawLine(
                            color = gridColor,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1.dp.toPx(),
                        )
                    }
                }

                if (metric.isBidirectional) {
                    Row(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(barSpacing),
                    ) {
                        positiveValues.forEachIndexed { index, positive ->
                            val negative = negativeValues.getOrElse(index) { 0.0 }
                            val positiveFraction = if (positive > 0.0 && positiveChartMax > 0.0) {
                                (positive / positiveChartMax).toFloat().coerceIn(0f, 1f).coerceAtLeast(0.03f)
                            } else {
                                0f
                            }
                            val negativeFraction = if (negative > 0.0 && negativeChartMax > 0.0) {
                                (negative / negativeChartMax).toFloat().coerceIn(0f, 1f).coerceAtLeast(0.03f)
                            } else {
                                0f
                            }
                            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                Box(
                                    modifier = Modifier
                                        .weight(positiveChartMax.toFloat())
                                        .fillMaxWidth(),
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
                                    modifier = Modifier
                                        .weight(negativeChartMax.toFloat())
                                        .fillMaxWidth(),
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
                            val rawFraction = if (positiveChartMax > 0.0) {
                                (value / positiveChartMax).toFloat().coerceIn(0f, 1f)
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
                    if (showAverage) {
                        if (metric.isBidirectional) {
                            val totalRange = positiveChartMax + negativeChartMax
                            if (totalRange > 0.0) {
                                val zeroY = size.height * zeroFraction
                                if (averagePositive > 0.0) {
                                    val y = (zeroY -
                                        size.height * (averagePositive / totalRange).toFloat())
                                        .coerceIn(0f, zeroY)
                                    drawLine(
                                        color = averageColor,
                                        start = Offset(0f, y),
                                        end = Offset(size.width, y),
                                        strokeWidth = 2.dp.toPx(),
                                    )
                                }
                                if (averageNegative > 0.0) {
                                    val y = (zeroY +
                                        size.height * (averageNegative / totalRange).toFloat())
                                        .coerceIn(zeroY, size.height)
                                    drawLine(
                                        color = averageColor,
                                        start = Offset(0f, y),
                                        end = Offset(size.width, y),
                                        strokeWidth = 2.dp.toPx(),
                                    )
                                }
                            }
                        } else if (averagePositive > 0.0 && positiveChartMax > 0.0) {
                            val ratio = (averagePositive / positiveChartMax).toFloat().coerceIn(0f, 1f)
                            val y = size.height * (1f - ratio)
                            drawLine(
                                color = averageColor,
                                start = Offset(0f, y),
                                end = Offset(size.width, y),
                                strokeWidth = 2.dp.toPx(),
                            )
                        }
                        if (!metric.isBidirectional &&
                            powerAverage != null &&
                            powerAverage > 0.0 &&
                            positiveChartMax > 0.0
                        ) {
                            val ratio = (powerAverage / positiveChartMax).toFloat().coerceIn(0f, 1f)
                            val y = size.height * (1f - ratio)
                            drawHatchedAverageLine(averageColor, y)
                        }
                    }
                }

                val activeIndex = selectedIndex
                if (activeIndex != null && activeIndex in positiveValues.indices) {
                    Canvas(modifier = Modifier.matchParentSize()) {
                        val lines = statsTooltipLines(
                            bucket = buckets.getOrNull(activeIndex) ?: return@Canvas,
                            metric = metric,
                            powerValue = powerValues.getOrNull(activeIndex),
                        )
                        if (lines.isEmpty()) return@Canvas
                        val horizontalPadding = 2.dp.toPx()
                        val spacing = barSpacing.toPx()
                        val count = positiveValues.size.coerceAtLeast(1)
                        val totalSpacing = spacing * (count - 1).coerceAtLeast(0)
                        val slotWidth =
                            ((size.width - horizontalPadding * 2 - totalSpacing) / count)
                                .coerceAtLeast(1f)
                        val barCenter = horizontalPadding +
                            activeIndex * (slotWidth + spacing) +
                            slotWidth / 2f
                        drawLine(
                            color = barColor.copy(alpha = 0.45f),
                            start = Offset(barCenter, 0f),
                            end = Offset(barCenter, size.height),
                            strokeWidth = 1.dp.toPx(),
                        )
                        val layouts = lines.mapIndexed { lineIndex, line ->
                            textMeasurer.measure(
                                text = line,
                                style = if (lineIndex == 0) tooltipTitleStyle else tooltipTextStyle,
                            )
                        }
                        val padding = 6.dp.toPx()
                        val lineGap = 1.dp.toPx()
                        val textWidth = layouts.maxOf { it.size.width }.toFloat()
                        val textHeight = layouts.sumOf { it.size.height } +
                            lineGap * (layouts.size - 1).coerceAtLeast(0)
                        val tooltipWidth = textWidth + padding * 2f
                        val tooltipHeight = textHeight + padding * 2f
                        val edge = 2.dp.toPx()
                        val tooltipX = (barCenter - tooltipWidth / 2f).coerceIn(
                            edge,
                            (size.width - tooltipWidth - edge).coerceAtLeast(edge),
                        )
                        val tooltipY = edge
                        val radius = 6.dp.toPx()
                        drawRoundRect(
                            color = surfaceColor.copy(alpha = 0.95f),
                            topLeft = Offset(tooltipX, tooltipY),
                            size = Size(tooltipWidth, tooltipHeight),
                            cornerRadius = CornerRadius(radius, radius),
                        )
                        drawRoundRect(
                            color = outlineColor,
                            topLeft = Offset(tooltipX, tooltipY),
                            size = Size(tooltipWidth, tooltipHeight),
                            cornerRadius = CornerRadius(radius, radius),
                            style = Stroke(width = 1.dp.toPx()),
                        )
                        var lineTop = tooltipY + padding
                        layouts.forEach { layout ->
                            drawText(
                                textLayoutResult = layout,
                                color = tooltipTextColor,
                                topLeft = Offset(tooltipX + padding, lineTop),
                            )
                            lineTop += layout.size.height + lineGap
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

internal fun statsTooltipTitle(bucket: StatsBucket): String? = when (bucket) {
    is DailyStats -> TooltipDateFormatter.format(bucket.date)
        .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.FRENCH) else it.toString() }
    is WeeklyPeriodStats -> "Semaine ${bucket.weekNumber}"
    is YearPeriodStats -> "Année ${bucket.year}"
    else -> null
}

internal fun statsTooltipLines(
    bucket: StatsBucket,
    metric: StatsMetric,
    powerValue: Double? = null,
): List<String> {
    val title = statsTooltipTitle(bucket) ?: return emptyList()
    val positive = metric.positiveValue(bucket) ?: 0.0
    val negative = metric.negativeValue(bucket) ?: 0.0
    val valueLines = when (metric) {
        StatsMetric.ENERGY -> listOf(
            "Énergie brute : ${metric.formatWithUnit(positive)}",
            "Énergie récupérée : ${metric.formatWithUnit(negative)}",
        )
        else -> listOf("${metric.label} : ${metric.formatWithUnit(positive)}")
    }
    val extraLines = if (
        metric == StatsMetric.AVG_CONSUMPTION &&
        powerValue != null &&
        powerValue > 0.0
    ) {
        listOf("Traction estimée : ${metric.formatWithUnit(powerValue)}")
    } else {
        emptyList()
    }
    return listOf(title) + valueLines + extraLines
}

internal fun statsBarIndexAt(
    x: Float,
    width: Float,
    count: Int,
    horizontalPaddingPx: Float,
    spacingPx: Float,
): Int? {
    if (count <= 0 || width <= 0f) return null
    val totalSpacing = spacingPx * (count - 1).coerceAtLeast(0)
    val slotWidth = (width - horizontalPaddingPx * 2 - totalSpacing) / count
    if (!slotWidth.isFinite() || slotWidth <= 0f) return null
    val step = slotWidth + spacingPx
    return floor((x - horizontalPaddingPx) / step).toInt().coerceIn(0, count - 1)
}

internal fun statsBarSelectionAfterTap(current: Int?, target: Int?): Int? = when {
    target == null -> null
    current == target -> null
    else -> target
}

private val TooltipDateFormatter =
    DateTimeFormatter.ofPattern("EEE d MMM", Locale.FRENCH)

internal fun bidirectionalZeroFraction(positiveMax: Double, negativeMax: Double): Float {
    val total = positiveMax + negativeMax
    if (!total.isFinite() || total <= 0.0) return 0.5f
    return (positiveMax / total).toFloat().coerceIn(0f, 1f)
}

internal fun tractionConsumptionShare(totalValue: Double, powerValue: Double?): Float {
    if (!totalValue.isFinite() || totalValue <= 0.0) return 0f
    val power = powerValue?.takeIf { it.isFinite() && it > 0.0 } ?: return 0f
    return (minOf(power, totalValue) / totalValue).toFloat().coerceIn(0f, 1f)
}

internal fun powerConsumptionAverageKwh100Km(buckets: List<StatsBucket>): Double? {
    val active = buckets.filter {
        it.powerDistanceKm > 0.0 && it.powerConsumptionKwh100Km != null
    }
    val totalDistanceKm = active.sumOf { it.powerDistanceKm }
    if (totalDistanceKm <= 0.0) return null
    val weighted = active.sumOf {
        (it.powerConsumptionKwh100Km ?: 0.0) * it.powerDistanceKm
    }
    return weighted / totalDistanceKm
}

private fun DrawScope.drawHatchedAverageLine(color: Color, y: Float) {
    val halfBand = 1.dp.toPx()
    val top = (y - halfBand).coerceAtLeast(0f)
    val bottom = (y + halfBand).coerceAtMost(size.height)
    val bandHeight = bottom - top
    if (bandHeight <= 0f) return
    clipRect(left = 0f, top = top, right = size.width, bottom = bottom) {
        drawRect(
            color = color.copy(alpha = 0.18f),
            topLeft = Offset(0f, top),
            size = Size(size.width, bandHeight),
        )
        val spacing = 4.dp.toPx()
        val stroke = 1.5.dp.toPx()
        var x = -bandHeight
        while (x < size.width) {
            drawLine(
                color = color,
                start = Offset(x, bottom),
                end = Offset(x + bandHeight, top),
                strokeWidth = stroke,
            )
            x += spacing
        }
    }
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
        normalized <= 2.5 -> 2.5
        normalized <= 5.0 -> 5.0
        else -> 10.0
    }
    return nice * magnitude
}
