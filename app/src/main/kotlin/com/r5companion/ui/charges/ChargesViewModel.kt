package com.r5companion.ui.charges

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.r5companion.data.datastore.VehicleProfilePresets
import com.r5companion.domain.model.Charge
import com.r5companion.domain.repository.ChargeRepository
import com.r5companion.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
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

    val simulations: StateFlow<List<Charge>> = settingsRepository.activeVehicleSpecs
        .map { specs -> buildSimulatedCharges(specs) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = buildSimulatedCharges(VehicleProfilePresets.default()),
        )

    fun deleteCharge(id: String) {
        viewModelScope.launch { chargeRepository.deleteCharge(id) }
    }
}
