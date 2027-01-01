package com.activa73.evdata.ui.obdcapture

import android.content.Context
import android.os.Environment
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.activa73.evdata.data.telemetry.obd.capture.ObdCaptureAccess
import com.activa73.evdata.data.telemetry.obd.capture.ObdCaptureAudioExport
import com.activa73.evdata.data.telemetry.obd.capture.ObdCaptureCsv
import com.activa73.evdata.data.telemetry.obd.capture.ObdCaptureCsvExport
import com.activa73.evdata.data.telemetry.obd.capture.ObdCaptureGpsExport
import com.activa73.evdata.data.telemetry.obd.capture.ObdCaptureGpsRecorder
import com.activa73.evdata.data.telemetry.obd.capture.ObdCaptureManager
import com.activa73.evdata.data.telemetry.obd.capture.ObdCaptureMicrophoneRecorder
import com.activa73.evdata.data.telemetry.obd.capture.ObdCaptureState
import com.activa73.evdata.service.ObdCaptureKeepAliveService
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

@HiltViewModel
class ObdCaptureViewModel @Inject constructor(
    private val manager: ObdCaptureManager,
    private val access: ObdCaptureAccess,
    @ApplicationContext private val appContext: Context,
) : ViewModel() {

    val state: StateFlow<ObdCaptureState> = manager.state
    val unlocked: StateFlow<Boolean> = access.unlocked

    private val microphoneRecorder = ObdCaptureMicrophoneRecorder(appContext)
    private val gpsRecorder = ObdCaptureGpsRecorder(appContext)

    private val _microphoneRecording = MutableStateFlow(false)
    val microphoneRecording: StateFlow<Boolean> = _microphoneRecording.asStateFlow()

    private val _microphoneMessage = MutableStateFlow<String?>(null)
    val microphoneMessage: StateFlow<String?> = _microphoneMessage.asStateFlow()

    private val _gpsRecording = MutableStateFlow(false)
    val gpsRecording: StateFlow<Boolean> = _gpsRecording.asStateFlow()

    private val _gpsMessage = MutableStateFlow<String?>(null)
    val gpsMessage: StateFlow<String?> = _gpsMessage.asStateFlow()

    private val _inputListMessage = MutableStateFlow<String?>(null)
    val inputListMessage: StateFlow<String?> = _inputListMessage.asStateFlow()

    private val _configuredMac = MutableStateFlow("")
    val configuredMac: StateFlow<String> = _configuredMac.asStateFlow()

    private var continuousJob: Job? = null
    private var lastRecordedAudioPath: String? = null
    private var lastRecordedGpxPath: String? = null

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
        withGps: Boolean = false,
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
        _gpsMessage.value = null
        _inputListMessage.value = null
        lastRecordedAudioPath = null
        lastRecordedGpxPath = null
        ObdCaptureKeepAliveService.start(
            appContext,
            withMicrophone = withMicrophone,
            withGps = withGps,
        )
        continuousJob = viewModelScope.launch {
            if (withMicrophone) startMicrophone()
            if (withGps) startGps()
            try {
                manager.runContinuous(
                    manualEcuCode = manualEcuCode,
                    manualDid = manualDid,
                )
            } finally {
                stopMicrophone()
                stopGps()
                saveAcquisitionInputList()
                ObdCaptureKeepAliveService.stop(appContext)
            }
        }
    }

    private suspend fun saveAcquisitionInputList() {
        val parameters = manager.acquisitionParametersSnapshot()
        if (parameters.isEmpty()) return
        val result = withContext(NonCancellable + Dispatchers.IO) {
            runCatching {
                val baseDir = appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                    ?: appContext.filesDir
                val directory = File(baseDir, "obd_capture").apply { mkdirs() }
                val file = File(
                    directory,
                    ObdCaptureCsv.selectionFileName(System.currentTimeMillis()),
                )
                file.writeText(ObdCaptureCsv.buildParameterSelection(parameters), Charsets.UTF_8)
                file
            }
        }
        _inputListMessage.value = result.fold(
            onSuccess = { "Liste d’acquisition enregistrée : ${it.name}" },
            onFailure = { "Liste d’acquisition non enregistrée : ${it.message ?: "erreur"}" },
        )
    }

    fun stopContinuous() {
        manager.stopContinuous()
        continuousJob?.cancel()
        continuousJob = null
        stopMicrophone()
        stopGps()
        ObdCaptureKeepAliveService.stop(appContext)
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

    private fun startGps() {
        gpsRecorder.start()
            .onSuccess {
                _gpsRecording.value = true
                _gpsMessage.value = "GPS : enregistrement en cours."
            }
            .onFailure { error ->
                _gpsRecording.value = false
                _gpsMessage.value =
                    "GPS indisponible : ${error.message ?: "erreur inconnue"}"
            }
    }

    private fun stopGps() {
        val wasRecording = _gpsRecording.value
        val path = gpsRecorder.stop()
        _gpsRecording.value = false
        if (path != null) {
            lastRecordedGpxPath = path
        }
        if (wasRecording) {
            _gpsMessage.value = if (path != null) {
                "GPS enregistré : $path"
            } else {
                "Aucun point GPS enregistré."
            }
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

    fun buildGpsExport(csvFileName: String): ObdCaptureGpsExport? {
        if (_gpsRecording.value) return null
        val path = lastRecordedGpxPath ?: return null
        val file = File(path)
        if (!file.isFile || file.length() <= 0L) return null
        val baseName = csvFileName.removeSuffix(".csv")
        return ObdCaptureGpsExport(
            fileName = "$baseName.gpx",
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

    fun buildAcquisitionSelectionExport(csvFileName: String): ObdCaptureCsvExport? {
        val parameters = manager.acquisitionParametersSnapshot()
        if (parameters.isEmpty()) return null
        return ObdCaptureCsvExport(
            fileName = ObdCaptureCsv.attachedSelectionFileName(csvFileName),
            content = ObdCaptureCsv.buildParameterSelection(parameters),
        )
    }

    fun closeAndLock() {
        manager.stopContinuous()
        continuousJob?.cancel()
        continuousJob = null
        stopMicrophone()
        stopGps()
        ObdCaptureKeepAliveService.stop(appContext)
        _microphoneMessage.value = null
        _gpsMessage.value = null
        _inputListMessage.value = null
        lastRecordedAudioPath = null
        lastRecordedGpxPath = null
        manager.close()
        manager.clearAllMemory()
        access.lock()
    }

    override fun onCleared() {
        closeAndLock()
    }
}
