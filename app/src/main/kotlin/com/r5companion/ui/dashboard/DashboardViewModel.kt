package com.r5companion.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.r5companion.domain.model.TelemetrySnapshot
import com.r5companion.domain.model.TelemetrySource
import com.r5companion.domain.model.Trip
import com.r5companion.domain.model.VehicleSpecs
import com.r5companion.domain.repository.SettingsRepository
import com.r5companion.domain.repository.TelemetryRepository
import com.r5companion.domain.repository.TripAutoDetectionController
import com.r5companion.domain.repository.TripRepository
import com.r5companion.domain.usecase.DetectVehicleProfileUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DashboardUiState(
    val telemetry: TelemetrySnapshot? = null,
    val profile: VehicleSpecs? = null,
    val isRefreshing: Boolean = false,
    val refreshFailed: Boolean = false,
)

@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val telemetryRepository: TelemetryRepository,
    settingsRepository: SettingsRepository,
    tripRepository: TripRepository,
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

    private val _isRefreshing = MutableStateFlow(false)
    private val _refreshFailed = MutableStateFlow(false)
    private val _refreshedTelemetry = MutableStateFlow<TelemetrySnapshot?>(null)

    val lastTrip: StateFlow<Trip?> = tripRepository.observeTrips()
        .map { trips -> trips.maxByOrNull { it.summary.startTime } }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = null,
        )

    val uiState: StateFlow<DashboardUiState> = combine(
        telemetryRepository.observeSnapshot(),
        settingsRepository.settings,
        _isRefreshing,
        _refreshFailed,
        _refreshedTelemetry,
    ) { telemetry, settings, isRefreshing, refreshFailed, refreshedTelemetry ->
        val latestTelemetry = if (
            refreshedTelemetry != null &&
            refreshedTelemetry.timestamp.toEpochMilliseconds() >=
            telemetry.timestamp.toEpochMilliseconds()
        ) {
            refreshedTelemetry
        } else {
            telemetry
        }
        runCatching { tripAutoDetectionController.evaluate(latestTelemetry) }
        DashboardUiState(
            telemetry = latestTelemetry,
            profile = settings.activeProfile,
            isRefreshing = isRefreshing,
            refreshFailed = refreshFailed,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DashboardUiState(),
    )

    fun refresh() {
        if (_isRefreshing.value) return
        viewModelScope.launch {
            _isRefreshing.value = true
            _refreshFailed.value = false
            val result = runCatching { telemetryRepository.snapshot() }
            result.fold(
                onSuccess = { snapshot -> _refreshedTelemetry.value = snapshot },
                onFailure = { _refreshFailed.value = true },
            )
            _isRefreshing.value = false
        }
    }
}
