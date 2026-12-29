package com.activa73.evdata.ui.charges

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.activa73.evdata.data.geocoding.ChargeAddressResolver
import com.activa73.evdata.domain.model.Charge
import com.activa73.evdata.domain.model.ChargeSample
import com.activa73.evdata.domain.repository.ChargeRepository
import com.activa73.evdata.domain.repository.ChargeSampleRepository
import com.activa73.evdata.domain.repository.SyncRepository
import com.activa73.evdata.domain.repository.TelemetryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface ChargeDetailUiState {
    data object Loading : ChargeDetailUiState
    data object NotFound : ChargeDetailUiState
    data class Loaded(
        val item: ChargeItem,
        val targetSocPct: Int? = null,
        val currentBatteryPct: Int? = null,
        val samples: List<ChargeSample> = emptyList(),
    ) : ChargeDetailUiState
}

private data class ChargeTelemetryInfo(
    val targetSocPct: Int? = null,
    val batteryPct: Int? = null,
)

@HiltViewModel
class ChargeDetailViewModel @Inject constructor(
    private val chargeRepository: ChargeRepository,
    private val chargeAddressResolver: ChargeAddressResolver,
    private val chargeEditManager: ChargeEditManager,
    private val chargeSampleRepository: ChargeSampleRepository,
    private val syncRepository: SyncRepository,
    telemetryRepository: TelemetryRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private var syncInFlight = false

    private val chargeId: String = savedStateHandle.get<String>("chargeId").orEmpty()
    private val address = MutableStateFlow<String?>(null)

    private val chargeFlow = if (chargeId.isBlank()) {
        flowOf(null)
    } else {
        chargeRepository.observeCharge(chargeId)
    }

    private val telemetryFlow = telemetryRepository.observeSnapshot()
        .map { snapshot ->
            ChargeTelemetryInfo(
                targetSocPct = snapshot.details?.evSettings?.socTargetPct,
                batteryPct = snapshot.batteryPct,
            )
        }
        .distinctUntilChanged()

    private val samplesFlow = if (chargeId.isBlank()) {
        flowOf(emptyList<ChargeSample>())
    } else {
        chargeSampleRepository.observeSamples(chargeId)
    }

    val uiState: StateFlow<ChargeDetailUiState> = combine(
        chargeFlow,
        address,
        telemetryFlow,
        samplesFlow,
    ) { charge, resolvedAddress, telemetryInfo, samples ->
        if (charge == null) {
            ChargeDetailUiState.NotFound
        } else {
            ChargeDetailUiState.Loaded(
                item = ChargeItem(
                    charge = charge,
                    address = resolvedAddress ?: chargeAddressResolver.fallback(charge),
                ),
                targetSocPct = telemetryInfo.targetSocPct,
                currentBatteryPct = telemetryInfo.batteryPct,
                samples = samples,
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ChargeDetailUiState.Loading,
    )

    init {
        viewModelScope.launch {
            var resolvedKey: String? = null
            var latestCharge: Charge? = null
            chargeFlow.collect { charge ->
                latestCharge = charge
                if (charge == null) {
                    resolvedKey = null
                    address.value = null
                    return@collect
                }
                val key = "${charge.id}:${charge.latitude}:${charge.longitude}"
                if (resolvedKey != key) {
                    resolvedKey = key
                    address.value = null
                    launch {
                        val resolved = chargeAddressResolver.resolve(charge)
                        if (latestCharge?.id == charge.id && resolvedKey == key) {
                            address.value = resolved
                        }
                    }
                }
            }
        }
    }

    fun updateCategory(id: String, category: String) {
        viewModelScope.launch { chargeEditManager.updateCategory(id, category) }
    }

    fun updateCost(id: String, costEur: Double) {
        viewModelScope.launch { chargeEditManager.updateCost(id, costEur) }
    }

    fun updateDriverLabel(id: String, label: String?) {
        viewModelScope.launch { chargeEditManager.updateDriverLabel(id, label) }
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
