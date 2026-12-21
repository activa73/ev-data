package com.r5companion.domain.usecase

import com.r5companion.domain.model.VehicleBattery
import com.r5companion.domain.model.VehicleFinish
import com.r5companion.domain.model.VehicleMotorization
import com.r5companion.domain.model.VehicleSpecs
import com.r5companion.domain.model.VehicleVariants
import com.r5companion.domain.repository.SettingsRepository
import com.r5companion.domain.repository.VehicleInfo
import com.r5companion.domain.repository.VehicleInfoProvider
import kotlinx.coroutines.flow.first
import javax.inject.Inject

data class DetectedVehicleProfile(
    val specs: VehicleSpecs,
    val battery: VehicleBattery,
    val finish: VehicleFinish,
)

/** Déduit le profil batterie/finition à partir des infos véhicule et de la télémétrie réelle. */
object VehicleInfoMatcher {
    private const val RANGE_SPLIT_KM = 355.0
    private val ELECTRIC_CODES = setOf("ELEC", "ELECX", "PHEV")

    fun inferBattery(info: VehicleInfo): VehicleBattery? {
        val label = info.modelLabel?.lowercase().orEmpty()
        if (label.contains("52")) return VehicleBattery.KWH_52
        if (label.contains("40")) return VehicleBattery.KWH_40

        val range = info.rangeKm
        val pct = info.batteryPct
        if (range != null && pct != null && range > 0.0 && pct > 0) {
            val fullRangeKm = range * 100.0 / pct
            return if (fullRangeKm < RANGE_SPLIT_KM) VehicleBattery.KWH_40 else VehicleBattery.KWH_52
        }
        return null
    }

    fun inferFinish(info: VehicleInfo): VehicleFinish? {
        val label = info.modelLabel?.lowercase() ?: return null
        return when {
            label.contains("roland") -> VehicleFinish.ROLAND_GARROS
            label.contains("iconic") -> VehicleFinish.ICONIC
            label.contains("techno") -> VehicleFinish.TECHNO
            label.contains("evolution") -> VehicleFinish.EVOLUTION
            else -> null
        }
    }

    fun isElectric(info: VehicleInfo): Boolean {
        val code = info.energyCode?.uppercase() ?: return true
        return code in ELECTRIC_CODES
    }
}

class DetectVehicleProfileUseCase @Inject constructor(
    private val vehicleInfoProvider: VehicleInfoProvider,
    private val settingsRepository: SettingsRepository,
) {
    suspend fun detectAndApply(): DetectedVehicleProfile? {
        val info = vehicleInfoProvider.fetchVehicleInfo() ?: return null
        if (!VehicleInfoMatcher.isElectric(info)) return null

        val battery = VehicleInfoMatcher.inferBattery(info) ?: return null
        val current = settingsRepository.settings.first().activeProfile
        val finish = VehicleInfoMatcher.inferFinish(info) ?: VehicleVariants.inferFinish(current)
        val motorization = when (battery) {
            VehicleBattery.KWH_40 -> VehicleMotorization.P90
            VehicleBattery.KWH_52 -> VehicleMotorization.P110
        }

        val specs = VehicleVariants.build(motorization, finish)
        settingsRepository.setActiveProfile(specs)
        return DetectedVehicleProfile(specs = specs, battery = battery, finish = finish)
    }
}
