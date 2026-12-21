package com.r5companion.data.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.r5companion.domain.model.Charge
import com.r5companion.domain.model.ChargingStatus
import com.r5companion.domain.repository.ChargeRepository
import com.r5companion.domain.repository.SettingsRepository
import com.r5companion.domain.repository.TelemetryRepository
import com.r5companion.domain.usecase.ComputeChargeCostUseCase
import kotlinx.coroutines.flow.first
import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import java.util.UUID
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Détecte passage en charge / fin de charge et enregistre localement (isSynced = false). */
class ChargeDetectionWorker(
    context: Context,
    params: WorkerParameters,
    private val telemetryRepository: TelemetryRepository,
    private val settingsRepository: SettingsRepository,
    private val chargeRepository: ChargeRepository,
    private val costUseCase: ComputeChargeCostUseCase,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): androidx.work.ListenableWorker.Result = try {
        val telemetry = telemetryRepository.snapshot()
        val settings = settingsRepository.settings.first()
        val active = chargeRepository.findActive()

        when {
            telemetry.chargingStatus == ChargingStatus.CHARGING && active == null -> {
                val specs = settings.activeProfile
                chargeRepository.insertCharge(
                    Charge(
                        id = UUID.randomUUID().toString(),
                        vehicleProfileId = specs.id,
                        vehicleProfileName = specs.name,
                        batteryCapacityKwh = specs.batteryCapacityKwh,
                        startTime = telemetry.timestamp,
                        locationType = resolveLocation(telemetry.latitude, telemetry.longitude, settings),
                        locationName = null,
                        latitude = telemetry.latitude,
                        longitude = telemetry.longitude,
                        startBatteryPct = telemetry.batteryPct,
                        isSynced = false,
                    ),
                )
            }

            telemetry.chargingStatus != ChargingStatus.CHARGING && active != null -> {
                val addedKwh = if (active.startBatteryPct != null && telemetry.batteryPct != null) {
                    (active.startBatteryPct - telemetry.batteryPct) / 100.0 *
                        active.batteryCapacityKwh
                } else {
                    0.0
                }
                val hour = Clock.System.now()
                    .toLocalDateTime(TimeZone.currentSystemDefault()).hour
                chargeRepository.updateCharge(
                    active.copy(
                        endTime = telemetry.timestamp,
                        endBatteryPct = telemetry.batteryPct,
                        energyAddedKwh = addedKwh,
                        avgPowerKw = telemetry.chargingPowerKw,
                        costEur = costUseCase(addedKwh, hour, settings),
                    ),
                )
            }
        }
        androidx.work.ListenableWorker.Result.success()
    } catch (exception: Exception) {
        androidx.work.ListenableWorker.Result.retry()
    }

    private fun resolveLocation(
        latitude: Double?,
        longitude: Double?,
        settings: com.r5companion.domain.model.UserSettings,
    ): com.r5companion.domain.model.ChargeLocation {
        if (latitude == null || longitude == null) return settings.defaultChargeLocation
        settings.homeLatitude?.let { lat ->
            settings.homeLongitude?.let { lon ->
                if (distanceMeters(latitude, longitude, lat, lon) <= GEOFENCE_M) {
                    return com.r5companion.domain.model.ChargeLocation.DOMICILE
                }
            }
        }
        settings.workLatitude?.let { lat ->
            settings.workLongitude?.let { lon ->
                if (distanceMeters(latitude, longitude, lat, lon) <= GEOFENCE_M) {
                    return com.r5companion.domain.model.ChargeLocation.TRAVAIL
                }
            }
        }
        return com.r5companion.domain.model.ChargeLocation.EXTERIEUR
    }

    private fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2) * sin(dLon / 2)
        return EARTH_RADIUS_M * 2 * atan2(sqrt(a), sqrt(1 - a))
    }

    private companion object {
        const val GEOFENCE_M = 500.0
        const val EARTH_RADIUS_M = 6_371_000.0
    }
}
