package com.r5companion.domain.usecase

import com.r5companion.domain.model.Charge
import com.r5companion.domain.model.Trip
import com.r5companion.domain.model.UserSettings
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import java.time.ZoneId
import javax.inject.Inject

enum class Period { SEMAINE, MOIS, ANNEE, TOUT }

data class PeriodSummary(
    val period: Period,
    val tripCount: Int,
    val distanceKm: Double,
    val durationSec: Long,
    val energyConsumedKwh: Double,
    val consumptionKwh100Km: Double?,
    val chargedKwh: Double,
    val electricityCostEur: Double,
    val thermalCostEur: Double,
    val savingsEur: Double,
)

/** Bilans Semaine / Mois / Année / Tout + comparateur électrique vs thermique. */
class BuildPeriodSummaryUseCase @Inject constructor() {

    operator fun invoke(
        trips: List<Trip>,
        charges: List<Charge>,
        period: Period,
        settings: UserSettings,
        now: Instant = Clock.System.now(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): PeriodSummary {
        val cutoff = when (period) {
            Period.SEMAINE -> currentWeekStartDate(now, zone)
                .atStartOfDay(zone)
                .toInstant()
                .toEpochMilli()
            Period.MOIS -> currentMonthStartDate(now, zone)
                .atStartOfDay(zone)
                .toInstant()
                .toEpochMilli()
            Period.ANNEE -> currentYearStartDate(now, zone)
                .atStartOfDay(zone)
                .toInstant()
                .toEpochMilli()
            Period.TOUT -> Long.MIN_VALUE
        }

        val filteredTrips = trips.filter { it.summary.startTime.toEpochMilliseconds() >= cutoff }
        val filteredCharges = charges.filter { it.startTime.toEpochMilliseconds() >= cutoff }

        val distanceKm = filteredTrips.sumOf { it.metrics.distanceKm }
        val energyKwh = filteredTrips.sumOf { it.metrics.energyConsumedKwh }
        val durationSec = filteredTrips.sumOf { it.metrics.durationSec }
        val chargedKwh = filteredCharges.sumOf { it.energyAddedKwh ?: 0.0 }
        val electricityCost = filteredCharges.sumOf { it.costEur ?: 0.0 }
        val thermalCost = distanceKm / 100.0 *
            settings.thermalConsumptionL100 * settings.thermalFuelEurPerL

        return PeriodSummary(
            period = period,
            tripCount = filteredTrips.size,
            distanceKm = distanceKm,
            durationSec = durationSec,
            energyConsumedKwh = energyKwh,
            consumptionKwh100Km = if (distanceKm > 0) energyKwh / distanceKm * 100.0 else null,
            chargedKwh = chargedKwh,
            electricityCostEur = electricityCost,
            thermalCostEur = thermalCost,
            savingsEur = thermalCost - electricityCost,
        )
    }

}
