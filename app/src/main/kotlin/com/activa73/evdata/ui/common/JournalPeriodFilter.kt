package com.activa73.evdata.ui.common

import com.activa73.evdata.domain.usecase.Period
import kotlinx.datetime.Instant
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** Bornes calendaires [startMs, endMs) d'une période ; null = pas de borne (Total). */
data class PeriodBounds(
    val startMs: Long?,
    val endMs: Long?,
)

fun periodBounds(
    period: Period,
    now: Instant,
    zone: ZoneId = ZoneId.systemDefault(),
): PeriodBounds {
    if (period == Period.TOUT) return PeriodBounds(null, null)
    val today = java.time.Instant.ofEpochMilli(now.toEpochMilliseconds())
        .atZone(zone)
        .toLocalDate()
    val startDate: LocalDate
    val endDate: LocalDate
    when (period) {
        Period.SEMAINE -> {
            startDate = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            endDate = startDate.plusWeeks(1)
        }
        Period.MOIS -> {
            startDate = today.withDayOfMonth(1)
            endDate = startDate.plusMonths(1)
        }
        Period.ANNEE -> {
            startDate = today.withDayOfYear(1)
            endDate = startDate.plusYears(1)
        }
        Period.TOUT -> return PeriodBounds(null, null)
    }
    return PeriodBounds(
        startMs = startDate.atStartOfDay(zone).toInstant().toEpochMilli(),
        endMs = endDate.atStartOfDay(zone).toInstant().toEpochMilli(),
    )
}

fun Instant.isWithin(bounds: PeriodBounds): Boolean {
    val time = toEpochMilliseconds()
    return (bounds.startMs == null || time >= bounds.startMs) &&
        (bounds.endMs == null || time < bounds.endMs)
}

fun Period.filterLabel(): String = when (this) {
    Period.SEMAINE -> "Semaine"
    Period.MOIS -> "Mois"
    Period.ANNEE -> "Année"
    Period.TOUT -> "Total"
}
