package com.activa73.evdata.ui.trips

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.activa73.evdata.domain.usecase.resolveTripEnergy
import com.activa73.evdata.ui.common.formatDurationHhMm

@Composable
fun TripHighlights(
    item: TripItem,
    modifier: Modifier = Modifier,
    showCategory: Boolean = true,
    extended: Boolean = false,
    showConsumptionSparkline: Boolean = false,
    consumptionReferenceKwh100Km: Double? = null,
    onCategoryClick: (() -> Unit)? = null,
    onDriverClick: (() -> Unit)? = null,
) {
    val trip = item.trip
    val resolvedEnergy = resolveTripEnergy(trip)
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        AddressLine(address = item.startAddress, checkered = false)
        AddressLine(address = item.endAddress, checkered = true)
        if (showCategory) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                MetricIcon(MetricKind.CATEGORY)
                val driverSuffix = trip.summary.driverLabel
                    ?.takeIf { it.isNotBlank() }
                    ?.let { " · $it" }
                    .orEmpty()
                Text(
                    text = "${trip.summary.category}$driverSuffix",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (showConsumptionSparkline) {
            item.consumptionSeries?.let { series ->
                ConsumptionSparkline(
                    series = series,
                    referenceKwh100Km = consumptionReferenceKwh100Km,
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MetricItem(
                icon = { MetricIcon(MetricKind.DISTANCE) },
                value = "%.1f km".format(trip.metrics.distanceKm),
                modifier = Modifier.weight(1.0f),
            )
            MetricItem(
                icon = { MetricIcon(MetricKind.DURATION) },
                value = formatDurationHhMm(trip.metrics.durationSec),
                modifier = Modifier.weight(0.85f),
            )
            MetricItem(
                icon = { MetricIcon(MetricKind.CONSUMPTION) },
                value = resolvedEnergy.consumptionKwh100Km
                    ?.let { "%.1f kWh/100 km".format(it.coerceAtLeast(0.0)) } ?: "—",
                modifier = Modifier.weight(1.7f),
            )
            MetricItem(
                icon = { MetricIcon(MetricKind.COST) },
                value = trip.metrics.estimatedCostEur
                    ?.let { "%.2f €".format(it.coerceAtLeast(0.0)) } ?: "—",
                modifier = Modifier.weight(0.95f),
            )
        }
        if (extended) {
            HorizontalDivider(
                modifier = Modifier.padding(vertical = 4.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MetricItem(
                    icon = { MetricIcon(MetricKind.AVG_SPEED) },
                    value = "moy. %.1f km/h".format(trip.metrics.avgSpeedKmh),
                    modifier = Modifier.weight(1f),
                )
                MetricItem(
                    icon = { MetricIcon(MetricKind.MAX_SPEED) },
                    value = "max %.1f km/h".format(trip.metrics.maxSpeedKmh),
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MetricItem(
                    icon = { MetricIcon(MetricKind.ELEVATION) },
                    value = "+%.0f m / -%.0f m".format(
                        trip.metrics.elevationGainM,
                        trip.metrics.elevationLossM,
                    ),
                    modifier = Modifier.weight(1f),
                )
                MetricItem(
                    icon = { MetricIcon(MetricKind.BATTERY) },
                    value = "${trip.summary.startBatteryPct ?: "—"} % → " +
                        "${trip.summary.endBatteryPct ?: "—"} %",
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MetricItem(
                    icon = { MetricIcon(MetricKind.TEMPERATURE) },
                    value = trip.metrics.avgBatteryTemperatureC
                        ?.let { "Batterie : %.1f °C".format(it) }
                        ?: "Batterie : —",
                    modifier = Modifier.weight(1f),
                )
                MetricItem(
                    icon = { MetricIcon(MetricKind.CABIN_TEMPERATURE) },
                    value = trip.metrics.avgCabinTemperatureC
                        ?.let { "Habitacle : %.1f °C".format(it) }
                        ?: "Habitacle : —",
                    modifier = Modifier.weight(1f),
                )
            }
            val energy = computeTripEnergyBreakdown(trip)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                EnergyMetric(
                    label = "Énergie nette",
                    value = energy.netKwh?.let { "%.1f kWh".format(it) } ?: "—",
                    modifier = Modifier.weight(1f),
                )
                EnergyMetric(
                    label = "Récupérée",
                    value = energy.recoveredKwh?.let { "%.1f kWh".format(it) } ?: "—",
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                EnergyMetric(
                    label = "Brute",
                    value = energy.tractionKwh?.let { "%.1f kWh".format(it) } ?: "—",
                    modifier = Modifier.weight(1f),
                )
                EnergyMetric(
                    label = "Part récupérée",
                    value = energy.recoveredSharePct
                        ?.let { "%.0f %%".format(it) } ?: "—",
                    modifier = Modifier.weight(1f),
                )
            }
            MetricItem(
                icon = { MetricIcon(MetricKind.CATEGORY) },
                value = trip.summary.category,
                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                onClick = onCategoryClick,
                trailing = if (onCategoryClick != null) {
                    {
                        Text(
                            "▾",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    null
                },
            )
            val driver = trip.summary.driverLabel?.takeIf { it.isNotBlank() }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (onDriverClick != null) {
                            Modifier.clickable(onClick = onDriverClick)
                        } else {
                            Modifier
                        },
                    )
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                MetricIcon(MetricKind.DRIVER)
                Text(
                    text = driver ?: "—",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (driver == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (onDriverClick != null) {
                    Text(
                        "▾",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun AddressLine(address: String, checkered: Boolean) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        FlagIcon(
            checkered = checkered,
            color = if (checkered) color else Color(0xFF2E9E4F),
        )
        Text(
            text = address,
            style = MaterialTheme.typography.bodySmall,
            color = color,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun FlagIcon(checkered: Boolean, color: Color) {
    Canvas(
        modifier = Modifier
            .size(16.dp)
            .semantics { contentDescription = if (checkered) "Arrivée" else "Départ" },
    ) {
        val stroke = 1.6.dp.toPx()
        val poleX = 3.dp.toPx()
        drawLine(
            color = if (checkered) Color(0xFFB0B0B0) else color,
            start = Offset(poleX, 1.dp.toPx()),
            end = Offset(poleX, size.height - 1.dp.toPx()),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        if (checkered) {
            val left = 4.dp.toPx()
            val top = 2.dp.toPx()
            val width = size.width - left - 1.dp.toPx()
            val height = 8.dp.toPx()
            val cols = 3
            val rows = 2
            val cellW = width / cols
            val cellH = height / rows
            for (row in 0 until rows) {
                for (col in 0 until cols) {
                    drawRect(
                        color = if ((row + col) % 2 == 0) Color.White else Color(0xFF5A5A5A),
                        topLeft = Offset(left + col * cellW, top + row * cellH),
                        size = Size(cellW, cellH),
                    )
                }
            }
        } else {
            val path = Path().apply {
                moveTo(4.dp.toPx(), 2.dp.toPx())
                lineTo(size.width - 1.dp.toPx(), 5.dp.toPx())
                lineTo(4.dp.toPx(), 9.dp.toPx())
                close()
            }
            drawPath(path = path, color = color)
        }
    }
}

internal enum class MetricKind {
    DISTANCE,
    DURATION,
    CONSUMPTION,
    AVG_SPEED,
    MAX_SPEED,
    ELEVATION,
    BATTERY,
    TEMPERATURE,
    CABIN_TEMPERATURE,
    CATEGORY,
    DRIVER,
    COST,
    TOTAL,
}

@Composable
private fun EnergyMetric(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = "$label :",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MetricItem(
    icon: @Composable () -> Unit,
    value: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier.then(
            if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
        ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        icon()
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        trailing?.invoke()
    }
}

@Composable
internal fun MetricIcon(kind: MetricKind) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    val description = when (kind) {
        MetricKind.DISTANCE -> "Distance"
        MetricKind.DURATION -> "Durée"
        MetricKind.CONSUMPTION -> "Consommation"
        MetricKind.AVG_SPEED -> "Vitesse moyenne"
        MetricKind.MAX_SPEED -> "Vitesse maximale"
        MetricKind.ELEVATION -> "Dénivelé"
        MetricKind.BATTERY -> "Batterie"
        MetricKind.TEMPERATURE -> "Température batterie"
        MetricKind.CABIN_TEMPERATURE -> "Température habitacle"
        MetricKind.CATEGORY -> "Catégorie"
        MetricKind.DRIVER -> "Conducteur"
        MetricKind.COST -> "Coût"
        MetricKind.TOTAL -> "Total"
    }
    if (kind == MetricKind.COST) {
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
        when (kind) {
            MetricKind.DISTANCE -> {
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
                drawPath(
                    path = path,
                    color = color,
                    style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
                drawCircle(color = color, radius = 1.8.dp.toPx(), center = Offset(3.dp.toPx(), 13.dp.toPx()))
                drawCircle(color = color, radius = 1.8.dp.toPx(), center = Offset(13.dp.toPx(), 3.dp.toPx()))
            }
            MetricKind.DURATION -> {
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
            MetricKind.CONSUMPTION -> {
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
            MetricKind.AVG_SPEED, MetricKind.MAX_SPEED -> {
                val center = Offset(8.dp.toPx(), 10.dp.toPx())
                drawArc(
                    color = color,
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = Offset(2.dp.toPx(), 4.dp.toPx()),
                    size = Size(12.dp.toPx(), 12.dp.toPx()),
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
                val needleEnd = if (kind == MetricKind.AVG_SPEED) {
                    Offset(5.5.dp.toPx(), 6.5.dp.toPx())
                } else {
                    Offset(11.5.dp.toPx(), 5.5.dp.toPx())
                }
                drawLine(
                    color = color,
                    start = center,
                    end = needleEnd,
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
                drawCircle(color = color, radius = 1.2.dp.toPx(), center = center)
            }
            MetricKind.ELEVATION -> {
                val mountain = Path().apply {
                    moveTo(1.dp.toPx(), 14.dp.toPx())
                    lineTo(6.dp.toPx(), 4.dp.toPx())
                    lineTo(9.dp.toPx(), 9.dp.toPx())
                    lineTo(11.dp.toPx(), 6.dp.toPx())
                    lineTo(15.dp.toPx(), 14.dp.toPx())
                    close()
                }
                drawPath(path = mountain, color = color)
            }
            MetricKind.BATTERY -> {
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
            MetricKind.TEMPERATURE, MetricKind.CABIN_TEMPERATURE -> {
                val tubeLeft = 6.3.dp.toPx()
                val tubeTop = 1.8.dp.toPx()
                val tubeWidth = 3.4.dp.toPx()
                val tubeHeight = 8.2.dp.toPx()
                drawRoundRect(
                    color = color,
                    topLeft = Offset(tubeLeft, tubeTop),
                    size = Size(tubeWidth, tubeHeight),
                    cornerRadius = CornerRadius(tubeWidth / 2f),
                    style = Stroke(width = stroke),
                )
                val bulbCenter = Offset(8.dp.toPx(), 12.dp.toPx())
                drawCircle(
                    color = color,
                    radius = 2.7.dp.toPx(),
                    center = bulbCenter,
                    style = Stroke(width = stroke),
                )
                drawLine(
                    color = color,
                    start = Offset(8.dp.toPx(), 5.5.dp.toPx()),
                    end = Offset(8.dp.toPx(), 12.dp.toPx()),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
                drawCircle(
                    color = color,
                    radius = 1.2.dp.toPx(),
                    center = bulbCenter,
                )
                drawLine(
                    color = color,
                    start = Offset(10.8.dp.toPx(), 4.4.dp.toPx()),
                    end = Offset(12.6.dp.toPx(), 4.4.dp.toPx()),
                    strokeWidth = 1.2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = color,
                    start = Offset(10.8.dp.toPx(), 7.2.dp.toPx()),
                    end = Offset(12.dp.toPx(), 7.2.dp.toPx()),
                    strokeWidth = 1.2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
            MetricKind.CATEGORY -> {
                val tag = Path().apply {
                    moveTo(2.dp.toPx(), 8.dp.toPx())
                    lineTo(6.dp.toPx(), 4.dp.toPx())
                    lineTo(14.dp.toPx(), 4.dp.toPx())
                    lineTo(14.dp.toPx(), 12.dp.toPx())
                    lineTo(6.dp.toPx(), 12.dp.toPx())
                    close()
                }
                drawPath(
                    path = tag,
                    color = color,
                    style = Stroke(width = stroke, join = StrokeJoin.Round),
                )
                drawCircle(color = color, radius = 1.1.dp.toPx(), center = Offset(6.5.dp.toPx(), 8.dp.toPx()))
            }
            MetricKind.DRIVER -> {
                val personStroke = 1.4.dp.toPx()
                drawCircle(
                    color = color,
                    radius = 2.1.dp.toPx(),
                    center = Offset(6.3.dp.toPx(), 4.2.dp.toPx()),
                    style = Stroke(width = personStroke),
                )
                drawArc(
                    color = color,
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = Offset(2.4.dp.toPx(), 7.1.dp.toPx()),
                    size = Size(8.dp.toPx(), 5.4.dp.toPx()),
                    style = Stroke(width = personStroke, cap = StrokeCap.Round),
                )
                val wheelCenter = Offset(11.4.dp.toPx(), 11.2.dp.toPx())
                drawCircle(
                    color = color,
                    radius = 3.dp.toPx(),
                    center = wheelCenter,
                    style = Stroke(width = personStroke),
                )
                drawLine(
                    color = color,
                    start = Offset(wheelCenter.x - 2.2.dp.toPx(), wheelCenter.y),
                    end = Offset(wheelCenter.x + 2.2.dp.toPx(), wheelCenter.y),
                    strokeWidth = 1.2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = color,
                    start = wheelCenter,
                    end = Offset(wheelCenter.x, wheelCenter.y + 2.3.dp.toPx()),
                    strokeWidth = 1.2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
            MetricKind.TOTAL -> {
                val receipt = Path().apply {
                    moveTo(3.dp.toPx(), 1.5.dp.toPx())
                    lineTo(13.dp.toPx(), 1.5.dp.toPx())
                    lineTo(13.dp.toPx(), 14.5.dp.toPx())
                    lineTo(11.dp.toPx(), 13.dp.toPx())
                    lineTo(9.5.dp.toPx(), 14.5.dp.toPx())
                    lineTo(8.dp.toPx(), 13.dp.toPx())
                    lineTo(6.5.dp.toPx(), 14.5.dp.toPx())
                    lineTo(5.dp.toPx(), 13.dp.toPx())
                    lineTo(3.dp.toPx(), 14.5.dp.toPx())
                    close()
                }
                drawPath(
                    path = receipt,
                    color = color,
                    style = Stroke(width = stroke, join = StrokeJoin.Round),
                )
                drawLine(
                    color = color,
                    start = Offset(5.5.dp.toPx(), 5.5.dp.toPx()),
                    end = Offset(10.5.dp.toPx(), 5.5.dp.toPx()),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = color,
                    start = Offset(5.5.dp.toPx(), 8.8.dp.toPx()),
                    end = Offset(10.5.dp.toPx(), 8.8.dp.toPx()),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
            }
            MetricKind.COST -> Unit
        }
    }
}
