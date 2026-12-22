package com.r5companion.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.r5companion.domain.model.TelemetrySnapshot
import com.r5companion.domain.model.TelemetrySource
import com.r5companion.domain.model.VehicleSpecs
import com.r5companion.domain.repository.SettingsRepository
import com.r5companion.domain.repository.TelemetryRepository
import com.r5companion.domain.repository.TripAutoDetectionController
import com.r5companion.domain.usecase.DetectVehicleProfileUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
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
    detectVehicleProfileUseCase: DetectVehicleProfileUseCase,
) : ViewModel() {

    init {
        viewModelScope.launch {
            telemetryRepository.observeSnapshot()
                .mapNotNull { snapshot ->
                    snapshot.takeIf { it.source == TelemetrySource.KAMEREON }
                        ?.details?.identity?.vcd
                }
                .distinctUntilChanged()
                .collect { vcd ->
                    runCatching { detectVehicleProfileUseCase.reconcileBatteryFromVcd(vcd) }
                }
        }
    }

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
