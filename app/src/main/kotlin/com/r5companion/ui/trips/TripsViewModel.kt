package com.r5companion.ui.trips

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.r5companion.data.geocoding.ReverseGeocoder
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
import java.util.Locale
import javax.inject.Inject

data class TripAddresses(
    val start: String,
    val end: String,
)

data class TripItem(
    val trip: Trip,
    val startAddress: String,
    val endAddress: String,
)

@HiltViewModel
class TripsViewModel @Inject constructor(
    private val tripRepository: TripRepository,
    private val reverseGeocoder: ReverseGeocoder,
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
            val points = trip.points.sortedBy { it.sequence }
            val resolved = addresses[trip.summary.id]
            TripItem(
                trip = trip,
                startAddress = resolved?.start
                    ?: points.firstOrNull()?.let { fallbackAddress(it.latitude, it.longitude) }
                    ?: NO_POINT,
                endAddress = resolved?.end
                    ?: points.lastOrNull()?.let { fallbackAddress(it.latitude, it.longitude) }
                    ?: NO_POINT,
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
        val points = trip.points.sortedBy { it.sequence }
        val startPoint = points.firstOrNull()
        val endPoint = points.lastOrNull()
        val startAddress = startPoint?.let { point ->
            reverseGeocoder.resolve(point.latitude, point.longitude)
                ?: fallbackAddress(point.latitude, point.longitude)
        } ?: NO_POINT
        val endAddress = when {
            endPoint == null -> NO_POINT
            startPoint != null &&
                endPoint.latitude == startPoint.latitude &&
                endPoint.longitude == startPoint.longitude -> startAddress
            else -> reverseGeocoder.resolve(endPoint.latitude, endPoint.longitude)
                ?: fallbackAddress(endPoint.latitude, endPoint.longitude)
        }
        _addresses.update { map ->
            map + (trip.summary.id to TripAddresses(startAddress, endAddress))
        }
    }

    fun deleteTrip(id: String) {
        viewModelScope.launch { tripRepository.deleteTrip(id) }
    }

    private fun fallbackAddress(latitude: Double, longitude: Double): String =
        String.format(Locale.US, "%.4f, %.4f", latitude, longitude)

    private companion object {
        const val NO_POINT = "Adresse indisponible"
    }
}
