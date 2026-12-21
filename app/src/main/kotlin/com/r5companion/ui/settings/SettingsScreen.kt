package com.r5companion.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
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
import androidx.compose.material3.OutlinedTextField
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
import com.r5companion.BuildConfig
import com.r5companion.domain.model.ChargeLocation
import com.r5companion.domain.model.TelemetrySource

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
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
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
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

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Véhicule & lieux", style = MaterialTheme.typography.titleMedium)

                    var mac by remember(settings?.bluetoothMacAddress) {
                        mutableStateOf(settings?.bluetoothMacAddress.orEmpty())
                    }
                    OutlinedTextField(
                        value = mac,
                        onValueChange = { mac = it },
                        label = { Text("Adresse MAC Bluetooth du véhicule") },
                        placeholder = { Text("AA:BB:CC:DD:EE:FF") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = { viewModel.saveBluetoothMac(mac) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Enregistrer la MAC")
                    }

                    Text("Lieu de recharge par défaut", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ChargeLocation.entries.forEach { location ->
                            FilterChip(
                                selected = settings?.defaultChargeLocation == location,
                                onClick = { viewModel.selectChargeLocation(location) },
                                label = { Text(chargeLocationLabel(location)) },
                            )
                        }
                    }

                    var homeLat by remember(settings?.homeLatitude) {
                        mutableStateOf(settings?.homeLatitude?.toString().orEmpty())
                    }
                    var homeLon by remember(settings?.homeLongitude) {
                        mutableStateOf(settings?.homeLongitude?.toString().orEmpty())
                    }
                    Text("Domicile (latitude / longitude)", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = homeLat,
                            onValueChange = { homeLat = it },
                            label = { Text("Lat.") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = homeLon,
                            onValueChange = { homeLon = it },
                            label = { Text("Lon.") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Button(
                        onClick = { viewModel.saveHomeCoordinates(homeLat, homeLon) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Enregistrer domicile")
                    }

                    var workLat by remember(settings?.workLatitude) {
                        mutableStateOf(settings?.workLatitude?.toString().orEmpty())
                    }
                    var workLon by remember(settings?.workLongitude) {
                        mutableStateOf(settings?.workLongitude?.toString().orEmpty())
                    }
                    Text("Travail (latitude / longitude)", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = workLat,
                            onValueChange = { workLat = it },
                            label = { Text("Lat.") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = workLon,
                            onValueChange = { workLon = it },
                            label = { Text("Lon.") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Button(
                        onClick = { viewModel.saveWorkCoordinates(workLat, workLon) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Enregistrer travail")
                    }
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

private fun chargeLocationLabel(location: ChargeLocation) = when (location) {
    ChargeLocation.DOMICILE -> "Domicile"
    ChargeLocation.TRAVAIL -> "Travail"
    ChargeLocation.EXTERIEUR -> "Extérieur"
}
