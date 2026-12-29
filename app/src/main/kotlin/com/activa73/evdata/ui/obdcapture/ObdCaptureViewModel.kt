package com.activa73.evdata.ui.obdcapture

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.activa73.evdata.data.bluetooth.BluetoothMacScanner
import com.activa73.evdata.data.telemetry.obd.capture.ObdCaptureAccess
import com.activa73.evdata.data.telemetry.obd.capture.ObdCaptureCsv
import com.activa73.evdata.data.telemetry.obd.capture.ObdCaptureCsvExport
import com.activa73.evdata.data.telemetry.obd.capture.ObdCaptureManager
import com.activa73.evdata.data.telemetry.obd.capture.ObdCaptureState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ObdCaptureViewModel @Inject constructor(
    private val manager: ObdCaptureManager,
    private val access: ObdCaptureAccess,
    private val bluetoothMacScanner: BluetoothMacScanner,
) : ViewModel() {

    val state: StateFlow<ObdCaptureState> = manager.state
    val unlocked: StateFlow<Boolean> = access.unlocked

    private val _configuredMac = MutableStateFlow("")
    val configuredMac: StateFlow<String> = _configuredMac.asStateFlow()

    private val _macScanning = MutableStateFlow(false)
    val macScanning: StateFlow<Boolean> = _macScanning.asStateFlow()

    private val _macMessage = MutableStateFlow<String?>(null)
    val macMessage: StateFlow<String?> = _macMessage.asStateFlow()

    private val _discoveredMac = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val discoveredMac: SharedFlow<String> = _discoveredMac.asSharedFlow()

    init {
        viewModelScope.launch {
            _configuredMac.value = manager.readConfiguredMac().orEmpty()
        }
    }

    fun connect(mac: String) {
        viewModelScope.launch { manager.connect(mac) }
    }

    fun disconnect() {
        viewModelScope.launch { manager.disconnect() }
    }

    fun discoverMac() {
        if (_macScanning.value || manager.state.value.connected || manager.state.value.busy) return
        viewModelScope.launch {
            _macScanning.value = true
            _macMessage.value = "Recherche du dongle OBD…"
            try {
                val candidate = bluetoothMacScanner.findLikelyObdMac()
                if (candidate != null) {
                    _discoveredMac.emit(candidate.address)
                    _macMessage.value =
                        "Dongle OBD détecté : ${candidate.name} (${candidate.address})."
                } else {
                    _macMessage.value =
                        "Aucun dongle OBD détecté. Vérifiez que le Bluetooth est activé et " +
                            "que le dongle est appairé ou à proximité."
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _macMessage.value =
                    "Recherche impossible : ${error.message ?: "erreur inconnue"}"
            } finally {
                _macScanning.value = false
            }
        }
    }

    fun setMacMessage(message: String?) {
        _macMessage.value = message
    }

    fun queryManual(address: String, did: String) {
        viewModelScope.launch { manager.queryManual(address, did) }
    }

    fun clearLog() = manager.clearLog()

    fun buildCsvExport(nowMillis: Long = System.currentTimeMillis()): ObdCaptureCsvExport? {
        val logs = manager.state.value.logs
        if (logs.isEmpty()) return null
        return ObdCaptureCsvExport(
            fileName = ObdCaptureCsv.fileName(nowMillis),
            content = ObdCaptureCsv.build(logs),
        )
    }

    fun closeAndLock() {
        manager.close()
        manager.clearLog()
        manager.clearMessage()
        _macMessage.value = null
        access.lock()
    }

    override fun onCleared() {
        closeAndLock()
    }
}
