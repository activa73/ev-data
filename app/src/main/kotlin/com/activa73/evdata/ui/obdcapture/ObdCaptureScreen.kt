package com.activa73.evdata.ui.obdcapture

import android.Manifest
import android.content.pm.PackageManager
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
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
import com.activa73.evdata.data.telemetry.obd.capture.ObdCaptureGpsExport
import com.activa73.evdata.data.telemetry.obd.capture.ObdCaptureLogEntry
import com.activa73.evdata.data.telemetry.obd.capture.ObdCaptureManager
import com.activa73.evdata.data.telemetry.obd.capture.sameParameterPeriodMs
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
    val microphoneRecording by viewModel.microphoneRecording.collectAsStateWithLifecycle()
    val microphoneMessage by viewModel.microphoneMessage.collectAsStateWithLifecycle()
    val gpsRecording by viewModel.gpsRecording.collectAsStateWithLifecycle()
    val gpsMessage by viewModel.gpsMessage.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var didInput by remember { mutableStateOf("02D2") }
    var selectedEcu by remember { mutableStateOf(ObdCaptureFormatting.ecuOptions.first()) }
    var ecuMenuExpanded by remember { mutableStateOf(false) }
    var pendingExport by remember { mutableStateOf<ObdCaptureCsvExport?>(null) }
    var pendingAudioExport by remember { mutableStateOf<ObdCaptureAudioExport?>(null) }
    var pendingGpsExport by remember { mutableStateOf<ObdCaptureGpsExport?>(null) }
    var pendingCsvFileName by remember { mutableStateOf<String?>(null) }
    var exportedAudioName by remember { mutableStateOf<String?>(null) }
    var exportedAudioOk by remember { mutableStateOf(false) }
    var exportedGpsName by remember { mutableStateOf<String?>(null) }
    var exportedGpsOk by remember { mutableStateOf(false) }
    var filePickerActive by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var ecuFilterCode by remember { mutableStateOf<String?>(null) }
    var ecuFilterMenuExpanded by remember { mutableStateOf(false) }
    var intervalInput by remember { mutableStateOf("80") }
    var cadenceExpanded by remember { mutableStateOf(false) }
    var recordMicrophone by remember { mutableStateOf(false) }
    var recordGps by remember { mutableStateOf(false) }

    val recordAudioPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            recordMicrophone = true
        } else {
            recordMicrophone = false
            scope.launch {
                snackbarHostState.showSnackbar(
                    "Permission microphone requise pour enregistrer l’audio.",
                )
            }
        }
    }

    val recordGpsPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            recordGps = true
        } else {
            recordGps = false
            scope.launch {
                snackbarHostState.showSnackbar(
                    "Permission de localisation requise pour enregistrer le GPS.",
                )
            }
        }
    }

    val toggleRecordMicrophone: (Boolean) -> Unit = { checked ->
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
                recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    val toggleRecordGps: (Boolean) -> Unit = { checked ->
        if (!checked) {
            recordGps = false
        } else {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                recordGps = true
            } else {
                recordGpsPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
            }
        }
    }

    LaunchedEffect(unlocked) {
        if (!unlocked) onClose()
    }

    LaunchedEffect(state.continuous) {
        if (state.continuous) cadenceExpanded = false
    }

    fun finalizeExportSnackbar() {
        val csv = pendingCsvFileName
        val audioName = exportedAudioName
        val audioOk = exportedAudioOk
        val gpsName = exportedGpsName
        val gpsOk = exportedGpsOk
        pendingCsvFileName = null
        pendingAudioExport = null
        pendingGpsExport = null
        exportedAudioName = null
        exportedAudioOk = false
        exportedGpsName = null
        exportedGpsOk = false
        filePickerActive = false
        val saved = buildList {
            csv?.let { add(it) }
            audioName?.takeIf { audioOk }?.let { add(it) }
            gpsName?.takeIf { gpsOk }?.let { add(it) }
        }
        val failed = buildList {
            audioName?.takeIf { !audioOk }?.let { add(it) }
            gpsName?.takeIf { !gpsOk }?.let { add(it) }
        }
        val message = when {
            saved.isEmpty() -> "Export annulé"
            failed.isEmpty() -> "Enregistré : ${saved.joinToString(", ")}"
            else -> "${saved.joinToString(", ")} · non exporté : ${failed.joinToString(", ")}"
        }
        scope.launch { snackbarHostState.showSnackbar(message) }
    }

    val gpsExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/gpx+xml"),
    ) { uri ->
        val gps = pendingGpsExport
        pendingGpsExport = null
        if (uri != null && gps != null) {
            scope.launch {
                val saved = withContext(Dispatchers.IO) {
                    runCatching {
                        val source = File(gps.sourcePath)
                        context.contentResolver.openOutputStream(uri)?.use { output ->
                            source.inputStream().use { input -> input.copyTo(output) }
                        } ?: error("Flux de sortie indisponible")
                    }.isSuccess
                }
                exportedGpsOk = saved
                finalizeExportSnackbar()
            }
        } else {
            exportedGpsOk = false
            finalizeExportSnackbar()
        }
    }

    val audioExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("audio/mp4"),
    ) { uri ->
        val audio = pendingAudioExport
        pendingAudioExport = null
        scope.launch {
            val saved = if (uri != null && audio != null) {
                withContext(Dispatchers.IO) {
                    runCatching {
                        val source = File(audio.sourcePath)
                        context.contentResolver.openOutputStream(uri)?.use { output ->
                            source.inputStream().use { input -> input.copyTo(output) }
                        } ?: error("Flux de sortie indisponible")
                    }.isSuccess
                }
            } else {
                false
            }
            exportedAudioOk = saved
            val gps = pendingGpsExport
            if (gps != null) {
                filePickerActive = true
                gpsExportLauncher.launch(gps.fileName)
            } else {
                finalizeExportSnackbar()
            }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri ->
        val export = pendingExport
        val audio = pendingAudioExport
        val gps = pendingGpsExport
        pendingExport = null
        if (uri != null && export != null) {
            pendingCsvFileName = export.fileName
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
                    pendingGpsExport = null
                    pendingCsvFileName = null
                    exportedAudioName = null
                    exportedAudioOk = false
                    exportedGpsName = null
                    exportedGpsOk = false
                    filePickerActive = false
                    snackbarHostState.showSnackbar("Échec de l’export CSV : ${export.fileName}")
                } else if (audio != null) {
                    pendingAudioExport = audio
                    filePickerActive = true
                    audioExportLauncher.launch(audio.fileName)
                } else if (gps != null) {
                    filePickerActive = true
                    gpsExportLauncher.launch(gps.fileName)
                } else {
                    finalizeExportSnackbar()
                }
            }
        } else {
            pendingAudioExport = null
            pendingGpsExport = null
            pendingCsvFileName = null
            exportedAudioName = null
            exportedAudioOk = false
            exportedGpsName = null
            exportedGpsOk = false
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
                    snackbarHostState.showSnackbar(
                        "Fichier importé : ${fileName ?: "CSV"}",
                    )
                } else {
                    snackbarHostState.showSnackbar(
                        "Import impossible : lecture du fichier",
                    )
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

    val launchExport: (ObdCaptureCsvExport, Boolean) -> Unit = { export, includeAttachments ->
        pendingExport = export
        pendingAudioExport = if (includeAttachments && recordMicrophone) {
            viewModel.buildAudioExport(export.fileName)
        } else {
            null
        }
        pendingGpsExport = if (includeAttachments && recordGps) {
            viewModel.buildGpsExport(export.fileName)
        } else {
            null
        }
        exportedAudioName = pendingAudioExport?.fileName
        exportedAudioOk = false
        exportedGpsName = pendingGpsExport?.fileName
        exportedGpsOk = false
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
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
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
                val statusLine = when {
                    state.busy -> "OBD : connexion en cours…"
                    state.connected -> "OBD : connecté"
                    configuredMac.isBlank() ->
                        "OBD : déconnecté — aucune MAC configurée dans Réglages avancés → OBD2"
                    !state.message.isNullOrBlank() ->
                        "OBD : déconnecté — ${state.message}"
                    else -> "OBD : déconnecté"
                }
                val statusContainerColor = when {
                    state.connected -> MaterialTheme.colorScheme.primaryContainer
                    state.busy -> MaterialTheme.colorScheme.surfaceVariant
                    else -> MaterialTheme.colorScheme.errorContainer
                }
                val statusContentColor = when {
                    state.connected -> MaterialTheme.colorScheme.onPrimaryContainer
                    state.busy -> MaterialTheme.colorScheme.onSurfaceVariant
                    else -> MaterialTheme.colorScheme.onErrorContainer
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(statusContainerColor, RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = statusLine,
                        style = MaterialTheme.typography.labelMedium,
                        color = statusContentColor,
                    )
                }
            }

            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("Cible de lecture", style = MaterialTheme.typography.titleMedium)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                val ecuFieldEnabled = !state.busy && !state.continuous
                                ExposedDropdownMenuBox(
                                    expanded = ecuMenuExpanded,
                                    onExpandedChange = {
                                        if (ecuFieldEnabled) {
                                            ecuMenuExpanded = !ecuMenuExpanded
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                            .fillMaxWidth()
                                            .height(40.dp)
                                            .border(
                                                width = 1.dp,
                                                color = if (ecuFieldEnabled) {
                                                    MaterialTheme.colorScheme.outline
                                                } else {
                                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.38f)
                                                },
                                                shape = RoundedCornerShape(4.dp),
                                            )
                                            .padding(horizontal = 12.dp),
                                        contentAlignment = Alignment.CenterStart,
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    "ECU ",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                                Text(
                                                    selectedEcu.displayLabel,
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    color = if (ecuFieldEnabled) {
                                                        MaterialTheme.colorScheme.onSurface
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                                                    },
                                                )
                                            }
                                            ExposedDropdownMenuDefaults.TrailingIcon(
                                                expanded = ecuMenuExpanded,
                                            )
                                        }
                                    }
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
                                                modifier = Modifier.height(36.dp),
                                                contentPadding = PaddingValues(
                                                    horizontal = 12.dp,
                                                    vertical = 0.dp,
                                                ),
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
                            Column(modifier = Modifier.weight(1f)) {
                                CompactTextField(
                                    value = didInput,
                                    onValueChange = { didInput = it },
                                    label = "DID ",
                                    enabled = !state.busy && !state.continuous,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                        val frameSummary = listOfNotNull(
                            state.manualSentFrame?.let { "TX $it" },
                            state.manualReceivedFrame?.let { "RX $it" },
                        ).joinToString(" · ")
                        if (frameSummary.isNotEmpty()) {
                            Text(
                                text = frameSummary,
                                style = MaterialTheme.typography.bodyMedium,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (state.manualSentFrame == null &&
                            state.manualReceivedFrame == null
                        ) {
                            state.manualResult?.let { result ->
                                Text(
                                    text = result,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.fillMaxWidth(),
                                )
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
                        Text("Requête simple", style = MaterialTheme.typography.titleMedium)
                        Button(
                            onClick = { viewModel.queryManual(selectedEcu.ecu.code, didInput) },
                            enabled = state.connected && !state.busy && !state.continuous,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Lecture simple", textAlign = TextAlign.Center)
                        }
                        ScrollableLogField(entries = visibleLogs.asReversed())
                        Button(
                            onClick = {
                                val export = viewModel.buildCsvExport() ?: return@Button
                                launchExport(export, false)
                            },
                            enabled = visibleLogs.isNotEmpty() && !state.continuous,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Enregistrer", textAlign = TextAlign.Center)
                        }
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

            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            "Requêtes continue",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        OutlinedButton(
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
                            val selectedCount = state.selectedParameterKeys.size
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "${state.parameters.size} paramètre(s)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Box(
                                    modifier = Modifier
                                        .background(
                                            color = if (selectedCount > 0) {
                                                MaterialTheme.colorScheme.primaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.surfaceVariant
                                            },
                                            shape = RoundedCornerShape(50),
                                        )
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Text(
                                        "$selectedCount sélectionné(s)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selectedCount > 0) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                }
                            }
                            val allSelected =
                                selectedCount == state.parameters.size &&
                                    state.parameters.isNotEmpty()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !state.continuous) {
                                        if (allSelected) {
                                            viewModel.clearParameterSelection()
                                        } else {
                                            viewModel.selectAllParameters()
                                        }
                                    },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = allSelected,
                                    onCheckedChange = { checked ->
                                        if (checked) {
                                            viewModel.selectAllParameters()
                                        } else {
                                            viewModel.clearParameterSelection()
                                        }
                                    },
                                    enabled = !state.continuous,
                                )
                                Text(
                                    "Tout sélectionner",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            CompactTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                label = "Rechercher ",
                                placeholder = "un paramètre",
                                modifier = Modifier.fillMaxWidth(),
                            )
                            ExposedDropdownMenuBox(
                                expanded = ecuFilterMenuExpanded,
                                onExpandedChange = {
                                    ecuFilterMenuExpanded = !ecuFilterMenuExpanded
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                        .fillMaxWidth()
                                        .height(40.dp)
                                        .border(
                                            width = 1.dp,
                                            color = MaterialTheme.colorScheme.outline,
                                            shape = RoundedCornerShape(4.dp),
                                        )
                                        .padding(horizontal = 12.dp),
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                "Filtrer ECU ",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            Text(
                                                ecuFilterCode ?: "Tous",
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                        }
                                        ExposedDropdownMenuDefaults.TrailingIcon(
                                            expanded = ecuFilterMenuExpanded,
                                        )
                                    }
                                }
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
                                        modifier = Modifier.height(36.dp),
                                        contentPadding = PaddingValues(
                                            horizontal = 12.dp,
                                            vertical = 0.dp,
                                        ),
                                    )
                                    ObdCaptureFormatting.ecuOptions.forEach { option ->
                                        DropdownMenuItem(
                                            text = { Text(option.displayLabel) },
                                            onClick = {
                                                ecuFilterCode = option.ecu.code
                                                ecuFilterMenuExpanded = false
                                            },
                                            modifier = Modifier.height(36.dp),
                                            contentPadding = PaddingValues(
                                                horizontal = 12.dp,
                                                vertical = 0.dp,
                                            ),
                                        )
                                    }
                                }
                            }
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 190.dp),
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
                                    itemsIndexed(
                                        items = filteredParameters,
                                        key = { _, parameter -> parameter.key },
                                    ) { index, parameter ->
                                        val selected = parameter.key in state.selectedParameterKeys
                                        val rowBackground = if (index % 2 == 1) {
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                        } else {
                                            Color.Transparent
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(rowBackground, RoundedCornerShape(4.dp))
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
                                            Text(
                                                "${parameter.ecu.code} ${parameter.didHex} - " +
                                                    parameter.name,
                                                style = MaterialTheme.typography.bodySmall,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                    }
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    val export = viewModel.buildSelectionCsvExport() ?: return@OutlinedButton
                                    launchExport(export, false)
                                },
                                enabled = state.selectedParameterKeys.isNotEmpty() && !state.continuous,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Enregistrer la liste", textAlign = TextAlign.Center)
                            }
                        }
                        Text(
                            "Lit en boucle en UDS 0x22, sans décodage (trame brute et valeur brute " +
                                "uniquement) : soit la cible ECU/DID définie en haut dans « Cible de " +
                                "lecture », soit les paramètres cochés après import CSV/CSP (les " +
                                "paramètres cochés sont prioritaires).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        val cadenceMs = intervalInput.toLongOrNull()
                        val cadenceTooLow = cadenceMs != null &&
                            cadenceMs < ObdCaptureManager.MIN_INTERVAL_MS
                        val cadenceValid = cadenceMs != null &&
                            cadenceMs >= ObdCaptureManager.MIN_INTERVAL_MS
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !state.continuous) {
                                    cadenceExpanded = !cadenceExpanded
                                },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "Cadence : ${intervalInput.ifBlank { "—" }} ms",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (cadenceTooLow) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                            )
                            Text(
                                if (cadenceExpanded) "Masquer" else "Modifier",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        if (cadenceExpanded) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Cadence", style = MaterialTheme.typography.bodyMedium)
                                OutlinedTextField(
                                    value = intervalInput,
                                    onValueChange = { input ->
                                        if (input.all { it.isDigit() } && input.length <= 6) {
                                            intervalInput = input
                                        }
                                    },
                                    singleLine = true,
                                    enabled = !state.continuous,
                                    isError = cadenceTooLow,
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Number,
                                    ),
                                    modifier = Modifier.width(104.dp),
                                )
                                Text("ms", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        if (cadenceTooLow) {
                            Text(
                                "Cadence minimale : ${ObdCaptureManager.MIN_INTERVAL_MS} ms.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                        val manualTargetActive = state.selectedParameterKeys.isEmpty() &&
                            ObdCaptureFormatting.parseDid(didInput) != null
                        val selectedParameterCount = state.selectedParameterKeys.size +
                            if (manualTargetActive) 1 else 0
                        val repeatPeriodMs = cadenceMs?.takeIf {
                            it >= ObdCaptureManager.MIN_INTERVAL_MS
                        }?.let {
                            sameParameterPeriodMs(it, selectedParameterCount)
                        }
                        if (repeatPeriodMs != null) {
                            val parametersLabel = when {
                                manualTargetActive -> "Cible de lecture"
                                selectedParameterCount > 1 ->
                                    "$selectedParameterCount paramètres sélectionnés"
                                else -> "1 paramètre sélectionné"
                            }
                            Text(
                                text = "$parametersLabel : 1 lecture du même paramètre toutes " +
                                    "les $repeatPeriodMs ms (minimum théorique).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable(enabled = !state.continuous) {
                                        toggleRecordMicrophone(!recordMicrophone)
                                    },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = recordMicrophone,
                                    onCheckedChange = toggleRecordMicrophone,
                                    enabled = !state.continuous,
                                )
                                Text(
                                    if (microphoneRecording) {
                                        "Capture audio (active)"
                                    } else {
                                        "Capture audio"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (microphoneRecording) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable(enabled = !state.continuous) {
                                        toggleRecordGps(!recordGps)
                                    },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = recordGps,
                                    onCheckedChange = toggleRecordGps,
                                    enabled = !state.continuous,
                                )
                                Text(
                                    if (gpsRecording) {
                                        "Capture GPS (active)"
                                    } else {
                                        "Capture GPS"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (gpsRecording) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                )
                            }
                        }
                        microphoneMessage?.let { message ->
                            Text(message, style = MaterialTheme.typography.bodySmall)
                        }
                        gpsMessage?.let { message ->
                            Text(message, style = MaterialTheme.typography.bodySmall)
                        }
                        if (state.continuous) {
                            Text(
                                text = "● Lecture continue en cours — ${state.intervalMs} ms",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Button(
                                onClick = viewModel::stopContinuous,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Arrêter la lecture continue", textAlign = TextAlign.Center)
                            }
                        } else {
                            Button(
                                onClick = {
                                    viewModel.startContinuous(
                                        rawIntervalMs = intervalInput,
                                        withMicrophone = recordMicrophone,
                                        withGps = recordGps,
                                        manualEcuCode = selectedEcu.ecu.code,
                                        manualDid = didInput,
                                    )
                                },
                                enabled = state.connected &&
                                    !state.busy &&
                                    cadenceValid &&
                                    (state.selectedParameterKeys.isNotEmpty() ||
                                        didInput.trim().isNotEmpty()),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Lecture continue", textAlign = TextAlign.Center)
                            }
                        }
                        state.message?.takeIf { it != "Connecté" }?.let { message ->
                            Text(message, style = MaterialTheme.typography.bodySmall)
                        }
                        Text(
                            "Durée d’acquisition : " +
                                "${formatAcquisitionDuration(state.seriesDurationMs)}, " +
                                "Nb samples = ${state.seriesCount}",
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
                            Text("Enregistrer", textAlign = TextAlign.Center)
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
                                            "${it.ecu.code} ${it.didHex} - ${it.name}"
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

        }
    }
}

private val LOG_FIELD_HEIGHT = 104.dp
private val LOG_ROW_HEIGHT = 52.dp

@Composable
private fun ScrollableLogField(
    entries: List<ObdCaptureLogEntry>,
    modifier: Modifier = Modifier,
) {
    val scrollState = rememberScrollState()
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(LOG_FIELD_HEIGHT)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outline,
                shape = RoundedCornerShape(4.dp),
            ),
    ) {
        if (entries.isEmpty()) {
            Text(
                text = "Aucune lecture",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.Center),
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(end = 12.dp),
            ) {
                entries.forEachIndexed { index, entry ->
                    LogEntryRow(entry)
                    if (index < entries.lastIndex) {
                        HorizontalDivider()
                    }
                }
            }
        }
        val maxScroll = scrollState.maxValue
        if (entries.isNotEmpty() && maxScroll in 1 until Int.MAX_VALUE) {
            BoxWithConstraints(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(vertical = 4.dp, horizontal = 2.dp)
                    .width(8.dp)
                    .fillMaxHeight()
                    .background(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        shape = RoundedCornerShape(4.dp),
                    ),
            ) {
                val density = LocalDensity.current
                val rawViewportPx = with(density) { maxHeight.toPx() }
                val viewportPx = if (rawViewportPx.isFinite() && rawViewportPx > 0f) {
                    rawViewportPx
                } else {
                    1f
                }
                val totalPx = viewportPx + maxScroll
                val thumbHeightPx = (viewportPx * (viewportPx / totalPx))
                    .takeIf { it.isFinite() }
                    ?.coerceIn(viewportPx * 0.15f, viewportPx)
                    ?: viewportPx
                val thumbTravelPx = (viewportPx - thumbHeightPx).coerceAtLeast(1f)
                val scrollFraction = (scrollState.value.toFloat() / maxScroll)
                    .coerceIn(0f, 1f)
                val thumbOffsetPx = (thumbTravelPx * scrollFraction)
                    .takeIf { it.isFinite() }
                    ?.coerceIn(0f, thumbTravelPx)
                    ?: 0f
                val dragState = rememberDraggableState { delta ->
                    val currentMax = scrollState.maxValue
                    if (currentMax > 0) {
                        val scrollDelta = delta * currentMax / thumbTravelPx
                        scrollState.dispatchRawDelta(scrollDelta)
                    }
                }
                Box(
                    modifier = Modifier
                        .width(8.dp)
                        .height(with(density) { thumbHeightPx.toDp() })
                        .offset { IntOffset(0, thumbOffsetPx.roundToInt()) }
                        .background(
                            color = MaterialTheme.colorScheme.primary,
                            shape = RoundedCornerShape(4.dp),
                        )
                        .draggable(
                            state = dragState,
                            orientation = Orientation.Vertical,
                        ),
                )
            }
        }
    }
}

@Composable
private fun CompactTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    placeholder: String? = null,
) {
    val contentColor = if (enabled) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
    }
    val borderColor = if (enabled) {
        MaterialTheme.colorScheme.outline
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.38f)
    }
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = contentColor),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        decorationBox = { innerTextField ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .border(1.dp, borderColor, RoundedCornerShape(4.dp))
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Box(modifier = Modifier.weight(1f)) {
                    if (value.isEmpty() && placeholder != null) {
                        Text(
                            text = placeholder,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        )
                    }
                    innerTextField()
                }
            }
        },
    )
}

@Composable
private fun LogEntryRow(entry: ObdCaptureLogEntry) {
    val timestamp = remember(entry.timestampMillis) {
        DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").format(
            Instant.ofEpochMilli(entry.timestampMillis).atZone(ZoneId.systemDefault()),
        )
    }
    val headline = remember(entry) {
        if (entry.event == ObdCaptureEvent.QUERY) {
            "$timestamp · ${resultLabel(entry.result)}"
        } else {
            "$timestamp · ${eventLabel(entry.event)} · ${resultLabel(entry.result)}"
        }
    }
    val details = remember(entry) {
        buildList {
            entry.ecuAddress?.let { address ->
                add("ECU ${ObdCaptureFormatting.formatEcuAddress(address)}")
            }
            entry.did?.let { did -> add("DID ${ObdCaptureFormatting.hex4(did)}") }
            val sent = entry.sentFrame?.takeIf { it.isNotBlank() } ?: entry.request
            if (!sent.isNullOrBlank()) {
                add("TX ${ObdCaptureFormatting.formatHexBytes(sent)}")
            }
            if (!entry.receivedFrame.isNullOrBlank()) {
                add("RX ${ObdCaptureFormatting.formatHexBytes(entry.receivedFrame)}")
            }
            entry.durationMs?.let { add("Durée ${it} ms") }
            entry.nrc?.let { nrc -> add("NRC 0x${ObdCaptureFormatting.hex2(nrc)}") }
            if (!entry.message.isNullOrBlank()) add(entry.message)
        }.joinToString(" · ")
    }
    val horizontalScroll = rememberScrollState()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(LOG_ROW_HEIGHT)
            .horizontalScroll(horizontalScroll)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = headline,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            softWrap = false,
        )
        if (details.isNotEmpty()) {
            Text(
                text = details,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

private fun formatAcquisitionDuration(durationMs: Long): String {
    val totalSeconds = (durationMs / 1_000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3_600L
    val minutes = (totalSeconds % 3_600L) / 60L
    val seconds = totalSeconds % 60L
    return String.format(Locale.ROOT, "%02d:%02d:%02d", hours, minutes, seconds)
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
