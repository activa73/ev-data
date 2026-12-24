package com.activa73.evdata.ui.stats

import com.activa73.evdata.domain.usecase.Period
import kotlinx.datetime.Instant
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

internal fun shiftReferenceDate(period: Period, date: LocalDate, direction: Int): LocalDate =
    when (period) {
        Period.SEMAINE -> date.plusWeeks(direction.toLong())
        Period.MOIS -> date.plusMonths(direction.toLong())
        Period.ANNEE -> date.plusYears(direction.toLong())
        Period.TOUT -> date
    }

internal fun periodNavigationLabel(period: Period, date: LocalDate): String = when (period) {
    Period.SEMAINE -> {
        val monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val sunday = monday.plusDays(6)
        val sameMonth = monday.year == sunday.year && monday.month == sunday.month
        if (sameMonth) {
            "${monday.dayOfMonth} – ${sunday.dayOfMonth} ${format(monday, "MMM yyyy")}"
        } else {
            "${format(monday, "d MMM yyyy")} – ${format(sunday, "d MMM yyyy")}"
        }
    }
    Period.MOIS -> format(date, "MMMM yyyy")
        .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.FRENCH) else it.toString() }
    Period.ANNEE -> date.year.toString()
    Period.TOUT -> "Total"
}

internal fun LocalDate.toReferenceInstant(zone: ZoneId): Instant =
    Instant.fromEpochMilliseconds(atStartOfDay(zone).toInstant().toEpochMilli())

private fun format(date: LocalDate, pattern: String): String =
    DateTimeFormatter.ofPattern(pattern, Locale.FRENCH).format(date)
