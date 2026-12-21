package com.r5companion.ui.charges

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.r5companion.domain.model.Charge
import com.r5companion.domain.repository.ChargeRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class ChargesViewModel @Inject constructor(
    chargeRepository: ChargeRepository,
) : ViewModel() {

    val charges: StateFlow<List<Charge>> = chargeRepository.observeCharges()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )
}
