package com.activa73.evdata.domain.usecase

import com.activa73.evdata.domain.model.Charge
import com.activa73.evdata.domain.model.Trip
import com.activa73.evdata.domain.model.UserSettings
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import javax.inject.Inject

data class ComparisonMetric(
    val current: Double?,
    val previous: Double?,
    val percentChange: Double?,
)

data class PeriodComparison(
    val current: PeriodSummary,
    val previous: PeriodSummary?,
    val comparableToDate: Boolean,
    val hasPreviousData: Boolean,
    val distanceKm: ComparisonMetric,
    val tripCount: ComparisonMetric,
    val consumptionKwh100Km: ComparisonMetric,
    val electricityCostEur: ComparisonMetric,
)

/**
 * Compare la période sélectionnée à la période précédente équivalente.
 * Pour la période en cours, la précédente est bornée à la même date écoulée
 * (ex. 1–23 décembre vs 1–23 novembre) ; pour une période passée, elle est complète.
 */
class BuildPeriodComparisonUseCase @Inject constructor(
    private val summaryUseCase: BuildPeriodSummaryUseCase,
) {

    operator fun invoke(
        trips: List<Trip>,
        charges: List<Charge>,
        period: Period,
        settings: UserSettings,
        referenceDate: LocalDate,
        today: LocalDate,
        zone: ZoneId,
    ): PeriodComparison {
        if (period == Period.TOUT) {
            val current = summaryUseCase.summarizeWindow(
                trips = trips,
                charges = charges,
                period = period,
                settings = settings,
                startMs = null,
                endMs = null,
            )
            val emptyMetric = ComparisonMetric(current = null, previous = null, percentChange = null)
            return PeriodComparison(
                current = current,
                previous = null,
                comparableToDate = false,
                hasPreviousData = false,
                distanceKm = emptyMetric,
                tripCount = emptyMetric,
                consumptionKwh100Km = emptyMetric,
                electricityCostEur = emptyMetric,
            )
        }

        val currentStart = periodStart(period, referenceDate)
        val currentEnd = nextPeriodStart(period, currentStart)
        val todayStart = periodStart(period, today)
        val todayEnd = nextPeriodStart(period, todayStart)
        val isCurrentPeriod = !referenceDate.isBefore(todayStart) && referenceDate.isBefore(todayEnd)

        val previousStart = previousPeriodStart(period, currentStart)
        val previousEnd = if (isCurrentPeriod) {
            val elapsedDays = ChronoUnit.DAYS.between(currentStart, referenceDate) + 1
            previousStart.plusDays(elapsedDays)
        } else {
            nextPeriodStart(period, previousStart)
        }

        val current = summaryUseCase.summarizeWindow(
            trips = trips,
            charges = charges,
            period = period,
            settings = settings,
            startMs = currentStart.startOfDayMs(zone),
            endMs = currentEnd.startOfDayMs(zone),
        )
        val previous = summaryUseCase.summarizeWindow(
            trips = trips,
            charges = charges,
            period = period,
            settings = settings,
            startMs = previousStart.startOfDayMs(zone),
            endMs = previousEnd.startOfDayMs(zone),
        )
        val hasPreviousData = previous.tripCount > 0 || previous.chargeCount > 0

        return PeriodComparison(
            current = current,
            previous = previous,
            comparableToDate = isCurrentPeriod,
            hasPreviousData = hasPreviousData,
            distanceKm = metric(
                current = current.distanceKm,
                previous = previous.distanceKm.takeIf { hasPreviousData },
            ),
            tripCount = metric(
                current = current.tripCount.toDouble(),
                previous = previous.tripCount.toDouble().takeIf { hasPreviousData },
            ),
            consumptionKwh100Km = metric(
                current = current.consumptionKwh100Km,
                previous = previous.consumptionKwh100Km.takeIf { hasPreviousData },
            ),
            electricityCostEur = metric(
                current = current.electricityCostEur,
                previous = previous.electricityCostEur.takeIf {
                    hasPreviousData && (previous.chargeCount > 0)
                },
            ),
        )
    }

    private fun metric(current: Double?, previous: Double?): ComparisonMetric {
        val percentChange = if (
            current != null && previous != null && previous > 0.0
        ) {
            (current - previous) / previous * 100.0
        } else {
            null
        }
        return ComparisonMetric(
            current = current,
            previous = previous,
            percentChange = percentChange,
        )
    }

    private fun periodStart(period: Period, date: LocalDate): LocalDate = when (period) {
        Period.SEMAINE -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        Period.MOIS -> date.withDayOfMonth(1)
        Period.ANNEE -> LocalDate.of(date.year, 1, 1)
        Period.TOUT -> date
    }

    private fun nextPeriodStart(period: Period, start: LocalDate): LocalDate = when (period) {
        Period.SEMAINE -> start.plusWeeks(1)
        Period.MOIS -> start.plusMonths(1)
        Period.ANNEE -> start.plusYears(1)
        Period.TOUT -> start
    }

    private fun previousPeriodStart(period: Period, start: LocalDate): LocalDate = when (period) {
        Period.SEMAINE -> start.minusWeeks(1)
        Period.MOIS -> start.minusMonths(1)
        Period.ANNEE -> start.minusYears(1)
        Period.TOUT -> start
    }

    private fun LocalDate.startOfDayMs(zone: ZoneId): Long =
        atStartOfDay(zone).toInstant().toEpochMilli()
}
