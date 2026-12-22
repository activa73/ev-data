package com.r5companion.ui.charges

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.r5companion.data.datastore.VehicleProfilePresets
import com.r5companion.domain.model.Charge
import com.r5companion.domain.repository.ChargeRepository
import com.r5companion.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ChargesViewModel @Inject constructor(
    private val chargeRepository: ChargeRepository,
    settingsRepository: SettingsRepository,
) : ViewModel() {

    val charges: StateFlow<List<Charge>> = chargeRepository.observeCharges()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    private val simulationCosts = MutableStateFlow<Map<String, Double>>(emptyMap())

    val simulations: StateFlow<List<Charge>> = combine(
        settingsRepository.activeVehicleSpecs,
        simulationCosts,
    ) { specs, costOverrides ->
        buildSimulatedCharges(specs).map { charge ->
            costOverrides[charge.id]?.let { charge.copy(costEur = it) } ?: charge
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = buildSimulatedCharges(VehicleProfilePresets.default()),
    )

    fun updateChargeCost(id: String, costEur: Double) {
        if (!costEur.isFinite() || costEur < 0.0) return
        val realCharge = charges.value.firstOrNull { it.id == id }
        if (realCharge != null) {
            viewModelScope.launch {
                chargeRepository.updateCharge(
                    realCharge.copy(
                        costEur = costEur,
                        isSynced = false,
                    ),
                )
            }
        } else if (simulations.value.any { it.id == id }) {
            simulationCosts.update { costs -> costs + (id to costEur) }
        }
    }

    fun deleteCharge(id: String) {
        viewModelScope.launch { chargeRepository.deleteCharge(id) }
    }
}
