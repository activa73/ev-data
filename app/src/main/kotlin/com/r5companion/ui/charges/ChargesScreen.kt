package com.r5companion.ui.charges

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.r5companion.domain.usecase.Period
import com.r5companion.ui.common.filterLabel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ChargesScreen(
    onBack: () -> Unit,
    viewModel: ChargesViewModel = hiltViewModel(),
) {
    val state by viewModel.journalState.collectAsStateWithLifecycle()
    var deleteCandidateId by remember { mutableStateOf<String?>(null) }
    var costEditTarget by remember { mutableStateOf<ChargeItem?>(null) }
    var categoryEditTarget by remember { mutableStateOf<ChargeItem?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Journal des recharges") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Retour") } },
            )
        },
    ) { padding ->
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
                    Text("Lieu", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.locationOptions.forEach { option ->
                            FilterChip(
                                selected = state.location == option.filter,
                                onClick = { viewModel.selectLocation(option.filter) },
                                label = { Text(option.label) },
                            )
                        }
                    }
                }
            }
            item {
                ChargeJournalTotalCard(totals = state.totals)
            }
            if (state.charges.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (!state.hasAnyCharges) {
                                "Aucune recharge enregistrée pour le moment."
                            } else {
                                "Aucune recharge pour ces filtres."
                            },
                        )
                    }
                }
            } else {
                items(state.charges, key = { it.charge.id }) { item ->
                    ChargeRow(
                        charge = item.charge,
                        address = item.address,
                        showDelete = deleteCandidateId == item.charge.id,
                        onClick = { deleteCandidateId = null },
                        onLongClick = { deleteCandidateId = item.charge.id },
                        onDeleteClick = {
                            deleteCandidateId = null
                            viewModel.deleteCharge(item.charge.id)
                        },
                        onCostClick = { costEditTarget = item },
                        onCategoryClick = { categoryEditTarget = item },
                    )
                }
            }

            if (state.simulations.isNotEmpty()) {
                item {
                    Column(
                        modifier = Modifier.padding(top = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text("Simulations d’aperçu", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Recharges fictives non enregistrées",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(state.simulations, key = { "sim-${it.charge.id}" }) { item ->
                    ChargeRow(
                        charge = item.charge,
                        address = item.address,
                        showDelete = false,
                        onClick = {},
                        onLongClick = {},
                        onDeleteClick = {},
                        onCostClick = { costEditTarget = item },
                        onCategoryClick = { categoryEditTarget = item },
                        isSimulation = item.isSimulation,
                    )
                }
            }
        }
    }

    costEditTarget?.let { item ->
        CostEditDialog(
            charge = item.charge,
            onDismiss = { costEditTarget = null },
            onConfirm = { cost ->
                viewModel.updateChargeCost(item.charge.id, cost)
                costEditTarget = null
            },
        )
    }

    categoryEditTarget?.let { item ->
        CategoryEditDialog(
            charge = item.charge,
            address = item.address,
            onDismiss = { categoryEditTarget = null },
            onConfirm = { category ->
                viewModel.updateChargeCategory(item.charge.id, category)
                categoryEditTarget = null
            },
        )
    }
}

@Composable
private fun ChargeJournalTotalCard(totals: ChargeJournalTotals) {
    val iconColor = MaterialTheme.colorScheme.onSurfaceVariant
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ChargeIcon(ChargeIconKind.TOTAL, iconColor, "Total enregistré")
                Text(
                    text = "${totals.chargeCount} recharge" +
                        if (totals.chargeCount > 1) "s" else "",
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ChargeTotalMetric(
                    icon = { ChargeIcon(ChargeIconKind.ENERGY, iconColor, "Énergie") },
                    value = "%.1f kWh".format(totals.energyKwh),
                    modifier = Modifier.weight(1f),
                )
                ChargeTotalMetric(
                    icon = {
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .semantics { contentDescription = "Coût" },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "€",
                                style = MaterialTheme.typography.labelMedium,
                                color = iconColor,
                            )
                        }
                    },
                    value = "%.2f €".format(totals.costEur),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun ChargeTotalMetric(
    icon: @Composable () -> Unit,
    value: String,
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
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
        )
    }
}
