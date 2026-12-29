package com.activa73.evdata.ui.charges

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.activa73.evdata.data.geocoding.ChargeAddressResolver
import com.activa73.evdata.data.worker.SyncScheduling
import com.activa73.evdata.domain.model.Charge
import com.activa73.evdata.domain.repository.ChargeRepository
import com.activa73.evdata.domain.repository.SyncRepository
import com.activa73.evdata.domain.repository.TelemetryRepository
import com.activa73.evdata.domain.usecase.Period
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ChargeItem(
    val charge: Charge,
    val address: String,
)

data class ChargesJournalUiState(
    val charges: List<ChargeItem> = emptyList(),
    val totals: ChargeJournalTotals = ChargeJournalTotals(),
    val period: Period = Period.TOUT,
    val location: ChargeLocationFilter = ChargeLocationFilter.Tous,
    val locationOptions: List<ChargeLocationOption> = listOf(
        ChargeLocationOption(ChargeLocationFilter.Tous, "Tous"),
    ),
    val hasAnyCharges: Boolean = false,
    val activeChargeTargetSocPct: Int? = null,
)

@HiltViewModel
class ChargesViewModel @Inject constructor(
    private val chargeRepository: ChargeRepository,
    private val chargeEditManager: ChargeEditManager,
    private val chargeAddressResolver: ChargeAddressResolver,
    private val telemetryRepository: TelemetryRepository,
    private val syncRepository: SyncRepository,
    @ApplicationContext private val appContext: Context,
) : ViewModel() {

    private var syncInFlight = false

    private val charges: StateFlow<List<Charge>> = chargeRepository.observeCharges()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    private val _addresses = MutableStateFlow<Map<String, String>>(emptyMap())
    private val requestedAddresses = mutableSetOf<String>()

    private val _period = MutableStateFlow(Period.TOUT)
    private val _location = MutableStateFlow<ChargeLocationFilter>(ChargeLocationFilter.Tous)

    private val realChargeItems: StateFlow<List<ChargeItem>> = combine(charges, _addresses) { list, addresses ->
        list.map { charge ->
            ChargeItem(
                charge = charge,
                address = addresses[charge.id] ?: chargeAddressResolver.fallback(charge),
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList(),
    )

    private val activeChargeTargetSoc: StateFlow<Int?> = telemetryRepository.observeSnapshot()
        .map { snapshot -> snapshot.details?.evSettings?.socTargetPct }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = null,
        )

    val journalState: StateFlow<ChargesJournalUiState> = combine(
        realChargeItems,
        _period,
        _location,
        activeChargeTargetSoc,
    ) { real, period, location, targetSoc ->
        val filteredReal = filterChargeItems(real, period, location)
        ChargesJournalUiState(
            charges = filteredReal,
            totals = chargeJournalTotals(filteredReal),
            period = period,
            location = location,
            locationOptions = chargeLocationOptions(real),
            hasAnyCharges = real.isNotEmpty(),
            activeChargeTargetSocPct = targetSoc,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ChargesJournalUiState(),
    )

    init {
        viewModelScope.launch {
            charges.collect { list -> resolveMissingAddresses(list) }
        }
    }

    private fun resolveMissingAddresses(list: List<Charge>) {
        list.forEach { charge ->
            if (requestedAddresses.add(charge.id)) {
                viewModelScope.launch {
                    val address = chargeAddressResolver.resolve(charge)
                    _addresses.update { it + (charge.id to address) }
                }
            }
        }
    }

    fun updateChargeCost(id: String, costEur: Double) {
        viewModelScope.launch { chargeEditManager.updateCost(id, costEur) }
    }

    fun updateChargeCategory(id: String, category: String) {
        viewModelScope.launch { chargeEditManager.updateCategory(id, category) }
    }

    fun updateChargeDriverLabel(id: String, label: String?) {
        viewModelScope.launch { chargeEditManager.updateDriverLabel(id, label) }
    }

    fun selectPeriod(period: Period) {
        _period.value = period
    }

    fun selectLocation(location: ChargeLocationFilter) {
        _location.value = location
    }

    fun deleteCharge(id: String) {
        viewModelScope.launch {
            chargeRepository.deleteCharge(id)
            SyncScheduling.requestImmediate(appContext)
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
