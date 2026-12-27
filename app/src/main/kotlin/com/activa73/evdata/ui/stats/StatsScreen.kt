package com.activa73.evdata.ui.stats

import android.content.ClipData
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.activa73.evdata.domain.usecase.ComparisonMetric
import com.activa73.evdata.domain.usecase.Period
import com.activa73.evdata.domain.usecase.PeriodComparison
import com.activa73.evdata.domain.usecase.WorkbookExport
import com.activa73.evdata.ui.charges.ChargeLocationFilter
import com.activa73.evdata.ui.common.formatDurationHhMm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

private const val XLSX_MIME_TYPE =
    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun StatsScreen(
    viewModel: StatsViewModel = hiltViewModel(),
) {
    val summary by viewModel.summary.collectAsStateWithLifecycle()
    val comparison by viewModel.comparison.collectAsStateWithLifecycle()
    val weeklyStats by viewModel.weeklyStats.collectAsStateWithLifecycle()
    val monthlyStats by viewModel.monthlyStats.collectAsStateWithLifecycle()
    val yearlyStats by viewModel.yearlyStats.collectAsStateWithLifecycle()
    val allTimeStats by viewModel.allTimeStats.collectAsStateWithLifecycle()
    val realRangeEstimate by viewModel.realRangeEstimate.collectAsStateWithLifecycle()
    val temperatureAnalysis by viewModel.temperatureAnalysis.collectAsStateWithLifecycle()
    val referenceDate by viewModel.referenceDate.collectAsStateWithLifecycle()
    val selectedPeriod by viewModel.period.collectAsStateWithLifecycle()
    val selectedDriver by viewModel.driverFilter.collectAsStateWithLifecycle()
    val driverOptions by viewModel.driverOptions.collectAsStateWithLifecycle()
    val selectedLocation by viewModel.locationFilter.collectAsStateWithLifecycle()
    val locationOptions by viewModel.locationOptions.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingExport by remember { mutableStateOf<WorkbookExport?>(null) }
    var pendingSavePath by remember { mutableStateOf<String?>(null) }
    var selectedMetric by rememberSaveable { mutableStateOf(StatsMetric.TRIPS) }
    var selectedBarIndex by remember { mutableStateOf<Int?>(null) }
    val chartBounds = remember { mutableStateOf(Rect.Zero) }
    val screenOrigin = remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(
        selectedPeriod,
        selectedMetric,
        selectedDriver,
        selectedLocation,
        referenceDate,
        weeklyStats,
        monthlyStats,
        yearlyStats,
        allTimeStats,
    ) {
        selectedBarIndex = null
    }

    val saveExportLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument(XLSX_MIME_TYPE),
    ) { uri ->
        val sourcePath = pendingSavePath
        pendingSavePath = null
        if (uri != null && sourcePath != null) {
            scope.launch {
                val saved = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { output ->
                            File(sourcePath).inputStream().use { input -> input.copyTo(output) }
                        } ?: error("Flux de sortie indisponible")
                    }.isSuccess
                }
                Toast.makeText(
                    context,
                    if (saved) "Classeur enregistré" else "Échec de l'enregistrement",
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    fun exportUri(export: WorkbookExport) = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        File(export.path),
    )

    fun openExport(export: WorkbookExport) {
        val uri = exportUri(export)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, XLSX_MIME_TYPE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Ouvrir le classeur Excel"))
        }.onFailure {
            Toast.makeText(context, "Aucune application tableur disponible", Toast.LENGTH_SHORT).show()
        }
    }

    fun shareExport(export: WorkbookExport) {
        val uri = exportUri(export)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = XLSX_MIME_TYPE
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, export.fileName)
            clipData = ClipData.newUri(context.contentResolver, export.fileName, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Partager le classeur Excel"))
        }.onFailure {
            Toast.makeText(context, "Partage impossible", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.exportEvent.collect { export ->
            pendingExport = export
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { screenOrigin.value = it.localToRoot(Offset.Zero) }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.type == PointerEventType.Press) {
                            val position = event.changes.firstOrNull()?.position ?: continue
                            val rootPosition = screenOrigin.value + position
                            if (!chartBounds.value.contains(rootPosition)) {
                                selectedBarIndex = null
                            }
                        }
                    }
                }
            },
        topBar = {
            TopAppBar(
                title = { Text("Statistiques & bilans") },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Period.entries.forEach { period ->
                    FilterChip(
                        selected = selectedPeriod == period,
                        onClick = { viewModel.selectPeriod(period) },
                        label = { Text(period.label()) },
                    )
                }
            }

            val showDriverFilter = driverOptions.size > 1
            val showLocationFilter = locationOptions.size > 1
            if (showDriverFilter || showLocationFilter) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (showDriverFilter) {
                        val selectedLabel = driverOptions
                            .firstOrNull { it.filter == selectedDriver }?.label ?: "Tous"
                        CompactFilterDropdown(
                            label = "Conducteur",
                            selectedLabel = selectedLabel,
                            active = selectedDriver != DriverFilter.Tous,
                            options = driverOptions.map { it.label to it.filter },
                            onSelect = viewModel::selectDriver,
                        )
                    }
                    if (showLocationFilter) {
                        val selectedLabel = locationOptions
                            .firstOrNull { it.filter == selectedLocation }?.label ?: "Tous"
                        CompactFilterDropdown(
                            label = "Lieu",
                            selectedLabel = selectedLabel,
                            active = selectedLocation != ChargeLocationFilter.Tous,
                            options = locationOptions.map { it.label to it.filter },
                            onSelect = viewModel::selectLocation,
                        )
                    }
                }
            }

            if (selectedPeriod != Period.TOUT) {
                PeriodNavigator(
                    label = periodNavigationLabel(selectedPeriod, referenceDate),
                    onPrevious = viewModel::goToPreviousPeriod,
                    onNext = viewModel::goToNextPeriod,
                )
            }

            val chartModifier = Modifier.onGloballyPositioned {
                chartBounds.value = it.boundsInRoot()
            }
            val onBarSelected: (Int?) -> Unit = { selectedBarIndex = it }
            when (selectedPeriod) {
                Period.SEMAINE -> WeeklyStatsChart(
                    stats = weeklyStats,
                    selectedMetric = selectedMetric,
                    onMetricSelected = { selectedMetric = it },
                    selectedBarIndex = selectedBarIndex,
                    onBarSelected = onBarSelected,
                    modifier = chartModifier,
                )
                Period.MOIS -> MonthlyStatsChart(
                    stats = monthlyStats,
                    selectedMetric = selectedMetric,
                    onMetricSelected = { selectedMetric = it },
                    selectedBarIndex = selectedBarIndex,
                    onBarSelected = onBarSelected,
                    modifier = chartModifier,
                )
                Period.ANNEE -> YearlyStatsChart(
                    stats = yearlyStats,
                    selectedMetric = selectedMetric,
                    onMetricSelected = { selectedMetric = it },
                    selectedBarIndex = selectedBarIndex,
                    onBarSelected = onBarSelected,
                    modifier = chartModifier,
                )
                Period.TOUT -> AllTimeStatsChart(
                    stats = allTimeStats,
                    selectedMetric = selectedMetric,
                    onMetricSelected = { selectedMetric = it },
                    selectedBarIndex = selectedBarIndex,
                    onBarSelected = onBarSelected,
                    modifier = chartModifier,
                )
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    val compactStyle = MaterialTheme.typography.bodySmall
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        StatsInfoRow(
                            kind = StatsInfoIconKind.TRIPS,
                            text = "Nb trajets : ${summary.tripCount}",
                            textStyle = compactStyle,
                        )
                        StatsInfoRow(
                            kind = StatsInfoIconKind.DISTANCE,
                            text = "Distance : %.1f km".format(summary.distanceKm),
                            textStyle = compactStyle,
                        )
                        StatsInfoRow(
                            kind = StatsInfoIconKind.DURATION,
                            text = "Durée : ${formatDurationHhMm(summary.durationSec)}",
                            textStyle = compactStyle,
                        )
                        StatsInfoRow(
                            kind = StatsInfoIconKind.CONSUMPTION,
                            text = "Consommation : " + (summary.consumptionKwh100Km
                                ?.let { "%.1f kWh/100 km".format(it) } ?: "—"),
                            textStyle = compactStyle,
                        )
                        StatsInfoRow(
                            kind = StatsInfoIconKind.ENERGY,
                            text = "Énergie brute / récupérée : %.1f / %.1f kWh".format(
                                summary.energyConsumedKwh,
                                summary.regeneratedKwh,
                            ),
                            textStyle = compactStyle,
                        )
                        StatsInfoRow(
                            kind = StatsInfoIconKind.ENERGY,
                            text = "Énergie nette : %.1f kWh".format(summary.netEnergyKwh),
                            textStyle = compactStyle,
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        StatsInfoRow(
                            kind = StatsInfoIconKind.CHARGES,
                            text = "Nb recharges : ${summary.chargeCount}",
                            textStyle = compactStyle,
                        )
                        StatsInfoRow(
                            kind = StatsInfoIconKind.CHARGED_KWH,
                            text = "Énergie rechargée : %.1f kWh".format(summary.chargedKwh),
                            textStyle = compactStyle,
                        )
                        StatsInfoRow(
                            kind = StatsInfoIconKind.COST,
                            text = "Coût : %.2f €".format(summary.electricityCostEur),
                            textStyle = compactStyle,
                        )
                        StatsInfoRow(
                            kind = StatsInfoIconKind.COST,
                            text = "Coût moyen / recharge : " + (summary.averageChargeCostEur
                                ?.let { "%.2f €".format(it) } ?: "—"),
                            textStyle = compactStyle,
                        )
                        StatsInfoRow(
                            kind = StatsInfoIconKind.COST,
                            text = "Coût aux 100 km : " + (summary.costPer100KmEur
                                ?.let { "%.2f €/100 km".format(it) } ?: "—"),
                            textStyle = compactStyle,
                        )
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("Autonomie réelle estimée", style = MaterialTheme.typography.titleMedium)
                    val estimate = realRangeEstimate
                    if (estimate == null) {
                        Text(
                            text = "Pas assez de trajets avec une consommation mesurée.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        StatsInfoRow(
                            kind = StatsInfoIconKind.CONSUMPTION,
                            text = "Consommation réelle : %.1f kWh/100 km".format(
                                estimate.averageConsumptionKwh100Km,
                            ),
                        )
                        StatsInfoRow(
                            kind = StatsInfoIconKind.DISTANCE,
                            text = "Autonomie estimée à 100 %% : %.0f km".format(
                                estimate.estimatedFullRangeKm,
                            ),
                        )
                        val remaining = estimate.estimatedRemainingRangeKm
                        StatsInfoRow(
                            kind = StatsInfoIconKind.DISTANCE,
                            text = if (remaining != null) {
                                "Autonomie restante estimée : %.0f km (batterie %d %%)".format(
                                    remaining,
                                    estimate.currentBatteryPct ?: 0,
                                )
                            } else {
                                "Autonomie restante estimée : —"
                            },
                        )
                        estimate.displayedRangeKm?.let { displayed ->
                            StatsInfoRow(
                                kind = StatsInfoIconKind.DISTANCE,
                                text = "Autonomie affichée véhicule : %.0f km".format(displayed),
                            )
                        }
                        Text(
                            text = "Basé sur %d trajet(s), %.0f km.".format(
                                estimate.tripCountUsed,
                                estimate.distanceKmUsed,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (selectedPeriod != Period.TOUT) {
                comparison?.let { PeriodComparisonCard(comparison = it) }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        "Consommation selon la température batterie",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    if (temperatureAnalysis.buckets.isEmpty()) {
                        Text(
                            text = "Températures enregistrées à partir des prochains trajets.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        temperatureAnalysis.buckets.forEach { bucket ->
                            StatsInfoRow(
                                kind = StatsInfoIconKind.CONSUMPTION,
                                text = "${bucket.bucket.label} : %.1f kWh/100 km · %d trajet(s)"
                                    .format(bucket.averageConsumptionKwh100Km, bucket.tripCount),
                            )
                        }
                        Text(
                            text = "Basé sur ${temperatureAnalysis.tripCountWithTemperature} " +
                                "trajet(s) avec température.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("Électrique vs thermique", style = MaterialTheme.typography.titleMedium)
                    StatsInfoRow(
                        kind = StatsInfoIconKind.COST,
                        text = "Coût électricité : %.2f €".format(summary.electricityCostEur),
                    )
                    StatsInfoRow(
                        kind = StatsInfoIconKind.THERMAL,
                        text = "Coût essence équivalent : %.2f €".format(summary.thermalCostEur),
                    )
                    StatsInfoRow(
                        kind = StatsInfoIconKind.SAVINGS,
                        text = "Économie nette : %.2f €".format(summary.savingsEur),
                    )
                }
            }

            Button(onClick = { viewModel.exportWorkbook() }, modifier = Modifier.fillMaxWidth()) {
                Text("Exporter en Excel (trajets + recharges)")
            }
        }
    }

    pendingExport?.let { export ->
        AlertDialog(
            onDismissRequest = { pendingExport = null },
            title = { Text("Export Excel prêt") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = export.fileName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text("Classeur à 2 onglets : Trajets et Recharges.")
                    Button(
                        onClick = {
                            pendingExport = null
                            pendingSavePath = export.path
                            saveExportLauncher.launch(export.fileName)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Enregistrer sous")
                    }
                    Button(
                        onClick = {
                            pendingExport = null
                            shareExport(export)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Partager")
                    }
                    TextButton(
                        onClick = {
                            pendingExport = null
                            openExport(export)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Ouvrir avec une application")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { pendingExport = null }) {
                    Text("Fermer")
                }
            },
        )
    }
}

@Composable
private fun <T> CompactFilterDropdown(
    label: String,
    selectedLabel: String,
    active: Boolean,
    options: List<Pair<String, T>>,
    onSelect: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = active,
            onClick = { expanded = true },
            label = {
                Text(
                    text = "$label : $selectedLabel",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            trailingIcon = {
                Icon(
                    imageVector = Icons.Filled.ArrowDropDown,
                    contentDescription = null,
                )
            },
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            options.forEach { (optionLabel, value) ->
                DropdownMenuItem(
                    text = { Text(optionLabel) },
                    onClick = {
                        expanded = false
                        onSelect(value)
                    },
                )
            }
        }
    }
}

@Composable
private fun PeriodComparisonCard(comparison: PeriodComparison) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("Comparaison", style = MaterialTheme.typography.titleMedium)
            Text(
                text = if (comparison.comparableToDate) {
                    "Période précédente à date comparable"
                } else {
                    "Période précédente complète"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!comparison.hasPreviousData) {
                Text(
                    text = "Aucune donnée sur la période précédente.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            ComparisonRow(
                kind = StatsInfoIconKind.DISTANCE,
                label = "Distance",
                value = comparison.distanceKm.current?.let { "%.1f km".format(it) } ?: "—",
                metric = comparison.distanceKm,
            )
            ComparisonRow(
                kind = StatsInfoIconKind.TRIPS,
                label = "Trajets",
                value = comparison.tripCount.current?.let { "%.0f".format(it) } ?: "—",
                metric = comparison.tripCount,
            )
            ComparisonRow(
                kind = StatsInfoIconKind.CONSUMPTION,
                label = "Consommation",
                value = comparison.consumptionKwh100Km.current
                    ?.let { "%.1f kWh/100 km".format(it) } ?: "—",
                metric = comparison.consumptionKwh100Km,
            )
            ComparisonRow(
                kind = StatsInfoIconKind.COST,
                label = "Coût recharges",
                value = comparison.electricityCostEur.current
                    ?.let { "%.2f €".format(it) } ?: "—",
                metric = comparison.electricityCostEur,
            )
        }
    }
}

@Composable
private fun ComparisonRow(
    kind: StatsInfoIconKind,
    label: String,
    value: String,
    metric: ComparisonMetric,
) {
    StatsInfoRow(
        kind = kind,
        text = "$label : $value (${formatPercentChange(metric.percentChange)})",
    )
}

private fun formatPercentChange(change: Double?): String = when {
    change == null -> "—"
    abs(change) < 0.5 -> "→ 0 %"
    change > 0 -> "↑ %.0f %%".format(change)
    else -> "↓ %.0f %%".format(-change)
}

@Composable
private fun PeriodNavigator(
    label: String,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        TextButton(
            onClick = onPrevious,
            modifier = Modifier.semantics { contentDescription = "Période précédente" },
        ) {
            Text("‹", style = MaterialTheme.typography.titleLarge)
        }
        Text(
            text = label,
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
        )
        TextButton(
            onClick = onNext,
            modifier = Modifier.semantics { contentDescription = "Période suivante" },
        ) {
            Text("›", style = MaterialTheme.typography.titleLarge)
        }
    }
}

private fun Period.label() = when (this) {
    Period.SEMAINE -> "Semaine"
    Period.MOIS -> "Mois"
    Period.ANNEE -> "Année"
    Period.TOUT -> "Total"
}
