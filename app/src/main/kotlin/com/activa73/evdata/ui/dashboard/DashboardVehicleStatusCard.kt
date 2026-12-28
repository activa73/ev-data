package com.activa73.evdata.ui.dashboard

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.activa73.evdata.domain.model.RenaultVcd
import com.activa73.evdata.domain.model.TelemetrySnapshot
import com.activa73.evdata.domain.model.TelemetrySource
import com.activa73.evdata.domain.model.VehicleSpecs
import kotlin.math.roundToInt

@Composable
internal fun VehicleStatusCard(
    profile: VehicleSpecs?,
    telemetry: TelemetrySnapshot?,
    tripActive: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
            ),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val identity = telemetry?.details?.identity
            val vcd = RenaultVcd.parse(identity?.vcd)
            val realTitle = if (telemetry?.source == TelemetrySource.KAMEREON && identity != null) {
                val horsepower = profile?.maxTractionPowerKw
                    ?.let { (it * 1.35962).roundToInt().toString() + " ch" }
                listOfNotNull(
                    identity.model?.takeIf { it.isNotBlank() } ?: identity.brand,
                    horsepower,
                    vcd?.batteryCapacityKwh?.let { "%.0f kWh".format(it) },
                ).joinToString(" · ")
            } else {
                null
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = realTitle ?: profile?.name ?: "Profil non chargé",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                if (onClick != null) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Détails du véhicule",
                    )
                }
            }

            val pct = telemetry?.batteryPct
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                DashboardMetricLine(
                    kind = DashboardIconKind.BATTERY,
                    text = pct?.let { "$it %" } ?: "—",
                )
                DashboardMetricLine(
                    kind = DashboardIconKind.RANGE,
                    text = telemetry?.rangeKm?.let { "%.0f km".format(it) } ?: "—",
                )
            }
            val charging = isCharging(telemetry)
            BatteryChargeBar(
                progress = (pct ?: 0) / 100f,
                charging = charging,
                targetSocPct = telemetry?.details?.evSettings?.socTargetPct
                    ?.takeIf { charging },
                modifier = Modifier.fillMaxWidth(),
            )
            if (charging) {
                Text(
                    text = chargingDetailsLine(telemetry).orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Statut : ${vehicleStatusLabel(telemetry, tripActive)}",
                    modifier = Modifier.weight(1f),
                )
                telemetry?.source?.let { source ->
                    TelemetryProvenanceBadge(source = source)
                }
            }
            dashboardObdSpeedLine(telemetry)?.let { line ->
                Text(
                    text = line,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (telemetry?.obd?.speedKmh != null) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            dashboardPlugAndBatteryLine(telemetry)?.let { line ->
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            dashboardClimateLine(telemetry)?.let { line ->
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            DashboardMetricLine(
                kind = DashboardIconKind.ODOMETER,
                text = "Kilométrage : ${telemetry?.odometerKm?.let { "%.0f km".format(it) } ?: "—"}",
            )
            Text(
                text = dashboardFreshnessLine(telemetry),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                textAlign = TextAlign.End,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private enum class DashboardIconKind { BATTERY, RANGE, ODOMETER }

@Composable
private fun DashboardMetricLine(kind: DashboardIconKind, text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        DashboardMetricIcon(kind)
        Text(text = text)
    }
}

@Composable
private fun DashboardMetricIcon(kind: DashboardIconKind) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    val description = when (kind) {
        DashboardIconKind.BATTERY -> "Batterie"
        DashboardIconKind.RANGE -> "Autonomie"
        DashboardIconKind.ODOMETER -> "Kilométrage"
    }
    Canvas(
        modifier = Modifier
            .size(18.dp)
            .semantics { contentDescription = description },
    ) {
        val stroke = 1.7.dp.toPx()
        when (kind) {
            DashboardIconKind.BATTERY -> {
                drawRoundRect(
                    color = color,
                    topLeft = Offset(1.5.dp.toPx(), 4.5.dp.toPx()),
                    size = Size(12.dp.toPx(), 9.dp.toPx()),
                    cornerRadius = CornerRadius(2.dp.toPx()),
                    style = Stroke(width = stroke),
                )
                drawRoundRect(
                    color = color.copy(alpha = 0.65f),
                    topLeft = Offset(3.5.dp.toPx(), 6.5.dp.toPx()),
                    size = Size(8.dp.toPx(), 5.dp.toPx()),
                    cornerRadius = CornerRadius(1.dp.toPx()),
                )
                drawLine(
                    color = color,
                    start = Offset(15.dp.toPx(), 7.5.dp.toPx()),
                    end = Offset(15.dp.toPx(), 10.5.dp.toPx()),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
            }
            DashboardIconKind.RANGE -> {
                val center = Offset(9.dp.toPx(), 11.dp.toPx())
                drawArc(
                    color = color,
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = Offset(2.5.dp.toPx(), 4.5.dp.toPx()),
                    size = Size(13.dp.toPx(), 13.dp.toPx()),
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
                drawLine(
                    color = color,
                    start = center,
                    end = Offset(12.5.dp.toPx(), 6.5.dp.toPx()),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
                drawCircle(color = color, radius = 1.4.dp.toPx(), center = center)
            }
            DashboardIconKind.ODOMETER -> {
                val path = Path().apply {
                    moveTo(3.5.dp.toPx(), 14.dp.toPx())
                    cubicTo(
                        3.5.dp.toPx(),
                        8.dp.toPx(),
                        14.5.dp.toPx(),
                        10.dp.toPx(),
                        14.5.dp.toPx(),
                        4.dp.toPx(),
                    )
                }
                drawPath(
                    path = path,
                    color = color,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
                drawCircle(
                    color = color,
                    radius = 2.dp.toPx(),
                    center = Offset(3.5.dp.toPx(), 14.dp.toPx()),
                )
                drawCircle(
                    color = color,
                    radius = 2.dp.toPx(),
                    center = Offset(14.5.dp.toPx(), 4.dp.toPx()),
                )
            }
        }
    }
}



