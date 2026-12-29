package com.activa73.evdata.ui.obdcapture

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.activa73.evdata.data.bluetooth.BluetoothMacScanner
import com.activa73.evdata.data.telemetry.obd.capture.ObdCaptureAccess
import com.activa73.evdata.data.telemetry.obd.capture.ObdCaptureAudioExport
import com.activa73.evdata.data.telemetry.obd.capture.ObdCaptureCsv
import com.activa73.evdata.data.telemetry.obd.capture.ObdCaptureCsvExport
import com.activa73.evdata.data.telemetry.obd.capture.ObdCaptureManager
import com.activa73.evdata.data.telemetry.obd.capture.ObdCaptureMicrophoneRecorder
import com.activa73.evdata.data.telemetry.obd.capture.ObdCaptureState
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

@HiltViewModel
class ObdCaptureViewModel @Inject constructor(
    private val manager: ObdCaptureManager,
    private val access: ObdCaptureAccess,
    private val bluetoothMacScanner: BluetoothMacScanner,
    @ApplicationContext appContext: Context,
) : ViewModel() {

    val state: StateFlow<ObdCaptureState> = manager.state
    val unlocked: StateFlow<Boolean> = access.unlocked

    private val microphoneRecorder = ObdCaptureMicrophoneRecorder(appContext)

    private val _microphoneRecording = MutableStateFlow(false)
    val microphoneRecording: StateFlow<Boolean> = _microphoneRecording.asStateFlow()

    private val _microphoneMessage = MutableStateFlow<String?>(null)
    val microphoneMessage: StateFlow<String?> = _microphoneMessage.asStateFlow()

    private val _configuredMac = MutableStateFlow("")
    val configuredMac: StateFlow<String> = _configuredMac.asStateFlow()

    private val _macScanning = MutableStateFlow(false)
    val macScanning: StateFlow<Boolean> = _macScanning.asStateFlow()

    private val _macMessage = MutableStateFlow<String?>(null)
    val macMessage: StateFlow<String?> = _macMessage.asStateFlow()

    private val _discoveredMac = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val discoveredMac: SharedFlow<String> = _discoveredMac.asSharedFlow()

    private var continuousJob: Job? = null
    private var lastRecordedAudioPath: String? = null

    init {
        viewModelScope.launch {
            _configuredMac.value = manager.readConfiguredMac().orEmpty()
        }
    }

    fun connect(mac: String) {
        viewModelScope.launch { manager.connect(mac) }
    }

    fun disconnect() {
        manager.stopContinuous()
        val job = continuousJob
        continuousJob = null
        viewModelScope.launch {
            job?.cancelAndJoin()
            manager.disconnect()
        }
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

    fun importParametersFile(fileName: String?, content: String) {
        manager.stopContinuous()
        continuousJob?.cancel()
        continuousJob = null
        viewModelScope.launch(Dispatchers.Default) {
            manager.importParametersFile(fileName, content)
        }
    }

    fun toggleParameter(key: String) = manager.toggleParameter(key)

    fun startContinuous(rawIntervalMs: String, withMicrophone: Boolean) {
        val interval = rawIntervalMs.trim().toLongOrNull()
        if (interval == null || interval < ObdCaptureManager.MIN_INTERVAL_MS) {
            manager.setMessage("Cadence minimale : ${ObdCaptureManager.MIN_INTERVAL_MS} ms.")
            return
        }
        if (continuousJob?.isActive == true) return
        manager.setIntervalMs(interval)
        _microphoneMessage.value = null
        lastRecordedAudioPath = null
        continuousJob = viewModelScope.launch {
            if (withMicrophone) startMicrophone()
            try {
                manager.runContinuous()
            } finally {
                stopMicrophone()
            }
        }
    }

    fun stopContinuous() {
        manager.stopContinuous()
        continuousJob?.cancel()
        continuousJob = null
        stopMicrophone()
    }

    private fun startMicrophone() {
        microphoneRecorder.start()
            .onSuccess {
                _microphoneRecording.value = true
                _microphoneMessage.value = "Microphone : enregistrement en cours."
            }
            .onFailure { error ->
                _microphoneRecording.value = false
                _microphoneMessage.value =
                    "Microphone indisponible : ${error.message ?: "erreur inconnue"}"
            }
    }

    private fun stopMicrophone() {
        val wasRecording = _microphoneRecording.value
        val path = microphoneRecorder.stop()
        _microphoneRecording.value = false
        if (path != null) {
            lastRecordedAudioPath = path
        }
        if (wasRecording && path != null) {
            _microphoneMessage.value = "Audio enregistré : $path"
        }
    }

    fun buildAudioExport(csvFileName: String): ObdCaptureAudioExport? {
        if (_microphoneRecording.value) return null
        val path = lastRecordedAudioPath ?: return null
        val file = File(path)
        if (!file.isFile || file.length() <= 0L) return null
        val baseName = csvFileName.removeSuffix(".csv")
        return ObdCaptureAudioExport(
            fileName = "$baseName.m4a",
            sourcePath = file.absolutePath,
        )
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

    fun buildSeriesCsvExport(nowMillis: Long = System.currentTimeMillis()): ObdCaptureCsvExport? {
        val entries = manager.seriesSnapshot()
        if (entries.isEmpty()) return null
        return ObdCaptureCsvExport(
            fileName = ObdCaptureCsv.seriesFileName(nowMillis),
            content = ObdCaptureCsv.buildSeries(entries),
        )
    }

    fun closeAndLock() {
        manager.stopContinuous()
        continuousJob?.cancel()
        continuousJob = null
        stopMicrophone()
        _microphoneMessage.value = null
        lastRecordedAudioPath = null
        manager.close()
        manager.clearAllMemory()
        _macMessage.value = null
        access.lock()
    }

    override fun onCleared() {
        closeAndLock()
    }
}
