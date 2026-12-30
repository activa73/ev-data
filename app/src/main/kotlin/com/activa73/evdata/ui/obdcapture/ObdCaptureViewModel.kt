package com.activa73.evdata.ui.obdcapture

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.activa73.evdata.data.telemetry.obd.capture.ObdCaptureAccess
import com.activa73.evdata.data.telemetry.obd.capture.ObdCaptureAudioExport
import com.activa73.evdata.data.telemetry.obd.capture.ObdCaptureCsv
import com.activa73.evdata.data.telemetry.obd.capture.ObdCaptureCsvExport
import com.activa73.evdata.data.telemetry.obd.capture.ObdCaptureManager
import com.activa73.evdata.data.telemetry.obd.capture.ObdCaptureMicrophoneRecorder
import com.activa73.evdata.data.telemetry.obd.capture.ObdCaptureState
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

@HiltViewModel
class ObdCaptureViewModel @Inject constructor(
    private val manager: ObdCaptureManager,
    private val access: ObdCaptureAccess,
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

    private var continuousJob: Job? = null
    private var lastRecordedAudioPath: String? = null

    init {
        viewModelScope.launch {
            val mac = manager.readConfiguredMac().orEmpty()
            _configuredMac.value = mac
            if (mac.isNotBlank()) {
                manager.connect(mac)
            }
        }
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

    fun selectAllParameters() = manager.selectAllParameters()

    fun clearParameterSelection() = manager.clearParameterSelection()

    fun startContinuous(
        rawIntervalMs: String,
        withMicrophone: Boolean,
        manualEcuCode: String? = null,
        manualDid: String? = null,
    ) {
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
                manager.runContinuous(
                    manualEcuCode = manualEcuCode,
                    manualDid = manualDid,
                )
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

    fun buildSelectionCsvExport(nowMillis: Long = System.currentTimeMillis()): ObdCaptureCsvExport? {
        val parameters = manager.selectedParametersSnapshot()
        if (parameters.isEmpty()) return null
        return ObdCaptureCsvExport(
            fileName = ObdCaptureCsv.selectionFileName(nowMillis),
            content = ObdCaptureCsv.buildParameterSelection(parameters),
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
        access.lock()
    }

    override fun onCleared() {
        closeAndLock()
    }
}
