package com.activa73.evdata.ui.trips

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
    var deleteCandidateId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(mergeState.selectionMode) {
        if (mergeState.selectionMode) deleteCandidateId = null
    }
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
                            "Fusionner des trajets"
                        } else {
                            "Journal des trajets"
                        },
                    )
                },
                actions = {
                    if (mergeState.selectionMode) {
                        TextButton(
                            onClick = viewModel::cancelMergeSelection,
                            enabled = !mergeState.isMerging,
                        ) {
                            Text("Annuler")
                        }
                        TextButton(
                            onClick = viewModel::requestMergePreview,
                            enabled = mergeState.selectedIds.size == 2 &&
                                !mergeState.isMerging &&
                                mergeState.preview == null,
                        ) {
                            Text(
                                if (mergeState.isMerging) {
                                    "Fusion…"
                                } else {
                                    "Fusionner (${mergeState.selectedIds.size})"
                                },
                            )
                        }
                    } else {
                        TextButton(
                            onClick = viewModel::startMergeSelection,
                            enabled = state.hasAnyTrips,
                        ) {
                            Text("Fusionner")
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
                            Text(
                                text = "Sélectionnez exactement 2 trajets terminés " +
                                    "(${mergeState.selectedIds.size}/2). Le trajet le plus " +
                                    "ancien sera conservé ; le second sera supprimé et marqué " +
                                    "comme fusionné.",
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
                            showDelete = !selectionMode && deleteCandidateId == tripId,
                            selectionMode = selectionMode,
                            selected = tripId in mergeState.selectedIds,
                            isSelectable = item.trip.summary.endTime != null,
                            onClick = {
                                when {
                                    selectionMode -> viewModel.toggleMergeSelection(tripId)
                                    deleteCandidateId != null -> deleteCandidateId = null
                                    else -> onTripClick(tripId)
                                }
                            },
                            onLongClick = {
                                if (!selectionMode) deleteCandidateId = tripId
                            },
                            onDeleteClick = {
                                deleteCandidateId = null
                                viewModel.deleteTrip(tripId)
                            },
                        )
                    }
                }
            }
        }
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

    mergeState.errorMessage?.let { message ->
        AlertDialog(
            onDismissRequest = viewModel::dismissMergeError,
            title = { Text("Fusion impossible") },
            text = { Text(message) },
            confirmButton = {
                TextButton(onClick = viewModel::dismissMergeError) { Text("OK") }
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
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TripTotalMetric(
                    kind = MetricKind.DISTANCE,
                    value = "%.1f km".format(totals.distanceKm),
                    modifier = Modifier.weight(1.0f),
                )
                TripTotalMetric(
                    kind = MetricKind.DURATION,
                    value = formatDurationHhMm(totals.durationSec),
                    modifier = Modifier.weight(0.85f),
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
                    modifier = Modifier.weight(0.95f),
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
        horizontalArrangement = Arrangement.spacedBy(4.dp),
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
    showDelete: Boolean,
    selectionMode: Boolean,
    selected: Boolean,
    isSelectable: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onDeleteClick: () -> Unit,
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
                    enabled = isSelectable,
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
                    )
                    .padding(end = if (showDelete) 28.dp else 0.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = formatFrenchDateTime(trip.summary.startTime),
                    style = MaterialTheme.typography.titleMedium,
                )
                TripHighlights(item = item)
            }
            SyncStatusDot(
                isSynced = trip.summary.isSynced,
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
