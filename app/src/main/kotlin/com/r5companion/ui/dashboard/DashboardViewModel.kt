package com.r5companion.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.r5companion.domain.model.TelemetrySnapshot
import com.r5companion.domain.model.VehicleSpecs
import com.r5companion.domain.repository.SettingsRepository
import com.r5companion.domain.repository.TelemetryRepository
import com.r5companion.domain.repository.TripAutoDetectionController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class DashboardUiState(
    val telemetry: TelemetrySnapshot? = null,
    val profile: VehicleSpecs? = null,
)

@HiltViewModel
class DashboardViewModel @Inject constructor(
    telemetryRepository: TelemetryRepository,
    settingsRepository: SettingsRepository,
    tripAutoDetectionController: TripAutoDetectionController,
) : ViewModel() {

    val uiState: StateFlow<DashboardUiState> = combine(
        telemetryRepository.observeSnapshot(),
        settingsRepository.settings,
    ) { telemetry, settings ->
        runCatching { tripAutoDetectionController.evaluate(telemetry) }
        DashboardUiState(telemetry = telemetry, profile = settings.activeProfile)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DashboardUiState(),
    )
}
