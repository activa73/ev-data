package com.activa73.evdata.ui.obdcapture

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.activa73.evdata.data.telemetry.obd.capture.ObdCaptureAccess
import com.activa73.evdata.data.telemetry.obd.capture.ObdCaptureCsv
import com.activa73.evdata.data.telemetry.obd.capture.ObdCaptureCsvExport
import com.activa73.evdata.data.telemetry.obd.capture.ObdCaptureManager
import com.activa73.evdata.data.telemetry.obd.capture.ObdCaptureState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ObdCaptureViewModel @Inject constructor(
    private val manager: ObdCaptureManager,
    private val access: ObdCaptureAccess,
) : ViewModel() {

    val state: StateFlow<ObdCaptureState> = manager.state
    val unlocked: StateFlow<Boolean> = access.unlocked

    private val _configuredMac = MutableStateFlow("")
    val configuredMac: StateFlow<String> = _configuredMac.asStateFlow()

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

    fun scanAll() {
        viewModelScope.launch { manager.scanAll() }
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
        access.lock()
    }

    override fun onCleared() {
        closeAndLock()
    }
}
