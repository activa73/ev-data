package com.activa73.evdata.ui.trips

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.activa73.evdata.data.geocoding.TripAddressResolver
import com.activa73.evdata.data.geocoding.TripAddresses
import com.activa73.evdata.data.worker.SyncScheduling
import com.activa73.evdata.domain.model.Trip
import com.activa73.evdata.domain.repository.TripRepository
import com.activa73.evdata.domain.usecase.Period
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class TripItem(
    val trip: Trip,
    val startAddress: String,
    val endAddress: String,
)

data class TripJournalUiState(
    val items: List<TripItem> = emptyList(),
    val totals: TripJournalTotals = TripJournalTotals(),
    val period: Period = Period.TOUT,
    val category: TripCategoryFilter = TripCategoryFilter.TOUS,
    val hasAnyTrips: Boolean = false,
)

@HiltViewModel
class TripsViewModel @Inject constructor(
    private val tripRepository: TripRepository,
    private val tripAddressResolver: TripAddressResolver,
    @ApplicationContext private val appContext: Context,
) : ViewModel() {

    private val trips: StateFlow<List<Trip>> = tripRepository.observeTrips()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    private val _addresses = MutableStateFlow<Map<String, TripAddresses>>(emptyMap())
    private val requestedAddresses = mutableSetOf<String>()

    private val _period = MutableStateFlow(Period.TOUT)
    private val _category = MutableStateFlow(TripCategoryFilter.TOUS)

    private val tripItems: StateFlow<List<TripItem>> = combine(trips, _addresses) { trips, addresses ->
        trips.map { trip ->
            val resolved = addresses[trip.summary.id] ?: tripAddressResolver.fallback(trip)
            TripItem(
                trip = trip,
                startAddress = resolved.start,
                endAddress = resolved.end,
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList(),
    )

    val journalState: StateFlow<TripJournalUiState> = combine(
        tripItems,
        _period,
        _category,
    ) { items, period, category ->
        val filtered = filterTripItems(items, period, category)
        TripJournalUiState(
            items = filtered,
            totals = tripJournalTotals(filtered),
            period = period,
            category = category,
            hasAnyTrips = items.isNotEmpty(),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TripJournalUiState(),
    )

    init {
        viewModelScope.launch {
            trips.collect { currentTrips ->
                val currentIds = currentTrips.map { it.summary.id }.toSet()
                _addresses.update { map -> map.filterKeys { it in currentIds } }
                requestedAddresses.retainAll { key -> key.substringBefore(':') in currentIds }
                currentTrips.forEach { trip ->
                    val id = trip.summary.id
                    val active = trip.summary.endTime == null
                    val canResolve = !active || trip.points.isNotEmpty()
                    if (!canResolve) return@forEach
                    val key = if (active) "$id:start" else "$id:end"
                    if (requestedAddresses.add(key)) {
                        launch { resolveAddresses(trip) }
                    }
                }
            }
        }
    }

    private suspend fun resolveAddresses(trip: Trip) {
        val addresses = tripAddressResolver.resolve(trip)
        _addresses.update { map ->
            map + (trip.summary.id to addresses)
        }
    }

    fun selectPeriod(period: Period) {
        _period.value = period
    }

    fun selectCategory(category: TripCategoryFilter) {
        _category.value = category
    }

    fun deleteTrip(id: String) {
        viewModelScope.launch {
            tripRepository.deleteTrip(id)
            SyncScheduling.requestImmediate(appContext)
        }
    }
}
