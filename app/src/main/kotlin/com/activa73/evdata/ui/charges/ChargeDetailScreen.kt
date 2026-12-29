package com.activa73.evdata.ui.charges

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.activa73.evdata.domain.model.Charge
import com.activa73.evdata.domain.model.ChargeSample
import com.activa73.evdata.domain.model.isHomeCharge
import com.activa73.evdata.ui.common.DriverLabelEditDialog
import com.activa73.evdata.ui.common.SyncStatusDot
import com.activa73.evdata.ui.common.formatDurationHhMm
import com.activa73.evdata.ui.common.formatFrenchDateTime
import com.activa73.evdata.ui.common.rememberChartTooltipDismissModifier
import com.activa73.evdata.ui.common.socTransitionText
import com.activa73.evdata.ui.dashboard.BatteryChargeBar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChargeDetailScreen(
    onBack: () -> Unit,
    viewModel: ChargeDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showCostDialog by remember { mutableStateOf(false) }
    var showCategoryDialog by remember { mutableStateOf(false) }
    var showDriverDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Détail de la recharge") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Retour") } },
            )
        },
    ) { padding ->
        when (val current = state) {
            ChargeDetailUiState.Loading -> {
                Box(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Chargement…")
                }
            }

            ChargeDetailUiState.NotFound -> {
                Box(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Recharge introuvable.")
                }
            }

            is ChargeDetailUiState.Loaded -> {
                ChargeDetailContent(
                    item = current.item,
                    targetSocPct = current.targetSocPct,
                    currentBatteryPct = current.currentBatteryPct,
                    samples = current.samples,
                    paddingModifier = Modifier.padding(padding),
                    onCategoryClick = { showCategoryDialog = true },
                    onDriverClick = { showDriverDialog = true },
                    onCostClick = { showCostDialog = true },
                    onSyncClick = viewModel::syncNow,
                )
            }
        }
    }

    val loadedItem = (state as? ChargeDetailUiState.Loaded)?.item
    if (loadedItem != null) {
        val charge = loadedItem.charge
        if (showCategoryDialog) {
            CategoryEditDialog(
                charge = charge,
                address = loadedItem.address,
                onDismiss = { showCategoryDialog = false },
                onConfirm = { category ->
                    viewModel.updateCategory(charge.id, category)
                    showCategoryDialog = false
                },
            )
        }
        if (showDriverDialog) {
            DriverLabelEditDialog(
                current = charge.driverLabel,
                onDismiss = { showDriverDialog = false },
                onConfirm = { label ->
                    viewModel.updateDriverLabel(charge.id, label)
                    showDriverDialog = false
                },
            )
        }
        if (showCostDialog && !charge.isHomeCharge()) {
            CostEditDialog(
                charge = charge,
                onDismiss = { showCostDialog = false },
                onConfirm = { cost ->
                    viewModel.updateCost(charge.id, cost)
                    showCostDialog = false
                },
            )
        }
    }
}

@Composable
private fun ChargeDetailContent(
    item: ChargeItem,
    targetSocPct: Int?,
    currentBatteryPct: Int?,
    samples: List<ChargeSample>,
    paddingModifier: Modifier,
    onCategoryClick: () -> Unit,
    onDriverClick: () -> Unit,
    onCostClick: () -> Unit,
    onSyncClick: () -> Unit,
) {
    val charge = item.charge
    val activeTargetSocPct = if (charge.endTime == null) targetSocPct else null
    val gaugeSocPct = if (charge.endTime == null) {
        currentBatteryPct
            ?: samples.lastOrNull { it.batteryPct != null }?.batteryPct
            ?: charge.startBatteryPct
    } else {
        charge.endBatteryPct ?: charge.startBatteryPct
    }
    var selectedSampleIndex by remember(charge.id, samples) { mutableStateOf<Int?>(null) }
    val chartBounds = remember { mutableStateOf(Rect.Zero) }
    val tooltipDismissModifier = rememberChartTooltipDismissModifier(chartBounds) {
        selectedSampleIndex = null
    }
    Column(
        modifier = paddingModifier
            .fillMaxSize()
            .padding(16.dp)
            .then(tooltipDismissModifier)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = formatFrenchDateTime(charge.startTime) +
                    if (charge.endTime == null) " · en cours" else "",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            SyncStatusDot(
                isSynced = charge.isSynced,
                onSyncClick = onSyncClick,
            )
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                ChargeDetailRow(
                    iconKind = ChargeIconKind.LOCATION,
                    label = "Adresse",
                    value = item.address,
                )
                val category = charge.locationName?.takeIf { it.isNotBlank() }
                ChargeDetailRow(
                    iconKind = ChargeIconKind.CATEGORY,
                    label = "Catégorie",
                    value = category ?: "Non catégorisée",
                    valueMuted = category == null,
                    onClick = onCategoryClick,
                )
                val driver = charge.driverLabel?.takeIf { it.isNotBlank() }
                ChargeDetailRow(
                    iconKind = ChargeIconKind.DRIVER,
                    label = "Conducteur",
                    value = driver ?: "—",
                    valueMuted = driver == null,
                    onClick = onDriverClick,
                )
                val costEditable = !charge.isHomeCharge()
                ChargeDetailRow(
                    iconKind = ChargeIconKind.COST,
                    label = "Coût",
                    value = charge.costEur?.let { "%.2f €".format(it) } ?: "—",
                    onClick = if (costEditable) onCostClick else null,
                )
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Batterie", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = socTransitionText(
                        startPct = charge.startBatteryPct,
                        endPct = charge.endBatteryPct,
                        provisionalEndPct = activeTargetSocPct,
                    ),
                    style = MaterialTheme.typography.titleLarge,
                )
                BatteryChargeBar(
                    progress = (gaugeSocPct ?: 0) / 100f,
                    charging = charge.endTime == null,
                    targetSocPct = activeTargetSocPct,
                    startSocPct = charge.startBatteryPct,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (activeTargetSocPct != null) {
                    ChargeDetailMetric(
                        iconKind = ChargeIconKind.BATTERY,
                        label = "SOC max prévu",
                        value = "$activeTargetSocPct %",
                    )
                }
                ChargeDetailMetric(
                    iconKind = ChargeIconKind.ENERGY,
                    label = "Énergie ajoutée",
                    value = charge.energyAddedKwh?.let { "%.1f kWh".format(it) } ?: "—",
                )
                val durationSec = charge.endTime?.let { end ->
                    ((end.toEpochMilliseconds() - charge.startTime.toEpochMilliseconds()) / 1_000L)
                        .coerceAtLeast(0L)
                }
                ChargeDetailMetric(
                    iconKind = ChargeIconKind.DURATION,
                    label = "Durée",
                    value = when {
                        durationSec != null -> formatDurationHhMm(durationSec)
                        charge.endTime == null -> "En cours"
                        else -> "—"
                    },
                )
                ChargeDetailMetric(
                    iconKind = ChargeIconKind.POWER,
                    label = "Puissance moyenne",
                    value = charge.avgPowerKw?.let { "%.1f kW".format(it) } ?: "—",
                )
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Courbe de charge", style = MaterialTheme.typography.titleMedium)
                ChargeChart(
                    samples = samples,
                    startTime = charge.startTime,
                    endTime = charge.endTime,
                    startBatteryPct = charge.startBatteryPct,
                    endBatteryPct = charge.endBatteryPct,
                    targetSocPct = activeTargetSocPct,
                    batteryCapacityKwh = charge.batteryCapacityKwh,
                    selectedIndex = selectedSampleIndex,
                    onSelectedIndexChange = { selectedSampleIndex = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned { chartBounds.value = it.boundsInRoot() },
                )
            }
        }
    }
}

@Composable
private fun ChargeDetailRow(
    iconKind: ChargeIconKind?,
    label: String,
    value: String,
    valueMuted: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (iconKind != null) {
            ChargeIcon(iconKind, color = muted, description = label)
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = muted,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (valueMuted) muted else MaterialTheme.colorScheme.onSurface,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (onClick != null) {
                    Text(
                        text = "▾",
                        style = MaterialTheme.typography.bodySmall,
                        color = muted,
                    )
                }
            }
        }
    }
}

@Composable
private fun ChargeDetailMetric(
    iconKind: ChargeIconKind?,
    label: String,
    value: String,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (iconKind != null) {
            ChargeIcon(iconKind, color = muted, description = label)
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = muted,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
