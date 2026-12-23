package com.r5companion.data.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.r5companion.domain.model.Charge
import com.r5companion.domain.model.ChargeLocation
import com.r5companion.domain.model.ChargingStatus
import com.r5companion.domain.model.isHomeCharge
import com.r5companion.domain.repository.ChargeRepository
import com.r5companion.domain.repository.ChargingPlaceRepository
import com.r5companion.domain.repository.SettingsRepository
import com.r5companion.domain.repository.TelemetryRepository
import com.r5companion.domain.usecase.ComputeChargeCostUseCase
import kotlinx.coroutines.flow.first
import java.util.UUID

/** Détecte passage en charge / fin de charge et enregistre localement (isSynced = false). */
class ChargeDetectionWorker(
    context: Context,
    params: WorkerParameters,
    private val telemetryRepository: TelemetryRepository,
    private val settingsRepository: SettingsRepository,
    private val chargeRepository: ChargeRepository,
    private val chargingPlaceRepository: ChargingPlaceRepository,
    private val costUseCase: ComputeChargeCostUseCase,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): androidx.work.ListenableWorker.Result = try {
        val telemetry = telemetryRepository.snapshot()
        val settings = settingsRepository.settings.first()
        val active = chargeRepository.findActive()

        when {
            telemetry.chargingStatus == ChargingStatus.CHARGING && active == null -> {
                val specs = settings.activeProfile
                val latitude = telemetry.latitude
                val longitude = telemetry.longitude
                val place = if (latitude != null && longitude != null) {
                    chargingPlaceRepository.findOrCreate(
                        latitude = latitude,
                        longitude = longitude,
                        defaultType = ChargeLocation.EXTERIEUR,
                    )
                } else {
                    null
                }
                val startTime = telemetry.details?.battery?.chargingStatusUpdatedAt
                    ?: telemetry.timestamp
                chargeRepository.insertCharge(
                    Charge(
                        id = UUID.randomUUID().toString(),
                        vehicleProfileId = specs.id,
                        vehicleProfileName = specs.name,
                        batteryCapacityKwh = specs.batteryCapacityKwh,
                        startTime = startTime,
                        locationType = place?.locationType ?: ChargeLocation.EXTERIEUR,
                        locationName = place?.name,
                        latitude = latitude,
                        longitude = longitude,
                        startBatteryPct = telemetry.batteryPct,
                        isSynced = false,
                    ),
                )
            }

            telemetry.chargingStatus != ChargingStatus.CHARGING && active != null -> {
                val addedKwh = if (active.startBatteryPct != null && telemetry.batteryPct != null) {
                    ((telemetry.batteryPct - active.startBatteryPct) / 100.0 *
                        active.batteryCapacityKwh).coerceAtLeast(0.0)
                } else {
                    0.0
                }
                val endTime = telemetry.details?.battery?.chargingStatusUpdatedAt
                    ?.takeIf { it >= active.startTime }
                    ?: telemetry.timestamp
                val durationMs = (endTime.toEpochMilliseconds() -
                    active.startTime.toEpochMilliseconds()).coerceAtLeast(0L)
                val averagePowerKw = if (durationMs > 0L && addedKwh > 0.0) {
                    addedKwh / (durationMs / 3_600_000.0)
                } else {
                    telemetry.chargingPowerKw
                }
                val cost = if (active.costEur == null && active.isHomeCharge()) {
                    costUseCase(addedKwh, active.startTime, endTime, settings)
                } else {
                    active.costEur
                }
                chargeRepository.updateCharge(
                    active.copy(
                        endTime = endTime,
                        endBatteryPct = telemetry.batteryPct,
                        energyAddedKwh = addedKwh,
                        avgPowerKw = averagePowerKw,
                        costEur = cost,
                    ),
                )
            }
        }
        androidx.work.ListenableWorker.Result.success()
    } catch (exception: Exception) {
        androidx.work.ListenableWorker.Result.retry()
    }
}
