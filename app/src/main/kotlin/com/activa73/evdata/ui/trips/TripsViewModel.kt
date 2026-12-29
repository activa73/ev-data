package com.activa73.evdata.ui.trips

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.activa73.evdata.data.geocoding.TripAddressResolver
import com.activa73.evdata.data.geocoding.TripAddresses
import com.activa73.evdata.data.worker.SyncScheduling
import com.activa73.evdata.domain.model.Charge
import com.activa73.evdata.domain.model.Trip
import com.activa73.evdata.domain.repository.ChargeRepository
import com.activa73.evdata.domain.repository.SyncRepository
import com.activa73.evdata.domain.repository.TripRepository
import com.activa73.evdata.domain.usecase.MergeTripsPreview
import com.activa73.evdata.domain.usecase.MergeTripsResult
import com.activa73.evdata.domain.usecase.MergeTripsUseCase
import com.activa73.evdata.domain.usecase.Period
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class TripItem(
    val trip: Trip,
    val startAddress: String,
    val endAddress: String,
    val consumptionSeries: ConsumptionSeries? = null,
)

data class TripJournalUiState(
    val items: List<TripItem> = emptyList(),
    val totals: TripJournalTotals = TripJournalTotals(),
    val period: Period = Period.TOUT,
    val category: TripCategoryFilter = TripCategoryFilter.TOUS,
    val hasAnyTrips: Boolean = false,
    val referenceConsumptionKwh100Km: Double? = null,
    val sinceLastCharge: SinceLastChargeSummary? = null,
)

data class TripActionError(
    val title: String,
    val message: String,
)

data class TripMergeUiState(
    val selectionMode: Boolean = false,
    val selectedIds: List<String> = emptyList(),
    val canMergeSelected: Boolean = false,
    val preview: MergeTripsPreview? = null,
    val pendingDeleteIds: List<String> = emptyList(),
    val isMerging: Boolean = false,
    val isDeleting: Boolean = false,
    val actionError: TripActionError? = null,
    val mergedTripId: String? = null,
)

@HiltViewModel
class TripsViewModel @Inject constructor(
    private val tripRepository: TripRepository,
    private val chargeRepository: ChargeRepository,
    private val tripAddressResolver: TripAddressResolver,
    private val mergeTripsUseCase: MergeTripsUseCase,
    private val syncRepository: SyncRepository,
    @ApplicationContext private val appContext: Context,
) : ViewModel() {

    private var syncInFlight = false

    private val trips: StateFlow<List<Trip>> = tripRepository.observeTrips()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    private val charges: StateFlow<List<Charge>> = chargeRepository.observeCharges()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    private val _addresses = MutableStateFlow<Map<String, TripAddresses>>(emptyMap())
    private val requestedAddresses = mutableSetOf<String>()

    private val _period = MutableStateFlow(Period.TOUT)
    private val _category = MutableStateFlow(TripCategoryFilter.TOUS)
    private val _mergeState = MutableStateFlow(TripMergeUiState())
    val mergeState: StateFlow<TripMergeUiState> = _mergeState
    private var previewJob: Job? = null

    private val tripItems: StateFlow<List<TripItem>> = combine(trips, _addresses) { trips, addresses ->
        trips.map { trip ->
            val resolved = addresses[trip.summary.id] ?: tripAddressResolver.fallback(trip)
            TripItem(
                trip = trip,
                startAddress = resolved.start,
                endAddress = resolved.end,
                consumptionSeries = computeConsumptionSeries(trip.points),
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList(),
    )

    private val referenceConsumption: StateFlow<Double?> = tripItems
        .map { items -> computeReferenceConsumptionKwh100Km(items.map { it.trip }) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = null,
        )

    private val sinceLastCharge: StateFlow<SinceLastChargeSummary?> = combine(
        tripItems,
        charges,
    ) { items, charges ->
        computeSinceLastCharge(items, charges)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = null,
    )

    val journalState: StateFlow<TripJournalUiState> = combine(
        tripItems,
        _period,
        _category,
        referenceConsumption,
        sinceLastCharge,
    ) { items, period, category, reference, sinceLastCharge ->
        val filtered = filterTripItems(items, period, category)
        TripJournalUiState(
            items = filtered,
            totals = tripJournalTotals(filtered),
            period = period,
            category = category,
            hasAnyTrips = items.isNotEmpty(),
            referenceConsumptionKwh100Km = reference,
            sinceLastCharge = sinceLastCharge,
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

    fun requestDeleteSelected() {
        val state = _mergeState.value
        if (!state.selectionMode || state.isMerging || state.isDeleting || state.selectedIds.isEmpty()) {
            return
        }
        val selected = state.selectedIds
        if (hasActiveTrip(selected)) {
            _mergeState.update {
                it.copy(
                    pendingDeleteIds = emptyList(),
                    preview = null,
                    actionError = TripActionError(
                        title = "Suppression impossible",
                        message = "Un trajet en cours ne peut pas être supprimé. " +
                            "Terminez-le ou désélectionnez-le.",
                    ),
                )
            }
            return
        }
        _mergeState.update {
            it.copy(
                pendingDeleteIds = selected,
                preview = null,
                actionError = null,
            )
        }
    }

    fun dismissDeleteConfirmation() {
        _mergeState.update { it.copy(pendingDeleteIds = emptyList()) }
    }

    fun confirmDeleteSelected() {
        val state = _mergeState.value
        val ids = state.pendingDeleteIds
        if (ids.isEmpty() || state.isMerging || state.isDeleting) return
        if (hasActiveTrip(ids)) {
            _mergeState.update {
                it.copy(
                    pendingDeleteIds = emptyList(),
                    actionError = TripActionError(
                        title = "Suppression impossible",
                        message = "Un trajet en cours ne peut pas être supprimé. " +
                            "Terminez-le ou désélectionnez-le.",
                    ),
                )
            }
            return
        }
        previewJob?.cancel()
        _mergeState.update {
            it.copy(
                pendingDeleteIds = emptyList(),
                isDeleting = true,
                actionError = null,
            )
        }
        viewModelScope.launch {
            runCatching { tripRepository.deleteTrips(ids) }.fold(
                onSuccess = {
                    SyncScheduling.requestImmediate(appContext)
                    _mergeState.value = TripMergeUiState()
                },
                onFailure = { error ->
                    _mergeState.update {
                        it.copy(
                            isDeleting = false,
                            actionError = TripActionError(
                                title = "Suppression impossible",
                                message = error.message
                                    ?: "La suppression des trajets a échoué. Réessayez.",
                            ),
                        )
                    }
                },
            )
        }
    }

    fun startSelection(tripId: String) {
        previewJob?.cancel()
        _mergeState.value = TripMergeUiState(
            selectionMode = true,
            selectedIds = listOf(tripId),
        )
    }

    fun cancelSelection() {
        if (_mergeState.value.isDeleting) return
        previewJob?.cancel()
        _mergeState.value = TripMergeUiState()
    }

    fun toggleMergeSelection(tripId: String) {
        val state = _mergeState.value
        if (!state.selectionMode || state.isMerging || state.isDeleting) return
        if (tripItems.value.none { it.trip.summary.id == tripId }) return
        val selectedIds = state.selectedIds
        val updatedSelection = if (tripId in selectedIds) {
            selectedIds - tripId
        } else {
            selectedIds + tripId
        }
        previewJob?.cancel()
        val canMerge = updatedSelection.size == 2 &&
            updatedSelection.all(::isFinalizedTrip)
        _mergeState.update {
            it.copy(
                selectedIds = updatedSelection,
                canMergeSelected = canMerge,
                preview = null,
                pendingDeleteIds = emptyList(),
                actionError = null,
            )
        }
    }

    fun requestMergePreview() {
        val state = _mergeState.value
        if (!state.selectionMode || state.isMerging || state.isDeleting) return
        val selection = state.selectedIds
        if (selection.size != 2) {
            _mergeState.update {
                it.copy(
                    preview = null,
                    actionError = TripActionError(
                        title = "Fusion impossible",
                        message = "Sélectionnez exactement 2 trajets terminés pour fusionner.",
                    ),
                )
            }
            return
        }
        if (!selection.all(::isFinalizedTrip)) {
            _mergeState.update {
                it.copy(
                    preview = null,
                    actionError = TripActionError(
                        title = "Fusion impossible",
                        message = "Les deux trajets doivent être terminés pour être fusionnés.",
                    ),
                )
            }
            return
        }
        previewJob?.cancel()
        previewJob = viewModelScope.launch {
            mergeTripsUseCase.preview(selection[0], selection[1]).fold(
                onSuccess = { preview ->
                    if (_mergeState.value.selectedIds == selection) {
                        _mergeState.update { it.copy(preview = preview, actionError = null) }
                    }
                },
                onFailure = { error ->
                    if (_mergeState.value.selectedIds == selection) {
                        _mergeState.update {
                            it.copy(
                                preview = null,
                                actionError = TripActionError(
                                    title = "Fusion impossible",
                                    message = error.message ?: "Fusion impossible.",
                                ),
                            )
                        }
                    }
                },
            )
        }
    }

    private fun hasActiveTrip(ids: List<String>): Boolean =
        ids.any { id ->
            tripItems.value.any { it.trip.summary.id == id && it.trip.summary.endTime == null }
        }

    private fun isFinalizedTrip(id: String): Boolean =
        tripItems.value.firstOrNull { it.trip.summary.id == id }
            ?.trip
            ?.summary
            ?.endTime != null

    fun dismissMergePreview() {
        previewJob?.cancel()
        _mergeState.update { it.copy(preview = null) }
    }

    fun confirmMerge() {
        val state = _mergeState.value
        val selection = state.selectedIds
        if (state.preview == null || state.isMerging || state.isDeleting || selection.size != 2) {
            return
        }
        previewJob?.cancel()
        _mergeState.update { it.copy(isMerging = true, actionError = null) }
        viewModelScope.launch {
            when (val result = mergeTripsUseCase.merge(selection[0], selection[1])) {
                is MergeTripsResult.Success -> {
                    SyncScheduling.requestImmediate(appContext)
                    _mergeState.value = TripMergeUiState(mergedTripId = result.tripId)
                }
                is MergeTripsResult.Failure -> {
                    _mergeState.update {
                        it.copy(
                            isMerging = false,
                            preview = null,
                            actionError = TripActionError(
                                title = "Fusion impossible",
                                message = result.message,
                            ),
                        )
                    }
                }
            }
        }
    }

    fun dismissActionError() {
        _mergeState.update { it.copy(actionError = null) }
    }

    fun consumeMergedTripNavigation() {
        _mergeState.update { it.copy(mergedTripId = null) }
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
