package com.activa73.evdata.data.telemetry.obd

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ObdConnectionSupervisorTest {

    private val mac = "AA:BB:CC:DD:EE:FF"

    private val policy = ObdBackoffPolicy(
        failureThreshold = 3,
        baseBackoffMs = 1_000L,
        maxBackoffMs = 30_000L,
        circuitOpenMs = 60_000L,
    )

    @Test
    fun `session reutilisee pour le meme mac puis fermee par disconnect`() = runBlocking {
        val transport = FakeObdTransport(
            elmHandlerWith(mapOf("22012C" to "62 01 2C 03\r\r>")),
        )
        var now = 0L
        val supervisor = ObdConnectionSupervisor(
            transportFactory = ObdTransportFactory { transport },
            policy = policy,
            timeProvider = ObdTimeProvider { now },
            sleep = {},
        )

        val first = supervisor.withConnection(mac) { session -> session.query(ObdEcu.DA, 0x012C) }
        assertEquals(
            ObdSupervisorResult.Success(ObdUdsResponse.Data(0x012C, listOf(0x03))),
            first,
        )
        assertEquals(ObdConnectionStatus.CONNECTED, supervisor.state.value.status)
        assertEquals(1, transport.connectCalls)
        assertEquals(0, transport.disconnectCalls)
        assertTrue(transport.connected)

        transport.commands.clear()
        val second = supervisor.withConnection(mac) { session -> session.query(ObdEcu.DA, 0x012C) }
        assertTrue(second is ObdSupervisorResult.Success)
        assertEquals(1, transport.connectCalls)
        assertEquals(listOf("22012C"), transport.commands)

        supervisor.disconnect()
        assertEquals(ObdConnectionStatus.DISCONNECTED, supervisor.state.value.status)
        assertEquals(1, transport.disconnectCalls)
        assertFalse(transport.connected)
    }

    @Test
    fun `deux appels simultanes donnent occupied au second`() = runBlocking {
        val transport = FakeObdTransport(elmHandlerWith(emptyMap()))
        val supervisor = ObdConnectionSupervisor(
            transportFactory = ObdTransportFactory { transport },
            policy = policy,
            timeProvider = ObdTimeProvider { 0L },
            sleep = {},
        )
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()

        val first = async {
            supervisor.withConnection(mac) {
                entered.complete(Unit)
                release.await()
                "ok"
            }
        }
        entered.await()
        assertEquals(ObdConnectionStatus.CONNECTED, supervisor.state.value.status)

        val second = supervisor.withConnection(mac) { "jamais" }
        assertEquals(ObdSupervisorResult.Occupied, second)

        release.complete(Unit)
        assertEquals(ObdSupervisorResult.Success("ok"), first.await())
        assertEquals(1, transport.connectCalls)
        supervisor.disconnect()
    }

    @Test
    fun `backoff exponentiel puis circuit breaker et reprise apres delai`() = runBlocking {
        val transport = FakeObdTransport()
        repeat(3) {
            transport.connectFailures += ObdTransportException(
                ObdTransportFailure.CONNECT_FAILED,
                "dongle absent",
            )
        }
        var now = 0L
        val supervisor = ObdConnectionSupervisor(
            transportFactory = ObdTransportFactory { transport },
            policy = policy,
            timeProvider = ObdTimeProvider { now },
            sleep = {},
        )

        val first = supervisor.withConnection(mac) { "jamais" }
        assertTrue(first is ObdSupervisorResult.Unavailable)
        assertEquals(1_000L, (first as ObdSupervisorResult.Unavailable).retryAfterMs)
        assertEquals(ObdConnectionStatus.UNAVAILABLE, supervisor.state.value.status)
        assertEquals(ObdConnectionIssue.CONNECT_FAILED, supervisor.state.value.issue)
        assertEquals(1, transport.connectCalls)

        val tooEarly = supervisor.withConnection(mac) { "jamais" }
        assertTrue(tooEarly is ObdSupervisorResult.Unavailable)
        assertEquals(1_000L, (tooEarly as ObdSupervisorResult.Unavailable).retryAfterMs)
        assertEquals(ObdConnectionIssue.BACKOFF, supervisor.state.value.issue)
        assertEquals(1_000L, supervisor.state.value.retryAfterMs)
        assertEquals(1, transport.connectCalls)

        now = 1_000L
        val second = supervisor.withConnection(mac) { "jamais" }
        assertEquals(2_000L, (second as ObdSupervisorResult.Unavailable).retryAfterMs)
        assertEquals(2, transport.connectCalls)

        now = 3_000L
        val third = supervisor.withConnection(mac) { "jamais" }
        assertTrue(third is ObdSupervisorResult.Unavailable)
        assertEquals(60_000L, (third as ObdSupervisorResult.Unavailable).retryAfterMs)
        assertEquals(ObdConnectionIssue.CIRCUIT_OPEN, supervisor.state.value.issue)
        assertEquals(60_000L, supervisor.state.value.retryAfterMs)
        assertEquals(3, transport.connectCalls)

        now = 10_000L
        val circuitOpen = supervisor.withConnection(mac) { "jamais" }
        assertTrue(circuitOpen is ObdSupervisorResult.Unavailable)
        assertEquals(53_000L, (circuitOpen as ObdSupervisorResult.Unavailable).retryAfterMs)
        assertEquals(3, transport.connectCalls)
        assertEquals(ObdConnectionIssue.CIRCUIT_OPEN, supervisor.state.value.issue)
        assertEquals(53_000L, supervisor.state.value.retryAfterMs)
        assertTrue(supervisor.state.value.detail.orEmpty().contains("Circuit"))

        now = 63_000L
        val recovered = supervisor.withConnection(mac) { session -> session.query(ObdEcu.DA, 0x012C) }
        assertTrue(recovered is ObdSupervisorResult.Success)
        assertEquals(4, transport.connectCalls)
        assertEquals(ObdConnectionStatus.CONNECTED, supervisor.state.value.status)
        assertEquals(ObdConnectionIssue.NONE, supervisor.state.value.issue)

        // Après succès, le compteur d'échecs est remis à zéro (backoff de base).
        transport.connectFailures += ObdTransportException(
            ObdTransportFailure.CONNECT_FAILED,
            "dongle absent",
        )
        supervisor.disconnect()
        now = 64_000L
        val afterRecoveryFailure = supervisor.withConnection(mac) { "jamais" }
        assertTrue(afterRecoveryFailure is ObdSupervisorResult.Unavailable)
        assertEquals(1_000L, (afterRecoveryFailure as ObdSupervisorResult.Unavailable).retryAfterMs)
        assertEquals(5, transport.connectCalls)
    }

    @Test
    fun `socket spp occupe echoue proprement sans crash`() = runBlocking {
        val transport = FakeObdTransport()
        transport.connectFailures += ObdTransportException(
            ObdTransportFailure.OCCUPIED,
            "Socket SPP déjà occupé par un autre appareil ou une autre application",
        )
        var now = 0L
        val supervisor = ObdConnectionSupervisor(
            transportFactory = ObdTransportFactory { transport },
            policy = policy,
            timeProvider = ObdTimeProvider { now },
            sleep = {},
        )

        val failed = supervisor.withConnection(mac) { "jamais" }
        assertTrue(failed is ObdSupervisorResult.Unavailable)
        assertEquals(1_000L, (failed as ObdSupervisorResult.Unavailable).retryAfterMs)
        assertTrue(failed.reason.contains("occupé"))
        assertEquals(ObdConnectionStatus.OCCUPIED, supervisor.state.value.status)
        assertEquals(ObdConnectionIssue.OCCUPIED, supervisor.state.value.issue)
        assertEquals(1_000L, supervisor.state.value.retryAfterMs)
        assertEquals(1, transport.disconnectCalls)
        assertFalse(transport.connected)

        // Pendant le backoff, l'état reste lisible comme occupé.
        val duringBackoff = supervisor.withConnection(mac) { "jamais" }
        assertTrue(duringBackoff is ObdSupervisorResult.Unavailable)
        assertEquals(ObdConnectionStatus.OCCUPIED, supervisor.state.value.status)
        assertEquals(ObdConnectionIssue.OCCUPIED, supervisor.state.value.issue)

        now = 1_000L
        val ok = supervisor.withConnection(mac) { session -> session.query(ObdEcu.DA, 0x012C) }
        assertTrue(ok is ObdSupervisorResult.Success)
        assertEquals(ObdConnectionStatus.CONNECTED, supervisor.state.value.status)
        assertEquals(ObdConnectionIssue.NONE, supervisor.state.value.issue)
        assertEquals(2, transport.connectCalls)
        supervisor.disconnect()
    }

    @Test
    fun `dongle introuvable expose un motif distinct`() = runBlocking {
        val transport = FakeObdTransport()
        transport.connectFailures += ObdTransportException(
            ObdTransportFailure.DEVICE_NOT_FOUND,
            "Adaptateur OBD introuvable",
        )
        val supervisor = ObdConnectionSupervisor(
            transportFactory = ObdTransportFactory { transport },
            policy = policy,
            timeProvider = ObdTimeProvider { 0L },
            sleep = {},
        )

        val result = supervisor.withConnection(mac) { "jamais" }
        assertTrue(result is ObdSupervisorResult.Unavailable)
        assertEquals(ObdConnectionIssue.DEVICE_NOT_FOUND, supervisor.state.value.issue)
        assertEquals(ObdConnectionStatus.UNAVAILABLE, supervisor.state.value.status)
    }

    @Test
    fun `timeout de requete ferme le lien et applique le backoff`() = runBlocking {
        val transport = FakeObdTransport(
            exchangeHandler = { command, _ ->
                when {
                    command == "ATZ" -> "ELM327 v2.3\r\r>"
                    command.startsWith("AT") -> "OK\r\r>"
                    else -> throw ObdTransportException(ObdTransportFailure.TIMEOUT, "délai dépassé")
                }
            },
        )
        var now = 0L
        val supervisor = ObdConnectionSupervisor(
            transportFactory = ObdTransportFactory { transport },
            policy = policy,
            timeProvider = ObdTimeProvider { now },
            sleep = {},
        )

        val failed = supervisor.withConnection(mac) { session -> session.query(ObdEcu.DA, 0x012C) }
        assertTrue(failed is ObdSupervisorResult.Unavailable)
        assertTrue((failed as ObdSupervisorResult.Unavailable).reason.contains("délai"))
        assertEquals(1_000L, failed.retryAfterMs)
        assertEquals(ObdConnectionStatus.UNAVAILABLE, supervisor.state.value.status)
        assertEquals(1, transport.disconnectCalls)
        assertFalse(transport.connected)

        transport.exchangeHandler = elmHandlerWith(mapOf("22012C" to "62 01 2C 01\r\r>"))
        now = 1_000L
        val ok = supervisor.withConnection(mac) { session -> session.query(ObdEcu.DA, 0x012C) }
        assertTrue(ok is ObdSupervisorResult.Success)
        assertEquals(2, transport.connectCalls)
        supervisor.disconnect()
    }

    @Test
    fun `reponse 7F 22 31 ne coupe pas la session`() = runBlocking {
        val transport = FakeObdTransport(
            elmHandlerWith(
                mapOf(
                    "229003" to "7F 22 31\r\r>",
                    "22012C" to "62 01 2C 03\r\r>",
                ),
            ),
        )
        val supervisor = ObdConnectionSupervisor(
            transportFactory = ObdTransportFactory { transport },
            policy = policy,
            timeProvider = ObdTimeProvider { 0L },
            sleep = {},
        )

        val refused = supervisor.withConnection(mac) { session -> session.query(ObdEcu.DB, 0x9003) }
        assertEquals(
            ObdSupervisorResult.Success(ObdUdsResponse.NegativeResponse(0x22, 0x31)),
            refused,
        )
        assertEquals(ObdConnectionStatus.CONNECTED, supervisor.state.value.status)
        assertTrue(transport.connected)

        val next = supervisor.withConnection(mac) { session -> session.query(ObdEcu.DA, 0x012C) }
        assertTrue(next is ObdSupervisorResult.Success)
        assertEquals(1, transport.connectCalls)
        supervisor.disconnect()
    }

    @Test
    fun `changement de mac ferme l ancien transport`() = runBlocking {
        val transports = mutableListOf<FakeObdTransport>()
        val supervisor = ObdConnectionSupervisor(
            transportFactory = ObdTransportFactory {
                FakeObdTransport(elmHandlerWith(emptyMap())).also { transports += it }
            },
            policy = policy,
            timeProvider = ObdTimeProvider { 0L },
            sleep = {},
        )

        supervisor.withConnection("AA:AA:AA:AA:AA:AA") { it.query(ObdEcu.DA, 0x012C) }
        supervisor.withConnection("BB:BB:BB:BB:BB:BB") { it.query(ObdEcu.DA, 0x012C) }

        assertEquals(2, transports.size)
        assertEquals(1, transports[0].disconnectCalls)
        assertFalse(transports[0].connected)
        assertTrue(transports[1].connected)
        assertEquals("BB:BB:BB:BB:BB:BB", supervisor.state.value.macAddress)
        supervisor.disconnect()
    }

    @Test
    fun `changement de mac reinitialise le backoff et le circuit breaker`() = runBlocking {
        val transportA = FakeObdTransport()
        repeat(3) {
            transportA.connectFailures += ObdTransportException(
                ObdTransportFailure.CONNECT_FAILED,
                "dongle A absent",
            )
        }
        val transportB = FakeObdTransport(elmHandlerWith(emptyMap()))
        var now = 0L
        val supervisor = ObdConnectionSupervisor(
            transportFactory = ObdTransportFactory { mac ->
                if (mac == "AA:AA:AA:AA:AA:AA") transportA else transportB
            },
            policy = policy,
            timeProvider = ObdTimeProvider { now },
            sleep = {},
        )

        supervisor.withConnection("AA:AA:AA:AA:AA:AA") { "jamais" }
        now = 1_000L
        supervisor.withConnection("AA:AA:AA:AA:AA:AA") { "jamais" }
        now = 3_000L
        supervisor.withConnection("AA:AA:AA:AA:AA:AA") { "jamais" }
        val circuitOpen = supervisor.withConnection("AA:AA:AA:AA:AA:AA") { "jamais" }
        assertTrue(circuitOpen is ObdSupervisorResult.Unavailable)
        assertEquals(3, transportA.connectCalls)

        // Nouveau MAC : nouvelle tentative immédiate malgré le circuit ouvert sur l'ancien.
        val result = supervisor.withConnection("BB:BB:BB:BB:BB:BB") { session ->
            session.query(ObdEcu.DA, 0x012C)
        }
        assertTrue(result is ObdSupervisorResult.Success)
        assertEquals(1, transportB.connectCalls)
        assertEquals(ObdConnectionStatus.CONNECTED, supervisor.state.value.status)
        assertEquals("BB:BB:BB:BB:BB:BB", supervisor.state.value.macAddress)
        supervisor.disconnect()
    }

    @Test
    fun `reset manuel du circuit breaker autorise une reprise immediate`() = runBlocking {
        val transport = FakeObdTransport()
        repeat(3) {
            transport.connectFailures += ObdTransportException(
                ObdTransportFailure.CONNECT_FAILED,
                "dongle absent",
            )
        }
        var now = 0L
        val supervisor = ObdConnectionSupervisor(
            transportFactory = ObdTransportFactory { transport },
            policy = policy,
            timeProvider = ObdTimeProvider { now },
            sleep = {},
        )

        supervisor.withConnection(mac) { "jamais" }
        now = 1_000L
        supervisor.withConnection(mac) { "jamais" }
        now = 3_000L
        supervisor.withConnection(mac) { "jamais" }
        val blocked = supervisor.withConnection(mac) { "jamais" }
        assertTrue(blocked is ObdSupervisorResult.Unavailable)
        assertEquals(3, transport.connectCalls)

        supervisor.resetCircuitBreaker()
        assertEquals(ObdConnectionStatus.DISCONNECTED, supervisor.state.value.status)

        val result = supervisor.withConnection(mac) { session -> session.query(ObdEcu.DA, 0x012C) }
        assertTrue(result is ObdSupervisorResult.Success)
        assertEquals(4, transport.connectCalls)
        assertEquals(ObdConnectionStatus.CONNECTED, supervisor.state.value.status)
        supervisor.disconnect()
    }

    @Test
    fun `classement des erreurs rfcomm`() {
        assertEquals(
            ObdTransportFailure.CONNECT_FAILED,
            classifySppConnectError(java.io.IOException("read failed, socket might closed")),
        )
        assertEquals(
            ObdTransportFailure.CONNECT_FAILED,
            classifySppConnectError(java.io.IOException("Connection refused")),
        )
        assertEquals(
            ObdTransportFailure.OCCUPIED,
            classifySppConnectError(java.io.IOException("device busy")),
        )
        assertEquals(
            ObdTransportFailure.OCCUPIED,
            classifySppConnectError(java.io.IOException("socket in use")),
        )
        assertEquals(
            ObdTransportFailure.CONNECT_FAILED,
            classifySppConnectError(java.io.IOException("I/O error")),
        )
    }
}
