package com.r5companion.ui.trips

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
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
import com.r5companion.ui.common.formatFrenchDateTime

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TripDetailScreen(
    onBack: () -> Unit,
    viewModel: TripDetailViewModel = hiltViewModel(),
) {
    val tripItem by viewModel.tripItem.collectAsStateWithLifecycle()
    var mode by remember { mutableStateOf(MapMode.VITESSE) }
    var selectedIndex by remember { mutableStateOf<Int?>(null) }
    var showCategoryDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Détail du trajet") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Retour") } },
            )
        },
    ) { padding ->
        val currentItem = tripItem
        val currentTrip = currentItem?.trip
        if (currentItem == null || currentTrip == null) {
            Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                Text("Trajet introuvable.")
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = formatFrenchDateTime(currentTrip.summary.startTime),
                style = MaterialTheme.typography.titleMedium,
            )

            Card(modifier = Modifier.fillMaxWidth()) {
                TripHighlights(
                    item = currentItem,
                    showCategory = false,
                    extended = true,
                    onCategoryClick = { showCategoryDialog = true },
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                )
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MapMode.entries.forEach { candidate ->
                    FilterChip(
                        selected = mode == candidate,
                        onClick = { mode = candidate },
                        label = { Text(MapStylePalette.modeLabel(candidate)) },
                    )
                }
            }

            RouteMap(
                points = currentTrip.points,
                mode = mode,
                selectedIndex = selectedIndex,
                onPointSelected = { selectedIndex = it },
                modifier = Modifier.fillMaxWidth().height(300.dp),
            )

            val point = selectedIndex?.let { currentTrip.points.getOrNull(it) }
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text("Point sélectionné", style = MaterialTheme.typography.titleSmall)
                    if (point == null) {
                        Text("Touchez la carte ou le graphique pour positionner le curseur.")
                    } else {
                        Text("Vitesse : %.0f km/h".format(point.speedKmh))
                        Text("Puissance : ${point.powerKw?.let { "%.1f kW".format(it) } ?: "—"}")
                        Text("Altitude : ${point.altitudeMeters?.let { "%.0f m".format(it) } ?: "—"}")
                        Text("Horodatage : ${point.timestamp.toString().take(19).replace('T', ' ')}")
                    }
                }
            }

            Text("Vitesse (km/h) et puissance (kW)", style = MaterialTheme.typography.titleSmall)
            TripChart(
                points = currentTrip.points,
                selectedIndex = selectedIndex,
                onPointSelected = { selectedIndex = it },
            )
        }

        if (showCategoryDialog) {
            val selectedCategory = currentTrip.summary.category
            AlertDialog(
                onDismissRequest = { showCategoryDialog = false },
                title = { Text("Catégorie du trajet") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("PERSO", "PRO").forEach { option ->
                            CategoryOption(
                                label = option,
                                selected = selectedCategory.equals(option, ignoreCase = true),
                                onSelect = {
                                    viewModel.updateCategory(option)
                                    showCategoryDialog = false
                                },
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showCategoryDialog = false }) { Text("Annuler") }
                },
            )
        }
    }
}

@Composable
private fun CategoryOption(
    label: String,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onSelect)
        Text(label, modifier = Modifier.padding(start = 4.dp))
    }
}
