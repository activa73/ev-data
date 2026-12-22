package com.r5companion.ui.settings

import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.r5companion.BuildConfig
import com.r5companion.data.bluetooth.isLikelyVehicleName
import com.r5companion.domain.model.ChargeLocation
import com.r5companion.domain.model.TelemetrySource
import com.r5companion.domain.model.VehicleBattery
import com.r5companion.domain.model.VehicleFinish
import com.r5companion.domain.model.VehicleMotorization
import com.r5companion.domain.model.VehicleVariants

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val places by viewModel.chargingPlaces.collectAsStateWithLifecycle()
    val scanState by viewModel.scanState.collectAsStateWithLifecycle()
    val profileDetectionMessage by viewModel.profileDetectionMessage.collectAsStateWithLifecycle()
    val renaultCredentials by viewModel.renaultCredentials.collectAsStateWithLifecycle()
    val renaultMessage by viewModel.renaultMessage.collectAsStateWithLifecycle()
    val renaultConfigured = renaultCredentials.isConfigured
    val forcedMock = BuildConfig.DEBUG && BuildConfig.USE_MOCK_TELEMETRY
    val context = LocalContext.current
    var permissionDenied by remember { mutableStateOf(false) }

    var renaultEmail by remember(renaultCredentials.email) { mutableStateOf(renaultCredentials.email) }
    var renaultPassword by remember(renaultCredentials.password) { mutableStateOf(renaultCredentials.password) }
    var gigyaApiKey by remember(renaultCredentials.gigyaApiKey) { mutableStateOf(renaultCredentials.gigyaApiKey) }
    var kamereonApiKey by remember(renaultCredentials.kamereonApiKey) { mutableStateOf(renaultCredentials.kamereonApiKey) }
    var renaultCountry by remember(renaultCredentials.country) { mutableStateOf(renaultCredentials.country) }
    var gigyaUrl by remember(renaultCredentials.gigyaUrl) { mutableStateOf(renaultCredentials.gigyaUrl) }
    var kamereonUrl by remember(renaultCredentials.kamereonUrl) { mutableStateOf(renaultCredentials.kamereonUrl) }

    val requiredPermissions = remember {
        buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(android.Manifest.permission.BLUETOOTH_SCAN)
                add(android.Manifest.permission.BLUETOOTH_CONNECT)
            }
            add(android.Manifest.permission.ACCESS_FINE_LOCATION)
        }.toTypedArray()
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { granted ->
        if (requiredPermissions.all { granted[it] == true }) {
            permissionDenied = false
            viewModel.scanBluetoothDevices()
        } else {
            permissionDenied = true
        }
    }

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
                        text = when {
                            settings?.telemetrySource == TelemetrySource.KAMEREON && !renaultConfigured ->
                                "Renault Kamereon sélectionné mais identifiants non renseignés : " +
                                    "repli temporaire sur Mock."
                            forcedMock && !renaultConfigured ->
                                "Mock par défaut en debug. Renseignez les identifiants My Renault " +
                                    "ci-dessous puis choisissez Renault Kamereon."
                            else -> "La source choisie pilote le provider actif."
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
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Compte My Renault", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Clés API Gigya et Kamereon préremplies. Saisis ton email et ton mot de passe " +
                            "My Renault : stockage chiffré sur le téléphone (Keystore).",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    OutlinedTextField(
                        value = renaultEmail,
                        onValueChange = { renaultEmail = it },
                        label = { Text("Email My Renault") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = renaultPassword,
                        onValueChange = { renaultPassword = it },
                        label = { Text("Mot de passe") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = gigyaApiKey,
                        onValueChange = { gigyaApiKey = it },
                        label = { Text("Clé API Gigya") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = kamereonApiKey,
                        onValueChange = { kamereonApiKey = it },
                        label = { Text("Clé API Kamereon") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = renaultCountry,
                        onValueChange = { renaultCountry = it },
                        label = { Text("Pays (FR par défaut)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = gigyaUrl,
                        onValueChange = { gigyaUrl = it },
                        label = { Text("URL Gigya") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = kamereonUrl,
                        onValueChange = { kamereonUrl = it },
                        label = { Text("URL Kamereon") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = {
                            viewModel.saveRenaultCredentials(
                                email = renaultEmail,
                                password = renaultPassword,
                                gigyaApiKey = gigyaApiKey,
                                kamereonApiKey = kamereonApiKey,
                                country = renaultCountry,
                                gigyaUrl = gigyaUrl,
                                kamereonUrl = kamereonUrl,
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Enregistrer les identifiants")
                    }
                    Button(
                        onClick = { viewModel.testRenaultConnection() },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Tester la connexion")
                    }
                    Button(
                        onClick = { viewModel.runKamereonDiagnostic() },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Diagnostic complet Kamereon")
                    }
                    TextButton(
                        onClick = { viewModel.clearRenaultCredentials() },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Effacer les identifiants Renault")
                    }
                    renaultMessage?.let { message ->
                        Text(message, style = MaterialTheme.typography.bodySmall)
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
                    if (profile != null) {
                        val motorization = VehicleVariants.inferMotorization(profile)
                        val battery = VehicleVariants.inferBattery(profile)
                        val finish = VehicleVariants.inferFinish(profile)

                        DropdownSelector(
                            label = "Motorisation",
                            options = VehicleMotorization.entries,
                            selected = motorization,
                            optionLabel = { it.label },
                            onSelect = { viewModel.selectMotorization(it) },
                        )
                        DropdownSelector(
                            label = "Batterie",
                            options = VehicleBattery.entries,
                            selected = battery,
                            optionLabel = { it.label },
                            onSelect = { viewModel.selectBattery(it) },
                        )
                        DropdownSelector(
                            label = "Finition",
                            options = VehicleFinish.entries,
                            selected = finish,
                            optionLabel = { it.label },
                            onSelect = { viewModel.selectFinish(it) },
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "Masse ajustée : %.0f kg (%.0f à vide + %.0f conducteur + %.0f finition)".format(
                                VehicleVariants.massKg(battery, finish),
                                battery.baseMassKg,
                                VehicleVariants.DRIVER_MASS_KG,
                                finish.extraMassKg,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Button(
                            onClick = { viewModel.detectVehicleProfileFromCar() },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Récupérer les infos depuis la voiture")
                        }
                        profileDetectionMessage?.let { message ->
                            Text(message, style = MaterialTheme.typography.bodySmall)
                        }
                    }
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
                    Button(
                        onClick = {
                            val allGranted = requiredPermissions.all {
                                ContextCompat.checkSelfPermission(context, it) ==
                                    PackageManager.PERMISSION_GRANTED
                            }
                            if (allGranted) {
                                permissionDenied = false
                                viewModel.scanBluetoothDevices()
                            } else {
                                permissionLauncher.launch(requiredPermissions)
                            }
                        },
                        enabled = !scanState.scanning,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            if (scanState.scanning) "Recherche Bluetooth en cours…"
                            else "Rechercher automatiquement la MAC",
                        )
                    }
                    if (permissionDenied) {
                        Text(
                            "Permissions Bluetooth et localisation requises pour la recherche.",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    scanState.error?.let { message ->
                        Text(message, style = MaterialTheme.typography.bodySmall)
                    }
                    LaunchedEffect(scanState.candidates) {
                        val best = scanState.candidates.firstOrNull { isLikelyVehicleName(it.name) }
                        if (best != null) mac = best.address
                    }
                    if (scanState.candidates.isNotEmpty()) {
                        Text(
                            "Appareils détectés (touchez pour utiliser l'adresse) :",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        scanState.candidates.forEach { candidate ->
                            val likely = isLikelyVehicleName(candidate.name)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { mac = candidate.address }
                                    .padding(vertical = 4.dp),
                            ) {
                                Text(
                                    candidate.name + if (likely) " · véhicule probable" else "",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Text(
                                    candidate.address,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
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

                    Text("Lieux de recharge enregistrés", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Coordonnées GPS capturées automatiquement au début de chaque recharge.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (places.isEmpty()) {
                        Text(
                            "Aucun lieu enregistré pour l'instant. Il sera créé dès qu'une recharge sera détectée.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    places.forEach { place ->
                        var placeName by remember(place.id, place.name) {
                            mutableStateOf(place.name.orEmpty())
                        }
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                "GPS : %.5f, %.5f".format(place.latitude, place.longitude),
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                OutlinedTextField(
                                    value = placeName,
                                    onValueChange = { placeName = it },
                                    label = { Text("Nom du lieu (optionnel)") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(
                                    onClick = {
                                        viewModel.renameChargingPlace(place.id, placeName)
                                    },
                                ) {
                                    Text("Nommer")
                                }
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ChargeLocation.entries.forEach { location ->
                                    FilterChip(
                                        selected = place.locationType == location,
                                        onClick = {
                                            viewModel.updateChargingPlaceType(place.id, location)
                                        },
                                        label = { Text(chargeLocationLabel(location)) },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Text(
                "Identifiants Renault : saisis ci-dessus et stockés chiffrés sur le téléphone. " +
                    "Clés Supabase : local.properties (non commité).",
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> DropdownSelector(
    label: String,
    options: List<T>,
    selected: T,
    optionLabel: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = modifier.fillMaxWidth(),
    ) {
        OutlinedTextField(
            value = optionLabel(selected),
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth(),
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(optionLabel(option)) },
                    onClick = {
                        expanded = false
                        onSelect(option)
                    },
                )
            }
        }
    }
}
