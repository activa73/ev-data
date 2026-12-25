package com.activa73.evdata.ui.charges

import android.content.Context
import com.activa73.evdata.data.worker.SyncScheduling
import com.activa73.evdata.domain.model.Charge
import com.activa73.evdata.domain.model.ChargeLocation
import com.activa73.evdata.domain.model.isHomeCharge
import com.activa73.evdata.domain.repository.ChargeRepository
import com.activa73.evdata.domain.repository.ChargingPlaceRepository
import com.activa73.evdata.domain.repository.SettingsRepository
import com.activa73.evdata.domain.usecase.ComputeChargeCostUseCase
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/** Règles d'édition partagées entre le journal et le détail d'une recharge. */
class ChargeEditManager @Inject constructor(
    private val chargeRepository: ChargeRepository,
    private val chargingPlaceRepository: ChargingPlaceRepository,
    private val settingsRepository: SettingsRepository,
    private val costUseCase: ComputeChargeCostUseCase,
    @ApplicationContext private val appContext: Context,
) {
    suspend fun updateCost(id: String, costEur: Double): Boolean {
        if (!costEur.isFinite() || costEur < 0.0) return false
        val realCharge = findCharge(id) ?: return false
        if (realCharge.isHomeCharge()) return false
        chargeRepository.updateCharge(
            realCharge.copy(
                costEur = costEur,
                isSynced = false,
            ),
        )
        SyncScheduling.requestImmediate(appContext)
        return true
    }

    suspend fun updateCategory(id: String, category: String): Boolean {
        val value = category.trim()
        if (value.isEmpty()) return false
        val realCharge = findCharge(id) ?: return false
        val settings = settingsRepository.settings.first()
        val allCharges = chargeRepository.observeCharges().first()
        val updatedLocationType = when {
            value.equals("DOMICILE", ignoreCase = true) -> ChargeLocation.DOMICILE
            value.equals("TRAVAIL", ignoreCase = true) -> ChargeLocation.TRAVAIL
            realCharge.locationType == ChargeLocation.DOMICILE ||
                realCharge.locationType == ChargeLocation.TRAVAIL -> ChargeLocation.EXTERIEUR
            else -> realCharge.locationType
        }
        var changed = false
        allCharges
            .filter { target -> isWithinChargeMargin(target, realCharge) }
            .forEach { target ->
                val becomingHome = updatedLocationType == ChargeLocation.DOMICILE &&
                    (target.locationType != ChargeLocation.DOMICILE ||
                        target.locationName != value)
                val updatedCost = if (
                    (target.costEur == null || becomingHome) &&
                    updatedLocationType == ChargeLocation.DOMICILE &&
                    target.endTime != null &&
                    target.energyAddedKwh != null
                ) {
                    costUseCase(
                        energyKwh = target.energyAddedKwh ?: 0.0,
                        start = target.startTime,
                        end = target.endTime,
                        settings = settings,
                    )
                } else {
                    target.costEur
                }
                if (target.locationName != value ||
                    target.locationType != updatedLocationType ||
                    target.costEur != updatedCost
                ) {
                    chargeRepository.updateCharge(
                        target.copy(
                            locationName = value,
                            locationType = updatedLocationType,
                            costEur = updatedCost,
                            isSynced = false,
                        ),
                    )
                    changed = true
                }
            }
        if (changed) {
            SyncScheduling.requestImmediate(appContext)
        }
        val latitude = realCharge.latitude
        val longitude = realCharge.longitude
        if (latitude != null && longitude != null) {
            val place = chargingPlaceRepository.findOrCreate(
                latitude = latitude,
                longitude = longitude,
                defaultType = updatedLocationType,
            )
            chargingPlaceRepository.updateCategory(
                id = place.id,
                name = value,
                locationType = updatedLocationType,
            )
        }
        return changed
    }

    suspend fun updateDriverLabel(id: String, label: String?): Boolean {
        val realCharge = findCharge(id) ?: return false
        val normalized = label?.trim()?.takeIf { it.isNotEmpty() }
        if (realCharge.driverLabel == normalized) return false
        chargeRepository.updateCharge(
            realCharge.copy(
                driverLabel = normalized,
                isSynced = false,
            ),
        )
        SyncScheduling.requestImmediate(appContext)
        return true
    }

    private suspend fun findCharge(id: String): Charge? =
        chargeRepository.observeCharges().first().firstOrNull { it.id == id }
}
