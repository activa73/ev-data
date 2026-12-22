package com.r5companion.ui.vehicle

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.r5companion.domain.model.TelemetrySnapshot
import com.r5companion.domain.repository.SettingsRepository
import com.r5companion.domain.repository.TelemetryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class VehicleDetailsUiState(
    val telemetry: TelemetrySnapshot? = null,
    val profileName: String? = null,
)

@HiltViewModel
class VehicleDetailsViewModel @Inject constructor(
    telemetryRepository: TelemetryRepository,
    settingsRepository: SettingsRepository,
) : ViewModel() {

    val uiState: StateFlow<VehicleDetailsUiState> = combine(
        telemetryRepository.observeSnapshot(),
        settingsRepository.settings,
    ) { telemetry, settings ->
        VehicleDetailsUiState(
            telemetry = telemetry,
            profileName = settings.activeProfile.name,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = VehicleDetailsUiState(),
    )
}
