package com.activa73.evdata.ui.charges

import com.activa73.evdata.domain.model.Charge
import com.activa73.evdata.domain.usecase.Period
import com.activa73.evdata.ui.common.isWithin
import com.activa73.evdata.ui.common.periodBounds
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import java.time.ZoneId
import java.util.Locale

sealed interface ChargeLocationFilter {
    data object Tous : ChargeLocationFilter
    data object NonCategorisee : ChargeLocationFilter
    data class Named(val name: String) : ChargeLocationFilter
}

data class ChargeLocationOption(
    val filter: ChargeLocationFilter,
    val label: String,
)

data class ChargeJournalTotals(
    val chargeCount: Int = 0,
    val energyKwh: Double = 0.0,
    val costEur: Double = 0.0,
)

fun Charge.locationFilterLabel(): String? =
    locationName?.trim()?.takeIf { it.isNotEmpty() }

fun Charge.matchesLocationFilter(filter: ChargeLocationFilter): Boolean = when (filter) {
    ChargeLocationFilter.Tous -> true
    ChargeLocationFilter.NonCategorisee -> locationFilterLabel() == null
    is ChargeLocationFilter.Named -> locationFilterLabel()?.equals(filter.name, ignoreCase = true) == true
}

fun filterChargeItems(
    items: List<ChargeItem>,
    period: Period,
    location: ChargeLocationFilter,
    now: Instant = Clock.System.now(),
    zone: ZoneId = ZoneId.systemDefault(),
): List<ChargeItem> {
    val bounds = periodBounds(period, now, zone)
    return items.filter { item ->
        item.charge.startTime.isWithin(bounds) &&
            item.charge.matchesLocationFilter(location)
    }
}

fun chargeLocationOptions(items: List<ChargeItem>): List<ChargeLocationOption> =
    chargeLocationOptionsFromCharges(items.map { it.charge })

fun chargeLocationOptionsFromCharges(charges: List<Charge>): List<ChargeLocationOption> {
    val names = charges
        .mapNotNull { it.locationFilterLabel() }
        .distinctBy { it.lowercase(Locale.FRENCH) }
        .sortedWith(
            compareBy(
                { locationSortRank(it) },
                { it.lowercase(Locale.FRENCH) },
            ),
        )
    return buildList {
        add(ChargeLocationOption(ChargeLocationFilter.Tous, "Tous"))
        names.forEach { add(ChargeLocationOption(ChargeLocationFilter.Named(it), it)) }
        if (charges.any { it.locationFilterLabel() == null }) {
            add(ChargeLocationOption(ChargeLocationFilter.NonCategorisee, "Non catégorisée"))
        }
    }
}

fun chargeJournalTotals(items: List<ChargeItem>): ChargeJournalTotals = ChargeJournalTotals(
    chargeCount = items.size,
    energyKwh = items.sumOf { it.charge.energyAddedKwh ?: 0.0 },
    costEur = items.sumOf { it.charge.costEur ?: 0.0 },
)

private fun locationSortRank(name: String): Int = when (name.uppercase(Locale.FRENCH)) {
    "DOMICILE" -> 0
    "TRAVAIL" -> 1
    else -> 2
}
