package com.activa73.evdata.ui.trips

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.activa73.evdata.data.gpx.TripGpx
import com.activa73.evdata.ui.dashboard.TelemetryProvenanceBadge
import com.activa73.evdata.ui.common.DriverLabelEditDialog
import com.activa73.evdata.ui.common.SyncStatusDot
import com.activa73.evdata.ui.common.formatFrenchDateTime
import com.activa73.evdata.ui.common.rememberChartTooltipDismissModifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TripDetailScreen(
    onBack: () -> Unit,
    showMergeConfirmation: Boolean = false,
    viewModel: TripDetailViewModel = hiltViewModel(),
) {
    val tripItem by viewModel.tripItem.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingGpxContent by remember { mutableStateOf<String?>(null) }
    val gpxExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/gpx+xml"),
    ) { uri ->
        val content = pendingGpxContent
        pendingGpxContent = null
        if (uri != null && content != null) {
            scope.launch {
                val saved = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { output ->
                            output.write(content.toByteArray(Charsets.UTF_8))
                        } ?: error("Flux de sortie indisponible")
                    }.isSuccess
                }
                Toast.makeText(
                    context,
                    if (saved) "GPX enregistré" else "Échec de l'enregistrement GPX",
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }
    var mode by remember { mutableStateOf(MapMode.VITESSE) }
    var selectedIndex by remember { mutableStateOf<Int?>(null) }
    var showCategoryDialog by remember { mutableStateOf(false) }
    var showDriverDialog by remember { mutableStateOf(false) }
    var showMergeSuccess by remember { mutableStateOf(showMergeConfirmation) }
    var mapTouchActive by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()
    val chartBounds = remember { mutableStateOf(Rect.Zero) }
    val tooltipDismissModifier = rememberChartTooltipDismissModifier(chartBounds) {
        selectedIndex = null
    }

    LaunchedEffect(tripItem?.trip?.summary?.id) {
        selectedIndex = null
    }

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
                .then(tooltipDismissModifier)
                .verticalScroll(scrollState, enabled = !mapTouchActive),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = formatFrenchDateTime(currentTrip.summary.startTime),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    currentTrip.summary.telemetrySource?.let { source ->
                        TelemetryProvenanceBadge(source = source)
                    }
                }
                Surface(
                    modifier = Modifier.clickable(enabled = currentTrip.points.isNotEmpty()) {
                        pendingGpxContent = TripGpx.build(currentTrip)
                        gpxExportLauncher.launch(TripGpx.fileName(currentTrip))
                    },
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ) {
                    Text(
                        text = "GPX",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
                SyncStatusDot(
                    isSynced = currentTrip.summary.isSynced,
                    onSyncClick = viewModel::syncNow,
                )
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                TripHighlights(
                    item = currentItem,
                    showCategory = false,
                    extended = true,
                    onCategoryClick = { showCategoryDialog = true },
                    onDriverClick = { showDriverDialog = true },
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
                onTouchActiveChanged = { mapTouchActive = it },
                modifier = Modifier.fillMaxWidth().height(300.dp),
            )

            Text("Vitesse (km/h) et puissance (kW)", style = MaterialTheme.typography.titleSmall)
            TripChart(
                points = currentTrip.points,
                selectedIndex = selectedIndex,
                onPointSelected = { selectedIndex = it },
                modifier = Modifier.onGloballyPositioned {
                    chartBounds.value = it.boundsInRoot()
                },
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

        if (showMergeSuccess) {
            AlertDialog(
                onDismissRequest = { showMergeSuccess = false },
                title = { Text("Fusion réussie") },
                text = {
                    Text(
                        "Les deux trajets ont été fusionnés. Le trajet fusionné s’affiche " +
                            "ci-dessous.",
                    )
                },
                confirmButton = {
                    TextButton(onClick = { showMergeSuccess = false }) { Text("OK") }
                },
            )
        }

        if (showDriverDialog) {
            DriverLabelEditDialog(
                current = currentTrip.summary.driverLabel,
                onDismiss = { showDriverDialog = false },
                onConfirm = { label ->
                    viewModel.updateDriverLabel(label)
                    showDriverDialog = false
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
