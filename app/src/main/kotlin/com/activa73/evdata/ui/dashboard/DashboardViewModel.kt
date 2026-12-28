package com.activa73.evdata.ui.dashboard

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.activa73.evdata.data.bluetooth.BluetoothMacScanner
import com.activa73.evdata.data.datastore.TripDetectionStore
import com.activa73.evdata.data.geocoding.ChargeAddressResolver
import com.activa73.evdata.data.geocoding.TripAddressResolver
import com.activa73.evdata.data.geocoding.TripAddresses
import com.activa73.evdata.domain.model.Charge
import com.activa73.evdata.domain.model.TelemetrySnapshot
import com.activa73.evdata.domain.model.TelemetrySource
import com.activa73.evdata.domain.model.Trip
import com.activa73.evdata.domain.model.VehicleSpecs
import com.activa73.evdata.domain.repository.ChargeRepository
import com.activa73.evdata.domain.repository.SettingsRepository
import com.activa73.evdata.domain.repository.SyncRepository
import com.activa73.evdata.domain.repository.TelemetryRepository
import com.activa73.evdata.domain.repository.TripRepository
import com.activa73.evdata.domain.usecase.DetectVehicleProfileUseCase
import com.activa73.evdata.service.TripAutoStartRequirements
import com.activa73.evdata.ui.charges.ChargeItem
import com.activa73.evdata.ui.trips.TripItem
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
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
    private val settingsRepository: SettingsRepository,
    private val tripRepository: TripRepository,
    private val chargeRepository: ChargeRepository,
    private val syncRepository: SyncRepository,
    private val tripAddressResolver: TripAddressResolver,
    private val chargeAddressResolver: ChargeAddressResolver,
    private val bluetoothMacScanner: BluetoothMacScanner,
    private val tripDetectionStore: TripDetectionStore,
    detectVehicleProfileUseCase: DetectVehicleProfileUseCase,
    @ApplicationContext private val appContext: Context,
) : ViewModel() {

    private var bluetoothMacDetectionAttempted = false

    private val autoStartPermissionState = MutableStateFlow(
        TripAutoStartRequirements.check(appContext),
    )
    val autoStartReady: StateFlow<Boolean> = autoStartPermissionState
        .map { it.isReady }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = autoStartPermissionState.value.isReady,
        )

    fun refreshAutoStartStatus() {
        autoStartPermissionState.value = TripAutoStartRequirements.check(appContext)
    }

    private val _isRefreshing = MutableStateFlow(false)
    private val _refreshFailed = MutableStateFlow(false)
    private val _refreshedTelemetry = MutableStateFlow<TelemetrySnapshot?>(null)
    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing
    private val _syncFailed = MutableStateFlow(false)
    val syncFailed: StateFlow<Boolean> = _syncFailed

    private val lastTripRaw: StateFlow<Trip?> = tripRepository.observeTrips()
        .map { trips -> trips.maxByOrNull { it.summary.startTime } }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = null,
        )

    val tripActive: StateFlow<Boolean> = tripRepository.observeTrips()
        .map { trips -> trips.any { it.summary.endTime == null } }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = false,
        )

    val autoTripActive: StateFlow<Boolean> = combine(
        tripActive,
        tripDetectionStore.autoRecordingActive,
    ) { active, auto -> active && auto }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = false,
        )

    val pendingSyncCount: StateFlow<Int> = combine(
        tripRepository.observeTrips(),
        chargeRepository.observeCharges(),
        settingsRepository.settings,
    ) { trips: List<Trip>, charges: List<Charge>, settings ->
        countPendingSync(trips, charges, settings.telemetrySource)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = 0,
    )

    private val lastTripAddresses = MutableStateFlow<TripAddresses?>(null)

    val lastTrip: StateFlow<TripItem?> = combine(lastTripRaw, lastTripAddresses) { trip, addresses ->
        if (trip == null) {
            null
        } else {
            val resolved = addresses ?: tripAddressResolver.fallback(trip)
            TripItem(
                trip = trip,
                startAddress = resolved.start,
                endAddress = resolved.end,
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = null,
    )

    private val lastChargeRaw: StateFlow<Charge?> = chargeRepository.observeCharges()
        .map { charges -> charges.maxByOrNull { it.startTime } }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = null,
        )

    private val lastChargeAddress = MutableStateFlow<String?>(null)

    val lastCharge: StateFlow<ChargeItem?> = combine(lastChargeRaw, lastChargeAddress) { charge, address ->
        if (charge == null) {
            null
        } else {
            ChargeItem(
                charge = charge,
                address = address ?: chargeAddressResolver.fallback(charge),
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = null,
    )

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
        viewModelScope.launch {
            var addressesTripId: String? = null
            var resolvedStartKey: String? = null
            var resolvedEndKey: String? = null
            lastTripRaw.collect { trip ->
                if (trip == null) {
                    addressesTripId = null
                    resolvedStartKey = null
                    resolvedEndKey = null
                    lastTripAddresses.value = null
                    return@collect
                }
                val id = trip.summary.id
                if (addressesTripId != id) {
                    addressesTripId = id
                    resolvedStartKey = null
                    resolvedEndKey = null
                    lastTripAddresses.value = null
                }
                val points = trip.points
                if (trip.summary.endTime == null) {
                    val first = points.firstOrNull()
                    if (first != null) {
                        val startKey = "$id:${first.latitude}:${first.longitude}"
                        if (resolvedStartKey != startKey) {
                            resolvedStartKey = startKey
                            launch {
                                val resolved = tripAddressResolver.resolve(trip)
                                val latest = lastTripRaw.value
                                if (latest?.summary?.id == id && latest.summary.endTime == null) {
                                    lastTripAddresses.value = resolved
                                }
                            }
                        }
                    }
                } else if (points.isNotEmpty()) {
                    val first = points.first()
                    val last = points.last()
                    val endKey = "$id:${points.size}:${first.latitude}:${first.longitude}:" +
                        "${last.latitude}:${last.longitude}"
                    if (resolvedEndKey != endKey) {
                        resolvedEndKey = endKey
                        launch {
                            val resolved = tripAddressResolver.resolve(trip)
                            val latest = lastTripRaw.value
                            if (latest?.summary?.id == id && latest.points.isNotEmpty()) {
                                lastTripAddresses.value = resolved
                            }
                        }
                    }
                }
            }
        }
        viewModelScope.launch {
            var resolvedChargeId: String? = null
            lastChargeRaw.collect { charge ->
                if (charge == null) {
                    resolvedChargeId = null
                    lastChargeAddress.value = null
                    return@collect
                }
                if (resolvedChargeId != charge.id) {
                    resolvedChargeId = charge.id
                    lastChargeAddress.value = null
                    launch {
                        val resolved = chargeAddressResolver.resolve(charge)
                        if (lastChargeRaw.value?.id == charge.id) {
                            lastChargeAddress.value = resolved
                        }
                    }
                }
            }
        }
    }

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

    fun autoDetectBluetoothMac() {
        if (bluetoothMacDetectionAttempted) return
        if (!bluetoothMacScanner.hasBluetoothPermissions()) return
        bluetoothMacDetectionAttempted = true
        viewModelScope.launch {
            val currentSettings = settingsRepository.settings.first()
            val needVehicleMac = currentSettings.bluetoothMacAddress.isNullOrBlank()
            val needObdMac = currentSettings.obdDeviceMacAddress.isNullOrBlank()
            if (!needVehicleMac && !needObdMac) return@launch
            val likely = bluetoothMacScanner.findLikelyBluetoothMacs()
            val latestSettings = settingsRepository.settings.first()
            if (likely.vehicle != null &&
                latestSettings.bluetoothMacAddress.isNullOrBlank()
            ) {
                settingsRepository.setBluetoothMacAddress(likely.vehicle.address)
            }
            if (likely.obd != null &&
                latestSettings.obdDeviceMacAddress.isNullOrBlank()
            ) {
                settingsRepository.setObdDeviceMacAddress(likely.obd.address)
            }
        }
    }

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

    fun syncNow() {
        if (_isSyncing.value) return
        viewModelScope.launch {
            _isSyncing.value = true
            _syncFailed.value = false
            val failed = runCatching { syncRepository.syncUnsynced().isFailure }
                .getOrDefault(true)
            if (failed) _syncFailed.value = true
            _isSyncing.value = false
        }
    }

    fun clearSyncFailed() {
        _syncFailed.value = false
    }
}
