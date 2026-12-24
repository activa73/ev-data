package com.activa73.evdata.domain.usecase

import com.activa73.evdata.domain.model.Charge
import com.activa73.evdata.domain.model.Trip
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

/** Statistiques détaillées pour chaque jour du mois en cours (1 → dernier jour). */
class BuildMonthlyStatsUseCase @Inject constructor() {

    operator fun invoke(
        trips: List<Trip>,
        charges: List<Charge>,
        now: Instant = Clock.System.now(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): MonthlyStats {
        val today = localDate(now, zone)
        val dates = (1..today.lengthOfMonth()).map { day ->
            LocalDate.of(today.year, today.monthValue, day)
        }
        return MonthlyStats(days = buildDailyStats(dates, trips, charges, zone))
    }
}

internal fun currentMonthStartDate(now: Instant, zone: ZoneId): LocalDate =
    localDate(now, zone).withDayOfMonth(1)
