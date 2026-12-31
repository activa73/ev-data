package com.activa73.evdata.data.backup

import com.activa73.evdata.domain.model.HcTimeRange
import com.activa73.evdata.domain.model.VehicleSpecs
import kotlinx.serialization.Serializable

class BackupFormatException(message: String) : IllegalArgumentException(message)

@Serializable
data class BackupEnvelope(
    val schemaVersion: Int,
    val exportedAt: String,
    val appVersion: String,
    val trips: List<BackupTrip> = emptyList(),
    val charges: List<BackupCharge> = emptyList(),
    val chargeSamples: List<BackupChargeSample> = emptyList(),
    val chargingPlaces: List<BackupChargingPlace> = emptyList(),
    val settings: BackupSettings? = null,
)

@Serializable
data class BackupPoint(
    val sequence: Int,
    val latitude: Double,
    val longitude: Double,
    val speedKmh: Double,
    val altitudeMeters: Double?,
    val powerKw: Double?,
    val timestamp: String,
)

@Serializable
data class BackupTrip(
    val id: String,
    val vehicleProfileId: String,
    val vehicleProfileName: String,
    val batteryCapacityKwh: Double,
    val startTime: String,
    val endTime: String?,
    val distanceKm: Double,
    val durationSec: Long,
    val avgSpeedKmh: Double,
    val maxSpeedKmh: Double,
    val elevationGainM: Double,
    val elevationLossM: Double,
    val startBatteryPct: Int?,
    val endBatteryPct: Int?,
    val energyConsumedKwh: Double,
    val regeneratedKwh: Double,
    val avgBatteryTemperatureC: Double? = null,
    val avgCabinTemperatureC: Double? = null,
    val consumptionKwh100Km: Double?,
    val estimatedCostEur: Double?,
    val ecoScore: Int?,
    val category: String,
    val createdAt: String,
    val driverLabel: String?,
    val updatedAt: String,
    val deletedAt: String?,
    val duplicateOf: String?,
    val telemetrySource: String? = null,
    val points: List<BackupPoint> = emptyList(),
)

@Serializable
data class BackupCharge(
    val id: String,
    val vehicleProfileId: String,
    val vehicleProfileName: String,
    val batteryCapacityKwh: Double,
    val startTime: String,
    val endTime: String?,
    val locationType: String,
    val locationName: String?,
    val latitude: Double?,
    val longitude: Double?,
    val startBatteryPct: Int?,
    val endBatteryPct: Int?,
    val energyAddedKwh: Double?,
    val avgPowerKw: Double?,
    val costEur: Double?,
    val createdAt: String,
    val driverLabel: String?,
    val updatedAt: String,
    val deletedAt: String?,
    val duplicateOf: String?,
)

@Serializable
data class BackupChargeSample(
    val chargeId: String,
    val timestamp: String,
    val batteryPct: Int?,
    val powerKw: Double?,
)

@Serializable
data class BackupChargingPlace(
    val id: String,
    val name: String?,
    val latitude: Double,
    val longitude: Double,
    val locationType: String,
    val createdAt: String,
)

@Serializable
data class BackupSettings(
    val activeProfile: VehicleSpecs,
    val telemetrySource: String,
    val bluetoothMacAddress: String?,
    val tariffType: String,
    val tariffStandardEurPerKwh: Double,
    val tariffHcEurPerKwh: Double,
    val tariffHpEurPerKwh: Double,
    val hcRanges: List<HcTimeRange>,
    val thermalConsumptionL100: Double,
    val thermalFuelEurPerL: Double,
    val idleTimeoutMin: Long,
    val interfaceColor: String,
    val driverName: String,
    val notifyChargeComplete: Boolean = true,
    val notifyLowBattery: Boolean = true,
    val lowBatteryThresholdPct: Int = 20,
    val notifyPlugReminder: Boolean = true,
    val plugReminderHour: Int = 21,
    val plugReminderMinute: Int = 0,
    val homeLatitude: Double? = null,
    val homeLongitude: Double? = null,
    val obdEnabled: Boolean = false,
    val obdDeviceMacAddress: String? = null,
)

/** Codec JSON de sauvegarde, volontairement sans aucun secret (identifiants, jetons). */
object BackupCodec {
    const val CURRENT_SCHEMA_VERSION = 1

    private val json = kotlinx.serialization.json.Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    fun encode(envelope: BackupEnvelope): String = json.encodeToString(BackupEnvelope.serializer(), envelope)

    fun decode(raw: String): BackupEnvelope {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) throw BackupFormatException("Sauvegarde vide")
        val envelope = runCatching {
            json.decodeFromString(BackupEnvelope.serializer(), trimmed)
        }.getOrElse {
            throw BackupFormatException("Fichier de sauvegarde invalide")
        }
        if (envelope.schemaVersion < 1 || envelope.schemaVersion > CURRENT_SCHEMA_VERSION) {
            throw BackupFormatException(
                "Version de sauvegarde non supportée : ${envelope.schemaVersion}",
            )
        }
        return envelope
    }
}
