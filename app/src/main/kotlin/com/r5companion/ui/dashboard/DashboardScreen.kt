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

@Composable
private fun SyncStatusBadge(
    pendingCount: Int,
    isSyncing: Boolean,
    onClick: () -> Unit,
) {
    val pending = pendingCount > 0
    val label = syncBadgeLabel(pendingCount, isSyncing)
    val dotColor = if (pending) Color(0xFFF59E0B) else R5Green
    val canSync = pending && !isSyncing
    val description = if (canSync) {
        "Synchroniser maintenant : $label"
    } else {
        "État de synchronisation : $label"
    }
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .then(
                if (canSync) {
                    Modifier.clickable(onClick = onClick)
                } else {
                    Modifier
                },
            )
            .semantics {
                contentDescription = description
            },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (isSyncing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(10.dp),
                    strokeWidth = 1.5.dp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(dotColor),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun VehicleStatusCard(profile: VehicleSpecs?, telemetry: TelemetrySnapshot?) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val identity = telemetry?.details?.identity
            val vcd = RenaultVcd.parse(identity?.vcd)
            val realTitle = if (telemetry?.source == TelemetrySource.KAMEREON && identity != null) {
                val horsepower = profile?.maxTractionPowerKw
                    ?.let { (it * 1.35962).roundToInt().toString() + " ch" }
                listOfNotNull(
                    identity.model?.takeIf { it.isNotBlank() } ?: identity.brand,
                    horsepower,
                    vcd?.batteryCapacityKwh?.let { "%.0f kWh".format(it) },
                ).joinToString(" · ")
            } else {
                null
            }
            Text(
                text = realTitle ?: profile?.name ?: "Profil non chargé",
                style = MaterialTheme.typography.titleLarge,
            )

            val pct = telemetry?.batteryPct
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                DashboardMetricLine(
                    kind = DashboardIconKind.BATTERY,
                    text = pct?.let { "$it %" } ?: "—",
                )
                DashboardMetricLine(
                    kind = DashboardIconKind.RANGE,
                    text = telemetry?.rangeKm?.let { "%.0f km".format(it) } ?: "—",
                )
            }
            val charging = isCharging(telemetry)
            BatteryChargeBar(
                progress = (pct ?: 0) / 100f,
                charging = charging,
                modifier = Modifier.fillMaxWidth(),
            )
            if (charging) {
                Text(
                    text = chargingDetailsLine(telemetry).orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                )
            }
            Text(text = "Statut : ${statusLabel(telemetry)}")
            DashboardMetricLine(
                kind = DashboardIconKind.ODOMETER,
                text = "Kilométrage : ${telemetry?.odometerKm?.let { "%.0f km".format(it) } ?: "—"}",
            )
            Text(
                text = dashboardFreshnessLine(telemetry),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                textAlign = TextAlign.End,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private enum class DashboardIconKind { BATTERY, RANGE, ODOMETER }

@Composable
private fun DashboardMetricLine(kind: DashboardIconKind, text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        DashboardMetricIcon(kind)
        Text(text = text)
    }
}

@Composable
private fun DashboardMetricIcon(kind: DashboardIconKind) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    val description = when (kind) {
        DashboardIconKind.BATTERY -> "Batterie"
        DashboardIconKind.RANGE -> "Autonomie"
        DashboardIconKind.ODOMETER -> "Kilométrage"
    }
    Canvas(
        modifier = Modifier
            .size(18.dp)
            .semantics { contentDescription = description },
    ) {
        val stroke = 1.7.dp.toPx()
        when (kind) {
            DashboardIconKind.BATTERY -> {
                drawRoundRect(
                    color = color,
                    topLeft = Offset(1.5.dp.toPx(), 4.5.dp.toPx()),
                    size = Size(12.dp.toPx(), 9.dp.toPx()),
                    cornerRadius = CornerRadius(2.dp.toPx()),
                    style = Stroke(width = stroke),
                )
                drawRoundRect(
                    color = color.copy(alpha = 0.65f),
                    topLeft = Offset(3.5.dp.toPx(), 6.5.dp.toPx()),
                    size = Size(8.dp.toPx(), 5.dp.toPx()),
                    cornerRadius = CornerRadius(1.dp.toPx()),
                )
                drawLine(
                    color = color,
                    start = Offset(15.dp.toPx(), 7.5.dp.toPx()),
                    end = Offset(15.dp.toPx(), 10.5.dp.toPx()),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
            }
            DashboardIconKind.RANGE -> {
                val center = Offset(9.dp.toPx(), 11.dp.toPx())
                drawArc(
                    color = color,
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = Offset(2.5.dp.toPx(), 4.5.dp.toPx()),
                    size = Size(13.dp.toPx(), 13.dp.toPx()),
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
                drawLine(
                    color = color,
                    start = center,
                    end = Offset(12.5.dp.toPx(), 6.5.dp.toPx()),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
                drawCircle(color = color, radius = 1.4.dp.toPx(), center = center)
            }
            DashboardIconKind.ODOMETER -> {
                val path = Path().apply {
                    moveTo(3.5.dp.toPx(), 14.dp.toPx())
                    cubicTo(
                        3.5.dp.toPx(),
                        8.dp.toPx(),
                        14.5.dp.toPx(),
                        10.dp.toPx(),
                        14.5.dp.toPx(),
                        4.dp.toPx(),
                    )
                }
                drawPath(
                    path = path,
                    color = color,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
                drawCircle(
                    color = color,
                    radius = 2.dp.toPx(),
                    center = Offset(3.5.dp.toPx(), 14.dp.toPx()),
                )
                drawCircle(
                    color = color,
                    radius = 2.dp.toPx(),
                    center = Offset(14.5.dp.toPx(), 4.dp.toPx()),
                )
            }
        }
    }
}

private fun statusLabel(telemetry: TelemetrySnapshot?): String {
    if (telemetry == null) return "—"
    return when (telemetry.chargingStatus) {
        ChargingStatus.CHARGING -> "En charge"
        ChargingStatus.COMPLETE -> "Charge terminée"
        ChargingStatus.IDLE -> "Stationnée"
        ChargingStatus.UNKNOWN -> "Statut inconnu"
    }
}

@Composable
private fun LastTripCard(
    lastTrip: TripItem?,
    onClick: (() -> Unit)? = null,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text = "Dernier trajet", style = MaterialTheme.typography.titleMedium)
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
                ),
        ) {
            if (lastTrip == null) {
                Text(
                    text = "Aucun trajet enregistré.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(16.dp),
                )
            } else {
                val summary = lastTrip.trip.summary
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = formatShortDateTime(summary.startTime) +
                            if (summary.endTime == null) " · en cours" else "",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    TripHighlights(item = lastTrip)
                }
            }
        }
    }
}
