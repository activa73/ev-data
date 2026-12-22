package com.r5companion.ui.trips

import androidx.lifecycle.SavedStateHandle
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class TripDetailViewModel @Inject constructor(
    tripRepository: TripRepository,
    private val tripAddressResolver: TripAddressResolver,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val tripId: String = savedStateHandle.get<String>("tripId").orEmpty()
    private val _addresses = MutableStateFlow<TripAddresses?>(null)
    private var resolvedTripId: String? = null

    val trip: StateFlow<Trip?> = tripRepository.observeTrips()
        .map { trips -> trips.firstOrNull { it.summary.id == tripId } }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = null,
        )

    val tripItem: StateFlow<TripItem?> = combine(trip, _addresses) { currentTrip, addresses ->
        currentTrip?.let { trip ->
            val resolved = addresses ?: tripAddressResolver.fallback(trip)
            TripItem(
                trip = trip,
                startAddress = resolved.start,
                endAddress = resolved.end,
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = null,
    )

    init {
        viewModelScope.launch {
            trip.collect { currentTrip ->
                if (currentTrip != null && currentTrip.summary.id != resolvedTripId) {
                    resolvedTripId = currentTrip.summary.id
                    launch {
                        val resolved = tripAddressResolver.resolve(currentTrip)
                        if (currentTrip.summary.id == resolvedTripId) {
                            _addresses.value = resolved
                        }
                    }
                }
            }
        }
    }
}
