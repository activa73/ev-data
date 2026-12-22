package com.r5companion.ui.charges

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChargesScreen(
    onBack: () -> Unit,
    viewModel: ChargesViewModel = hiltViewModel(),
) {
    val charges by viewModel.realChargeItems.collectAsStateWithLifecycle()
    val simulations by viewModel.simulationItems.collectAsStateWithLifecycle()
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
            if (charges.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("Aucune recharge enregistrée pour le moment.")
                    }
                }
            } else {
                items(charges, key = { it.charge.id }) { item ->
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
            items(simulations, key = { "sim-${it.charge.id}" }) { item ->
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
