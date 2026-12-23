package com.r5companion.ui.trips

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.r5companion.domain.usecase.Period
import com.r5companion.ui.common.JournalTotalCard
import com.r5companion.ui.common.JournalTotalMetric
import com.r5companion.ui.common.filterLabel
import com.r5companion.ui.common.formatDurationHhMm
import com.r5companion.ui.common.formatFrenchDateTime

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TripsScreen(
    onBack: () -> Unit,
    onTripClick: (String) -> Unit,
    viewModel: TripsViewModel = hiltViewModel(),
) {
    val state by viewModel.journalState.collectAsStateWithLifecycle()
    var deleteCandidateId by remember { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Journal des trajets") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Retour") } },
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
                    JournalTotalCard(
                        title = "Total · ${state.totals.tripCount} trajet" +
                            if (state.totals.tripCount > 1) "s" else "",
                        metrics = listOf(
                            JournalTotalMetric(
                                label = "Distance",
                                value = "%.1f km".format(state.totals.distanceKm),
                            ),
                            JournalTotalMetric(
                                label = "Durée",
                                value = formatDurationHhMm(state.totals.durationSec),
                            ),
                            JournalTotalMetric(
                                label = "Coût",
                                value = "%.2f €".format(state.totals.costEur),
                            ),
                        ),
                    )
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
                        TripRow(
                            item = item,
                            showDelete = deleteCandidateId == item.trip.summary.id,
                            onClick = {
                                if (deleteCandidateId != null) {
                                    deleteCandidateId = null
                                } else {
                                    onTripClick(item.trip.summary.id)
                                }
                            },
                            onLongClick = { deleteCandidateId = item.trip.summary.id },
                            onDeleteClick = {
                                deleteCandidateId = null
                                viewModel.deleteTrip(item.trip.summary.id)
                            },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TripRow(
    item: TripItem,
    showDelete: Boolean,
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
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .padding(end = if (showDelete) 28.dp else 0.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = formatFrenchDateTime(trip.summary.startTime),
                    style = MaterialTheme.typography.titleMedium,
                )
                TripHighlights(item = item)
            }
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
