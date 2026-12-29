package com.activa73.evdata.data.telemetry.obd

import kotlinx.coroutines.delay

/** Défaillances normalisées du lien SPP / ELM327. */
enum class ObdTransportFailure {
    PERMISSION_DENIED,
    BLUETOOTH_DISABLED,
    DEVICE_NOT_FOUND,
    CONNECT_FAILED,
    OCCUPIED,
    TIMEOUT,
    IO_ERROR,
    PROTOCOL_ERROR,
}

class ObdTransportException(
    val failure: ObdTransportFailure,
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

data class ObdTransportTimeouts(
    val connectTimeoutMs: Long = 10_000L,
    val resetTimeoutMs: Long = 6_000L,
    val atTimeoutMs: Long = 1_500L,
    val queryTimeoutMs: Long = 1_500L,
)

/** Lien série brut avec l'adaptateur ELM327 (SPP réel ou factice en test). */
interface ObdTransport {
    /** Ouvre le canal RFCOMM/SPP. L'initialisation ELM327 est faite par [ObdElm327Session]. */
    suspend fun connect()

    /** Envoie une commande ASCII et renvoie la réponse complète jusqu'au prompt `>`. */
    suspend fun exchange(command: String, timeoutMs: Long): String

    /** Ferme le canal et libère le socket SPP. */
    suspend fun disconnect()
}

/**
 * Dialogue séquentiel avec un ELM327 côté véhicule 29 bits, en lecture seule.
 *
 * Toutes les commandes AT sont explicites et traçables ; aucune commande
 * d'écriture, de vidage de défaut ou d'ouverture de session UDS n'est envoyée.
 */
class ObdElm327Session(
    private val transport: ObdTransport,
    private val timeouts: ObdTransportTimeouts = ObdTransportTimeouts(),
    private val sleep: suspend (Long) -> Unit = { delay(it) },
) {
    var adapterVersion: String? = null
        private set

    private var selectedEcu: ObdEcu? = null
    private var initialized = false

    suspend fun initialize() {
        if (initialized) return

        val resetResponse = sendAt("ATZ", timeouts.resetTimeoutMs)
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
        // Laisser le temps à l'adaptateur de terminer son redémarrage.
        sleep(300L)

        for (command in INIT_COMMANDS) {
            val response = sendAt(command, timeouts.atTimeoutMs)
            if (!isOk(response) && command !in OPTIONAL_INIT_COMMANDS) {
                throw ObdTransportException(
                    ObdTransportFailure.PROTOCOL_ERROR,
                    "Commande d'initialisation refusée ($command) : ${response.trim()}",
                )
            }
        }
        selectedEcu = null
        initialized = true
    }

    /** Lit un DID via le service UDS 0x22 après sélection de l'ECU cible. */
    suspend fun query(ecu: ObdEcu, did: Int): ObdUdsResponse {
        check(initialized) { "session ELM327 non initialisée" }
        if (did !in 0..0xFFFF) {
            return ObdUdsResponse.Malformed("DID hors plage 16 bits : $did")
        }
        if (ObdPrivacyPolicy.isBlocked(did)) {
            // Ne jamais envoyer un identifiant interdit sur le bus, même en diagnostic.
            return ObdUdsResponse.Error("DID bloqué — confidentiel")
        }
        selectEcu(ecu)
        val command = "22" + ObdDiagnosticFormatter.hex4(did)
        val response = transport.exchange(command, timeouts.queryTimeoutMs)
        return ObdUdsDecoder.decode(response, expectedDid = did)
    }

    private suspend fun selectEcu(ecu: ObdEcu) {
        if (selectedEcu == ecu) return
        val commands = selectEcuCommands(ecu)
        for (command in commands) {
            val response = sendAt(command, timeouts.atTimeoutMs)
            if (!isOk(response)) {
                throw ObdTransportException(
                    ObdTransportFailure.PROTOCOL_ERROR,
                    "Sélection ECU refusée ($command) : ${response.trim()}",
                )
            }
        }
        selectedEcu = ecu
    }

    private suspend fun sendAt(command: String, timeoutMs: Long): String =
        transport.exchange(command, timeoutMs)

    private fun isElmError(text: String): Boolean {
        val upper = text.uppercase()
        return upper.contains("ERROR") ||
            upper.contains("UNABLE TO CONNECT") ||
            upper.contains("BUS BUSY") ||
            upper.lines().any { it.trim() == "?" }
    }

    private fun isOk(text: String): Boolean = !isElmError(text) && text.contains("OK", ignoreCase = true)

    companion object {
        /** Séquence initiale alignée sur la référence upstream (`07-abrp.md`), sans écriture. */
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

        fun selectEcuCommands(ecu: ObdEcu): List<String> = listOf(
            "ATSH${ecu.requestId.drop(2)}",
            "ATCRA18DAF1${ecu.code}",
            "ATFCSH${ecu.requestId}",
        )
    }
}
