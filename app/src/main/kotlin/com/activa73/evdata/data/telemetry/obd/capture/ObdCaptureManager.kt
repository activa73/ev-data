package com.activa73.evdata.data.telemetry.obd.capture

import com.activa73.evdata.data.telemetry.obd.ObdDeviceAccess
import com.activa73.evdata.data.telemetry.obd.ObdPrivacyPolicy
import com.activa73.evdata.data.telemetry.obd.ObdTransport
import com.activa73.evdata.data.telemetry.obd.ObdTransportException
import com.activa73.evdata.data.telemetry.obd.ObdTransportFactory
import com.activa73.evdata.data.telemetry.obd.ObdTransportFailure
import com.activa73.evdata.data.telemetry.obd.ObdUdsResponse
import com.activa73.evdata.domain.repository.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking

class ObdCaptureManager(
    private val transportFactory: ObdTransportFactory,
    private val settingsRepository: SettingsRepository,
    private val deviceAccess: ObdDeviceAccess,
    private val timeProvider: () -> Long = { System.currentTimeMillis() },
    private val sleep: suspend (Long) -> Unit = { delay(it) },
) {
    private val _state = MutableStateFlow(ObdCaptureState())
    val state: StateFlow<ObdCaptureState> = _state.asStateFlow()

    private val macRegex = Regex("^([0-9A-F]{2}:){5}[0-9A-F]{2}$")
    private var transport: ObdTransport? = null
    private var session: ObdCaptureSession? = null
    private var nextLogId = 1L

    suspend fun readConfiguredMac(): String? = try {
        settingsRepository.settings.first()
            .obdDeviceMacAddress
            ?.trim()
            ?.uppercase()
            ?.takeIf { it.isNotEmpty() }
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        null
    }

    suspend fun connect(rawMac: String) {
        val mac = rawMac.trim().uppercase()
        if (!macRegex.matches(mac)) {
            setMessage("Adresse MAC invalide (format AA:BB:CC:DD:EE:FF).")
            return
        }
        if (_state.value.connected || _state.value.busy) return
        if (!deviceAccess.beginCapture()) {
            setMessage("Une capture OBD est déjà active.")
            return
        }

        _state.update { it.copy(busy = true, message = "Connexion au dongle OBD…") }
        var createdTransport: ObdTransport? = null
        try {
            val newTransport = transportFactory.create(mac)
            createdTransport = newTransport
            val newSession = ObdCaptureSession(
                transport = newTransport,
                sleep = sleep,
                nowMillis = timeProvider,
            )
            newSession.connectAndInitialize()
            transport = newTransport
            session = newSession
            appendLog(
                event = ObdCaptureEvent.CONNECTION,
                result = "connecte",
                message = "Dongle OBD connecté",
            )
            _state.update { it.copy(connected = true, busy = false, message = "Connecté") }
        } catch (error: CancellationException) {
            createdTransport?.let { disconnectQuietly(it) }
            deviceAccess.endCapture()
            _state.update {
                it.copy(connected = false, busy = false, message = "Connexion annulée")
            }
            throw error
        } catch (error: Exception) {
            createdTransport?.let { disconnectQuietly(it) }
            deviceAccess.endCapture()
            val reason = error.message ?: "Connexion OBD impossible"
            appendLog(
                event = ObdCaptureEvent.CONNECTION,
                result = "erreur",
                message = reason,
            )
            _state.update {
                it.copy(connected = false, busy = false, message = reason)
            }
        }
    }

    suspend fun disconnect(logDisconnect: Boolean = true) {
        val oldSession = session
        val oldTransport = transport
        session = null
        transport = null
        val wasConnected = _state.value.connected
        if (oldSession != null) {
            runCatching { oldSession.disconnect() }
        } else if (oldTransport != null) {
            disconnectQuietly(oldTransport)
        }
        deviceAccess.endCapture()
        if (logDisconnect && wasConnected) {
            appendLog(
                event = ObdCaptureEvent.CONNECTION,
                result = "deconnecte",
                message = "Dongle OBD déconnecté",
            )
        }
        _state.update {
            it.copy(connected = false, busy = false, scanning = false, message = "Déconnecté")
        }
    }

    /** Libération synchrone à la sortie de l'écran (le socket SPP est refermé vite). */
    fun close() {
        val oldTransport = transport
        session = null
        transport = null
        deviceAccess.endCapture()
        if (oldTransport != null) {
            runBlocking {
                runCatching { oldTransport.disconnect() }
            }
        }
        _state.update { it.copy(connected = false, busy = false, scanning = false) }
    }

    suspend fun scanAll() {
        if (_state.value.scanning || _state.value.busy) return
        val activeSession = session
        if (activeSession == null || !_state.value.connected) {
            setMessage("Connectez le dongle OBD d'abord.")
            return
        }

        _state.update {
            it.copy(
                scanning = true,
                scanProgress = 0,
                scanTotal = 256,
                message = "Scan des adresses ECU…",
            )
        }
        var fatalMessage: String? = null
        try {
            for (address in 0..0xFF) {
                currentCoroutineContext().ensureActive()
                try {
                    val probe = activeSession.query(address, ObdCaptureFormatting.SCAN_DID)
                    appendProbe(probe, ObdCaptureEvent.SCAN_ADDRESS)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    val failure = (error as? ObdTransportException)?.failure
                    val result = if (failure == ObdTransportFailure.TIMEOUT) "timeout" else "erreur"
                    appendLog(
                        event = ObdCaptureEvent.SCAN_ADDRESS,
                        ecuAddress = address,
                        ecuName = ObdCaptureFormatting.ecuName(address),
                        did = ObdCaptureFormatting.SCAN_DID,
                        request = "22 ${ObdCaptureFormatting.hex4(ObdCaptureFormatting.SCAN_DID)}",
                        result = result,
                        message = error.message ?: "Erreur de communication OBD",
                    )
                    fatalMessage = error.message ?: "Erreur de communication OBD"
                    break
                }
                _state.update { it.copy(scanProgress = address + 1) }
            }
            if (fatalMessage == null) {
                _state.update {
                    it.copy(
                        message = "Scan terminé (${it.scanProgress}/${it.scanTotal} adresses).",
                    )
                }
            }
        } catch (error: CancellationException) {
            _state.update { it.copy(message = "Scan annulé.") }
            throw error
        } finally {
            _state.update { it.copy(scanning = false) }
        }

        if (fatalMessage != null) {
            session = null
            transport = null
            deviceAccess.endCapture()
            runCatching { activeSession.disconnect() }
            _state.update {
                it.copy(connected = false, busy = false, message = "Scan interrompu : $fatalMessage")
            }
        }
    }

    suspend fun queryManual(rawAddress: String, rawDid: String) {
        val address = ObdCaptureFormatting.parseHexByte(rawAddress)
        if (address == null) {
            setMessage("Adresse ECU invalide (ex. DA).")
            return
        }
        val did = ObdCaptureFormatting.parseDid(rawDid)
        if (did == null) {
            setMessage("DID invalide (4 chiffres hexadécimaux, ex. 012C).")
            return
        }
        if (ObdPrivacyPolicy.isBlocked(did)) {
            val message = "DID bloqué — confidentiel"
            appendLog(
                event = ObdCaptureEvent.QUERY,
                ecuAddress = address,
                ecuName = ObdCaptureFormatting.ecuName(address),
                result = "bloque",
                message = message,
            )
            setMessage(message)
            return
        }
        if (_state.value.busy || _state.value.scanning) return
        val activeSession = session
        if (activeSession == null || !_state.value.connected) {
            setMessage("Connectez le dongle OBD d'abord.")
            return
        }

        _state.update { it.copy(busy = true) }
        try {
            val probe = activeSession.query(address, did)
            appendProbe(probe, ObdCaptureEvent.QUERY)
            _state.update {
                it.copy(busy = false, message = ObdCaptureFormatting.formatResponse(probe.response))
            }
        } catch (error: CancellationException) {
            _state.update { it.copy(busy = false) }
            throw error
        } catch (error: Exception) {
            val failure = (error as? ObdTransportException)?.failure
            val result = if (failure == ObdTransportFailure.TIMEOUT) "timeout" else "erreur"
            appendLog(
                event = ObdCaptureEvent.QUERY,
                ecuAddress = address,
                ecuName = ObdCaptureFormatting.ecuName(address),
                did = did,
                request = "22 ${ObdCaptureFormatting.hex4(did)}",
                result = result,
                message = error.message ?: "Erreur de communication OBD",
            )
            val message = error.message ?: "Erreur de communication OBD"
            if (failure != null && failure != ObdTransportFailure.PROTOCOL_ERROR) {
                session = null
                transport = null
                deviceAccess.endCapture()
                runCatching { activeSession.disconnect() }
                _state.update {
                    it.copy(connected = false, busy = false, message = "Lien OBD interrompu : $message")
                }
            } else {
                _state.update { it.copy(busy = false, message = message) }
            }
        }
    }

    fun clearLog() {
        _state.update { it.copy(logs = emptyList()) }
    }

    fun setMessage(message: String?) {
        _state.update { it.copy(message = message) }
    }

    fun clearMessage() = setMessage(null)

    private fun appendProbe(probe: ObdCaptureProbe, event: ObdCaptureEvent) {
        if (probe.blocked) {
            appendLog(
                event = event,
                ecuAddress = probe.address,
                ecuName = ObdCaptureFormatting.ecuName(probe.address),
                result = "bloque",
                message = "DID bloqué — confidentiel",
            )
            return
        }
        val response = probe.response
        val message = when (response) {
            is ObdUdsResponse.Data -> null
            is ObdUdsResponse.NegativeResponse -> null
            ObdUdsResponse.NoData -> "NO DATA"
            is ObdUdsResponse.Error -> response.reason
            is ObdUdsResponse.Malformed -> response.reason
        }
        appendLog(
            event = event,
            ecuAddress = probe.address,
            ecuName = ObdCaptureFormatting.ecuName(probe.address),
            did = probe.did,
            request = "22 ${ObdCaptureFormatting.hex4(probe.did)}",
            result = ObdCaptureFormatting.resultOf(response),
            nrc = ObdCaptureFormatting.nrcOf(response),
            durationMs = probe.durationMs,
            sentFrame = probe.sentFrame,
            receivedFrame = probe.receivedFrame,
            message = message,
        )
    }

    private fun appendLog(
        event: ObdCaptureEvent,
        ecuAddress: Int? = null,
        ecuName: String? = null,
        did: Int? = null,
        request: String? = null,
        result: String,
        nrc: Int? = null,
        durationMs: Long? = null,
        sentFrame: String? = null,
        receivedFrame: String? = null,
        message: String? = null,
    ) {
        val entry = ObdCaptureLogEntry(
            id = nextLogId++,
            timestampMillis = timeProvider(),
            event = event,
            ecuAddress = ecuAddress,
            ecuName = ecuName,
            did = did,
            request = request,
            result = result,
            nrc = nrc,
            durationMs = durationMs,
            sentFrame = sentFrame,
            receivedFrame = receivedFrame,
            message = message,
        )
        _state.update { current ->
            val logs = (current.logs + entry).let { entries ->
                if (entries.size > MAX_LOG_ENTRIES) entries.takeLast(MAX_LOG_ENTRIES) else entries
            }
            current.copy(logs = logs)
        }
    }

    private suspend fun disconnectQuietly(target: ObdTransport) {
        try {
            target.disconnect()
        } catch (_: Exception) {
            // Nettoyage best-effort.
        }
    }

    companion object {
        private const val MAX_LOG_ENTRIES = 5000
    }
}
