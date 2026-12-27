package com.activa73.evdata.domain.usecase

import com.activa73.evdata.domain.model.Charge
import com.activa73.evdata.domain.model.Trip
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import java.time.ZoneId
import javax.inject.Inject

data class YearPeriodStats(
    val year: Int,
    override val tripCount: Int = 0,
    override val distanceKm: Double = 0.0,
    override val durationSec: Long = 0L,
    override val energyConsumedKwh: Double = 0.0,
    override val regeneratedKwh: Double = 0.0,
    override val consumptionKwh100Km: Double? = null,
    override val chargedKwh: Double = 0.0,
    override val chargeCount: Int = 0,
    override val chargingCostEur: Double = 0.0,
    override val powerConsumptionKwh100Km: Double? = null,
    override val powerDistanceKm: Double = 0.0,
    override val powerTripCount: Int = 0,
) : StatsBucket

data class AllTimeStats(
    val years: List<YearPeriodStats>,
)

/** Statistiques détaillées par année sur l'ensemble de l'historique. */
class BuildAllTimeStatsUseCase @Inject constructor() {

    operator fun invoke(
        trips: List<Trip>,
        charges: List<Charge>,
        now: Instant = Clock.System.now(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): AllTimeStats {
        val currentYear = localDate(now, zone).year
        val tripYears = trips.map { localDate(it.summary.startTime, zone).year }
        val chargeYears = charges.map { localDate(it.startTime, zone).year }
        val allYears = tripYears + chargeYears
        val startYear = allYears.minOrNull() ?: currentYear
        val endYear = maxOf(currentYear, allYears.maxOrNull() ?: currentYear)
        val tripsByYear = trips.groupBy { localDate(it.summary.startTime, zone).year }
        val chargesByYear = charges.groupBy { localDate(it.startTime, zone).year }

        val years = (startYear..endYear).map { year ->
            val yearTrips = tripsByYear[year].orEmpty()
            val yearCharges = chargesByYear[year].orEmpty()
            val distanceKm = yearTrips.sumOf { it.metrics.distanceKm }
            val resolvedEnergy = yearTrips.map { resolveTripEnergy(it) }
            val grossEnergyKwh = resolvedEnergy.sumOf { it.grossTractionKwh ?: 0.0 }
            val netEnergyKwh = resolvedEnergy.sumOf { it.netKwh ?: 0.0 }
            val power = computePowerConsumption(yearTrips)
            YearPeriodStats(
                year = year,
                tripCount = yearTrips.size,
                distanceKm = distanceKm,
                durationSec = yearTrips.sumOf { it.metrics.durationSec },
                energyConsumedKwh = grossEnergyKwh,
                regeneratedKwh = resolvedEnergy.sumOf { it.recoveredKwh ?: 0.0 },
                consumptionKwh100Km = if (distanceKm > 0.0) {
                    netEnergyKwh / distanceKm * 100.0
                } else {
                    null
                },
                chargedKwh = yearCharges.sumOf { it.energyAddedKwh ?: 0.0 },
                chargeCount = yearCharges.size,
                chargingCostEur = yearCharges.sumOf { it.costEur ?: 0.0 },
                powerConsumptionKwh100Km = power.consumptionKwh100Km,
                powerDistanceKm = power.distanceKm,
                powerTripCount = power.poweredTripCount,
            )
        }
        return AllTimeStats(years = years)
    }
}
