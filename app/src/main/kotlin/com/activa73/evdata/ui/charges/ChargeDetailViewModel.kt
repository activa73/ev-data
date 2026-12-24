package com.activa73.evdata.ui.charges

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.activa73.evdata.data.geocoding.ChargeAddressResolver
import com.activa73.evdata.domain.model.Charge
import com.activa73.evdata.domain.repository.ChargeRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface ChargeDetailUiState {
    data object Loading : ChargeDetailUiState
    data object NotFound : ChargeDetailUiState
    data class Loaded(val item: ChargeItem) : ChargeDetailUiState
}

@HiltViewModel
class ChargeDetailViewModel @Inject constructor(
    private val chargeRepository: ChargeRepository,
    private val chargeAddressResolver: ChargeAddressResolver,
    private val chargeEditManager: ChargeEditManager,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val chargeId: String = savedStateHandle.get<String>("chargeId").orEmpty()
    private val address = MutableStateFlow<String?>(null)

    private val chargeFlow = if (chargeId.isBlank()) {
        flowOf(null)
    } else {
        chargeRepository.observeCharge(chargeId)
    }

    val uiState: StateFlow<ChargeDetailUiState> = combine(chargeFlow, address) { charge, resolvedAddress ->
        if (charge == null) {
            ChargeDetailUiState.NotFound
        } else {
            ChargeDetailUiState.Loaded(
                ChargeItem(
                    charge = charge,
                    address = resolvedAddress ?: chargeAddressResolver.fallback(charge),
                ),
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
}
