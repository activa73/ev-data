package com.activa73.evdata.domain.usecase

import com.activa73.evdata.domain.model.Charge
import com.activa73.evdata.domain.model.Trip
import com.activa73.evdata.domain.model.UserSettings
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
    val regeneratedKwh: Double,
    val netEnergyKwh: Double,
    val consumptionKwh100Km: Double?,
    val chargedKwh: Double,
    val chargeCount: Int,
    val electricityCostEur: Double,
    val averageChargeCostEur: Double?,
    val costPer100KmEur: Double?,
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
        val startDate: java.time.LocalDate? = when (period) {
            Period.SEMAINE -> currentWeekStartDate(now, zone)
            Period.MOIS -> currentMonthStartDate(now, zone)
            Period.ANNEE -> currentYearStartDate(now, zone)
            Period.TOUT -> null
        }
        val endDate: java.time.LocalDate? = when (period) {
            Period.SEMAINE -> startDate?.plusWeeks(1)
            Period.MOIS -> startDate?.plusMonths(1)
            Period.ANNEE -> startDate?.plusYears(1)
            Period.TOUT -> null
        }
        val startMs = startDate
            ?.atStartOfDay(zone)
            ?.toInstant()
            ?.toEpochMilli()
        val endMs = endDate
            ?.atStartOfDay(zone)
            ?.toInstant()
            ?.toEpochMilli()
        return summarizeWindow(trips, charges, period, settings, startMs, endMs)
    }

    internal fun summarizeWindow(
        trips: List<Trip>,
        charges: List<Charge>,
        period: Period,
        settings: UserSettings,
        startMs: Long?,
        endMs: Long?,
    ): PeriodSummary {
        val filteredTrips = trips.filter { trip ->
            val time = trip.summary.startTime.toEpochMilliseconds()
            (startMs == null || time >= startMs) && (endMs == null || time < endMs)
        }
        val filteredCharges = charges.filter { charge ->
            val time = charge.startTime.toEpochMilliseconds()
            (startMs == null || time >= startMs) && (endMs == null || time < endMs)
        }

        val distanceKm = filteredTrips.sumOf { it.metrics.distanceKm }
        val resolvedEnergy = filteredTrips.map { resolveTripEnergy(it) }
        val energyKwh = resolvedEnergy.sumOf { it.grossTractionKwh ?: 0.0 }
        val regeneratedKwh = resolvedEnergy.sumOf { it.recoveredKwh ?: 0.0 }
        val netEnergyKwh = resolvedEnergy.sumOf { it.netKwh ?: 0.0 }
        val durationSec = filteredTrips.sumOf { it.metrics.durationSec }
        val chargedKwh = filteredCharges.sumOf { it.energyAddedKwh ?: 0.0 }
        val chargeCount = filteredCharges.size
        val knownChargeCosts = filteredCharges.mapNotNull { it.costEur }
        val electricityCost = knownChargeCosts.sum()
        val averageChargeCost = if (knownChargeCosts.isNotEmpty()) {
            knownChargeCosts.average()
        } else {
            null
        }
        val tripCost = filteredTrips.sumOf { it.metrics.estimatedCostEur ?: 0.0 }
        val costPer100Km = if (distanceKm > 0.0) {
            tripCost / distanceKm * 100.0
        } else {
            null
        }
        val thermalCost = distanceKm / 100.0 *
            settings.thermalConsumptionL100 * settings.thermalFuelEurPerL

        return PeriodSummary(
            period = period,
            tripCount = filteredTrips.size,
            distanceKm = distanceKm,
            durationSec = durationSec,
            energyConsumedKwh = energyKwh,
            regeneratedKwh = regeneratedKwh,
            netEnergyKwh = netEnergyKwh,
            consumptionKwh100Km = if (distanceKm > 0) netEnergyKwh / distanceKm * 100.0 else null,
            chargedKwh = chargedKwh,
            chargeCount = chargeCount,
            electricityCostEur = electricityCost,
            averageChargeCostEur = averageChargeCost,
            costPer100KmEur = costPer100Km,
            thermalCostEur = thermalCost,
            savingsEur = thermalCost - electricityCost,
        )
    }

}
