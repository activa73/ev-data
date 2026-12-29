package com.activa73.evdata.ui.obdcapture

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.activa73.evdata.data.telemetry.obd.ObdPrivacyPolicy
import com.activa73.evdata.data.telemetry.obd.capture.ObdCaptureAudioExport
import com.activa73.evdata.data.telemetry.obd.capture.ObdCaptureCsvExport
import com.activa73.evdata.data.telemetry.obd.capture.ObdCaptureEvent
import com.activa73.evdata.data.telemetry.obd.capture.ObdCaptureFormatting
import com.activa73.evdata.data.telemetry.obd.capture.ObdCaptureLogEntry
import com.activa73.evdata.data.telemetry.obd.capture.ObdCaptureManager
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
fun ObdCaptureScreen(
    onClose: () -> Unit,
    viewModel: ObdCaptureViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val unlocked by viewModel.unlocked.collectAsStateWithLifecycle()
    val configuredMac by viewModel.configuredMac.collectAsStateWithLifecycle()
    val macScanning by viewModel.macScanning.collectAsStateWithLifecycle()
    val macMessage by viewModel.macMessage.collectAsStateWithLifecycle()
    val microphoneRecording by viewModel.microphoneRecording.collectAsStateWithLifecycle()
    val microphoneMessage by viewModel.microphoneMessage.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var mac by remember { mutableStateOf("") }
    var didInput by remember { mutableStateOf("012C") }
    var selectedEcu by remember { mutableStateOf(ObdCaptureFormatting.ecuOptions.first()) }
    var ecuMenuExpanded by remember { mutableStateOf(false) }
    var macPermissionDenied by remember { mutableStateOf(false) }
    var pendingExport by remember { mutableStateOf<ObdCaptureCsvExport?>(null) }
    var pendingAudioExport by remember { mutableStateOf<ObdCaptureAudioExport?>(null) }
    var filePickerActive by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var ecuFilterCode by remember { mutableStateOf<String?>(null) }
    var ecuFilterMenuExpanded by remember { mutableStateOf(false) }
    var intervalInput by remember { mutableStateOf("200") }
    var recordMicrophone by remember { mutableStateOf(false) }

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
    val recordAudioPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            recordMicrophone = true
        } else {
            recordMicrophone = false
            Toast.makeText(
                context,
                "Permission microphone requise pour enregistrer l'audio.",
                Toast.LENGTH_SHORT,
            ).show()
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

    val audioExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("audio/mp4"),
    ) { uri ->
        val audio = pendingAudioExport
        pendingAudioExport = null
        if (uri != null && audio != null) {
            scope.launch {
                val saved = withContext(Dispatchers.IO) {
                    runCatching {
                        val source = File(audio.sourcePath)
                        context.contentResolver.openOutputStream(uri)?.use { output ->
                            source.inputStream().use { input -> input.copyTo(output) }
                        } ?: error("Flux de sortie indisponible")
                    }.isSuccess
                }
                filePickerActive = false
                Toast.makeText(
                    context,
                    if (saved) {
                        "Export CSV et audio enregistrés"
                    } else {
                        "Échec de l'export audio"
                    },
                    Toast.LENGTH_SHORT,
                ).show()
            }
        } else {
            filePickerActive = false
            Toast.makeText(
                context,
                "Export CSV enregistré, audio non exporté",
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri ->
        val export = pendingExport
        val audio = pendingAudioExport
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
                if (!saved) {
                    pendingAudioExport = null
                    filePickerActive = false
                    Toast.makeText(
                        context,
                        "Échec de l'export CSV",
                        Toast.LENGTH_SHORT,
                    ).show()
                } else if (audio != null) {
                    pendingAudioExport = audio
                    filePickerActive = true
                    audioExportLauncher.launch(audio.fileName)
                } else {
                    pendingAudioExport = null
                    filePickerActive = false
                    Toast.makeText(
                        context,
                        "Export CSV enregistré",
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        } else {
            pendingAudioExport = null
            filePickerActive = false
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        filePickerActive = false
        if (uri != null) {
            scope.launch {
                val imported = withContext(Dispatchers.IO) {
                    val fileName = runCatching {
                        context.contentResolver.query(
                            uri,
                            arrayOf(OpenableColumns.DISPLAY_NAME),
                            null,
                            null,
                            null,
                        )?.use { cursor ->
                            if (cursor.moveToFirst()) cursor.getString(0) else null
                        }
                    }.getOrNull()
                    val content = runCatching {
                        context.contentResolver.openInputStream(uri)
                            ?.bufferedReader(Charsets.UTF_8)
                            ?.use { it.readText() }
                            ?: error("Flux d'entrée indisponible")
                    }.getOrNull()
                    fileName to content
                }
                val (fileName, content) = imported
                if (content != null) {
                    viewModel.importParametersFile(fileName, content)
                } else {
                    Toast.makeText(
                        context,
                        "Lecture du fichier impossible",
                        Toast.LENGTH_SHORT,
                    ).show()
                }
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
    val filteredParameters = remember(state.parameters, searchQuery, ecuFilterCode) {
        val query = searchQuery.trim().lowercase(Locale.ROOT)
        state.parameters.filter { parameter ->
            (ecuFilterCode == null || parameter.ecu.code == ecuFilterCode) &&
                (
                    query.isEmpty() ||
                        parameter.name.lowercase(Locale.ROOT).contains(query) ||
                        parameter.didHex.lowercase(Locale.ROOT).contains(query) ||
                        parameter.ecu.code.lowercase(Locale.ROOT).contains(query)
                    )
        }
    }

    val launchExport: (ObdCaptureCsvExport, Boolean) -> Unit = { export, includeAudio ->
        pendingExport = export
        pendingAudioExport = if (includeAudio && recordMicrophone) {
            viewModel.buildAudioExport(export.fileName)
        } else {
            null
        }
        filePickerActive = true
        exportLauncher.launch(export.fileName)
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                ExposedDropdownMenuBox(
                                    expanded = ecuMenuExpanded,
                                    onExpandedChange = {
                                        if (!state.busy && !state.continuous) {
                                            ecuMenuExpanded = !ecuMenuExpanded
                                        }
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
                                        enabled = !state.busy && !state.continuous,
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
                                Text(
                                    text = selectedEcu.name,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                                )
                            }
                            OutlinedTextField(
                                value = didInput,
                                onValueChange = { didInput = it },
                                label = { Text("DID (hex)") },
                                singleLine = true,
                                enabled = !state.busy && !state.continuous,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Button(
                            onClick = { viewModel.queryManual(selectedEcu.ecu.code, didInput) },
                            enabled = state.connected && !state.busy && !state.continuous,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Lecture simple UDS 0x22", textAlign = TextAlign.Center)
                        }
                        Text(
                            "Requêtes UDS 0x22 uniquement. Les DIDs exclus et le VIN sont " +
                                "bloqués avant affichage et export.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(
                            onClick = {
                                val export = viewModel.buildCsvExport() ?: return@Button
                                launchExport(export, false)
                            },
                            enabled = visibleLogs.isNotEmpty() && !state.continuous,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Export datas", textAlign = TextAlign.Center)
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
                        Text(
                            "Paramètres importés (CSV 29 bits)",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            "Formats acceptés : .csv (pids-29bit.csv) et .csp (Car Scanner), détectés " +
                                "selon l'extension. Liste en mémoire uniquement, aucun envoi cloud. " +
                                "Les DIDs exclus et identifiants véhicule sont filtrés à l'import.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(
                            onClick = {
                                filePickerActive = true
                                importLauncher.launch(
                                    arrayOf(
                                        "text/csv",
                                        "text/comma-separated-values",
                                        "application/json",
                                        "text/plain",
                                        "*/*",
                                    ),
                                )
                            },
                            enabled = !state.continuous,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Importer CSV / CSP", textAlign = TextAlign.Center)
                        }
                        state.importMessage?.let { message ->
                            Text(message, style = MaterialTheme.typography.bodySmall)
                        }
                        if (state.parameters.isNotEmpty()) {
                            Text(
                                "${state.parameters.size} paramètre(s) · " +
                                    "${state.selectedParameterKeys.size} sélectionné(s)",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                label = { Text("Rechercher un paramètre") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            ExposedDropdownMenuBox(
                                expanded = ecuFilterMenuExpanded,
                                onExpandedChange = {
                                    ecuFilterMenuExpanded = !ecuFilterMenuExpanded
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                OutlinedTextField(
                                    value = ecuFilterCode ?: "Tous",
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text("Filtrer par ECU") },
                                    trailingIcon = {
                                        ExposedDropdownMenuDefaults.TrailingIcon(
                                            expanded = ecuFilterMenuExpanded,
                                        )
                                    },
                                    modifier = Modifier
                                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                        .fillMaxWidth(),
                                )
                                ExposedDropdownMenu(
                                    expanded = ecuFilterMenuExpanded,
                                    onDismissRequest = { ecuFilterMenuExpanded = false },
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Tous") },
                                        onClick = {
                                            ecuFilterCode = null
                                            ecuFilterMenuExpanded = false
                                        },
                                    )
                                    ObdCaptureFormatting.ecuOptions.forEach { option ->
                                        DropdownMenuItem(
                                            text = { Text(option.displayLabel) },
                                            onClick = {
                                                ecuFilterCode = option.ecu.code
                                                ecuFilterMenuExpanded = false
                                            },
                                        )
                                    }
                                }
                            }
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 380.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                if (filteredParameters.isEmpty()) {
                                    item {
                                        Text(
                                            "Aucun paramètre ne correspond au filtre.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                } else {
                                    items(filteredParameters, key = { it.key }) { parameter ->
                                        val selected = parameter.key in state.selectedParameterKeys
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable(enabled = !state.continuous) {
                                                    viewModel.toggleParameter(parameter.key)
                                                },
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Checkbox(
                                                checked = selected,
                                                onCheckedChange = {
                                                    viewModel.toggleParameter(parameter.key)
                                                },
                                                enabled = !state.continuous,
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    parameter.name,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    "${parameter.ecu.code} · ${parameter.didHex} · " +
                                                        parameter.status,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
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
                        Text(
                            "Lecture continue UDS 0x22",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            "Lit en boucle les paramètres sélectionnés, sans décodage : trame brute " +
                                "et valeur brute uniquement. Cadence minimale 200 ms.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedTextField(
                            value = intervalInput,
                            onValueChange = { input ->
                                if (input.all { it.isDigit() } && input.length <= 6) {
                                    intervalInput = input
                                }
                            },
                            label = { Text("Cadence (ms)") },
                            singleLine = true,
                            enabled = !state.continuous,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !state.continuous) {
                                    if (recordMicrophone) {
                                        recordMicrophone = false
                                    } else {
                                        val granted = ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.RECORD_AUDIO,
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (granted) {
                                            recordMicrophone = true
                                        } else {
                                            recordAudioPermissionLauncher.launch(
                                                Manifest.permission.RECORD_AUDIO,
                                            )
                                        }
                                    }
                                },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = recordMicrophone,
                                onCheckedChange = { checked ->
                                    if (!checked) {
                                        recordMicrophone = false
                                    } else {
                                        val granted = ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.RECORD_AUDIO,
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (granted) {
                                            recordMicrophone = true
                                        } else {
                                            recordAudioPermissionLauncher.launch(
                                                Manifest.permission.RECORD_AUDIO,
                                            )
                                        }
                                    }
                                },
                                enabled = !state.continuous,
                            )
                            Text(
                                if (microphoneRecording) {
                                    "Enregistrer le microphone (actif)"
                                } else {
                                    "Enregistrer le microphone"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (microphoneRecording) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                            )
                        }
                        microphoneMessage?.let { message ->
                            Text(message, style = MaterialTheme.typography.bodySmall)
                        }
                        if (state.continuous) {
                            Button(
                                onClick = viewModel::stopContinuous,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Arrêter la lecture continue", textAlign = TextAlign.Center)
                            }
                        } else {
                            Button(
                                onClick = {
                                    viewModel.startContinuous(intervalInput, recordMicrophone)
                                },
                                enabled = state.connected &&
                                    !state.busy &&
                                    state.selectedParameterKeys.isNotEmpty(),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Lecture continue UDS 0x22", textAlign = TextAlign.Center)
                            }
                        }
                        state.message?.let { message ->
                            Text(message, style = MaterialTheme.typography.bodySmall)
                        }
                        Text(
                            "${state.seriesCount} lecture(s) en série en mémoire",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        if (state.seriesTruncated) {
                            Text(
                                "Série limitée aux ${ObdCaptureManager.MAX_SERIES_ENTRIES} " +
                                    "dernières lectures.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                        Button(
                            onClick = {
                                val export = viewModel.buildSeriesCsvExport() ?: return@Button
                                launchExport(export, true)
                            },
                            enabled = state.seriesCount > 0 && !state.continuous,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Exporter série continue", textAlign = TextAlign.Center)
                        }
                        if (state.latestReadings.isNotEmpty()) {
                            Text(
                                "Dernières lectures",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            state.latestReadings.values.forEach { reading ->
                                val parameter = state.parameters.firstOrNull {
                                    it.key == reading.parameterKey
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 2.dp),
                                ) {
                                    Text(
                                        parameter?.let {
                                            "${it.name} (${it.ecu.code} ${it.didHex})"
                                        } ?: reading.parameterKey,
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                    Text(
                                        "Valeur brute : ${reading.rawValue.ifBlank { "—" }} · " +
                                            "Trame : ${reading.rawFrame}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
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
                        Text("Journal brut (mémoire uniquement)", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${visibleLogs.size} événement(s) en mémoire",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        OutlinedButton(
                            onClick = viewModel::clearLog,
                            enabled = visibleLogs.isNotEmpty(),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Vider", textAlign = TextAlign.Center)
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
