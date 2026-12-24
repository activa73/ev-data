package com.activa73.evdata.ui.trips

import com.activa73.evdata.domain.usecase.Period
import com.activa73.evdata.domain.usecase.resolveTripEnergy
import com.activa73.evdata.ui.common.isWithin
import com.activa73.evdata.ui.common.periodBounds
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import java.time.ZoneId

enum class TripCategoryFilter(val label: String) {
    TOUS("Tous"),
    PERSO("PERSO"),
    PRO("PRO"),
}

data class TripJournalTotals(
    val tripCount: Int = 0,
    val distanceKm: Double = 0.0,
    val durationSec: Long = 0L,
    val consumptionKwh100Km: Double? = null,
    val costEur: Double = 0.0,
)

fun filterTripItems(
    items: List<TripItem>,
    period: Period,
    category: TripCategoryFilter,
    now: Instant = Clock.System.now(),
    zone: ZoneId = ZoneId.systemDefault(),
): List<TripItem> {
    val bounds = periodBounds(period, now, zone)
    return items.filter { item ->
        val summary = item.trip.summary
        summary.startTime.isWithin(bounds) &&
            (category == TripCategoryFilter.TOUS ||
                summary.category.equals(category.name, ignoreCase = true))
    }
}

fun tripJournalTotals(items: List<TripItem>): TripJournalTotals {
    val distanceKm = items.sumOf { it.trip.metrics.distanceKm }
    val energyKwh = items.sumOf {
        resolveTripEnergy(it.trip).netKwh?.coerceAtLeast(0.0) ?: 0.0
    }
    return TripJournalTotals(
        tripCount = items.size,
        distanceKm = distanceKm,
        durationSec = items.sumOf { it.trip.metrics.durationSec },
        consumptionKwh100Km = if (distanceKm > 0.0) energyKwh / distanceKm * 100.0 else null,
        costEur = items.sumOf {
            (it.trip.metrics.estimatedCostEur ?: 0.0).coerceAtLeast(0.0)
        },
    )
}
