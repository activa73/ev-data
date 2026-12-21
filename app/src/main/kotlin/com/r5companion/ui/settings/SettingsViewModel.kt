package com.r5companion.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.r5companion.data.bluetooth.BluetoothDeviceCandidate
import com.r5companion.data.bluetooth.BluetoothMacScanner
import com.r5companion.domain.model.ChargeLocation
import com.r5companion.domain.model.TelemetrySource
import com.r5companion.domain.model.UserSettings
import com.r5companion.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class BluetoothScanUiState(
    val scanning: Boolean = false,
    val candidates: List<BluetoothDeviceCandidate> = emptyList(),
    val error: String? = null,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val bluetoothMacScanner: BluetoothMacScanner,
) : ViewModel() {

    private val _scanState = MutableStateFlow(BluetoothScanUiState())
    val scanState: StateFlow<BluetoothScanUiState> = _scanState.asStateFlow()

    val settings: StateFlow<UserSettings?> = settingsRepository.settings
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = null,
        )

    fun selectSource(source: TelemetrySource) {
        viewModelScope.launch { settingsRepository.setTelemetrySource(source) }
    }

    fun saveBluetoothMac(mac: String) {
        viewModelScope.launch { settingsRepository.setBluetoothMacAddress(mac) }
    }

    fun selectChargeLocation(location: ChargeLocation) {
        viewModelScope.launch { settingsRepository.setChargeLocation(location) }
    }

    fun saveHomeCoordinates(latitude: String, longitude: String) {
        viewModelScope.launch {
            settingsRepository.setHomeCoordinates(latitude.toCoordinate(), longitude.toCoordinate())
        }
    }

    fun saveWorkCoordinates(latitude: String, longitude: String) {
        viewModelScope.launch {
            settingsRepository.setWorkCoordinates(latitude.toCoordinate(), longitude.toCoordinate())
        }
    }

    fun scanBluetoothDevices() {
        if (_scanState.value.scanning) return
        viewModelScope.launch {
            _scanState.value = BluetoothScanUiState(scanning = true)
            val result = bluetoothMacScanner.scan()
            val error = when {
                !result.bluetoothEnabled ->
                    "Bluetooth désactivé : activez-le puis réessayez."
                result.candidates.isEmpty() ->
                    "Aucun appareil détecté. Rapprochez-vous du véhicule et relancez la recherche."
                else -> null
            }
            _scanState.value = BluetoothScanUiState(
                scanning = false,
                candidates = result.candidates,
                error = error,
            )
        }
    }

    fun clearScanState() {
        _scanState.value = BluetoothScanUiState()
    }

    private fun String.toCoordinate(): Double? =
        trim().replace(',', '.').toDoubleOrNull()
}
