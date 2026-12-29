package com.activa73.evdata.ui.charges

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.activa73.evdata.domain.model.Charge
import com.activa73.evdata.domain.model.isHomeCharge
import com.activa73.evdata.ui.common.SyncStatusDot
import com.activa73.evdata.ui.common.formatFrenchDateTime
import com.activa73.evdata.ui.common.socTransitionText
import androidx.compose.ui.text.AnnotatedString

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ChargeRow(
    charge: Charge,
    address: String,
    targetSocPct: Int? = null,
    showDelete: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onCostClick: () -> Unit,
    onCategoryClick: () -> Unit,
    onDriverClick: () -> Unit,
    onSyncClick: (() -> Unit)? = null,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val costEditable = !charge.isHomeCharge()
    Card(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .padding(end = if (showDelete) 28.dp else 0.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = formatFrenchDateTime(charge.startTime),
                    style = MaterialTheme.typography.titleMedium,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ChargeIcon(ChargeIconKind.LOCATION, color = muted, description = "Adresse")
                    Text(
                        text = address,
                        style = MaterialTheme.typography.bodySmall,
                        color = muted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val category = charge.locationName?.takeIf { it.isNotBlank() }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onCategoryClick)
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ChargeIcon(ChargeIconKind.CATEGORY, color = muted, description = "Catégorie")
                    Text(
                        text = category ?: "Non catégorisée",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (category == null) muted else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Text(
                        "▾",
                        style = MaterialTheme.typography.bodySmall,
                        color = muted,
                    )
                }
                val driver = charge.driverLabel?.takeIf { it.isNotBlank() }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onDriverClick)
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ChargeIcon(
                        ChargeIconKind.DRIVER,
                        color = if (driver == null) muted else MaterialTheme.colorScheme.onSurface,
                        description = "Conducteur",
                    )
                    Text(
                        text = driver ?: "—",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (driver == null) muted else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Text(
                        "▾",
                        style = MaterialTheme.typography.bodySmall,
                        color = muted,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val provisionalTarget = if (charge.endTime == null) targetSocPct else null
                    ChargeMetricItem(
                        icon = { ChargeIcon(ChargeIconKind.BATTERY, muted, "Batterie") },
                        value = socTransitionText(
                            startPct = charge.startBatteryPct,
                            endPct = charge.endBatteryPct,
                            provisionalEndPct = provisionalTarget,
                        ),
                        modifier = Modifier.weight(1.45f),
                    )
                    ChargeMetricItem(
                        icon = { ChargeIcon(ChargeIconKind.ENERGY, muted, "Énergie") },
                        value = AnnotatedString(
                            charge.energyAddedKwh?.let { "%.1f kWh".format(it) } ?: "—",
                        ),
                        modifier = Modifier.weight(1f),
                    )
                    ChargeMetricItem(
                        icon = { ChargeIcon(ChargeIconKind.POWER, muted, "Puissance moyenne") },
                        value = AnnotatedString(
                            charge.avgPowerKw?.let { "%.1f kW".format(it) } ?: "—",
                        ),
                        modifier = Modifier.weight(0.85f),
                    )
                    Row(
                        modifier = Modifier
                            .weight(1.05f)
                            .then(
                                if (costEditable) {
                                    Modifier.clickable(onClick = onCostClick)
                                } else {
                                    Modifier
                                },
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .semantics { contentDescription = "Coût" },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "€",
                                style = MaterialTheme.typography.labelSmall,
                                color = muted,
                            )
                        }
                        Text(
                            text = charge.costEur?.let { "%.2f €".format(it) } ?: "—",
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (costEditable) {
                            Text(
                                "▾",
                                style = MaterialTheme.typography.bodySmall,
                                color = muted,
                            )
                        }
                    }
                }
            }
            SyncStatusDot(
                isSynced = charge.isSynced,
                onSyncClick = onSyncClick,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(
                        top = 14.dp,
                        end = if (showDelete) 40.dp else 14.dp,
                    ),
            )
            if (showDelete) {
                TextButton(
                    onClick = onDeleteClick,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(32.dp),
                    contentPadding = PaddingValues(0.dp),
                ) {
                    Text(
                        "✕",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
        }
    }
}

@Composable
internal fun CostEditDialog(
    charge: Charge,
    onDismiss: () -> Unit,
    onConfirm: (Double) -> Unit,
) {
    var input by remember(charge.id) {
        mutableStateOf(charge.costEur?.let { "%.2f".format(it) } ?: "")
    }
    val parsed = parseChargeCostInput(input)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Coût de la recharge") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = formatFrenchDateTime(charge.startTime),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = input,
                    onValueChange = { value ->
                        if (value.length <= 8 && value.all { it.isDigit() || it == '.' || it == ',' }) {
                            input = value
                        }
                    },
                    label = { Text("Montant (€)") },
                    singleLine = true,
                    isError = input.isNotBlank() && parsed == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { parsed?.let(onConfirm) },
                enabled = parsed != null,
            ) {
                Text("Valider")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler") }
        },
    )
}

@Composable
internal fun CategoryEditDialog(
    charge: Charge,
    address: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val existing = charge.locationName?.trim().orEmpty()
    val isCategorized = existing.isNotEmpty()
    var category by remember(charge.id) { mutableStateOf(existing) }
    val trimmed = category.trim()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (isCategorized) "Catégorie de la recharge" else "Catégoriser cette adresse")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = address,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!isCategorized) {
                    Text(
                        "Cette adresse n'est pas encore catégorisée. " +
                            "Saisissez une catégorie libre ou choisissez DOMICILE/TRAVAIL.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = category.equals("DOMICILE", ignoreCase = true),
                        onClick = { category = "DOMICILE" },
                        label = { Text("DOMICILE") },
                    )
                    FilterChip(
                        selected = category.equals("TRAVAIL", ignoreCase = true),
                        onClick = { category = "TRAVAIL" },
                        label = { Text("TRAVAIL") },
                    )
                }
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text("Catégorie (texte libre)") },
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(trimmed) },
                enabled = trimmed.isNotEmpty(),
            ) {
                Text("Valider")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler") }
        },
    )
}

@Composable
private fun ChargeMetricItem(
    icon: @Composable () -> Unit,
    value: AnnotatedString,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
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
    }
}

internal enum class ChargeIconKind {
    LOCATION,
    CATEGORY,
    BATTERY,
    ENERGY,
    POWER,
    TOTAL,
    DURATION,
    DRIVER,
    COST,
}

@Composable
internal fun ChargeIcon(kind: ChargeIconKind, color: Color, description: String) {
    if (kind == ChargeIconKind.COST) {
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
            ChargeIconKind.LOCATION -> {
                drawCircle(
                    color = color,
                    radius = 4.dp.toPx(),
                    center = Offset(8.dp.toPx(), 6.dp.toPx()),
                    style = Stroke(width = stroke),
                )
                drawLine(
                    color = color,
                    start = Offset(5.2.dp.toPx(), 8.8.dp.toPx()),
                    end = Offset(8.dp.toPx(), 14.5.dp.toPx()),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = color,
                    start = Offset(10.8.dp.toPx(), 8.8.dp.toPx()),
                    end = Offset(8.dp.toPx(), 14.5.dp.toPx()),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
                drawCircle(
                    color = color,
                    radius = 1.3.dp.toPx(),
                    center = Offset(8.dp.toPx(), 6.dp.toPx()),
                )
            }
            ChargeIconKind.CATEGORY -> {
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
                drawCircle(
                    color = color,
                    radius = 1.1.dp.toPx(),
                    center = Offset(6.5.dp.toPx(), 8.dp.toPx()),
                )
            }
            ChargeIconKind.BATTERY -> {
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
            ChargeIconKind.ENERGY -> {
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
            ChargeIconKind.TOTAL -> {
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
            ChargeIconKind.COST -> Unit
            ChargeIconKind.POWER -> {
                drawLine(
                    color = color,
                    start = Offset(5.5.dp.toPx(), 1.5.dp.toPx()),
                    end = Offset(5.5.dp.toPx(), 5.dp.toPx()),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = color,
                    start = Offset(10.5.dp.toPx(), 1.5.dp.toPx()),
                    end = Offset(10.5.dp.toPx(), 5.dp.toPx()),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
                drawRoundRect(
                    color = color,
                    topLeft = Offset(4.5.dp.toPx(), 5.dp.toPx()),
                    size = Size(7.dp.toPx(), 5.dp.toPx()),
                    cornerRadius = CornerRadius(2.dp.toPx()),
                    style = Stroke(width = stroke),
                )
                drawLine(
                    color = color,
                    start = Offset(8.dp.toPx(), 10.dp.toPx()),
                    end = Offset(8.dp.toPx(), 15.dp.toPx()),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
            }
            ChargeIconKind.DURATION -> {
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
            ChargeIconKind.DRIVER -> {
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
        }
    }
}
