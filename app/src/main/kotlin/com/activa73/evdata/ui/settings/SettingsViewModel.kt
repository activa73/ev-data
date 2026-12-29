package com.activa73.evdata.ui.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.activa73.evdata.data.bluetooth.BluetoothDeviceCandidate
import com.activa73.evdata.data.bluetooth.BluetoothMacScanner
import com.activa73.evdata.data.datastore.TripDetectionStore
import com.activa73.evdata.data.telemetry.kamereon.KamereonDiagnosticSummary
import com.activa73.evdata.data.telemetry.kamereon.KamereonTelemetryProvider
import com.activa73.evdata.data.telemetry.kamereon.buildKamereonDiagnosticSummary
import com.activa73.evdata.data.telemetry.obd.ObdConnectionState
import com.activa73.evdata.data.telemetry.obd.ObdDiagnosticsGateway
import com.activa73.evdata.data.telemetry.obd.ObdLocalDiagnostic
import com.activa73.evdata.data.telemetry.obd.capture.ObdCaptureAccess
import com.activa73.evdata.data.worker.SyncScheduling
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.util.Locale
import com.activa73.evdata.domain.model.Charge
import com.activa73.evdata.domain.model.ChargeLocation
import com.activa73.evdata.domain.model.CloudAccountState
import com.activa73.evdata.domain.model.ElectricityTariffType
import com.activa73.evdata.domain.model.HcTimeRange
import com.activa73.evdata.domain.model.InterfaceColor
import com.activa73.evdata.domain.model.RenaultCredentials
import com.activa73.evdata.domain.model.TelemetryFetchMode
import com.activa73.evdata.domain.model.TelemetrySource
import com.activa73.evdata.domain.model.TripAutoStartFailure
import com.activa73.evdata.domain.model.UserSettings
import com.activa73.evdata.domain.repository.ChargeRepository
import com.activa73.evdata.domain.repository.CloudAccountRepository
import com.activa73.evdata.domain.repository.RenaultCredentialsRepository
import com.activa73.evdata.domain.repository.SettingsRepository
import com.activa73.evdata.domain.repository.TelemetryRepository
import com.activa73.evdata.domain.util.Geo
import com.activa73.evdata.service.TripAutoStartPermissionState
import com.activa73.evdata.service.TripAutoStartRequirements
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class BluetoothScanUiState(
    val scanning: Boolean = false,
    val candidates: List<BluetoothDeviceCandidate> = emptyList(),
    val error: String? = null,
)

data class AutoStartUiState(
    val permissions: TripAutoStartPermissionState = TripAutoStartPermissionState(),
    val lastFailure: TripAutoStartFailure? = null,
)

data class DiagnosticReportFile(
    val path: String,
    val fileName: String,
    val summary: KamereonDiagnosticSummary,
)

data class HomeLocationCandidate(
    val id: String,
    val label: String,
    val latitude: Double,
    val longitude: Double,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val bluetoothMacScanner: BluetoothMacScanner,
    private val renaultCredentialsRepository: RenaultCredentialsRepository,
    private val cloudAccountRepository: CloudAccountRepository,
    private val kamereonTelemetryProvider: KamereonTelemetryProvider,
    private val telemetryRepository: TelemetryRepository,
    private val obdDiagnosticsGateway: ObdDiagnosticsGateway,
    private val chargeRepository: ChargeRepository,
    private val detectionStore: TripDetectionStore,
    private val obdCaptureAccess: ObdCaptureAccess,
    @ApplicationContext private val appContext: Context,
) : ViewModel() {

    private val _scanState = MutableStateFlow(BluetoothScanUiState())
    val scanState: StateFlow<BluetoothScanUiState> = _scanState.asStateFlow()

    private val _obdScanState = MutableStateFlow(BluetoothScanUiState())
    val obdScanState: StateFlow<BluetoothScanUiState> = _obdScanState.asStateFlow()

    private val _renaultMessage = MutableStateFlow<String?>(null)
    val renaultMessage: StateFlow<String?> = _renaultMessage.asStateFlow()

    private val _cloudMessage = MutableStateFlow<String?>(null)
    val cloudMessage: StateFlow<String?> = _cloudMessage.asStateFlow()

    private val _notificationMessage = MutableStateFlow<String?>(null)
    val notificationMessage: StateFlow<String?> = _notificationMessage.asStateFlow()

    private val _diagnosticReport = MutableStateFlow<DiagnosticReportFile?>(null)
    val diagnosticReport: StateFlow<DiagnosticReportFile?> = _diagnosticReport.asStateFlow()

    private val _obdMessage = MutableStateFlow<String?>(null)
    val obdMessage: StateFlow<String?> = _obdMessage.asStateFlow()

    private val _obdDiagnostic = MutableStateFlow<ObdLocalDiagnostic?>(null)
    val obdDiagnostic: StateFlow<ObdLocalDiagnostic?> = _obdDiagnostic.asStateFlow()

    private val _obdDiagnosticRunning = MutableStateFlow(false)
    val obdDiagnosticRunning: StateFlow<Boolean> = _obdDiagnosticRunning.asStateFlow()

    val obdConnectionState: StateFlow<ObdConnectionState> = obdDiagnosticsGateway.connectionState

    val obdCaptureUnlocked: StateFlow<Boolean> = obdCaptureAccess.unlocked

    fun unlockObdCapture(code: String): Boolean = obdCaptureAccess.unlock(code)

    fun lockObdCapture() = obdCaptureAccess.lock()

    val cloudAccount: StateFlow<CloudAccountState> = cloudAccountRepository.state
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = CloudAccountState.Loading,
        )

    val renaultCredentials: StateFlow<RenaultCredentials> = renaultCredentialsRepository.credentials

    val homeLocationCandidates: StateFlow<List<HomeLocationCandidate>> = chargeRepository
        .observeCharges()
        .map { charges -> buildHomeLocationCandidates(charges) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    val settings: StateFlow<UserSettings?> = settingsRepository.settings
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = null,
        )

    private val autoStartPermissions = MutableStateFlow(
        TripAutoStartRequirements.check(appContext),
    )

    val autoStartState: StateFlow<AutoStartUiState> = combine(
        autoStartPermissions,
        detectionStore.autoStartFailure,
    ) { permissions, failure ->
        AutoStartUiState(permissions = permissions, lastFailure = failure)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AutoStartUiState(permissions = autoStartPermissions.value),
    )

    fun refreshAutoStartStatus() {
        autoStartPermissions.value = TripAutoStartRequirements.check(appContext)
    }

    fun selectSource(source: TelemetrySource) {
        viewModelScope.launch {
            settingsRepository.setTelemetrySource(source)
            if (source == TelemetrySource.OBD) {
                settingsRepository.setObdEnabled(true)
            }
        }
    }

    fun selectInterfaceColor(color: InterfaceColor) {
        viewModelScope.launch { settingsRepository.setInterfaceColor(color) }
    }

    fun saveDriverName(name: String) {
        viewModelScope.launch { settingsRepository.setDriverName(name) }
    }

    fun saveNotificationSettings(
        notifyChargeComplete: Boolean,
        notifyLowBattery: Boolean,
        lowBatteryThresholdPct: Int,
        notifyPlugReminder: Boolean,
        plugReminderHour: Int,
        plugReminderMinute: Int,
    ) {
        viewModelScope.launch {
            settingsRepository.setNotificationSettings(
                notifyChargeComplete = notifyChargeComplete,
                notifyLowBattery = notifyLowBattery,
                lowBatteryThresholdPct = lowBatteryThresholdPct,
                notifyPlugReminder = notifyPlugReminder,
                plugReminderHour = plugReminderHour,
                plugReminderMinute = plugReminderMinute,
            )
            _notificationMessage.value = "Notifications enregistrées."
        }
    }

    fun saveHomeLocationFromVehicle() {
        viewModelScope.launch {
            _notificationMessage.value = "Lecture de la position du véhicule…"
            val snapshot = runCatching {
                telemetryRepository.snapshot(
                    triggerChargeDetection = false,
                    mode = TelemetryFetchMode.FULL,
                )
            }.getOrNull()
            val latitude = snapshot?.latitude ?: snapshot?.details?.location?.latitude
            val longitude = snapshot?.longitude ?: snapshot?.details?.location?.longitude
            if (latitude != null && longitude != null) {
                settingsRepository.setHomeLocation(latitude, longitude)
                _notificationMessage.value = "Domicile enregistré (%.5f, %.5f).".format(
                    Locale.FRENCH,
                    latitude,
                    longitude,
                )
            } else {
                _notificationMessage.value =
                    "Position du véhicule indisponible. Vérifiez les identifiants Kamereon et réessayez."
            }
        }
    }

    fun clearHomeLocation() {
        viewModelScope.launch {
            settingsRepository.setHomeLocation(null, null)
            _notificationMessage.value = "Domicile effacé."
        }
    }

    fun saveHomeLocationFromCoordinates(latitude: Double, longitude: Double) {
        viewModelScope.launch {
            settingsRepository.setHomeLocation(latitude, longitude)
            _notificationMessage.value = "Domicile enregistré (%.5f, %.5f).".format(
                Locale.FRENCH,
                latitude,
                longitude,
            )
        }
    }

    fun useHomeLocationCandidate(candidate: HomeLocationCandidate) {
        saveHomeLocationFromCoordinates(candidate.latitude, candidate.longitude)
    }

    private fun buildHomeLocationCandidates(charges: List<Charge>): List<HomeLocationCandidate> {
        val candidates = mutableListOf<HomeLocationCandidate>()
        charges.forEach { charge ->
            if (charge.duplicateOf != null) return@forEach
            val isHome = charge.locationType == ChargeLocation.DOMICILE ||
                charge.locationName?.trim()?.equals("DOMICILE", ignoreCase = true) == true
            if (!isHome) return@forEach
            val latitude = charge.latitude ?: return@forEach
            val longitude = charge.longitude ?: return@forEach
            val alreadyKnown = candidates.any { candidate ->
                Geo.distanceMeters(
                    latitude,
                    longitude,
                    candidate.latitude,
                    candidate.longitude,
                ) <= 150.0
            }
            if (alreadyKnown) return@forEach
            val name = charge.locationName
                ?.trim()
                ?.takeIf { it.isNotEmpty() && !it.equals("DOMICILE", ignoreCase = true) }
                ?: "Domicile"
            candidates += HomeLocationCandidate(
                id = charge.id,
                label = "$name · %.5f, %.5f".format(Locale.FRENCH, latitude, longitude),
                latitude = latitude,
                longitude = longitude,
            )
        }
        return candidates
    }

    fun signInCloudAccount(email: String, password: String) {
        viewModelScope.launch {
            if (email.isBlank() || password.isBlank()) {
                _cloudMessage.value = "Renseignez l'email et le mot de passe du compte partagé."
                return@launch
            }
            _cloudMessage.value = "Connexion au compte partagé…"
            val result = cloudAccountRepository.signIn(email, password)
            if (result.isSuccess) {
                SyncScheduling.requestImmediate(appContext)
            }
            _cloudMessage.value = result.fold(
                onSuccess = { "Connecté au compte partagé." },
                onFailure = { "Échec connexion : ${it.message ?: "impossible"}" },
            )
        }
    }

    fun signUpCloudAccount(email: String, password: String) {
        viewModelScope.launch {
            if (email.isBlank() || password.isBlank()) {
                _cloudMessage.value = "Renseignez l'email et le mot de passe du compte partagé."
                return@launch
            }
            _cloudMessage.value = "Création du compte partagé…"
            val result = cloudAccountRepository.signUp(email, password)
            if (result.isSuccess) {
                SyncScheduling.requestImmediate(appContext)
            }
            _cloudMessage.value = result.fold(
                onSuccess = {
                    "Compte créé. S'il est demandé de confirmer l'email, validez le lien puis connectez-vous."
                },
                onFailure = { "Échec création : ${it.message ?: "impossible"}" },
            )
        }
    }

    fun signOutCloudAccount() {
        viewModelScope.launch {
            val result = cloudAccountRepository.signOut()
            _cloudMessage.value = result.fold(
                onSuccess = { "Déconnecté de ce téléphone (les données locales restent)." },
                onFailure = { "Échec déconnexion : ${it.message ?: "impossible"}" },
            )
        }
    }

    fun saveElectricityTariff(
        type: ElectricityTariffType,
        standardEurPerKwh: Double,
        hcEurPerKwh: Double,
        hpEurPerKwh: Double,
        hcRanges: List<HcTimeRange>,
    ) {
        viewModelScope.launch {
            settingsRepository.setElectricityTariffSettings(
                type = type,
                standardEurPerKwh = standardEurPerKwh,
                hcEurPerKwh = hcEurPerKwh,
                hpEurPerKwh = hpEurPerKwh,
                hcRanges = hcRanges,
            )
        }
    }

    fun saveThermalComparison(consumptionL100: Double, fuelEurPerL: Double) {
        viewModelScope.launch {
            settingsRepository.setThermalComparisonSettings(
                consumptionL100 = consumptionL100,
                fuelEurPerL = fuelEurPerL,
            )
        }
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
                onSuccess = { "Connexion réussie" },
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
                    val reportFile = withContext(Dispatchers.IO) {
                        val directory = File(appContext.filesDir, "exports").apply { mkdirs() }
                        File(directory, "kamereon_diag.txt").apply { writeText(report) }
                    }
                    val summary = buildKamereonDiagnosticSummary(entries)
                    _diagnosticReport.value = DiagnosticReportFile(
                        path = reportFile.absolutePath,
                        fileName = reportFile.name,
                        summary = summary,
                    )
                    _renaultMessage.value =
                        "Diagnostic terminé : ${summary.okCount}/${summary.totalCount} endpoints OK" +
                            if (summary.issues.isNotEmpty()) {
                                " · ${summary.issues.size} erreur(s) (rapport ${reportFile.name})."
                            } else {
                                " (rapport ${reportFile.name})."
                            }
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

    fun dismissDiagnosticReport() {
        _diagnosticReport.value = null
    }

    fun saveBluetoothMac(mac: String) {
        viewModelScope.launch { settingsRepository.setBluetoothMacAddress(mac) }
    }

    fun setObdEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setObdEnabled(enabled)
            val switchedToKamereon = !enabled &&
                settings.value?.telemetrySource == TelemetrySource.OBD
            if (switchedToKamereon) {
                settingsRepository.setTelemetrySource(TelemetrySource.KAMEREON)
            }
            _obdMessage.value = when {
                enabled -> "OBD2 activé (prioritaire avec repli Kamereon)."
                switchedToKamereon -> "OBD2 désactivé ; source repassée sur Kamereon."
                else -> "OBD2 désactivé."
            }
        }
    }

    fun saveObdDeviceMac(mac: String) {
        viewModelScope.launch {
            settingsRepository.setObdDeviceMacAddress(mac)
            obdDiagnosticsGateway.resetCircuitBreaker()
            _obdMessage.value = if (mac.trim().isNotEmpty()) {
                "Adresse MAC du dongle OBD enregistrée."
            } else {
                "Adresse MAC du dongle OBD effacée."
            }
        }
    }

    fun resetObdConnection() {
        viewModelScope.launch {
            obdDiagnosticsGateway.resetCircuitBreaker()
            _obdMessage.value = "Connexion OBD réinitialisée."
        }
    }

    fun runObdDiagnostic() {
        if (_obdDiagnosticRunning.value) return
        viewModelScope.launch {
            _obdDiagnosticRunning.value = true
            _obdMessage.value = "Diagnostic OBD local en cours…"
            try {
                val result = withContext(Dispatchers.IO) {
                    try {
                        Result.success(obdDiagnosticsGateway.runLocalDiagnostic())
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Exception) {
                        Result.failure(error)
                    }
                }
                result.fold(
                    onSuccess = { diagnostic ->
                        _obdDiagnostic.value = diagnostic
                        _obdMessage.value = if (diagnostic.isSuccess) {
                            "Diagnostic OBD terminé : ${diagnostic.readCount}/${diagnostic.totalCount} DID lus."
                        } else {
                            "Diagnostic OBD impossible : ${diagnostic.unavailableReason}"
                        }
                    },
                    onFailure = { error ->
                        _obdMessage.value =
                            "Échec diagnostic OBD : ${error.message ?: "erreur inconnue"}"
                    },
                )
            } finally {
                _obdDiagnosticRunning.value = false
            }
        }
    }

    fun dismissObdDiagnostic() {
        _obdDiagnostic.value = null
    }

    fun scanBluetoothDevices() {
        if (_scanState.value.scanning || _obdScanState.value.scanning) return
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

    fun scanObdBluetoothDevices() {
        if (_obdScanState.value.scanning || _scanState.value.scanning) return
        viewModelScope.launch {
            _obdScanState.value = BluetoothScanUiState(scanning = true)
            val result = bluetoothMacScanner.scan()
            val error = when {
                !result.bluetoothEnabled ->
                    "Bluetooth désactivé : activez-le puis réessayez."
                result.candidates.isEmpty() ->
                    "Aucun appareil détecté. Rapprochez-vous du dongle OBD et relancez la recherche."
                else -> null
            }
            _obdScanState.value = BluetoothScanUiState(
                scanning = false,
                candidates = result.candidates,
                error = error,
            )
        }
    }
}
