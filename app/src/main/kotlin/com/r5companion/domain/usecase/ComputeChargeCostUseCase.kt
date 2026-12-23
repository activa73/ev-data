package com.r5companion.domain.usecase

import com.r5companion.domain.model.UserSettings
import com.r5companion.domain.model.electricityTariffAtMinute
import javax.inject.Inject

/** Coût d'une recharge selon l'abonnement et l'heure de début (minute de la journée). */
class ComputeChargeCostUseCase @Inject constructor() {

    operator fun invoke(
        energyKwh: Double,
        startMinuteOfDay: Int,
        settings: UserSettings,
    ): Double = energyKwh * settings.electricityTariffAtMinute(startMinuteOfDay)
}
