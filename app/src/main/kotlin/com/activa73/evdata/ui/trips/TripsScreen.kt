package com.activa73.evdata.ui.trips

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.activa73.evdata.domain.usecase.Period
import com.activa73.evdata.ui.common.filterLabel
import com.activa73.evdata.ui.common.SyncStatusDot
import com.activa73.evdata.ui.common.formatDurationHhMm
import com.activa73.evdata.ui.common.formatFrenchDateTime

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TripsScreen(
    onTripClick: (String) -> Unit,
    onMergedTripOpen: (String) -> Unit,
    viewModel: TripsViewModel = hiltViewModel(),
) {
    val state by viewModel.journalState.collectAsStateWithLifecycle()
    val mergeState by viewModel.mergeState.collectAsStateWithLifecycle()

    LaunchedEffect(mergeState.mergedTripId) {
        val mergedTripId = mergeState.mergedTripId ?: return@LaunchedEffect
        viewModel.consumeMergedTripNavigation()
        onMergedTripOpen(mergedTripId)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (mergeState.selectionMode) {
                            "Sélection"
                        } else {
                            "Journal des trajets"
                        },
                    )
                },
                actions = {
                    if (mergeState.selectionMode) {
                        TextButton(
                            onClick = viewModel::cancelSelection,
                            enabled = !mergeState.isMerging && !mergeState.isDeleting,
                        ) {
                            Text("Annuler")
                        }
                        TextButton(
                            onClick = viewModel::requestMergePreview,
                            enabled = !mergeState.isMerging &&
                                !mergeState.isDeleting &&
                                mergeState.preview == null,
                        ) {
                            Text(if (mergeState.isMerging) "Fusion…" else "Fusionner")
                        }
                        TextButton(
                            onClick = viewModel::requestDeleteSelected,
                            enabled = mergeState.selectedIds.isNotEmpty() &&
                                !mergeState.isMerging &&
                                !mergeState.isDeleting,
                        ) {
                            Text(
                                if (mergeState.isDeleting) "Suppression…" else "Supprimer",
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (!state.hasAnyTrips) {
            Box(
                modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("Aucun trajet enregistré pour le moment.")
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (mergeState.selectionMode) {
                    item {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            val count = mergeState.selectedIds.size
                            val guidance = if (mergeState.canMergeSelected) {
                                "2 trajets terminés sélectionnés : Fusionner est disponible. " +
                                    "Le plus ancien sera conservé."
                            } else {
                                "Sélectionnez plusieurs trajets pour les supprimer, ou " +
                                    "exactement 2 trajets terminés pour les fusionner."
                            }
                            Text(
                                text = "$count sélectionné(s). $guidance",
                                modifier = Modifier.padding(12.dp),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Période", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Period.entries.forEach { period ->
                                FilterChip(
                                    selected = state.period == period,
                                    onClick = { viewModel.selectPeriod(period) },
                                    label = { Text(period.filterLabel()) },
                                )
                            }
                        }
                        Text("Catégorie", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TripCategoryFilter.entries.forEach { category ->
                                FilterChip(
                                    selected = state.category == category,
                                    onClick = { viewModel.selectCategory(category) },
                                    label = { Text(category.label) },
                                )
                            }
                        }
                    }
                }
                item {
                    TripJournalTotalCard(totals = state.totals)
                }
                state.sinceLastCharge?.let { since ->
                    item(key = "since-last-charge") {
                        SinceLastChargeCard(
                            summary = since,
                            referenceKwh100Km = state.referenceConsumptionKwh100Km,
                        )
                    }
                }
                if (
                    state.sinceLastCharge?.series != null ||
                    state.items.any { it.consumptionSeries != null }
                ) {
                    item(key = "consumption-legend") {
                        ConsumptionLegend()
                    }
                }
                if (state.items.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("Aucun trajet pour ces filtres.")
                        }
                    }
                } else {
                    items(state.items, key = { it.trip.summary.id }) { item ->
                        val tripId = item.trip.summary.id
                        val selectionMode = mergeState.selectionMode
                        TripRow(
                            item = item,
                            selectionMode = selectionMode,
                            selected = tripId in mergeState.selectedIds,
                            referenceConsumptionKwh100Km = state.referenceConsumptionKwh100Km,
                            onClick = {
                                if (selectionMode) {
                                    viewModel.toggleMergeSelection(tripId)
                                } else {
                                    onTripClick(tripId)
                                }
                            },
                            onLongClick = {
                                if (selectionMode) {
                                    viewModel.toggleMergeSelection(tripId)
                                } else {
                                    viewModel.startSelection(tripId)
                                }
                            },
                            onSyncClick = viewModel::syncNow,
                        )
                    }
                }
            }
        }
    }

    if (mergeState.pendingDeleteIds.isNotEmpty()) {
        val count = mergeState.pendingDeleteIds.size
        AlertDialog(
            onDismissRequest = viewModel::dismissDeleteConfirmation,
            title = {
                Text(
                    if (count == 1) {
                        "Supprimer ce trajet ?"
                    } else {
                        "Supprimer ces $count trajets ?"
                    },
                )
            },
            text = {
                Text(
                    "Cette action est irréversible. " +
                        if (count == 1) {
                            "Le trajet sélectionné sera supprimé de l’historique et de la synchronisation."
                        } else {
                            "Les $count trajets sélectionnés seront supprimés de l’historique et de la synchronisation."
                        },
                )
            },
            confirmButton = {
                TextButton(onClick = viewModel::confirmDeleteSelected) {
                    Text("Supprimer", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissDeleteConfirmation) {
                    Text("Annuler")
                }
            },
        )
    }

    mergeState.preview?.let { preview ->
        AlertDialog(
            onDismissRequest = {
                if (!mergeState.isMerging) viewModel.dismissMergePreview()
            },
            title = { Text("Fusionner ces deux trajets ?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Début : ${formatFrenchDateTime(preview.startTime)}")
                    Text("Fin : ${formatFrenchDateTime(preview.endTime)}")
                    Text("Distance cumulée : %.1f km".format(preview.distanceKm))
                    Text("Points GPS : ${preview.pointCount}")
                    Text("Écart entre les deux : ${formatDurationHhMm(preview.gapSec)}")
                    if (preview.requiresGapWarning) {
                        Text(
                            "Écart important : vérifiez qu’il s’agit bien de deux parties " +
                                "du même trajet.",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Text(
                        "Le trajet le plus ancien sera conservé et le second sera supprimé.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = viewModel::confirmMerge,
                    enabled = !mergeState.isMerging,
                ) {
                    Text(if (mergeState.isMerging) "Fusion…" else "Fusionner")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = viewModel::dismissMergePreview,
                    enabled = !mergeState.isMerging,
                ) {
                    Text("Annuler")
                }
            },
        )
    }

    mergeState.actionError?.let { error ->
        AlertDialog(
            onDismissRequest = viewModel::dismissActionError,
            title = { Text(error.title) },
            text = { Text(error.message) },
            confirmButton = {
                TextButton(onClick = viewModel::dismissActionError) { Text("OK") }
            },
        )
    }
}

@Composable
private fun TripJournalTotalCard(totals: TripJournalTotals) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                MetricIcon(MetricKind.TOTAL)
                Text(
                    text = "${totals.tripCount} trajet" +
                        if (totals.tripCount > 1) "s" else "",
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TripTotalMetric(
                    kind = MetricKind.DISTANCE,
                    value = "%.1f km".format(totals.distanceKm),
                    modifier = Modifier.weight(1.25f),
                )
                TripTotalMetric(
                    kind = MetricKind.DURATION,
                    value = formatDurationHhMm(totals.durationSec),
                    modifier = Modifier.weight(0.8f),
                )
                TripTotalMetric(
                    kind = MetricKind.CONSUMPTION,
                    value = totals.consumptionKwh100Km
                        ?.let { "%.1f kWh/100 km".format(it) } ?: "—",
                    modifier = Modifier.weight(1.8f),
                )
                TripTotalMetric(
                    kind = MetricKind.COST,
                    value = "%.2f €".format(totals.costEur),
                    modifier = Modifier.weight(0.9f),
                )
            }
        }
    }
}

@Composable
private fun TripTotalMetric(
    kind: MetricKind,
    value: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        MetricIcon(kind)
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TripRow(
    item: TripItem,
    selectionMode: Boolean,
    selected: Boolean,
    referenceConsumptionKwh100Km: Double?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onSyncClick: () -> Unit,
) {
    val trip = item.trip
    Card(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        ) {
            if (selectionMode) {
                Checkbox(
                    checked = selected,
                    onCheckedChange = null,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 4.dp),
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        top = 16.dp,
                        bottom = 16.dp,
                        start = if (selectionMode) 48.dp else 16.dp,
                        end = 16.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = formatFrenchDateTime(trip.summary.startTime),
                    style = MaterialTheme.typography.titleMedium,
                )
                TripHighlights(
                    item = item,
                    showConsumptionSparkline = true,
                    consumptionReferenceKwh100Km = referenceConsumptionKwh100Km,
                )
            }
            SyncStatusDot(
                isSynced = trip.summary.isSynced,
                onSyncClick = onSyncClick,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 14.dp, end = 14.dp),
            )
        }
    }
}
