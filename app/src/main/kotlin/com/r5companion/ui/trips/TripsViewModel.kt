package com.r5companion.ui.trips

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.r5companion.data.geocoding.TripAddressResolver
import com.r5companion.data.geocoding.TripAddresses
import com.r5companion.domain.model.Trip
import com.r5companion.domain.repository.TripRepository
import dagger.hilt.android.lifecycle.HiltViewModel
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

@HiltViewModel
class TripsViewModel @Inject constructor(
    private val tripRepository: TripRepository,
    private val tripAddressResolver: TripAddressResolver,
) : ViewModel() {

    private val trips: StateFlow<List<Trip>> = tripRepository.observeTrips()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    private val _addresses = MutableStateFlow<Map<String, TripAddresses>>(emptyMap())
    private val requestedAddresses = mutableSetOf<String>()

    val tripItems: StateFlow<List<TripItem>> = combine(trips, _addresses) { trips, addresses ->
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

    init {
        viewModelScope.launch {
            trips.collect { currentTrips ->
                val currentIds = currentTrips.map { it.summary.id }.toSet()
                _addresses.update { map -> map.filterKeys { it in currentIds } }
                requestedAddresses.retainAll(currentIds)
                currentTrips.forEach { trip ->
                    val id = trip.summary.id
                    if (requestedAddresses.add(id)) {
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

    fun deleteTrip(id: String) {
        viewModelScope.launch { tripRepository.deleteTrip(id) }
    }
}
