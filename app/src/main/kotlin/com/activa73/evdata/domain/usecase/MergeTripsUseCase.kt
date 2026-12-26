package com.activa73.evdata.domain.usecase

import com.activa73.evdata.domain.model.Trip
import com.activa73.evdata.domain.repository.ChargeRepository
import com.activa73.evdata.domain.repository.SettingsRepository
import com.activa73.evdata.domain.repository.TripRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import javax.inject.Inject

sealed interface MergeTripsResult {
    data class Success(val tripId: String) : MergeTripsResult
    data class Failure(val message: String) : MergeTripsResult
}

class MergeTripsUseCase @Inject constructor(
    private val tripRepository: TripRepository,
    private val chargeRepository: ChargeRepository,
    private val settingsRepository: SettingsRepository,
    private val calibrationUseCase: CalibrateTripEnergyUseCase,
    private val computeTripCostUseCase: ComputeTripCostUseCase,
) {

    suspend fun preview(firstId: String, secondId: String): Result<MergeTripsPreview> =
        try {
            Result.success(loadPlan(firstId, secondId).preview)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Result.failure(error)
        }

    suspend fun merge(firstId: String, secondId: String): MergeTripsResult =
        try {
            val plan = loadPlan(firstId, secondId)
            val mergedTrip = finalizeMergedTrip(plan)
            tripRepository.mergeTrips(mergedTrip, plan.removedTripId)
            MergeTripsResult.Success(plan.keptTripId)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            MergeTripsResult.Failure(error.message ?: "Fusion impossible.")
        }

    private suspend fun loadPlan(firstId: String, secondId: String): MergedTripsPlan {
        val first = tripRepository.findTrip(firstId)
            ?: error("Trajet introuvable.")
        val second = tripRepository.findTrip(secondId)
            ?: error("Trajet introuvable.")
        return when (val result = planTripMerge(first, second)) {
            is MergeTripsPlanResult.Success -> result.plan
            is MergeTripsPlanResult.Failure -> error(result.message)
        }
    }

    private suspend fun finalizeMergedTrip(plan: MergedTripsPlan): Trip {
        val baseTrip = plan.mergedTrip
        val summary = baseTrip.summary
        val activeProfile = runCatching { settingsRepository.activeProfile() }.getOrNull()
        val specs = activeProfile?.copy(batteryCapacityKwh = summary.batteryCapacityKwh)
        val calibration = specs?.let { vehicleSpecs ->
            calibrationUseCase(
                estimatedEnergyKwh = baseTrip.metrics.energyConsumedKwh,
                distanceKm = baseTrip.metrics.distanceKm,
                startBatteryPct = summary.startBatteryPct,
                endBatteryPct = summary.endBatteryPct,
                specs = vehicleSpecs,
            )
        }
        val energyKwh = when {
            calibration == null -> null
            calibration.applied -> calibration.energyKwh
            else -> (baseTrip.metrics.energyConsumedKwh - baseTrip.metrics.regeneratedKwh)
                .coerceAtLeast(0.0)
        }
        val consumption = if (baseTrip.metrics.distanceKm > 0.0 && energyKwh != null) {
            (energyKwh / baseTrip.metrics.distanceKm * 100.0).coerceAtLeast(0.0)
        } else {
            null
        }
        val withConsumption = baseTrip.copy(
            metrics = baseTrip.metrics.copy(consumptionKwh100Km = consumption),
        )
        val settings = settingsRepository.settings.first()
        val allTrips = tripRepository.observeTrips().first()
            .filterNot { it.summary.id == plan.removedTripId }
        val charges = chargeRepository.observeCharges().first()
        val pricing = computeTripCostUseCase(
            currentTrip = withConsumption,
            allTrips = allTrips,
            charges = charges,
            settings = settings,
        )
        val cost = if (consumption != null) {
            pricing.costForEnergy(consumption / 100.0 * baseTrip.metrics.distanceKm)
                .coerceAtLeast(0.0)
        } else {
            null
        }
        return withConsumption.copy(
            metrics = withConsumption.metrics.copy(estimatedCostEur = cost),
        )
    }
}
