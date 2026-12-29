package com.activa73.evdata.ui.trips

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.activa73.evdata.data.geocoding.TripAddressResolver
import com.activa73.evdata.data.geocoding.TripAddresses
import com.activa73.evdata.data.worker.SyncScheduling
import com.activa73.evdata.domain.model.Trip
import com.activa73.evdata.domain.repository.SyncRepository
import com.activa73.evdata.domain.repository.TripRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import android.content.Context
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
    private val tripRepository: TripRepository,
    private val tripAddressResolver: TripAddressResolver,
    private val syncRepository: SyncRepository,
    savedStateHandle: SavedStateHandle,
    @ApplicationContext private val appContext: Context,
) : ViewModel() {

    private var syncInFlight = false

    private val tripId: String = savedStateHandle.get<String>("tripId").orEmpty()
    private val _addresses = MutableStateFlow<TripAddresses?>(null)
    private var resolvedTripKey: String? = null
    private var resolvedStartKey: String? = null
    private var addressesTripId: String? = null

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

    fun updateCategory(category: String) {
        val current = trip.value ?: return
        if (current.summary.category == category) return
        viewModelScope.launch {
            tripRepository.updateTrip(
                current.copy(
                    summary = current.summary.copy(
                        category = category,
                        isSynced = false,
                    ),
                ),
            )
            SyncScheduling.requestImmediate(appContext)
        }
    }

    fun updateDriverLabel(label: String?) {
        val current = trip.value ?: return
        val normalized = label?.trim()?.takeIf { it.isNotEmpty() }
        if (current.summary.driverLabel == normalized) return
        viewModelScope.launch {
            tripRepository.updateTrip(
                current.copy(
                    summary = current.summary.copy(
                        driverLabel = normalized,
                        isSynced = false,
                    ),
                ),
            )
            SyncScheduling.requestImmediate(appContext)
        }
    }

    init {
        viewModelScope.launch {
            trip.collect { currentTrip ->
                if (currentTrip == null) return@collect
                val id = currentTrip.summary.id
                if (addressesTripId != id) {
                    addressesTripId = id
                    resolvedTripKey = null
                    resolvedStartKey = null
                    _addresses.value = null
                }
                val points = currentTrip.points
                if (currentTrip.summary.endTime == null) {
                    val first = points.firstOrNull()
                    if (first != null) {
                        val startKey = "$id:${first.latitude}:${first.longitude}"
                        if (resolvedStartKey != startKey) {
                            resolvedStartKey = startKey
                            launch {
                                val resolved = tripAddressResolver.resolve(currentTrip)
                                val latest = trip.value
                                if (latest?.summary?.id == id && latest.summary.endTime == null) {
                                    _addresses.value = resolved
                                }
                            }
                        }
                    }
                    return@collect
                }
                if (points.isNotEmpty()) {
                    val first = points.first()
                    val last = points.last()
                    val tripKey = "$id:${points.size}:${first.latitude}:${first.longitude}:" +
                        "${last.latitude}:${last.longitude}"
                    if (tripKey != resolvedTripKey) {
                        resolvedTripKey = tripKey
                        launch {
                            val resolved = tripAddressResolver.resolve(currentTrip)
                            val latest = trip.value
                            if (latest?.summary?.id == id && latest.points.isNotEmpty()) {
                                _addresses.value = resolved
                            }
                        }
                    }
                }
            }
        }
    }

    fun syncNow() {
        if (syncInFlight) return
        syncInFlight = true
        viewModelScope.launch {
            try {
                runCatching { syncRepository.syncUnsynced() }
            } finally {
                syncInFlight = false
            }
        }
    }
}
