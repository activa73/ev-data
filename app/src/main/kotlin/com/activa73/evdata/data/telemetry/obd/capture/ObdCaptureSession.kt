package com.activa73.evdata.data.telemetry.obd.capture

import com.activa73.evdata.data.telemetry.obd.ObdPrivacyPolicy
import com.activa73.evdata.data.telemetry.obd.ObdTransport
import com.activa73.evdata.data.telemetry.obd.ObdTransportException
import com.activa73.evdata.data.telemetry.obd.ObdTransportFailure
import com.activa73.evdata.data.telemetry.obd.ObdTransportTimeouts
import com.activa73.evdata.data.telemetry.obd.ObdUdsDecoder
import com.activa73.evdata.data.telemetry.obd.ObdUdsResponse
import kotlinx.coroutines.delay

data class ObdCaptureProbe(
    val address: Int,
    val did: Int,
    val sentFrame: String,
    val receivedFrame: String,
    val response: ObdUdsResponse,
    val durationMs: Long,
    val blocked: Boolean = false,
)

/**
 * Session ELM327 dédiée au mode caché de capture.
 *
 * Elle n'utilise que des commandes AT de configuration et le service UDS
 * `0x22` en lecture : aucune écriture véhicule, aucun DID bloqué envoyé.
 */
class ObdCaptureSession(
    private val transport: ObdTransport,
    private val timeouts: ObdTransportTimeouts = ObdTransportTimeouts(),
    private val sleep: suspend (Long) -> Unit = { delay(it) },
    private val nowMillis: () -> Long = { System.currentTimeMillis() },
    initiallyInitialized: Boolean = false,
) {
    var adapterVersion: String? = null
        private set

    private var initialized = initiallyInitialized
    private var selectedAddress: Int? = null

    suspend fun connectAndInitialize() {
        transport.connect()
        try {
            initialize()
        } catch (error: Exception) {
            runCatching { transport.disconnect() }
            throw error
        }
    }

    suspend fun initialize() {
        if (initialized) return

        val resetResponse = transport.exchange("ATZ", timeouts.resetTimeoutMs)
        if (isElmError(resetResponse)) {
            throw ObdTransportException(
                ObdTransportFailure.PROTOCOL_ERROR,
                "Adaptateur ELM327 en erreur après ATZ : ${resetResponse.trim()}",
            )
        }
        adapterVersion = resetResponse
            .lines()
            .map { it.trim() }
            .firstOrNull { it.isNotEmpty() }
        sleep(300L)

        for (command in INIT_COMMANDS) {
            val response = transport.exchange(command, timeouts.atTimeoutMs)
            if (!isOk(response) && command !in OPTIONAL_INIT_COMMANDS) {
                throw ObdTransportException(
                    ObdTransportFailure.PROTOCOL_ERROR,
                    "Commande d'initialisation refusée ($command) : ${response.trim()}",
                )
            }
        }
        selectedAddress = null
        initialized = true
    }

    suspend fun query(address: Int, did: Int): ObdCaptureProbe {
        check(initialized) { "session ELM327 non initialisée" }
        require(address in 0..0xFF) { "adresse ECU hors plage : $address" }
        require(did in 0..0xFFFF) { "DID hors plage 16 bits : $did" }

        val request = "22 ${ObdCaptureFormatting.hex4(did)}"
        if (ObdPrivacyPolicy.isBlocked(did)) {
            return ObdCaptureProbe(
                address = address,
                did = did,
                sentFrame = "",
                receivedFrame = "",
                response = ObdUdsResponse.Error("DID bloqué — confidentiel"),
                durationMs = 0L,
                blocked = true,
            )
        }

        selectAddress(address)
        val startedAt = nowMillis()
        val rawResponse = transport.exchange(
            "22${ObdCaptureFormatting.hex4(did)}",
            timeouts.queryTimeoutMs,
        )
        val durationMs = (nowMillis() - startedAt).coerceAtLeast(0L)
        val response = ObdUdsDecoder.decode(rawResponse, expectedDid = did)
        return ObdCaptureProbe(
            address = address,
            did = did,
            sentFrame = request,
            receivedFrame = sanitizeRawResponse(rawResponse),
            response = response,
            durationMs = durationMs,
        )
    }

    suspend fun disconnect() {
        initialized = false
        selectedAddress = null
        transport.disconnect()
    }

    private suspend fun selectAddress(address: Int) {
        if (selectedAddress == address) return
        val code = ObdCaptureFormatting.hex2(address)
        val requestId = "18DA${code}F1"
        val commands = listOf(
            "ATSHDA${code}F1",
            "ATCRA18DAF1$code",
            "ATFCSH$requestId",
        )
        for (command in commands) {
            val response = transport.exchange(command, timeouts.atTimeoutMs)
            if (!isOk(response)) {
                throw ObdTransportException(
                    ObdTransportFailure.PROTOCOL_ERROR,
                    "Sélection ECU refusée ($command) : ${response.trim()}",
                )
            }
        }
        selectedAddress = address
    }

    private fun sanitizeRawResponse(raw: String): String = raw
        .replace(">", " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    private fun isElmError(text: String): Boolean {
        val upper = text.uppercase()
        return upper.contains("ERROR") ||
            upper.contains("UNABLE TO CONNECT") ||
            upper.contains("BUS BUSY") ||
            upper.lines().any { it.trim() == "?" }
    }

    private fun isOk(text: String): Boolean =
        !isElmError(text) && text.contains("OK", ignoreCase = true)

    companion object {
        val INIT_COMMANDS: List<String> = listOf(
            "ATE0",
            "ATL0",
            "ATS1",
            "ATAL",
            "ATCP18",
            "ATSP7",
            "ATFCSD300000",
            "ATFCSM1",
        )

        /** Certains vLinker MC refusent `ATFCSM1` (`?`) : le mode flux par défaut reste utilisable. */
        val OPTIONAL_INIT_COMMANDS: Set<String> = setOf("ATFCSM1")
    }
}
