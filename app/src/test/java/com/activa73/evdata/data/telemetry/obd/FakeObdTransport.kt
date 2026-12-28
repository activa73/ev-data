package com.activa73.evdata.data.telemetry.obd

/** Transport ELM327 factice pour tests JVM : aucune dépendance Android. */
class FakeObdTransport(
    var exchangeHandler: suspend (command: String, timeoutMs: Long) -> String = { command, _ ->
        when {
            command == "ATZ" -> "ELM327 v2.3\r\r>"
            command.startsWith("AT") -> "OK\r\r>"
            else -> "NO DATA\r\r>"
        }
    },
) : ObdTransport {
    val connectFailures = ArrayDeque<ObdTransportException>()
    val commands = mutableListOf<String>()
    val timeouts = mutableListOf<Long>()

    var connectCalls = 0
        private set
    var disconnectCalls = 0
        private set
    var connected = false
        private set

    override suspend fun connect() {
        connectCalls++
        if (connected) {
            throw ObdTransportException(ObdTransportFailure.IO_ERROR, "déjà connecté")
        }
        val failure = connectFailures.removeFirstOrNull()
        if (failure != null) throw failure
        connected = true
    }

    override suspend fun exchange(command: String, timeoutMs: Long): String {
        if (!connected) {
            throw ObdTransportException(ObdTransportFailure.IO_ERROR, "transport non connecté")
        }
        commands += command
        timeouts += timeoutMs
        return exchangeHandler(command, timeoutMs)
    }

    override suspend fun disconnect() {
        disconnectCalls++
        connected = false
    }
}

fun elmHandlerWith(responses: Map<String, String>): suspend (String, Long) -> String =
    { command, _ ->
        when {
            command == "ATZ" -> "ELM327 v2.3\r\r>"
            command.startsWith("AT") -> "OK\r\r>"
            else -> responses[command] ?: "NO DATA\r\r>"
        }
    }
