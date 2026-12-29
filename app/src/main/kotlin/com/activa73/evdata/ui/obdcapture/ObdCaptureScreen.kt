package com.activa73.evdata.ui.obdcapture

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.activa73.evdata.data.telemetry.obd.ObdPrivacyPolicy
import com.activa73.evdata.data.telemetry.obd.capture.ObdCaptureCsvExport
import com.activa73.evdata.data.telemetry.obd.capture.ObdCaptureEvent
import com.activa73.evdata.data.telemetry.obd.capture.ObdCaptureFormatting
import com.activa73.evdata.data.telemetry.obd.capture.ObdCaptureLogEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ObdCaptureScreen(
    onClose: () -> Unit,
    viewModel: ObdCaptureViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val unlocked by viewModel.unlocked.collectAsStateWithLifecycle()
    val configuredMac by viewModel.configuredMac.collectAsStateWithLifecycle()
    val macScanning by viewModel.macScanning.collectAsStateWithLifecycle()
    val macMessage by viewModel.macMessage.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var mac by remember { mutableStateOf("") }
    var didInput by remember { mutableStateOf("012C") }
    var selectedEcu by remember { mutableStateOf(ObdCaptureFormatting.ecuOptions.first()) }
    var ecuMenuExpanded by remember { mutableStateOf(false) }
    var macPermissionDenied by remember { mutableStateOf(false) }
    var pendingExport by remember { mutableStateOf<ObdCaptureCsvExport?>(null) }
    var filePickerActive by remember { mutableStateOf(false) }

    val requiredPermissions = remember {
        buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_SCAN)
                add(Manifest.permission.BLUETOOTH_CONNECT)
            }
            add(Manifest.permission.ACCESS_FINE_LOCATION)
        }.toTypedArray()
    }
    val macPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { granted ->
        if (requiredPermissions.all { granted[it] == true }) {
            macPermissionDenied = false
            viewModel.discoverMac()
        } else {
            macPermissionDenied = true
        }
    }

    LaunchedEffect(configuredMac) {
        if (mac.isBlank() && configuredMac.isNotBlank()) mac = configuredMac
    }

    LaunchedEffect(viewModel) {
        viewModel.discoveredMac.collect { address -> mac = address }
    }

    LaunchedEffect(unlocked) {
        if (!unlocked) onClose()
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri ->
        filePickerActive = false
        val export = pendingExport
        pendingExport = null
        if (uri != null && export != null) {
            scope.launch {
                val saved = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { output ->
                            output.write(export.content.toByteArray(Charsets.UTF_8))
                        } ?: error("Flux de sortie indisponible")
                    }.isSuccess
                }
                Toast.makeText(
                    context,
                    if (saved) "Export CSV enregistré" else "Échec de l'export CSV",
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        if (!filePickerActive) viewModel.closeAndLock()
    }

    DisposableEffect(Unit) {
        onDispose { viewModel.closeAndLock() }
    }

    val visibleLogs = state.logs.filterNot { entry ->
        entry.did?.let(ObdPrivacyPolicy::isBlocked) == true
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("OBD capture") },
                navigationIcon = {
                    TextButton(
                        onClick = {
                            viewModel.closeAndLock()
                            onClose()
                        },
                    ) {
                        Text("Retour")
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("Dongle OBD (SPP, lecture seule)", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Session isolée de la télémétrie OBD standard. Aucune écriture, " +
                                "aucune commande AT brute, aucun envoi cloud.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedTextField(
                            value = mac,
                            onValueChange = { mac = it },
                            label = { Text("Adresse MAC du dongle OBD") },
                            placeholder = { Text("AA:BB:CC:DD:EE:FF") },
                            singleLine = true,
                            enabled = !state.connected && !state.busy && !macScanning,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (state.connected) {
                                Button(
                                    onClick = viewModel::disconnect,
                                    enabled = !state.busy && !macScanning,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("Déconnecter", textAlign = TextAlign.Center)
                                }
                            } else {
                                Button(
                                    onClick = { viewModel.connect(mac) },
                                    enabled = !state.busy && !macScanning && mac.isNotBlank(),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(
                                        if (state.busy) "Connexion…" else "Connecter",
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    val allGranted = requiredPermissions.all {
                                        ContextCompat.checkSelfPermission(context, it) ==
                                            PackageManager.PERMISSION_GRANTED
                                    }
                                    if (allGranted) {
                                        macPermissionDenied = false
                                        viewModel.discoverMac()
                                    } else {
                                        macPermissionLauncher.launch(requiredPermissions)
                                    }
                                },
                                enabled = !state.connected && !state.busy && !macScanning,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    if (macScanning) "Recherche…" else "MAC auto",
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                        Text(
                            text = when {
                                state.connected -> "État : connecté"
                                state.busy -> "État : connexion en cours"
                                else -> "État : déconnecté"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        state.message?.let { message ->
                            Text(message, style = MaterialTheme.typography.bodySmall)
                        }
                        if (macPermissionDenied) {
                            Text(
                                "Permissions Bluetooth et localisation requises pour rechercher le dongle OBD.",
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        macMessage?.let { message ->
                            Text(message, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("Requête manuelle UDS 0x22", style = MaterialTheme.typography.titleMedium)
                        ExposedDropdownMenuBox(
                            expanded = ecuMenuExpanded,
                            onExpandedChange = {
                                if (!state.busy) ecuMenuExpanded = !ecuMenuExpanded
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            OutlinedTextField(
                                value = selectedEcu.displayLabel,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("ECU (hex)") },
                                trailingIcon = {
                                    ExposedDropdownMenuDefaults.TrailingIcon(
                                        expanded = ecuMenuExpanded,
                                    )
                                },
                                enabled = !state.busy,
                                modifier = Modifier
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                    .fillMaxWidth(),
                            )
                            ExposedDropdownMenu(
                                expanded = ecuMenuExpanded,
                                onDismissRequest = { ecuMenuExpanded = false },
                            ) {
                                ObdCaptureFormatting.ecuOptions.forEach { option ->
                                    DropdownMenuItem(
                                        text = { Text(option.displayLabel) },
                                        onClick = {
                                            selectedEcu = option
                                            ecuMenuExpanded = false
                                        },
                                    )
                                }
                            }
                        }
                        OutlinedTextField(
                            value = selectedEcu.name,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Nom") },
                            singleLine = true,
                            enabled = !state.busy,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = didInput,
                            onValueChange = { didInput = it },
                            label = { Text("DID (hex)") },
                            singleLine = true,
                            enabled = !state.busy,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Button(
                            onClick = { viewModel.queryManual(selectedEcu.ecu.code, didInput) },
                            enabled = state.connected && !state.busy,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Lire UDS 0x22", textAlign = TextAlign.Center)
                        }
                        Text(
                            "Requêtes UDS 0x22 uniquement. Les DIDs exclus et le VIN sont " +
                                "bloqués avant affichage et export.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("Journal brut (mémoire uniquement)", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${visibleLogs.size} événement(s) en mémoire",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = {
                                    val export = viewModel.buildCsvExport() ?: return@Button
                                    pendingExport = export
                                    filePickerActive = true
                                    exportLauncher.launch(export.fileName)
                                },
                                enabled = visibleLogs.isNotEmpty(),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Exporter CSV", textAlign = TextAlign.Center)
                            }
                            OutlinedButton(
                                onClick = viewModel::clearLog,
                                enabled = visibleLogs.isNotEmpty(),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Vider", textAlign = TextAlign.Center)
                            }
                        }
                    }
                }
            }

            if (visibleLogs.isEmpty()) {
                item {
                    Text(
                        "Aucun événement. Connectez le dongle puis lancez une requête UDS 0x22.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(visibleLogs.asReversed(), key = { it.id }) { entry ->
                    LogEntryCard(entry)
                }
            }
        }
    }
}

@Composable
private fun LogEntryCard(entry: ObdCaptureLogEntry) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            val timestamp = remember(entry.timestampMillis) {
                DateTimeFormatter.ofPattern("HH:mm:ss.SSS").format(
                    Instant.ofEpochMilli(entry.timestampMillis).atZone(ZoneId.systemDefault()),
                )
            }
            Text(
                "$timestamp · ${eventLabel(entry.event)} · ${resultLabel(entry.result)}",
                style = MaterialTheme.typography.labelMedium,
            )
            val details = buildList {
                entry.ecuAddress?.let { address ->
                    val name = entry.ecuName ?: ObdCaptureFormatting.ecuName(address)
                    add("ECU ${ObdCaptureFormatting.formatEcuAddress(address)} ($name)")
                }
                entry.did?.let { did -> add("DID ${ObdCaptureFormatting.hex4(did)}") }
                if (!entry.request.isNullOrBlank()) add("TX ${entry.request}")
                if (!entry.sentFrame.isNullOrBlank()) add("Trame envoyée ${entry.sentFrame}")
                if (!entry.receivedFrame.isNullOrBlank()) add("RX ${entry.receivedFrame}")
                entry.durationMs?.let { add("Durée ${it} ms") }
                entry.nrc?.let { nrc -> add("NRC 0x${ObdCaptureFormatting.hex2(nrc)}") }
                if (!entry.message.isNullOrBlank()) add(entry.message)
            }
            if (details.isNotEmpty()) {
                Text(
                    details.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

private fun eventLabel(event: ObdCaptureEvent): String = when (event) {
    ObdCaptureEvent.CONNECTION -> "Connexion"
    ObdCaptureEvent.QUERY -> "Requête UDS 0x22"
    ObdCaptureEvent.ERROR -> "Erreur"
}

private fun resultLabel(result: String): String = when (result) {
    "connecte" -> "Connecté"
    "deconnecte" -> "Déconnecté"
    "reponse_positive" -> "Réponse positive"
    "reponse_negative" -> "Réponse négative"
    "aucune_reponse" -> "Aucune réponse"
    "timeout" -> "Timeout"
    "bloque" -> "Bloqué"
    "erreur" -> "Erreur"
    else -> result
}
