package com.r5companion.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.r5companion.BuildConfig
import com.r5companion.domain.model.TelemetrySource

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val forcedMock = BuildConfig.DEBUG && BuildConfig.USE_MOCK_TELEMETRY

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Réglages") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Retour") } },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text("Source de télémétrie", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = if (forcedMock) {
                            "Mock forcé par BuildConfig.DEBUG && USE_MOCK_TELEMETRY. " +
                                "Le choix ci-dessous sera ignoré dans ce build."
                        } else {
                            "La source choisie pilote le provider actif."
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )

                    TelemetrySource.entries.forEach { source ->
                        val selected = settings?.telemetrySource == source
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.selectSource(source) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = selected,
                                onClick = { viewModel.selectSource(source) },
                            )
                            Text(sourceLabel(source))
                        }
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text("Profil véhicule actif", style = MaterialTheme.typography.titleMedium)
                    val profile = settings?.activeProfile
                    Text("Nom : ${profile?.name ?: "—"}")
                    Text("Capacité batterie : ${profile?.batteryCapacityKwh?.let { "%.1f kWh".format(it) } ?: "—"}")
                    Text("Masse : ${profile?.massKg?.let { "%.0f kg".format(it) } ?: "—"}")
                    Text("P_max / P_regen : ${profile?.maxTractionPowerKw ?: "—"} / ${profile?.maxRegenPowerKw ?: "—"} kW")
                    Text("MAC Bluetooth : ${settings?.bluetoothMacAddress ?: "non configurée"}")
                    Text(
                        "Tarifs : HC %.2f €/kWh · HP %.2f €/kWh".format(
                            settings?.tariffHcEurPerKwh ?: 0.0,
                            settings?.tariffHpEurPerKwh ?: 0.0,
                        ),
                    )
                }
            }

            Text(
                "Identifiants Renault et Supabase : renseignés dans local.properties (non commité).",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

private fun sourceLabel(source: TelemetrySource) = when (source) {
    TelemetrySource.MOCK -> "Mock (simulation locale)"
    TelemetrySource.KAMEREON -> "Renault Kamereon (cloud)"
    TelemetrySource.MQTT -> "MQTT Home Assistant (non implémenté)"
}
