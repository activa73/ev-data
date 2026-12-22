package com.r5companion.ui.charges

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.r5companion.domain.model.Charge
import com.r5companion.ui.common.formatFrenchDateTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChargesScreen(
    onBack: () -> Unit,
    viewModel: ChargesViewModel = hiltViewModel(),
) {
    val charges by viewModel.charges.collectAsStateWithLifecycle()
    val simulations by viewModel.simulations.collectAsStateWithLifecycle()
    var deleteCandidateId by remember { mutableStateOf<String?>(null) }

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
                items(charges, key = { it.id }) { charge ->
                    ChargeRow(
                        charge = charge,
                        showDelete = deleteCandidateId == charge.id,
                        onClick = { deleteCandidateId = null },
                        onLongClick = { deleteCandidateId = charge.id },
                        onDeleteClick = {
                            deleteCandidateId = null
                            viewModel.deleteCharge(charge.id)
                        },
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
            items(simulations, key = { "sim-${it.id}" }) { charge ->
                ChargeRow(
                    charge = charge,
                    showDelete = false,
                    onClick = {},
                    onLongClick = {},
                    onDeleteClick = {},
                    isSimulation = true,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChargeRow(
    charge: Charge,
    showDelete: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onDeleteClick: () -> Unit,
    isSimulation: Boolean = false,
) {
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
                    text = formatFrenchDateTime(charge.startTime),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(text = "Lieu : ${charge.locationName ?: charge.locationType.name}")
                if (charge.latitude != null && charge.longitude != null) {
                    Text(text = "GPS : %.5f, %.5f".format(charge.latitude, charge.longitude))
                }
                Text(text = "Profil : ${charge.vehicleProfileName}")
                Text(text = "Batterie : ${charge.startBatteryPct ?: "—"} % → ${charge.endBatteryPct ?: "—"} %")
                Text(text = "Énergie : ${charge.energyAddedKwh?.let { "%.1f kWh".format(it) } ?: "—"}")
                Text(text = "Puissance moy. : ${charge.avgPowerKw?.let { "%.1f kW".format(it) } ?: "—"}")
                Text(text = "Coût : ${charge.costEur?.let { "%.2f €".format(it) } ?: "—"}")
                Text(
                    text = if (isSimulation) {
                        "Simulation · non enregistrée"
                    } else {
                        "Synchronisé : ${charge.isSynced}"
                    },
                )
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
