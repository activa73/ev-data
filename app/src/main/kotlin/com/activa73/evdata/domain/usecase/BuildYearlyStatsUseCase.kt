package com.activa73.evdata.domain.usecase

import com.activa73.evdata.domain.model.Charge
import com.activa73.evdata.domain.model.Trip
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.IsoFields
import javax.inject.Inject

/** Statistiques détaillées par semaine ISO de l'année en cours (1 → 52 ou 53). */
class BuildYearlyStatsUseCase @Inject constructor() {

    operator fun invoke(
        trips: List<Trip>,
        charges: List<Charge>,
        now: Instant = Clock.System.now(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): YearlyStats {
        val weekBasedYear = localDate(now, zone).get(IsoFields.WEEK_BASED_YEAR)
        val totalWeeks = weeksInYear(weekBasedYear)
        val tripsByWeek = trips.groupBy { weekNumber(it.summary.startTime, zone, weekBasedYear) }
        val chargesByWeek = charges.groupBy { weekNumber(it.startTime, zone, weekBasedYear) }

        val weeks = (1..totalWeeks).map { week ->
            val weekTrips = tripsByWeek[week].orEmpty()
            val weekCharges = chargesByWeek[week].orEmpty()
            val distanceKm = weekTrips.sumOf { it.metrics.distanceKm }
            val resolvedEnergy = weekTrips.map { resolveTripEnergy(it) }
            val grossEnergyKwh = resolvedEnergy.sumOf { it.grossTractionKwh ?: 0.0 }
            val netEnergyKwh = resolvedEnergy.sumOf { it.netKwh ?: 0.0 }
            val power = computePowerConsumption(weekTrips)
            WeeklyPeriodStats(
                weekNumber = week,
                tripCount = weekTrips.size,
                distanceKm = distanceKm,
                durationSec = weekTrips.sumOf { it.metrics.durationSec },
                energyConsumedKwh = grossEnergyKwh,
                regeneratedKwh = resolvedEnergy.sumOf { it.recoveredKwh ?: 0.0 },
                consumptionKwh100Km = if (distanceKm > 0.0) {
                    netEnergyKwh / distanceKm * 100.0
                } else {
                    null
                },
                chargedKwh = weekCharges.sumOf { it.energyAddedKwh ?: 0.0 },
                chargeCount = weekCharges.size,
                chargingCostEur = weekCharges.sumOf { it.costEur ?: 0.0 },
                powerConsumptionKwh100Km = power.consumptionKwh100Km,
                powerDistanceKm = power.distanceKm,
                powerTripCount = power.poweredTripCount,
            )
        }
        return YearlyStats(weeks = weeks)
    }
}

internal fun weeksInYear(year: Int): Int =
    LocalDate.of(year, 12, 28).get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)

private fun weekNumber(instant: Instant, zone: ZoneId, year: Int): Int? {
    val date = localDate(instant, zone)
    return if (date.get(IsoFields.WEEK_BASED_YEAR) == year) {
        date.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)
    } else {
        null
    }
}

internal fun currentYearStartDate(now: Instant, zone: ZoneId): LocalDate =
    LocalDate.of(localDate(now, zone).year, 1, 1)
