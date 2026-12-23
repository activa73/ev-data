package com.r5companion.ui.dashboard

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.r5companion.R
import com.r5companion.domain.model.ChargingStatus
import com.r5companion.domain.model.RenaultVcd
import com.r5companion.domain.model.TelemetrySnapshot
import com.r5companion.domain.model.TelemetrySource
import com.r5companion.domain.model.VehicleSpecs
import com.r5companion.service.TripRecordingService
import com.r5companion.ui.common.formatShortDateTime
import com.r5companion.ui.theme.R5Green
import com.r5companion.ui.theme.R5Red
import com.r5companion.ui.trips.TripHighlights
import com.r5companion.ui.trips.TripItem
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    onOpenTrips: () -> Unit,
    onOpenTrip: (String) -> Unit,
    onOpenCharges: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenVehicleDetails: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenNotice: () -> Unit,
    viewModel: DashboardViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lastTrip by viewModel.lastTrip.collectAsStateWithLifecycle()
    val pendingSyncCount by viewModel.pendingSyncCount.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val syncFailed by viewModel.syncFailed.collectAsStateWithLifecycle()
    val context = LocalContext.current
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

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Image(
                            painter = painterResource(R.drawable.ic_evdata_mark),
                            contentDescription = null,
                            modifier = Modifier.height(24.dp).width(48.dp),
                        )
                        Text("EV Data")
                        SyncStatusBadge(
                            pendingCount = pendingSyncCount,
                            isSyncing = isSyncing,
                            onClick = viewModel::syncNow,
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
            VehicleStatusCard(state.profile, state.telemetry)
            LastTripCard(
                lastTrip = lastTrip,
                onClick = lastTrip?.let { item ->
                    { onOpenTrip(item.trip.summary.id) }
                },
            )

            Button(onClick = onOpenTrips, modifier = Modifier.fillMaxWidth()) {
                Text("Journal des trajets")
            }
            Button(onClick = onOpenCharges, modifier = Modifier.fillMaxWidth()) {
                Text("Journal des recharges")
            }
            Button(onClick = onOpenStats, modifier = Modifier.fillMaxWidth()) {
                Text("Statistiques & bilans")
            }
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = { viewModel.refresh() },
                    enabled = !state.isRefreshing,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp),
                ) {
                    if (state.isRefreshing) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = LocalContentColor.current,
                            )
                            Text("Actualisation…", textAlign = TextAlign.Center)
                        }
                    } else {
                        Text("Actualiser maintenant", textAlign = TextAlign.Center)
                    }
                }
                Button(
                    onClick = onOpenVehicleDetails,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp),
                ) {
                    Text("Toutes les infos véhicule", textAlign = TextAlign.Center)
                }
            }
            if (state.refreshFailed) {
                Text(
                    text = "Actualisation impossible, dernière donnée conservée.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = onOpenSettings,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp),
                ) {
                    Text("Réglages", textAlign = TextAlign.Center)
                }
                Button(
                    onClick = onOpenNotice,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp),
                ) {
                    Text("Notice", textAlign = TextAlign.Center)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = {
                        if (ContextCompat.checkSelfPermission(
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
                    },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = R5Green,
                        contentColor = Color.White,
                    ),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp),
                ) {
                    Text(
                        text = "Démarrer un trajet (test)",
                        textAlign = TextAlign.Center,
                    )
                }
                Button(
                    onClick = {
                        val intent = Intent(context, TripRecordingService::class.java).apply {
                            action = TripRecordingService.ACTION_STOP
                        }
                        val stopped = runCatching { context.startService(intent) }.isSuccess
                        Toast.makeText(
                            context,
                            if (stopped) "Arrêt de l'enregistrement demandé" else "Aucun enregistrement en cours",
                            Toast.LENGTH_SHORT,
                        ).show()
                    },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = R5Red,
                        contentColor = Color.White,
                    ),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp),
                ) {
                    Text(
                        text = "Arrêter l'enregistrement",
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}
