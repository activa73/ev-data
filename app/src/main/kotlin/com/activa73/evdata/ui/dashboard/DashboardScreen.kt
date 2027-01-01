package com.activa73.evdata.ui.dashboard

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.activa73.evdata.R
import com.activa73.evdata.domain.model.TelemetrySource
import com.activa73.evdata.service.TripRecordingService
import com.activa73.evdata.ui.theme.R5Green
import com.activa73.evdata.ui.theme.R5Red

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    onOpenTrip: (String) -> Unit,
    onOpenCharge: (String) -> Unit,
    onOpenVehicleDetails: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenNotice: () -> Unit,
    onOpenAutoDetectionSettings: () -> Unit,
    viewModel: DashboardViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val autoStartReady by viewModel.autoStartReady.collectAsStateWithLifecycle()
    val lastTrip by viewModel.lastTrip.collectAsStateWithLifecycle()
    val tripActive by viewModel.tripActive.collectAsStateWithLifecycle()
    val autoTripActive by viewModel.autoTripActive.collectAsStateWithLifecycle()
    val lastCharge by viewModel.lastCharge.collectAsStateWithLifecycle()
    val pendingSyncCount by viewModel.pendingSyncCount.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val syncFailed by viewModel.syncFailed.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LifecycleResumeEffect(Unit) {
        viewModel.refreshAutoStartStatus()
        onPauseOrDispose { }
    }
    val startRecordingNow: () -> Unit = {
        val intent = Intent(context, TripRecordingService::class.java).apply {
            action = TripRecordingService.ACTION_START
        }
        val started = runCatching { ContextCompat.startForegroundService(context, intent) }.isSuccess
        Toast.makeText(
            context,
            if (started) "Enregistrement du trajet démarré" else "Impossible de démarrer l'enregistrement",
            Toast.LENGTH_SHORT,
        ).show()
    }
    val stopRecordingNow: () -> Unit = {
        val intent = Intent(context, TripRecordingService::class.java).apply {
            action = TripRecordingService.ACTION_STOP
        }
        val stopped = runCatching { context.startService(intent) }.isSuccess
        Toast.makeText(
            context,
            if (stopped) "Arrêt de l'enregistrement demandé" else "Aucun enregistrement en cours",
            Toast.LENGTH_SHORT,
        ).show()
    }

    val permissionsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { granted ->
        val locationOk = granted[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED
        if (locationOk) {
            startRecordingNow()
        } else {
            Toast.makeText(
                context,
                "Permission de localisation requise",
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    // Demande unique des permissions nécessaires au démarrage automatique des trajets.
    val autoPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        viewModel.autoDetectBluetoothMac()
    }
    LaunchedEffect(Unit) {
        val required = buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_SCAN)
                add(Manifest.permission.BLUETOOTH_CONNECT)
            }
        }
        if (required.any {
                ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
            }
        ) {
            autoPermissionLauncher.launch(required.toTypedArray())
        }
        viewModel.autoDetectBluetoothMac()
    }
    LaunchedEffect(syncFailed) {
        if (syncFailed) {
            Toast.makeText(
                context,
                "Synchronisation impossible",
                Toast.LENGTH_SHORT,
            ).show()
            viewModel.clearSyncFailed()
        }
    }

    var showStartConfirm by remember { mutableStateOf(false) }
    val requestStartRecording: () -> Unit = {
        if (
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            startRecordingNow()
        } else {
            permissionsLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.POST_NOTIFICATIONS,
                ),
            )
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = "EV Data",
                            style = MaterialTheme.typography.titleLarge,
                        )
                        if (pendingSyncCount > 0 || isSyncing) {
                            SyncStatusBadge(
                                pendingCount = pendingSyncCount,
                                isSyncing = isSyncing,
                                onClick = viewModel::syncNow,
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.refresh() },
                        enabled = !state.isRefreshing,
                    ) {
                        if (state.isRefreshing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Actualiser",
                            )
                        }
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = "Réglages",
                        )
                    }
                    IconButton(onClick = onOpenNotice) {
                        Text(
                            text = "?",
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.semantics {
                                contentDescription = "Notice"
                            },
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            VehicleStatusCard(
                profile = state.profile,
                telemetry = state.telemetry,
                tripActive = tripActive,
                onClick = onOpenVehicleDetails,
            )
            if (!autoStartReady && state.telemetry?.source != TelemetrySource.MOCK) {
                Card(
                    onClick = onOpenAutoDetectionSettings,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "Démarrage automatique des trajets incomplet",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = "Touchez pour autoriser la localisation « à tout moment » " +
                                "et l'arrière-plan.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
            if (state.refreshFailed) {
                Text(
                    text = "Actualisation impossible, dernière donnée conservée.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Button(
                onClick = {
                    if (tripActive) {
                        stopRecordingNow()
                    } else {
                        showStartConfirm = true
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (tripActive) R5Red else R5Green,
                    contentColor = Color.White,
                ),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            ) {
                if (tripActive) {
                    Icon(
                        painter = painterResource(R.drawable.ic_trip_stop),
                        contentDescription = null,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = when {
                        autoTripActive -> "Arrêter le trajet auto"
                        tripActive -> "Arrêter le trajet"
                        else -> "Démarrer le trajet"
                    },
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            LastTripCard(
                lastTrip = lastTrip,
                onClick = lastTrip?.let { item ->
                    { onOpenTrip(item.trip.summary.id) }
                },
                onSyncClick = viewModel::syncNow,
                isSyncing = isSyncing,
            )
            LastChargeCard(
                lastCharge = lastCharge,
                targetSocPct = state.telemetry?.details?.evSettings?.socTargetPct,
                onClick = lastCharge?.let { item ->
                    { onOpenCharge(item.charge.id) }
                },
                onSyncClick = viewModel::syncNow,
                isSyncing = isSyncing,
            )
        }
    }

    if (showStartConfirm) {
        AlertDialog(
            onDismissRequest = { showStartConfirm = false },
            title = { Text("Démarrer un trajet ?") },
            text = {
                Text(
                    "L’enregistrement GPS démarre immédiatement. " +
                        "Utilise ce bouton uniquement pour un départ manuel.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showStartConfirm = false
                        requestStartRecording()
                    },
                ) {
                    Text("Démarrer")
                }
            },
            dismissButton = {
                TextButton(onClick = { showStartConfirm = false }) {
                    Text("Annuler")
                }
            },
        )
    }
}
