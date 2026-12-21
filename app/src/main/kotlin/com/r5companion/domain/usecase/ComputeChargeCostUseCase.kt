package com.r5companion.domain.usecase

import com.r5companion.domain.model.UserSettings
import javax.inject.Inject

/** Coût d'une recharge selon l'heure de début (HP 8h-22h, HC sinon). */
class ComputeChargeCostUseCase @Inject constructor() {

    operator fun invoke(
        energyKwh: Double,
        startHour: Int,
        settings: UserSettings,
    ): Double {
        val tariff = if (startHour in PEAK_START_HOUR until PEAK_END_HOUR) {
            settings.tariffHpEurPerKwh
        } else {
            settings.tariffHcEurPerKwh
        }
        return energyKwh * tariff
    }

    private companion object {
        const val PEAK_START_HOUR = 8
        const val PEAK_END_HOUR = 22
    }
}
