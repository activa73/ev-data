package com.r5companion.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.r5companion.domain.model.ChargeLocation
import com.r5companion.domain.model.TelemetrySource
import com.r5companion.domain.model.UserSettings
import com.r5companion.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
) : ViewModel() {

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

    private fun String.toCoordinate(): Double? =
        trim().replace(',', '.').toDoubleOrNull()
}
