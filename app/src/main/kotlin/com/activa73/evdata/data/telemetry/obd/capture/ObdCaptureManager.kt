package com.activa73.evdata.data.telemetry.obd.capture

import com.activa73.evdata.data.telemetry.obd.ObdCaptureGrant
import com.activa73.evdata.data.telemetry.obd.ObdDeviceAccess
import com.activa73.evdata.data.telemetry.obd.ObdPrivacyPolicy
import com.activa73.evdata.data.telemetry.obd.ObdTransport
import com.activa73.evdata.data.telemetry.obd.ObdTransportException
import com.activa73.evdata.data.telemetry.obd.ObdTransportFactory
import com.activa73.evdata.data.telemetry.obd.ObdTransportFailure
import com.activa73.evdata.data.telemetry.obd.ObdUdsResponse
import com.activa73.evdata.domain.repository.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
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
    private var connectedMac: String? = null
    private var seriesStartedAtMs = 0L
    private val seriesEntries = ArrayDeque<ObdCaptureSeriesEntry>()
    private var lastAcquisitionParameters: List<ObdCaptureParameter> = emptyList()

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
        val grant = when (val result = deviceAccess.beginCapture(mac)) {
            ObdCaptureGrant.AlreadyActive -> {
                setMessage("Une capture OBD est déjà active.")
                return
            }
            is ObdCaptureGrant.Granted -> result
        }

        _state.update { it.copy(busy = true, message = "Connexion au dongle OBD…") }
        var createdTransport: ObdTransport? = null
        try {
            val newTransport: ObdTransport
            val newSession: ObdCaptureSession
            val existingTransport = grant.existingTransport
            if (existingTransport != null) {
                newTransport = existingTransport
                createdTransport = newTransport
                newSession = ObdCaptureSession(
                    transport = newTransport,
                    sleep = sleep,
                    nowMillis = timeProvider,
                    initiallyInitialized = true,
                )
            } else {
                sleep(STANDARD_RELEASE_SETTLE_MS)
                newTransport = transportFactory.create(mac)
                createdTransport = newTransport
                newSession = ObdCaptureSession(
                    transport = newTransport,
                    sleep = sleep,
                    nowMillis = timeProvider,
                )
                newSession.connectAndInitialize()
            }
            transport = newTransport
            session = newSession
            connectedMac = mac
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
        stopContinuous()
        val oldSession = session
        val oldTransport = transport
        session = null
        transport = null
        connectedMac = null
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
            it.copy(connected = false, busy = false, message = "Déconnecté")
        }
    }

    /** Libération synchrone à la sortie de l'écran (le socket SPP est refermé vite). */
    fun close() {
        stopContinuous()
        val oldTransport = transport
        session = null
        transport = null
        connectedMac = null
        deviceAccess.endCapture()
        if (oldTransport != null) {
            runBlocking {
                runCatching { oldTransport.disconnect() }
            }
        }
        _state.update { it.copy(connected = false, busy = false, continuous = false) }
    }

    fun clearAllMemory() {
        stopContinuous()
        synchronized(seriesEntries) { seriesEntries.clear() }
        lastAcquisitionParameters = emptyList()
        _state.update {
            it.copy(
                logs = emptyList(),
                message = null,
                parameters = emptyList(),
                selectedParameterKeys = emptySet(),
                importMessage = null,
                continuous = false,
                manualResult = null,
                manualSentFrame = null,
                manualReceivedFrame = null,
                latestReadings = emptyMap(),
                seriesCount = 0,
                seriesDurationMs = 0L,
                seriesTruncated = false,
            )
        }
        seriesStartedAtMs = 0L
    }

    fun importParametersFile(fileName: String?, content: String) {
        applyImportResult(ObdCaptureParameterImport.parse(fileName, content))
    }

    fun importParametersCsv(content: String) {
        applyImportResult(ObdCaptureParametersCsv.parse(content))
    }

    private fun applyImportResult(result: ObdCaptureImportResult) {
        stopContinuous()
        synchronized(seriesEntries) { seriesEntries.clear() }
        lastAcquisitionParameters = emptyList()
        _state.update {
            it.copy(
                parameters = result.parameters,
                selectedParameterKeys = if (result.preselectAll) {
                    result.parameters.map { parameter -> parameter.key }.toSet()
                } else {
                    emptySet()
                },
                importMessage = result.message,
                latestReadings = emptyMap(),
                seriesCount = 0,
                seriesDurationMs = 0L,
                seriesTruncated = false,
            )
        }
        seriesStartedAtMs = 0L
    }

    fun selectAllParameters() {
        val current = _state.value
        if (current.continuous) return
        val keys = current.parameters
            .filterNot { parameter -> ObdPrivacyPolicy.isBlocked(parameter.did) }
            .map { parameter -> parameter.key }
            .toSet()
        _state.update { it.copy(selectedParameterKeys = keys) }
    }

    fun clearParameterSelection() {
        if (_state.value.continuous) return
        _state.update { it.copy(selectedParameterKeys = emptySet()) }
    }

    fun selectedParametersSnapshot(): List<ObdCaptureParameter> {
        val state = _state.value
        val selected = state.selectedParameterKeys
        return state.parameters.filter { parameter ->
            parameter.key in selected && !ObdPrivacyPolicy.isBlocked(parameter.did)
        }
    }

    fun toggleParameter(key: String) {
        val current = _state.value
        if (current.continuous) return
        val parameter = current.parameters.firstOrNull { it.key == key } ?: return
        if (ObdPrivacyPolicy.isBlocked(parameter.did)) return
        val selected = if (key in current.selectedParameterKeys) {
            current.selectedParameterKeys - key
        } else {
            current.selectedParameterKeys + key
        }
        _state.update { it.copy(selectedParameterKeys = selected) }
    }

    fun setIntervalMs(intervalMs: Long) {
        if (intervalMs < MIN_INTERVAL_MS) {
            setMessage("Cadence minimale : $MIN_INTERVAL_MS ms.")
            return
        }
        _state.update { it.copy(intervalMs = intervalMs) }
    }

    fun stopContinuous() {
        _state.update { it.copy(continuous = false) }
    }

    fun seriesSnapshot(): List<ObdCaptureSeriesEntry> =
        synchronized(seriesEntries) { seriesEntries.toList() }

    /** Paramètres réellement utilisés par la dernière lecture continue (sélection ou cible manuelle). */
    fun acquisitionParametersSnapshot(): List<ObdCaptureParameter> = lastAcquisitionParameters

    /**
     * Lit en boucle les paramètres sélectionnés en UDS 0x22, sans décodage :
     * trame brute et valeur brute uniquement. S'arrête sur arrêt demandé, perte du
     * lien ou erreur de transport (avec libération du verrou SPP).
     */
    suspend fun runContinuous(
        manualEcuCode: String? = null,
        manualDid: String? = null,
    ) {
        val initial = _state.value
        if (initial.continuous) return
        lastAcquisitionParameters = emptyList()
        if (!initial.connected || session == null) {
            setMessage("Connectez le dongle OBD d'abord.")
            return
        }
        val selectedParameters = orderedSelectedParameters(initial)
        val manualParameter = if (selectedParameters.isEmpty()) {
            val rawEcu = manualEcuCode?.trim().orEmpty()
            val rawDid = manualDid?.trim().orEmpty()
            if (rawEcu.isEmpty() && rawDid.isEmpty()) {
                setMessage("Sélectionnez au moins un paramètre.")
                return
            }
            resolveManualContinuousParameter(rawEcu, rawDid).getOrElse { error ->
                setMessage(error.message ?: "Cible de lecture invalide.")
                return
            }
        } else {
            null
        }
        synchronized(seriesEntries) { seriesEntries.clear() }
        lastAcquisitionParameters = selectedParameters.ifEmpty { listOfNotNull(manualParameter) }
        seriesStartedAtMs = timeProvider()
        _state.update {
            it.copy(
                continuous = true,
                latestReadings = emptyMap(),
                seriesCount = 0,
                seriesDurationMs = 0L,
                seriesTruncated = false,
                message = null,
            )
        }
        try {
            // Laisse le calculateur et l'adaptateur se stabiliser avant la première mesure.
            sleep(FIRST_READING_SETTLE_MS)
            var reconnectUsed = false
            while (_state.value.continuous) {
                val cycleStartedAt = timeProvider()
                val parameters = orderedSelectedParameters(_state.value).ifEmpty {
                    listOfNotNull(manualParameter)
                }
                if (parameters.isEmpty()) {
                    setMessage("Aucun paramètre sélectionné.")
                    break
                }
                for (parameter in parameters) {
                    if (!_state.value.continuous) break
                    if (ObdPrivacyPolicy.isBlocked(parameter.did)) continue
                    val activeSession = session
                    if (activeSession == null || !_state.value.connected) {
                        stopContinuous()
                        break
                    }
                    val probe = try {
                        activeSession.query(parameter.address, parameter.did)
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Exception) {
                        val failure = (error as? ObdTransportException)?.failure
                        val linkLost = failure == ObdTransportFailure.IO_ERROR
                        val reason = if (linkLost) {
                            "liaison Bluetooth perdue"
                        } else {
                            error.message ?: "Erreur de communication OBD"
                        }
                        appendLog(
                            event = ObdCaptureEvent.QUERY,
                            ecuAddress = parameter.address,
                            ecuName = ObdCaptureFormatting.ecuName(parameter.address),
                            did = parameter.did,
                            parameterName = parameter.name,
                            request = "22 ${parameter.didHex}",
                            result = if (failure == ObdTransportFailure.TIMEOUT) "timeout" else "erreur",
                            message = reason,
                        )
                        if (failure != null && failure != ObdTransportFailure.PROTOCOL_ERROR) {
                            val mac = connectedMac
                            session = null
                            transport = null
                            deviceAccess.endCapture()
                            runCatching { activeSession.disconnect() }
                            if (linkLost && !reconnectUsed && !mac.isNullOrBlank()) {
                                reconnectUsed = true
                                _state.update {
                                    it.copy(
                                        connected = false,
                                        busy = false,
                                        message = "Liaison Bluetooth perdue — reconnexion automatique…",
                                    )
                                }
                                connect(mac)
                                if (_state.value.connected && session != null) {
                                    if (_state.value.continuous) {
                                        _state.update {
                                            it.copy(
                                                message = "Liaison Bluetooth rétablie — lecture continue reprise",
                                            )
                                        }
                                    }
                                } else {
                                    _state.update {
                                        it.copy(
                                            connected = false,
                                            busy = false,
                                            continuous = false,
                                            message = "Lecture interrompue : liaison Bluetooth perdue",
                                        )
                                    }
                                }
                            } else {
                                _state.update {
                                    it.copy(
                                        connected = false,
                                        busy = false,
                                        continuous = false,
                                        message = if (linkLost) {
                                            "Lecture interrompue : liaison Bluetooth perdue"
                                        } else {
                                            "Lecture continue interrompue : $reason"
                                        },
                                    )
                                }
                            }
                        } else {
                            _state.update {
                                it.copy(
                                    continuous = false,
                                    message = "Lecture continue interrompue : $reason",
                                )
                            }
                        }
                        break
                    }
                    recordSeriesReading(parameter, probe)
                }
                if (!_state.value.continuous) break
                val elapsed = (timeProvider() - cycleStartedAt).coerceAtLeast(0L)
                val wait = (_state.value.intervalMs - elapsed).coerceAtLeast(0L)
                if (wait > 0) sleep(wait)
            }
        } finally {
            _state.update { it.copy(continuous = false) }
        }
    }

    private fun orderedSelectedParameters(state: ObdCaptureState): List<ObdCaptureParameter> {
        val selected = state.selectedParameterKeys
        if (selected.isEmpty()) return emptyList()
        val order = ObdCaptureFormatting.ecuOptions.mapIndexed { index, option -> option.ecu.code to index }.toMap()
        return state.parameters
            .filter { it.key in selected }
            .sortedWith(compareBy({ order[it.ecu.code] ?: Int.MAX_VALUE }, { it.did }))
    }

    private fun resolveManualContinuousParameter(
        rawEcuCode: String,
        rawDid: String,
    ): Result<ObdCaptureParameter> {
        val code = rawEcuCode.trim().uppercase().removePrefix("0X")
        val option = ObdCaptureFormatting.ecuOptions.firstOrNull { it.ecu.code == code }
            ?: return Result.failure(
                IllegalArgumentException("ECU inconnu : choisissez un ECU de la liste."),
            )
        val did = ObdCaptureFormatting.parseDid(rawDid)
            ?: return Result.failure(
                IllegalArgumentException(
                    "DID invalide (4 chiffres hexadécimaux, ex. 012C).",
                ),
            )
        if (ObdPrivacyPolicy.isBlocked(did)) {
            return Result.failure(IllegalArgumentException("DID bloqué — confidentiel"))
        }
        val didHex = ObdCaptureFormatting.hex4(did)
        return Result.success(
            ObdCaptureParameter(
                key = "${option.ecu.code}-$didHex",
                ecu = option.ecu,
                did = did,
                name = parameterNameOf(option.address, did) ?: "Cible ${option.ecu.code} $didHex",
                lengthBytes = null,
                status = "manual",
                confidence = null,
                requestId = option.ecu.requestId,
            ),
        )
    }

    private fun recordSeriesReading(parameter: ObdCaptureParameter, probe: ObdCaptureProbe) {
        if (probe.blocked || ObdPrivacyPolicy.isBlocked(parameter.did)) return
        val response = probe.response
        val rawValue = ObdCaptureFormatting.rawValue(response)
        val rawFrame = probe.receivedFrame.ifBlank {
            ObdCaptureFormatting.formatResponse(response)
        }
        val timestamp = timeProvider()
        val message = when (response) {
            is ObdUdsResponse.Data -> null
            is ObdUdsResponse.NegativeResponse -> null
            ObdUdsResponse.NoData -> "NO DATA"
            is ObdUdsResponse.Error -> response.reason
            is ObdUdsResponse.Malformed -> response.reason
        }
        val entry = ObdCaptureSeriesEntry(
            timestampMillis = timestamp,
            ecuCode = parameter.ecu.code,
            ecuAddress = parameter.address,
            did = parameter.did,
            parameterName = parameter.name,
            rawFrame = rawFrame,
            ecuName = ObdCaptureFormatting.ecuName(parameter.address),
            nrc = ObdCaptureFormatting.nrcOf(response),
            durationMs = probe.durationMs,
            sentFrame = probe.sentFrame,
            message = message,
        )
        var truncated = false
        val count: Int
        synchronized(seriesEntries) {
            if (seriesEntries.size >= MAX_SERIES_ENTRIES) {
                seriesEntries.removeFirst()
                truncated = true
            }
            seriesEntries.addLast(entry)
            count = seriesEntries.size
        }
        val reading = ObdCaptureReading(
            parameterKey = parameter.key,
            timestampMillis = timestamp,
            rawValue = rawValue,
            rawFrame = rawFrame,
            result = ObdCaptureFormatting.resultOf(response),
        )
        val acquisitionDurationMs = (timestamp - seriesStartedAtMs).coerceAtLeast(0L)
        _state.update { current ->
            current.copy(
                seriesCount = count,
                seriesDurationMs = acquisitionDurationMs,
                seriesTruncated = current.seriesTruncated || truncated,
                latestReadings = current.latestReadings + (parameter.key to reading),
            )
        }
    }

    suspend fun queryManual(rawAddress: String, rawDid: String) {
        if (_state.value.continuous) {
            setManualResult("Lecture continue en cours.")
            return
        }
        val address = rawAddress.trim().uppercase().let { code ->
            ObdCaptureFormatting.ecuOptions
                .firstOrNull { it.ecu.code == code || it.ecu.code == code.removePrefix("0X") }
                ?.address
        }
        if (address == null) {
            setManualResult("ECU inconnu : choisissez un ECU de la liste.")
            return
        }
        val did = ObdCaptureFormatting.parseDid(rawDid)
        if (did == null) {
            setManualResult("DID invalide (4 chiffres hexadécimaux, ex. 012C).")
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
            setManualResult(message)
            return
        }
        if (_state.value.busy) return
        val activeSession = session
        if (activeSession == null || !_state.value.connected) {
            setManualResult("Connectez le dongle OBD d'abord.")
            return
        }

        _state.update {
            it.copy(
                busy = true,
                manualResult = null,
                manualSentFrame = null,
                manualReceivedFrame = null,
            )
        }
        try {
            // Laisse le calculateur et l'adaptateur se stabiliser avant la mesure.
            sleep(FIRST_READING_SETTLE_MS)
            val probe = activeSession.query(address, did)
            appendProbe(probe, ObdCaptureEvent.QUERY)
            val receivedFrame = probe.receivedFrame.ifBlank {
                ObdCaptureFormatting.formatResponse(probe.response)
            }
            _state.update {
                it.copy(
                    busy = false,
                    manualResult = ObdCaptureFormatting.formatResponse(probe.response),
                    manualSentFrame = ObdCaptureFormatting.formatHexBytes(probe.sentFrame),
                    manualReceivedFrame = ObdCaptureFormatting.formatHexBytes(receivedFrame),
                )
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
                parameterName = parameterNameOf(address, did),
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
                    it.copy(
                        connected = false,
                        busy = false,
                        manualResult = "Lien OBD interrompu : $message",
                        manualSentFrame = null,
                        manualReceivedFrame = null,
                    )
                }
            } else {
                _state.update {
                    it.copy(
                        busy = false,
                        manualResult = message,
                        manualSentFrame = null,
                        manualReceivedFrame = null,
                    )
                }
            }
        }
    }

    private fun setManualResult(message: String?) {
        _state.update {
            it.copy(
                manualResult = message,
                manualSentFrame = null,
                manualReceivedFrame = null,
            )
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
            parameterName = parameterNameOf(probe.address, probe.did),
            request = "22 ${ObdCaptureFormatting.hex4(probe.did)}",
            result = ObdCaptureFormatting.resultOf(response),
            nrc = ObdCaptureFormatting.nrcOf(response),
            durationMs = probe.durationMs,
            sentFrame = probe.sentFrame,
            receivedFrame = probe.receivedFrame,
            message = message,
        )
    }

    private fun parameterNameOf(address: Int, did: Int?): String? {
        if (did == null) return null
        return _state.value.parameters
            .firstOrNull { it.address == address && it.did == did }
            ?.name
    }

    private fun appendLog(
        event: ObdCaptureEvent,
        ecuAddress: Int? = null,
        ecuName: String? = null,
        did: Int? = null,
        parameterName: String? = null,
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
            parameterName = parameterName,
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
        const val MIN_INTERVAL_MS = 80L
        const val MAX_SERIES_ENTRIES = 100_000
        private const val FIRST_READING_SETTLE_MS = 500L
        private const val STANDARD_RELEASE_SETTLE_MS = 250L
        private const val MAX_LOG_ENTRIES = 100
    }
}
