package com.activa73.evdata.ui.stats

import com.activa73.evdata.domain.model.Charge
import com.activa73.evdata.domain.model.Trip
import com.activa73.evdata.ui.charges.ChargeLocationFilter
import com.activa73.evdata.ui.charges.matchesLocationFilter
import java.util.Locale

sealed interface DriverFilter {
    data object Tous : DriverFilter
    data object NonRenseigne : DriverFilter
    data class Named(val name: String) : DriverFilter
}

data class DriverFilterOption(
    val filter: DriverFilter,
    val label: String,
)

data class FilteredStatsData(
    val trips: List<Trip>,
    val charges: List<Charge>,
)

fun Trip.statsDriverLabel(): String? =
    summary.driverLabel?.trim()?.takeIf { it.isNotEmpty() }

fun Charge.statsDriverLabel(): String? =
    driverLabel?.trim()?.takeIf { it.isNotEmpty() }

fun driverFilterOptions(
    trips: List<Trip>,
    charges: List<Charge>,
): List<DriverFilterOption> {
    val labels = (trips.mapNotNull { it.statsDriverLabel() } + charges.mapNotNull { it.statsDriverLabel() })
        .distinctBy { it.lowercase(Locale.FRENCH) }
        .sortedBy { it.lowercase(Locale.FRENCH) }
    return buildList {
        add(DriverFilterOption(DriverFilter.Tous, "Tous"))
        labels.forEach { label ->
            add(DriverFilterOption(DriverFilter.Named(label), label))
        }
        if (trips.any { it.statsDriverLabel() == null } || charges.any { it.statsDriverLabel() == null }) {
            add(DriverFilterOption(DriverFilter.NonRenseigne, "Non renseigné"))
        }
    }
}

fun matchesDriverFilter(label: String?, filter: DriverFilter): Boolean = when (filter) {
    DriverFilter.Tous -> true
    DriverFilter.NonRenseigne -> label == null
    is DriverFilter.Named -> label?.equals(filter.name, ignoreCase = true) == true
}

fun filterStatsData(
    trips: List<Trip>,
    charges: List<Charge>,
    filter: DriverFilter,
    locationFilter: ChargeLocationFilter = ChargeLocationFilter.Tous,
): FilteredStatsData {
    val driverFiltered = if (filter == DriverFilter.Tous) {
        FilteredStatsData(trips, charges)
    } else {
        FilteredStatsData(
            trips = trips.filter { matchesDriverFilter(it.statsDriverLabel(), filter) },
            charges = charges.filter { matchesDriverFilter(it.statsDriverLabel(), filter) },
        )
    }
    if (locationFilter == ChargeLocationFilter.Tous) return driverFiltered
    return driverFiltered.copy(
        charges = driverFiltered.charges.filter { it.matchesLocationFilter(locationFilter) },
    )
}
