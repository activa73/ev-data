package com.r5companion.ui.stats

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.r5companion.domain.usecase.Period
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun StatsScreen(
    onBack: () -> Unit,
    viewModel: StatsViewModel = hiltViewModel(),
) {
    val summary by viewModel.summary.collectAsStateWithLifecycle()
    val weeklyStats by viewModel.weeklyStats.collectAsStateWithLifecycle()
    val monthlyStats by viewModel.monthlyStats.collectAsStateWithLifecycle()
    val yearlyStats by viewModel.yearlyStats.collectAsStateWithLifecycle()
    val allTimeStats by viewModel.allTimeStats.collectAsStateWithLifecycle()
    val referenceDate by viewModel.referenceDate.collectAsStateWithLifecycle()
    val selectedPeriod by viewModel.period.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        viewModel.exportEvent.collect { files ->
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                File(files.tripsPath),
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "text/csv")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            runCatching { context.startActivity(Intent.createChooser(intent, "Exporter les trajets")) }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Statistiques & bilans") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Retour") } },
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

            if (selectedPeriod != Period.TOUT) {
                PeriodNavigator(
                    label = periodNavigationLabel(selectedPeriod, referenceDate),
                    onPrevious = viewModel::goToPreviousPeriod,
                    onNext = viewModel::goToNextPeriod,
                )
            }

            when (selectedPeriod) {
                Period.SEMAINE -> WeeklyStatsChart(stats = weeklyStats)
                Period.MOIS -> MonthlyStatsChart(stats = monthlyStats)
                Period.ANNEE -> YearlyStatsChart(stats = yearlyStats)
                Period.TOUT -> AllTimeStatsChart(stats = allTimeStats)
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    StatsInfoRow(
                        kind = StatsInfoIconKind.TRIPS,
                        text = "Nb trajets : ${summary.tripCount}",
                    )
                    StatsInfoRow(
                        kind = StatsInfoIconKind.DISTANCE,
                        text = "Distance : %.1f km".format(summary.distanceKm),
                    )
                    StatsInfoRow(
                        kind = StatsInfoIconKind.DURATION,
                        text = "Durée de conduite : %d s".format(summary.durationSec),
                    )
                    StatsInfoRow(
                        kind = StatsInfoIconKind.CONSUMPTION,
                        text = "Conso moyenne : " + (summary.consumptionKwh100Km
                            ?.let { "%.1f kWh/100 km".format(it) } ?: "—"),
                    )
                    StatsInfoRow(
                        kind = StatsInfoIconKind.ENERGY,
                        text = "Énergie consommée : %.1f kWh".format(summary.energyConsumedKwh),
                    )
                    StatsInfoRow(
                        kind = StatsInfoIconKind.REGENERATED,
                        text = "Énergie régénérée : %.1f kWh".format(summary.chargedKwh),
                    )
                    StatsInfoRow(
                        kind = StatsInfoIconKind.CHARGES,
                        text = "Nb recharges : ${summary.chargeCount}",
                    )
                    StatsInfoRow(
                        kind = StatsInfoIconKind.CHARGED_KWH,
                        text = "Énergie rechargée : %.1f kWh".format(summary.chargedKwh),
                    )
                    StatsInfoRow(
                        kind = StatsInfoIconKind.COST,
                        text = "Coût : %.2f €".format(summary.electricityCostEur),
                    )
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

            Button(onClick = { viewModel.exportCsv() }, modifier = Modifier.fillMaxWidth()) {
                Text("Exporter les CSV (trajets + recharges)")
            }
        }
    }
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
