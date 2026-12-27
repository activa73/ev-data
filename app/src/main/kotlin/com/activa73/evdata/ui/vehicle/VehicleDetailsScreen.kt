package com.activa73.evdata.ui.vehicle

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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.activa73.evdata.domain.model.BatteryTelemetry
import com.activa73.evdata.domain.model.ChargingStatus
import com.activa73.evdata.domain.model.ClimateTelemetry
import com.activa73.evdata.domain.model.EvProgramTelemetry
import com.activa73.evdata.domain.model.EvSettingsTelemetry
import com.activa73.evdata.domain.model.HvacStatus
import com.activa73.evdata.domain.model.LocationTelemetry
import com.activa73.evdata.domain.model.RenaultVcd
import com.activa73.evdata.domain.model.TelemetrySnapshot
import com.activa73.evdata.domain.model.TelemetrySource
import com.activa73.evdata.domain.model.VehicleContractTelemetry
import com.activa73.evdata.domain.model.VehicleIdentityTelemetry
import com.activa73.evdata.domain.model.VehicleTelemetryDetails
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VehicleDetailsScreen(
    onBack: () -> Unit,
    viewModel: VehicleDetailsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snapshot = state.telemetry
    val details = snapshot?.details

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Infos véhicule") },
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
            if (snapshot == null) {
                Text("Chargement des informations véhicule…")
                return@Column
            }

            if (snapshot.source != TelemetrySource.KAMEREON) {
                Text(
                    "Source active : ${snapshot.source.name}. Les détails Kamereon ne sont " +
                        "disponibles qu'avec la source Renault Kamereon.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            SummaryCard(snapshot, details)
            details?.identity?.let { identity ->
                IdentityCard(identity)
                if (!identity.vcd.isNullOrBlank()) VcdCard(identity)
            }
            BatteryCard(snapshot, details?.battery)
            details?.evSettings?.let { EvSettingsCard(it) }
            ClimateCard(snapshot, details?.climate)
            details?.location?.let { LocationCard(it) }
            if (!details?.contracts.isNullOrEmpty()) {
                ContractsCard(details.contracts)
            }
        }
    }
}

@Composable
private fun InfoCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String?) {
    if (value.isNullOrBlank()) return
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun SummaryCard(
    snapshot: TelemetrySnapshot,
    details: VehicleTelemetryDetails?,
) {
    val identity = details?.identity
    val vcd = RenaultVcd.parse(identity?.vcd)
    val vehicleLabel = (identity?.model?.takeIf { it.isNotBlank() } ?: identity?.brand)
        ?.takeIf { it.isNotBlank() }
    InfoCard("Résumé") {
        InfoRow("Véhicule (Kamereon)", vehicleLabel)
        InfoRow(
            "Batterie réelle (VCD)",
            vcd?.batteryCapacityKwh?.let { capacity ->
                "%.0f kWh · %s".format(capacity, vcd.batteryToken ?: "VCD")
            },
        )
        InfoRow("Source", snapshot.source.name)
        InfoRow("Kilométrage", snapshot.odometerKm?.let { formatKm(it) })
        InfoRow("Dernière mise à jour véhicule", formatInstant(details?.cockpitUpdatedAt))
        InfoRow("Dernière télémétrie", formatInstant(snapshot.timestamp))
        InfoRow("Dernière synchronisation complète", formatInstant(details?.syncedAt))
    }
}

@Composable
private fun IdentityCard(identity: VehicleIdentityTelemetry) {
    InfoCard("Véhicule") {
        InfoRow("Marque", identity.brand)
        InfoRow("Modèle", identity.model)
        InfoRow("Code modèle", identity.modelCode)
        InfoRow("Version", identity.version)
        InfoRow("Immatriculation", identity.registrationNumber)
        InfoRow("VIN", identity.vin)
        InfoRow("Énergie", identity.energy)
        InfoRow("Code énergie", identity.energyCode)
        InfoRow("Type énergie moteur", identity.engineEnergyType)
        InfoRow("Type de batterie", identity.batteryType)
        InfoRow("Batterie", identity.battery)
        InfoRow("Motorisation", listOfNotNull(identity.engineType, identity.engineRatio).joinToString(" · "))
        InfoRow("Boîte / réducteur", identity.gearbox)
        InfoRow("Carrosserie", identity.bodyType)
        InfoRow("Direction", identity.steeringSide)
        InfoRow("Radio / multimédia", identity.radioType)
        InfoRow("Code radio", identity.radioCode)
        InfoRow("TCU", identity.tcu)
        InfoRow("Famille", identity.family)
        InfoRow("Pays de livraison", identity.deliveryCountry)
        InfoRow("Pays d'immatriculation", identity.registrationCountry)
        InfoRow("Zone de livraison", identity.geographicalDeliveryArea)
        InfoRow("1re mise en circulation", identity.firstRegistrationDate)
        InfoRow("Date d'immatriculation", identity.registrationDate)
        InfoRow("Date de fabrication", identity.manufacturingDate)
        InfoRow("Date de livraison", identity.deliveryDate)
        InfoRow("Date de vente", identity.passToSalesDate)
        InfoRow("Années de maintenance", identity.yearsOfMaintenance?.let { "$it ans" })
        InfoRow("Technologie de connectivité", identity.connectivityTechnology)
        InfoRow("Easy Connect Store", yesNo(identity.easyConnectStore))
        InfoRow("Électrique", yesNo(identity.electrical))
        InfoRow("Abonnement Premium", yesNo(identity.premiumSubscribed))
    }
}

@Composable
private fun VcdCard(identity: VehicleIdentityTelemetry) {
    val vcd = RenaultVcd.parse(identity.vcd) ?: return
    InfoCard("Données constructeur (VCD)") {
        InfoRow(
            "Batterie réelle",
            vcd.batteryCapacityKwh?.let { capacity ->
                "%.0f kWh · %s".format(capacity, vcd.batteryToken ?: "VCD")
            },
        )
        InfoRow("Énergie (VCD)", vcd.energyToken)
        InfoRow("Réducteur (VCD)", vcd.reducerToken)
        InfoRow("Conduite (VCD)", vcd.steeringToken)
        InfoRow("Transmission (VCD)", vcd.drivetrainToken)
        InfoRow("Millésime (VCD)", vcd.modelYearToken)
        InfoRow("Code modèle", identity.modelCode)
        InfoRow("Batterie", identity.battery)
        InfoRow("Code VCD brut", vcd.raw)
    }
}

@Composable
private fun BatteryCard(snapshot: TelemetrySnapshot, battery: BatteryTelemetry?) {
    InfoCard("Batterie & charge") {
        val level = battery?.levelPct ?: snapshot.batteryPct
        InfoRow("Niveau de batterie", level?.let { "$it %" })
        val autonomy = battery?.autonomyKm ?: snapshot.rangeKm
        InfoRow("Autonomie", autonomy?.let { formatKm(it) })
        InfoRow(
            "Statut de charge",
            chargingStatusLabel(battery?.chargingStatusRaw, snapshot.chargingStatus),
        )
        InfoRow("Branchement", plugStatusLabel(battery?.plugStatus))
        val power = battery?.chargingPowerKw ?: snapshot.chargingPowerKw
        InfoRow("Puissance de charge", power?.let { "%.1f kW".format(it) })
        InfoRow(
            "Temps de charge restant",
            battery?.chargingRemainingTimeMin?.let { formatDuration(it) },
        )
        InfoRow("Température batterie", battery?.temperatureC?.let { "%.1f °C".format(it) })
        battery?.capacityKwh?.takeIf { it > 0.0 }?.let {
            InfoRow("Capacité batterie", "%.1f kWh".format(it))
        }
        battery?.availableEnergyKwh?.takeIf { it > 0.0 }?.let {
            InfoRow("Énergie disponible", "%.1f kWh".format(it))
        }
        InfoRow(
            "V2L",
            battery?.v2lStatusDisplay?.let { if (it == 0) "Inactif (0)" else "Code $it" },
        )
        InfoRow("Mise à jour batterie", formatInstant(battery?.updatedAt))
        InfoRow("Mise à jour statut charge", formatInstant(battery?.chargingStatusUpdatedAt))
        InfoRow("Mise à jour temps restant", formatInstant(battery?.chargingRemainingUpdatedAt))
    }
}

@Composable
private fun EvSettingsCard(settings: EvSettingsTelemetry) {
    InfoCard("Charge programmée & préconditionnement") {
        InfoRow("Mode de charge", chargeModeLabel(settings.chargeMode))
        InfoRow("Début de charge programmée", settings.chargeTimeStart)
        InfoRow("Durée de charge", settings.chargeDurationMin?.let { formatDurationLong(it) })
        InfoRow("Charge déléguée", yesNo(settings.delegatedActivated))
        InfoRow(
            "Température de préconditionnement",
            settings.preconditioningTemperatureC?.let { "%.1f °C".format(it) },
        )
        InfoRow(
            "Volant chauffant (préconditionnement)",
            yesNo(settings.preconditioningHeatedSteeringWheel),
        )
        InfoRow("Siège gauche chauffant (préconditionnement)", yesNo(settings.preconditioningHeatedLeftSeat))
        InfoRow("Siège droit chauffant (préconditionnement)", yesNo(settings.preconditioningHeatedRightSeat))
        if (settings.programs.isNotEmpty()) {
            InfoRow("Programmes", settings.programs.size.toString())
            settings.programs.forEachIndexed { index, program ->
                InfoRow("Programme ${index + 1}", programLabel(program))
            }
        } else {
            InfoRow("Programmes", "Aucun")
        }
        InfoRow("Seuil SOC minimum", settings.socMinPct?.let { "$it %" })
        InfoRow("SOC cible", settings.socTargetPct?.let { "$it %" })
        InfoRow("Mise à jour réglages EV", formatInstant(settings.settingsUpdatedAt))
        InfoRow("Mise à jour seuils énergie", formatInstant(settings.socLevelsUpdatedAt))
    }
}

@Composable
private fun ClimateCard(snapshot: TelemetrySnapshot, climate: ClimateTelemetry?) {
    InfoCard("Climatisation / habitacle") {
        val status = climate?.status ?: snapshot.hvacStatus
        InfoRow("État", hvacLabel(status))
        InfoRow("Température intérieure", climate?.internalTemperatureC?.let { "%.1f °C".format(it) })
        InfoRow("Seuil SOC climatisation", climate?.socThresholdPct?.let { "%.1f %%".format(it) })
        InfoRow("Mise à jour", formatInstant(climate?.updatedAt))
    }
}

@Composable
private fun LocationCard(location: LocationTelemetry) {
    InfoCard("Localisation") {
        InfoRow("Latitude", location.latitude?.let { "%.6f".format(it) })
        InfoRow("Longitude", location.longitude?.let { "%.6f".format(it) })
        InfoRow("Mise à jour", formatInstant(location.updatedAt))
    }
}

@Composable
private fun ContractsCard(contracts: List<VehicleContractTelemetry>) {
    InfoCard("Contrats, services & garanties (${contracts.size})") {
        contracts.forEachIndexed { index, contract ->
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (index > 0) Text("—", color = MaterialTheme.colorScheme.onSurfaceVariant)
                InfoRow("Description", contract.description ?: contract.code)
                InfoRow("Type", contractTypeLabel(contract.type))
                InfoRow(
                    "Statut",
                    listOfNotNull(contract.statusLabel, contract.status).distinct().joinToString(" · "),
                )
                InfoRow(
                    "Période",
                    listOfNotNull(contract.startDate, contract.endDate).joinToString(" → "),
                )
                InfoRow("Durée", contract.durationMonths?.let { "$it mois" })
                val mileage = contract.conditions
                    .mapNotNull { condition ->
                        when {
                            condition.unlimitedMileage == true -> "Illimité"
                            condition.maximumMileageKm != null && condition.maximumMileageKm > 0 ->
                                "${formatKm(condition.maximumMileageKm.toDouble())} max"
                            else -> null
                        }
                    }
                    .distinct()
                    .joinToString(" · ")
                InfoRow("Kilométrage", mileage.takeIf { it.isNotBlank() })
                InfoRow("Connectivité", contract.connectivityType)
                InfoRow("Gestionnaire", contract.manager)
                InfoRow("Option commerciale", contract.salesOption)
                InfoRow(
                    "Prix",
                    contract.price?.let { price ->
                        listOfNotNull(price, contract.currency).joinToString(" ")
                    },
                )
                InfoRow("Code", contract.code)
            }
        }
    }
}

private fun formatInstant(instant: Instant?): String? {
    if (instant == null) return null
    val local = instant.toLocalDateTime(TimeZone.currentSystemDefault())
    val time = local.time.toString().take(5)
    return "${local.date} $time"
}

private fun formatKm(value: Double): String = "%.0f km".format(value)

private fun yesNo(value: Boolean?): String? = when (value) {
    true -> "Oui"
    false -> "Non"
    null -> null
}

private fun formatDuration(minutes: Int): String = when {
    minutes <= 0 -> "0 min"
    minutes >= 60 -> "${minutes / 60} h ${minutes % 60}".trim()
    else -> "$minutes min"
}

private fun formatDurationLong(minutes: Int): String {
    val hours = minutes / 60
    val remaining = minutes % 60
    return when {
        hours > 0 && remaining > 0 -> "$hours h $remaining min ($minutes min)"
        hours > 0 -> "$hours h ($minutes min)"
        else -> "$minutes min"
    }
}

private fun chargingStatusLabel(raw: Double?, mapped: ChargingStatus): String? = when (raw) {
    0.0 -> "Pas en charge (stationnée)"
    0.1 -> "En attente de charge programmée"
    0.2 -> "Charge terminée"
    0.3 -> "En attente de courant"
    0.4 -> "Trappe de charge ouverte"
    1.0 -> "Charge en cours"
    -1.0 -> "Erreur de charge"
    -1.1 -> "Indisponible"
    -1.3 -> "V2G en attente"
    -1.4 -> "V2L branché"
    -1.5 -> "Décharge V2G"
    -1.6 -> "Charge V2G normale"
    null -> when (mapped) {
        ChargingStatus.CHARGING -> "Charge en cours"
        ChargingStatus.COMPLETE -> "Charge terminée"
        ChargingStatus.IDLE -> "Pas en charge (stationnée)"
        ChargingStatus.UNKNOWN -> null
    }
    else -> "Code $raw"
}

private fun plugStatusLabel(status: Int?): String? = when (status) {
    0 -> "Débranché"
    1 -> "Branché"
    -1 -> "Erreur de prise"
    null -> null
    else -> "Code $status"
}

private fun chargeModeLabel(mode: String?): String? = when (mode?.uppercase()) {
    "SCHEDULED" -> "Programmée"
    "ALWAYS" -> "Immédiate / toujours"
    "DELAYED" -> "Différée"
    null -> null
    else -> mode
}

private fun hvacLabel(status: HvacStatus): String = when (status) {
    HvacStatus.ON -> "Allumée"
    HvacStatus.OFF -> "Éteinte"
    HvacStatus.UNKNOWN -> "Inconnue"
}

private fun contractTypeLabel(type: String?): String? = when (type?.uppercase()) {
    "CONNECTED_SERVICES" -> "Service connecté"
    "WARRANTY" -> "Garantie"
    null -> null
    else -> type
}

private fun programLabel(program: EvProgramTelemetry): String {
    val type = when (program.type?.uppercase()) {
        "CHARGE" -> "Charge"
        "PRECONDITIONING" -> "Préconditionnement"
        "CHARGE_AND_PRECONDITIONING" -> "Charge + préconditionnement"
        null -> "Programme"
        else -> program.type
    }
    val days = listOf(
        "Lun" to program.monday,
        "Mar" to program.tuesday,
        "Mer" to program.wednesday,
        "Jeu" to program.thursday,
        "Ven" to program.friday,
        "Sam" to program.saturday,
        "Dim" to program.sunday,
    ).filter { it.second == true }.joinToString(", ") { it.first }
    val status = when (program.activationStatus) {
        true -> "actif"
        false -> "inactif"
        null -> null
    }
    return listOfNotNull(
        type,
        program.departureTime?.let { "départ $it" },
        days.takeIf { it.isNotBlank() },
        status,
    ).joinToString(" · ")
}
