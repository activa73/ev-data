package com.r5companion.ui.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.r5companion.data.bluetooth.BluetoothDeviceCandidate
import com.r5companion.data.bluetooth.BluetoothMacScanner
import com.r5companion.data.telemetry.kamereon.KamereonTelemetryProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import com.r5companion.domain.model.ChargeLocation
import com.r5companion.domain.model.ChargingPlace
import com.r5companion.domain.model.RenaultCredentials
import com.r5companion.domain.model.TelemetrySource
import com.r5companion.domain.model.UserSettings
import com.r5companion.domain.model.VehicleBattery
import com.r5companion.domain.model.VehicleFinish
import com.r5companion.domain.model.VehicleMotorization
import com.r5companion.domain.model.VehicleSpecs
import com.r5companion.domain.model.VehicleVariants
import com.r5companion.domain.repository.ChargingPlaceRepository
import com.r5companion.domain.repository.RenaultCredentialsRepository
import com.r5companion.domain.repository.SettingsRepository
import com.r5companion.domain.usecase.DetectVehicleProfileUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
    private val chargingPlaceRepository: ChargingPlaceRepository,
    private val detectVehicleProfileUseCase: DetectVehicleProfileUseCase,
    private val renaultCredentialsRepository: RenaultCredentialsRepository,
    private val kamereonTelemetryProvider: KamereonTelemetryProvider,
    @ApplicationContext private val appContext: Context,
) : ViewModel() {

    private val _scanState = MutableStateFlow(BluetoothScanUiState())
    val scanState: StateFlow<BluetoothScanUiState> = _scanState.asStateFlow()

    private val _profileDetectionMessage = MutableStateFlow<String?>(null)
    val profileDetectionMessage: StateFlow<String?> = _profileDetectionMessage.asStateFlow()

    private val _renaultMessage = MutableStateFlow<String?>(null)
    val renaultMessage: StateFlow<String?> = _renaultMessage.asStateFlow()

    val renaultCredentials: StateFlow<RenaultCredentials> = renaultCredentialsRepository.credentials

    val settings: StateFlow<UserSettings?> = settingsRepository.settings
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = null,
        )

    val chargingPlaces: StateFlow<List<ChargingPlace>> = chargingPlaceRepository.observePlaces()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    fun selectSource(source: TelemetrySource) {
        viewModelScope.launch { settingsRepository.setTelemetrySource(source) }
    }

    fun saveRenaultCredentials(
        email: String,
        password: String,
        gigyaApiKey: String,
        kamereonApiKey: String,
        country: String,
        gigyaUrl: String,
        kamereonUrl: String,
    ) {
        viewModelScope.launch {
            val credentials = RenaultCredentials(
                email = email,
                password = password,
                gigyaApiKey = gigyaApiKey,
                kamereonApiKey = kamereonApiKey,
                country = country,
                gigyaUrl = gigyaUrl,
                kamereonUrl = kamereonUrl,
            ).normalized()
            renaultCredentialsRepository.saveCredentials(credentials)
            val switched = credentials.isConfigured &&
                settings.value?.telemetrySource != TelemetrySource.KAMEREON
            if (switched) {
                settingsRepository.setTelemetrySource(TelemetrySource.KAMEREON)
            }
            _renaultMessage.value = if (credentials.isConfigured) {
                if (switched) {
                    "Identifiants enregistrés (chiffrés). Source passée sur Renault Kamereon."
                } else {
                    "Identifiants enregistrés (stockage chiffré)."
                }
            } else {
                "Identifiants incomplets : renseignez email, mot de passe et les deux clés API."
            }
        }
    }

    fun testRenaultConnection() {
        viewModelScope.launch {
            _renaultMessage.value = "Test de connexion à My Renault…"
            val result = renaultCredentialsRepository.testConnection()
            _renaultMessage.value = result.fold(
                onSuccess = { it },
                onFailure = { "Échec : ${it.message ?: "connexion impossible"}" },
            )
        }
    }

    fun runKamereonDiagnostic() {
        viewModelScope.launch {
            _renaultMessage.value = "Diagnostic Kamereon complet en cours…"
            val result = withContext(Dispatchers.IO) {
                runCatching { kamereonTelemetryProvider.runDiagnostic() }
            }
            result.fold(
                onSuccess = { entries ->
                    val report = buildString {
                        appendLine("GENERATED_AT=${System.currentTimeMillis()}")
                        entries.forEach { entry ->
                            appendLine("=== ${entry.name} ===")
                            appendLine("URL=${entry.url}")
                            appendLine("STATUS=${entry.status ?: "ERROR"}")
                            entry.error?.let { appendLine("ERROR=$it") }
                            appendLine(entry.body.orEmpty())
                            appendLine()
                        }
                    }
                    withContext(Dispatchers.IO) {
                        File(appContext.filesDir, "kamereon_diag.txt").writeText(report)
                    }
                    val okCount = entries.count { it.status in 200..299 }
                    _renaultMessage.value =
                        "Diagnostic terminé : $okCount/${entries.size} endpoints OK " +
                            "(rapport kamereon_diag.txt)."
                },
                onFailure = {
                    _renaultMessage.value = "Échec diagnostic : ${it.message ?: "erreur inconnue"}"
                },
            )
        }
    }

    fun clearRenaultCredentials() {
        viewModelScope.launch {
            renaultCredentialsRepository.clearCredentials()
            _renaultMessage.value = "Identifiants Renault effacés."
        }
    }

    fun saveBluetoothMac(mac: String) {
        viewModelScope.launch { settingsRepository.setBluetoothMacAddress(mac) }
    }

    fun selectChargeLocation(location: ChargeLocation) {
        viewModelScope.launch { settingsRepository.setChargeLocation(location) }
    }

    fun selectMotorization(motorization: VehicleMotorization) {
        val profile = settings.value?.activeProfile ?: return
        updateProfile(VehicleVariants.build(motorization, VehicleVariants.inferFinish(profile)))
    }

    fun selectBattery(battery: VehicleBattery) {
        val profile = settings.value?.activeProfile ?: return
        val currentMotorization = VehicleVariants.inferMotorization(profile)
        val motorization = VehicleVariants.compatibleMotorization(currentMotorization, battery)
        updateProfile(VehicleVariants.build(motorization, VehicleVariants.inferFinish(profile)))
    }

    fun selectFinish(finish: VehicleFinish) {
        val profile = settings.value?.activeProfile ?: return
        val motorization = VehicleVariants.inferMotorization(profile)
        updateProfile(VehicleVariants.build(motorization, finish))
    }

    private fun updateProfile(specs: VehicleSpecs) {
        viewModelScope.launch { settingsRepository.setActiveProfile(specs) }
    }

    fun renameChargingPlace(id: String, name: String) {
        viewModelScope.launch { chargingPlaceRepository.rename(id, name) }
    }

    fun updateChargingPlaceType(id: String, location: ChargeLocation) {
        viewModelScope.launch { chargingPlaceRepository.updateType(id, location) }
    }

    fun detectVehicleProfileFromCar() {
        viewModelScope.launch {
            _profileDetectionMessage.value = "Lecture des informations véhicule…"
            val result = runCatching { detectVehicleProfileUseCase.detectAndApply() }.getOrNull()
            _profileDetectionMessage.value = if (result != null) {
                "Profil détecté : ${result.specs.name} (${result.specs.batteryCapacityKwh.toInt()} kWh, " +
                    "${result.specs.massKg.toInt()} kg, ${result.finish.label})"
            } else {
                "Infos véhicule indisponibles (source réelle Kamereon requise et voiture connectée)."
            }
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
}
