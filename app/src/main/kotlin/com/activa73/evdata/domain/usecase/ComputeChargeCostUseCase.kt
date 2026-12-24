package com.activa73.evdata.domain.usecase

import com.activa73.evdata.domain.model.ElectricityTariffType
import com.activa73.evdata.domain.model.UserSettings
import com.activa73.evdata.domain.model.electricityTariffAtMinute
import kotlinx.datetime.Instant
import java.time.ZoneId
import javax.inject.Inject

/** Coût d'une recharge selon l'abonnement et l'heure de début (minute de la journée). */
class ComputeChargeCostUseCase @Inject constructor() {

    operator fun invoke(
        energyKwh: Double,
        startMinuteOfDay: Int,
        settings: UserSettings,
    ): Double = energyKwh * settings.electricityTariffAtMinute(startMinuteOfDay)

    /**
     * Coût sur la durée réelle de recharge, en répartissant l'énergie au prorata
     * du temps passé en heures creuses / heures pleines.
     */
    operator fun invoke(
        energyKwh: Double,
        start: Instant,
        end: Instant?,
        settings: UserSettings,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Double {
        if (settings.tariffType == ElectricityTariffType.STANDARD) {
            return energyKwh * settings.tariffStandardEurPerKwh
        }
        val startMs = start.toEpochMilliseconds()
        val endMs = end?.toEpochMilliseconds()
        if (endMs == null || endMs <= startMs) {
            val local = java.time.Instant.ofEpochMilli(startMs).atZone(zoneId)
            return energyKwh * settings.electricityTariffAtMinute(local.hour * 60 + local.minute)
        }

        val firstSlot = Math.floorDiv(startMs, 60_000L)
        val lastSlot = Math.floorDiv(endMs - 1L, 60_000L)
        var totalSlots = 0L
        var offPeakSlots = 0L
        var slot = firstSlot
        while (slot <= lastSlot) {
            val midpoint = slot * 60_000L + 30_000L
            val local = java.time.Instant.ofEpochMilli(midpoint).atZone(zoneId)
            val minuteOfDay = local.hour * 60 + local.minute
            if (settings.hcRanges.any { it.contains(minuteOfDay) }) {
                offPeakSlots++
            }
            totalSlots++
            slot++
        }
        if (totalSlots <= 0L) {
            val local = java.time.Instant.ofEpochMilli(startMs).atZone(zoneId)
            return energyKwh * settings.electricityTariffAtMinute(local.hour * 60 + local.minute)
        }
        val peakSlots = totalSlots - offPeakSlots
        val averageTariff = (
            offPeakSlots * settings.tariffHcEurPerKwh +
                peakSlots * settings.tariffHpEurPerKwh
            ) / totalSlots
        return energyKwh * averageTariff
    }
}
