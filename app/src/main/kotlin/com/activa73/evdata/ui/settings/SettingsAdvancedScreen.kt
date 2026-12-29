package com.activa73.evdata.ui.settings

import android.Manifest
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.activa73.evdata.BuildConfig
import com.activa73.evdata.data.bluetooth.isLikelyObdAdapterName
import com.activa73.evdata.data.bluetooth.isLikelyVehicleName
import com.activa73.evdata.data.telemetry.kamereon.KamereonDiagnosticIssueOrigin
import com.activa73.evdata.data.telemetry.obd.ObdConnectionStatus
import com.activa73.evdata.data.telemetry.obd.capture.ObdCapturePin
import com.activa73.evdata.domain.model.TelemetrySource
import com.activa73.evdata.service.tripAutoStartFailureMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsAdvancedScreen(
    onBack: () -> Unit,
    onOpenObdCapture: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val scanState by viewModel.scanState.collectAsStateWithLifecycle()
    val obdScanState by viewModel.obdScanState.collectAsStateWithLifecycle()
    val renaultCredentials by viewModel.renaultCredentials.collectAsStateWithLifecycle()
    val renaultMessage by viewModel.renaultMessage.collectAsStateWithLifecycle()
    val diagnosticReport by viewModel.diagnosticReport.collectAsStateWithLifecycle()
    val obdConnectionState by viewModel.obdConnectionState.collectAsStateWithLifecycle()
    val obdMessage by viewModel.obdMessage.collectAsStateWithLifecycle()
    val obdDiagnostic by viewModel.obdDiagnostic.collectAsStateWithLifecycle()
    val obdDiagnosticRunning by viewModel.obdDiagnosticRunning.collectAsStateWithLifecycle()
    val renaultConfigured = renaultCredentials.isConfigured
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingSaveReportPath by remember { mutableStateOf<String?>(null) }
    val autoStartState by viewModel.autoStartState.collectAsStateWithLifecycle()
    var permissionDenied by remember { mutableStateOf(false) }
    var obdPermissionDenied by remember { mutableStateOf(false) }
    var pendingObdScan by remember { mutableStateOf(false) }
    var showObdCapturePin by remember { mutableStateOf(false) }
    var obdCapturePin by remember { mutableStateOf("") }
    var obdCapturePinError by remember { mutableStateOf<String?>(null) }

    val saveReportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        val sourcePath = pendingSaveReportPath
        pendingSaveReportPath = null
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
                    if (saved) "Rapport enregistré" else "Échec de l'enregistrement",
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    LifecycleResumeEffect(Unit) {
        viewModel.refreshAutoStartStatus()
        onPauseOrDispose { }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { viewModel.refreshAutoStartStatus() }
    val autoStartPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { viewModel.refreshAutoStartStatus() }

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
        val scanObd = pendingObdScan
        pendingObdScan = false
        if (requiredPermissions.all { granted[it] == true }) {
            permissionDenied = false
            obdPermissionDenied = false
            if (scanObd) {
                viewModel.scanObdBluetoothDevices()
            } else {
                viewModel.scanBluetoothDevices()
            }
        } else if (scanObd) {
            obdPermissionDenied = true
        } else {
            permissionDenied = true
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Réglages avancés") },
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
            AutoStartCard(
                state = autoStartState,
                onRequestFineLocation = {
                    if (!autoStartState.permissions.locationEnabled) {
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                        }
                    } else {
                        val permissions = buildList {
                            add(Manifest.permission.ACCESS_FINE_LOCATION)
                            add(Manifest.permission.ACCESS_COARSE_LOCATION)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                add(Manifest.permission.POST_NOTIFICATIONS)
                            }
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                add(Manifest.permission.BLUETOOTH_SCAN)
                                add(Manifest.permission.BLUETOOTH_CONNECT)
                            }
                        }.toTypedArray()
                        autoStartPermissionLauncher.launch(permissions)
                    }
                },
                onOpenAppSettings = {
                    runCatching {
                        context.startActivity(
                            Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:${context.packageName}"),
                            ),
                        )
                    }
                },
                onRequestBatteryExemption = {
                    val request = Intent(
                        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        Uri.parse("package:${context.packageName}"),
                    )
                    runCatching {
                        context.startActivity(request)
                    }.onFailure {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
                            )
                        }
                    }
                },
                onRequestNotifications = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationPermissionLauncher.launch(
                            Manifest.permission.POST_NOTIFICATIONS,
                        )
                    } else {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                            )
                        }
                    }
                },
            )

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text("Source de télémétrie", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = when (settings?.telemetrySource) {
                            TelemetrySource.KAMEREON -> if (renaultConfigured) {
                                "Télémétrie réelle via Renault Kamereon."
                            } else {
                                "Renault Kamereon sélectionné mais identifiants non renseignés : " +
                                    "télémétrie indisponible."
                            }
                            TelemetrySource.MOCK ->
                                "Mode démo local : données simulées, sans synchronisation cloud " +
                                    "ni détection automatique de trajets/recharges."
                            TelemetrySource.OBD ->
                                "Télémétrie temps réel via dongle OBD2 (vLinker MC) si activé et " +
                                    "adresse MAC renseignée ; repli Kamereon sinon."
                            TelemetrySource.MQTT ->
                                "Source MQTT non implémentée : télémétrie indisponible."
                            null -> "Chargement des réglages…"
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )

                    TelemetrySource.entries
                        .filter { source ->
                            source != TelemetrySource.MOCK || BuildConfig.USE_MOCK_TELEMETRY
                        }
                        .forEach { source ->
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
                    Text(
                        "OBD2 est prioritaire (repli Kamereon, jamais Mock) si l'interrupteur OBD2 " +
                            "est activé ou la source OBD2 sélectionnée, avec une MAC de dongle " +
                            "renseignée. Désactiver OBD2 avec cette source repasse sur Kamereon.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("OBD2 (dongle Bluetooth SPP)", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Lecture seule UDS 0x22 via Vgate vLinker MC (Bluetooth Classic, sans BLE). " +
                            "Les données OBD2 restent complémentaires de Kamereon.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Activer la télémétrie OBD2",
                            modifier = Modifier.weight(1f),
                        )
                        Switch(
                            checked = settings?.obdEnabled == true,
                            onCheckedChange = viewModel::setObdEnabled,
                        )
                    }
                    var obdMac by remember(settings?.obdDeviceMacAddress) {
                        mutableStateOf(settings?.obdDeviceMacAddress.orEmpty())
                    }
                    OutlinedTextField(
                        value = obdMac,
                        onValueChange = { obdMac = it },
                        label = { Text("Adresse MAC du dongle OBD") },
                        placeholder = { Text("AA:BB:CC:DD:EE:FF") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = {
                                val allGranted = requiredPermissions.all {
                                    ContextCompat.checkSelfPermission(context, it) ==
                                        PackageManager.PERMISSION_GRANTED
                                }
                                pendingObdScan = false
                                if (allGranted) {
                                    obdPermissionDenied = false
                                    viewModel.scanObdBluetoothDevices()
                                } else {
                                    pendingObdScan = true
                                    permissionLauncher.launch(requiredPermissions)
                                }
                            },
                            enabled = !obdScanState.scanning && !scanState.scanning,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = if (obdScanState.scanning) {
                                    "Recherche…"
                                } else {
                                    "Recherche MAC OBD"
                                },
                                textAlign = TextAlign.Center,
                            )
                        }
                        Button(
                            onClick = { viewModel.saveObdDeviceMac(obdMac) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Enregistrer MAC", textAlign = TextAlign.Center)
                        }
                    }
                    TextButton(
                        onClick = viewModel::resetObdConnection,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Réinitialiser la connexion OBD")
                    }
                    if (obdPermissionDenied) {
                        Text(
                            "Permissions Bluetooth et localisation requises pour la recherche du dongle OBD.",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    obdScanState.error?.let { message ->
                        Text(message, style = MaterialTheme.typography.bodySmall)
                    }
                    LaunchedEffect(obdScanState.candidates) {
                        val best = obdScanState.candidates.firstOrNull {
                            isLikelyObdAdapterName(it.name)
                        }
                        if (best != null) obdMac = best.address
                    }
                    if (obdScanState.candidates.isNotEmpty()) {
                        Text(
                            "Appareils détectés (touchez pour enregistrer l'adresse) :",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        obdScanState.candidates.forEach { candidate ->
                            val likely = isLikelyObdAdapterName(candidate.name)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        obdMac = candidate.address
                                        viewModel.saveObdDeviceMac(candidate.address)
                                    }
                                    .padding(vertical = 4.dp),
                            ) {
                                Text(
                                    candidate.name + if (likely) " · dongle OBD probable" else "",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Text(
                                    candidate.address,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }
                    Text(
                        text = "État de connexion : " +
                            formatObdConnectionStatus(obdConnectionState.status),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (obdConnectionState.status == ObdConnectionStatus.CONNECTED) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                    formatObdConnectionIssue(obdConnectionState.issue)?.let { issueLabel ->
                        Text(
                            text = issueLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    obdConnectionState.detail?.takeIf { it.isNotBlank() }?.let { detail ->
                        Text(
                            text = detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    formatObdRetryDelay(obdConnectionState.retryAfterMs)?.let { delayLabel ->
                        Text(
                            text = "Nouvelle tentative dans $delayLabel.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Button(
                        onClick = viewModel::runObdDiagnostic,
                        enabled = !obdDiagnosticRunning,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = if (obdDiagnosticRunning) {
                                "Diagnostic OBD en cours…"
                            } else {
                                "Diagnostic OBD complet (local)"
                            },
                            textAlign = TextAlign.Center,
                        )
                    }
                    Text(
                        "DIAG_ALL lit uniquement les DIDs autorisés, sans persistance ni envoi cloud. " +
                            "Pendant le roulage, la vitesse lue (DA 01F0) s'affiche en direct sur l'accueil " +
                            "lorsque la source active est OBD2.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    obdMessage?.let { message ->
                        Text(message, style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(
                        onClick = {
                            obdCapturePin = ""
                            obdCapturePinError = null
                            showObdCapturePin = true
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("OBD capture")
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Configuration Renault avancée", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Clés API Gigya et Kamereon préremplies. Modifie ces valeurs uniquement si nécessaire.",
                        style = MaterialTheme.typography.bodySmall,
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = {
                                viewModel.saveRenaultCredentials(
                                    email = renaultCredentials.email,
                                    password = renaultCredentials.password,
                                    gigyaApiKey = gigyaApiKey,
                                    kamereonApiKey = kamereonApiKey,
                                    country = renaultCountry,
                                    gigyaUrl = gigyaUrl,
                                    kamereonUrl = kamereonUrl,
                                )
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Enregistrer", textAlign = TextAlign.Center)
                        }
                        Button(
                            onClick = { viewModel.runKamereonDiagnostic() },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Diag complet", textAlign = TextAlign.Center)
                        }
                    }
                    renaultMessage?.let { message ->
                        Text(message, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Véhicule & Bluetooth", style = MaterialTheme.typography.titleMedium)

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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = {
                                val allGranted = requiredPermissions.all {
                                    ContextCompat.checkSelfPermission(context, it) ==
                                        PackageManager.PERMISSION_GRANTED
                                }
                                pendingObdScan = false
                                if (allGranted) {
                                    permissionDenied = false
                                    viewModel.scanBluetoothDevices()
                                } else {
                                    permissionLauncher.launch(requiredPermissions)
                                }
                            },
                            enabled = !scanState.scanning && !obdScanState.scanning,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = if (scanState.scanning) "Recherche…" else "Recherche MAC",
                                textAlign = TextAlign.Center,
                            )
                        }
                        Button(
                            onClick = { viewModel.saveBluetoothMac(mac) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Enregistrer MAC", textAlign = TextAlign.Center)
                        }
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
                }
            }

        }
    }

    diagnosticReport?.let { report ->
        val reportUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            File(report.path),
        )
        AlertDialog(
            onDismissRequest = viewModel::dismissDiagnosticReport,
            title = { Text("Rapport de diagnostic prêt") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = report.fileName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val summary = report.summary
                    Text(
                        text = buildString {
                            append("${summary.okCount}/${summary.totalCount} endpoints OK")
                            if (summary.issues.isNotEmpty()) {
                                append(" · ${summary.issues.size} erreur(s)")
                            }
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (summary.issues.isNotEmpty()) {
                        Text(
                            text = "Erreurs par endpoint",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 240.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            summary.issues.forEach { issue ->
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "${issue.endpoint} · ${issue.origin.label}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = when (issue.origin) {
                                            KamereonDiagnosticIssueOrigin.RENAULT_UNAVAILABLE ->
                                                MaterialTheme.colorScheme.error
                                            KamereonDiagnosticIssueOrigin.NETWORK_OR_APP ->
                                                MaterialTheme.colorScheme.tertiary
                                        },
                                    )
                                    val meta = listOfNotNull(issue.httpLabel, issue.type)
                                        .joinToString(" · ")
                                    Text(
                                        text = meta,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    issue.message?.takeIf { it.isNotBlank() }?.let { message ->
                                        Text(
                                            text = message,
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Button(
                        onClick = {
                            pendingSaveReportPath = report.path
                            saveReportLauncher.launch(report.fileName)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Enregistrer sous")
                    }
                    Button(
                        onClick = {
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_STREAM, reportUri)
                                putExtra(Intent.EXTRA_SUBJECT, report.fileName)
                                clipData = ClipData.newUri(
                                    context.contentResolver,
                                    report.fileName,
                                    reportUri,
                                )
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            runCatching {
                                context.startActivity(
                                    Intent.createChooser(shareIntent, "Partager le rapport"),
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Partager")
                    }
                    TextButton(
                        onClick = {
                            val openIntent = Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(reportUri, "text/plain")
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            runCatching {
                                context.startActivity(
                                    Intent.createChooser(openIntent, "Ouvrir le rapport"),
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Ouvrir avec une application")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = viewModel::dismissDiagnosticReport) {
                    Text("Fermer")
                }
            },
        )
    }

    if (showObdCapturePin) {
        AlertDialog(
            onDismissRequest = {
                showObdCapturePin = false
                obdCapturePin = ""
                obdCapturePinError = null
            },
            title = { Text("OBD capture") },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        "Code d'accès (4 chiffres)",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = (0 until ObdCapturePin.CODE_LENGTH)
                            .joinToString(" ") { index ->
                                if (index < obdCapturePin.length) "●" else "○"
                            },
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    obdCapturePinError?.let { error ->
                        Text(
                            text = error,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    ObdCapturePinKeypad(
                        onDigit = { digit ->
                            if (obdCapturePin.length < ObdCapturePin.CODE_LENGTH) {
                                obdCapturePin += digit
                                obdCapturePinError = null
                            }
                        },
                        onClear = {
                            if (obdCapturePin.isNotEmpty()) {
                                obdCapturePin = obdCapturePin.dropLast(1)
                                obdCapturePinError = null
                            }
                        },
                        onConfirm = {
                            if (viewModel.unlockObdCapture(obdCapturePin)) {
                                showObdCapturePin = false
                                obdCapturePin = ""
                                obdCapturePinError = null
                                onOpenObdCapture()
                            } else {
                                obdCapturePin = ""
                                obdCapturePinError = "Code incorrect"
                            }
                        },
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showObdCapturePin = false
                        obdCapturePin = ""
                        obdCapturePinError = null
                    },
                ) {
                    Text("Annuler")
                }
            },
        )
    }

    obdDiagnostic?.let { diagnostic ->
        AlertDialog(
            onDismissRequest = viewModel::dismissObdDiagnostic,
            title = { Text("Diagnostic OBD local") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val reason = diagnostic.unavailableReason
                    if (reason != null) {
                        Text(reason)
                    } else {
                        Text("${diagnostic.readCount}/${diagnostic.totalCount} DID lus (DIAG_ALL).")
                        Text(
                            "Résultat en mémoire uniquement : ni fichier, ni partage, ni envoi cloud.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 280.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            diagnostic.lines.forEach { line ->
                                Text(text = line, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = viewModel::dismissObdDiagnostic) {
                    Text("Fermer")
                }
            },
        )
    }
}

@Composable
private fun ObdCapturePinKeypad(
    onDigit: (String) -> Unit,
    onClear: () -> Unit,
    onConfirm: () -> Unit,
) {
    val rows = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
    )
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                row.forEach { digit ->
                    Button(
                        onClick = { onDigit(digit) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(digit)
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TextButton(
                onClick = onClear,
                modifier = Modifier.weight(1f),
            ) {
                Text("Effacer")
            }
            Button(
                onClick = { onDigit("0") },
                modifier = Modifier.weight(1f),
            ) {
                Text("0")
            }
            Button(
                onClick = onConfirm,
                modifier = Modifier.weight(1f),
            ) {
                Text("Valider")
            }
        }
    }
}

@Composable
private fun AutoStartCard(
    state: AutoStartUiState,
    onRequestFineLocation: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onRequestBatteryExemption: () -> Unit,
    onRequestNotifications: () -> Unit,
) {
    val permissions = state.permissions
    val locationReady = permissions.fineLocationGranted && permissions.locationEnabled
    val backgroundReady = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
        permissions.backgroundLocationGranted

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("Démarrage automatique des trajets", style = MaterialTheme.typography.titleMedium)
            Text(
                "Pour démarrer un trajet sans ouvrir l'app, Android exige la localisation " +
                    "« à tout moment » et l'optimisation batterie désactivée.",
                style = MaterialTheme.typography.bodySmall,
            )
            AutoStartStatusRow("Localisation précise activée", locationReady)
            if (!locationReady) {
                TextButton(onClick = onRequestFineLocation) {
                    Text(
                        if (!permissions.locationEnabled) {
                            "Activer la localisation"
                        } else {
                            "Autoriser la localisation"
                        },
                    )
                }
            }
            AutoStartStatusRow("Localisation « à tout moment »", backgroundReady)
            if (!backgroundReady) {
                Text(
                    "Dans la page de l'app : Autorisations > Localisation > Tout autoriser.",
                    style = MaterialTheme.typography.bodySmall,
                )
                TextButton(onClick = onOpenAppSettings) {
                    Text("Ouvrir les autorisations")
                }
            }
            AutoStartStatusRow(
                "Optimisation batterie désactivée",
                permissions.ignoringBatteryOptimizations,
            )
            if (!permissions.ignoringBatteryOptimizations) {
                TextButton(onClick = onRequestBatteryExemption) {
                    Text("Autoriser en arrière-plan")
                }
            }
            AutoStartStatusRow("Notifications autorisées", permissions.notificationsEnabled)
            if (!permissions.notificationsEnabled) {
                TextButton(onClick = onRequestNotifications) {
                    Text("Autoriser les notifications")
                }
            }
            state.lastFailure?.let { failure ->
                Text(
                    text = "Dernier échec (${formatAutoStartFailureTime(failure.timestampMs)}) : " +
                        tripAutoStartFailureMessage(failure.reason),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Text(
                "Sur Samsung, vérifiez aussi que l'app n'est pas mise en veille " +
                    "(Batterie > Limites d'utilisation en arrière-plan).",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun AutoStartStatusRow(label: String, ok: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            text = if (ok) "OK" else "À faire",
            color = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

private fun formatAutoStartFailureTime(timestampMs: Long): String =
    DateTimeFormatter.ofPattern("dd/MM HH:mm", Locale.getDefault())
        .format(Instant.ofEpochMilli(timestampMs).atZone(ZoneId.systemDefault()))

private fun sourceLabel(source: TelemetrySource) = when (source) {
    TelemetrySource.MOCK -> "Mock (démo locale)"
    TelemetrySource.KAMEREON -> "Renault Kamereon (cloud)"
    TelemetrySource.MQTT -> "MQTT Home Assistant (non implémenté)"
    TelemetrySource.OBD -> "OBD2 vLinker MC (repli Kamereon)"
}
