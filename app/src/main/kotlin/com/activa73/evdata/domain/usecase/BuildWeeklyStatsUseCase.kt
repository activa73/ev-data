package com.activa73.evdata.domain.usecase

import com.activa73.evdata.domain.model.Charge
import com.activa73.evdata.domain.model.Trip
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import javax.inject.Inject

interface StatsBucket {
    val tripCount: Int
    val distanceKm: Double
    val durationSec: Long
    val energyConsumedKwh: Double
    val regeneratedKwh: Double
    val consumptionKwh100Km: Double?
    val chargedKwh: Double
    val chargeCount: Int
    val chargingCostEur: Double
    val powerConsumptionKwh100Km: Double?
    val powerDistanceKm: Double
    val powerTripCount: Int
}

data class DailyStats(
    val date: LocalDate,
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

data class WeeklyPeriodStats(
    val weekNumber: Int,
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

data class WeeklyStats(
    val days: List<DailyStats>,
)

data class MonthlyStats(
    val days: List<DailyStats>,
)

data class YearlyStats(
    val weeks: List<WeeklyPeriodStats>,
)

/** Statistiques détaillées par jour de la semaine en cours (lundi → dimanche). */
class BuildWeeklyStatsUseCase @Inject constructor() {

    operator fun invoke(
        trips: List<Trip>,
        charges: List<Charge>,
        now: Instant = Clock.System.now(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): WeeklyStats {
        val monday = currentWeekStartDate(now, zone)
        val dates = (0L..6L).map { monday.plusDays(it) }
        return WeeklyStats(days = buildDailyStats(dates, trips, charges, zone))
    }
}

internal fun buildDailyStats(
    dates: List<LocalDate>,
    trips: List<Trip>,
    charges: List<Charge>,
    zone: ZoneId,
): List<DailyStats> {
    val tripsByDate = trips.groupBy { localDate(it.summary.startTime, zone) }
    val chargesByDate = charges.groupBy { localDate(it.startTime, zone) }

    return dates.map { date ->
        val dayTrips = tripsByDate[date].orEmpty()
        val dayCharges = chargesByDate[date].orEmpty()
        val distanceKm = dayTrips.sumOf { it.metrics.distanceKm }
        val resolvedEnergy = dayTrips.map { resolveTripEnergy(it) }
        val grossEnergyKwh = resolvedEnergy.sumOf { it.grossTractionKwh ?: 0.0 }
        val netEnergyKwh = resolvedEnergy.sumOf { it.netKwh ?: 0.0 }
        val power = computePowerConsumption(dayTrips)
        DailyStats(
            date = date,
            tripCount = dayTrips.size,
            distanceKm = distanceKm,
            durationSec = dayTrips.sumOf { it.metrics.durationSec },
            energyConsumedKwh = grossEnergyKwh,
            regeneratedKwh = resolvedEnergy.sumOf { it.recoveredKwh ?: 0.0 },
            consumptionKwh100Km = if (distanceKm > 0.0) {
                netEnergyKwh / distanceKm * 100.0
            } else {
                null
            },
            chargedKwh = dayCharges.sumOf { it.energyAddedKwh ?: 0.0 },
            chargeCount = dayCharges.size,
            chargingCostEur = dayCharges.sumOf { it.costEur ?: 0.0 },
            powerConsumptionKwh100Km = power.consumptionKwh100Km,
            powerDistanceKm = power.distanceKm,
            powerTripCount = power.poweredTripCount,
        )
    }
}

internal fun currentWeekStartDate(now: Instant, zone: ZoneId): LocalDate {
    val today = localDate(now, zone)
    return today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
}

internal fun localDate(instant: Instant, zone: ZoneId): LocalDate =
    java.time.Instant.ofEpochMilli(instant.toEpochMilliseconds()).atZone(zone).toLocalDate()
