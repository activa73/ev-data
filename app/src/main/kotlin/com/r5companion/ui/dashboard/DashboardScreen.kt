package com.r5companion.ui.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.r5companion.domain.model.ChargingStatus
import com.r5companion.domain.model.RenaultVcd
import com.r5companion.domain.model.TelemetrySnapshot
import com.r5companion.domain.model.TelemetrySource
import com.r5companion.domain.model.VehicleSpecs
import kotlin.math.roundToInt
import com.r5companion.service.TripRecordingService

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    onOpenTrips: () -> Unit,
    onOpenCharges: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenVehicleDetails: () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: DashboardViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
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
    ) { }
    LaunchedEffect(Unit) {
        val required = buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (required.any {
                ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
            }
        ) {
            autoPermissionLauncher.launch(required.toTypedArray())
        }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("R5 Connect") }) },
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
            Button(onClick = onOpenVehicleDetails, modifier = Modifier.fillMaxWidth()) {
                Text("Toutes les infos véhicule")
            }
            LastTripCard()

            Button(onClick = onOpenTrips, modifier = Modifier.fillMaxWidth()) {
                Text("Journal des trajets")
            }
            Button(onClick = onOpenCharges, modifier = Modifier.fillMaxWidth()) {
                Text("Journal des recharges")
            }
            Button(onClick = onOpenStats, modifier = Modifier.fillMaxWidth()) {
                Text("Statistiques & bilans")
            }
            Button(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) {
                Text("Réglages")
            }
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
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Démarrer un trajet (test)")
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
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Arrêter l'enregistrement")
            }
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
                    vcd?.modelYearToken,
                ).joinToString(" · ")
            } else {
                null
            }
            Text(
                text = realTitle ?: profile?.name ?: "Profil non chargé",
                style = MaterialTheme.typography.titleLarge,
            )

            val pct = telemetry?.batteryPct
            Text(text = "Batterie : ${pct?.let { "$it %" } ?: "—"}")
            LinearProgressIndicator(
                progress = { (pct ?: 0) / 100f },
                modifier = Modifier.fillMaxWidth(),
            )

            Text(text = "Autonomie : ${telemetry?.rangeKm?.let { "%.0f km".format(it) } ?: "—"}")
            Text(text = "Kilométrage : ${telemetry?.odometerKm?.let { "%.0f km".format(it) } ?: "—"}")
            Text(text = "Statut : ${statusLabel(telemetry)}")
            Text(text = "Source : ${telemetry?.source?.name ?: "—"}")
            Text(text = "Horodatage : ${telemetry?.timestamp?.toString()?.take(19)?.replace('T', ' ') ?: "—"}")
        }
    }
}

private fun statusLabel(telemetry: TelemetrySnapshot?): String {
    if (telemetry == null) return "—"
    return when (telemetry.chargingStatus) {
        ChargingStatus.CHARGING ->
            "En charge${telemetry.chargingPowerKw?.let { " · %.0f kW".format(it) } ?: ""}"
        ChargingStatus.COMPLETE -> "Charge terminée"
        ChargingStatus.IDLE -> "Stationnée"
        ChargingStatus.UNKNOWN -> "Statut inconnu"
    }
}

@Composable
private fun LastTripCard() {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(text = "Dernier trajet", style = MaterialTheme.typography.titleMedium)
            Text(
                text = "Aucun trajet enregistré (journal GPS prévu à l'étape 2).",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}
