package com.activa73.evdata.data.telemetry.obd

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ObdElm327SessionTest {

    private val timeouts = ObdTransportTimeouts(
        resetTimeoutMs = 6_000L,
        atTimeoutMs = 1_500L,
        queryTimeoutMs = 1_900L,
    )

    @Test
    fun `initialisation envoie la sequence AT 29 bits dans l ordre`() = runBlocking {
        val transport = FakeObdTransport()
        val sleeps = mutableListOf<Long>()
        val session = ObdElm327Session(transport, timeouts) { sleeps += it }
        transport.connect()

        session.initialize()
        session.initialize()

        assertEquals("ELM327 v2.3", session.adapterVersion)
        assertEquals(listOf("ATZ") + ObdElm327Session.INIT_COMMANDS, transport.commands)
        assertEquals(listOf(300L), sleeps)
        assertEquals(listOf(6_000L, 1_500L, 1_500L, 1_500L, 1_500L, 1_500L, 1_500L, 1_500L, 1_500L), transport.timeouts)
        assertTrue(
            ObdElm327Session.INIT_COMMANDS.containsAll(
                listOf("ATE0", "ATSP7", "ATCP18", "ATFCSD300000", "ATFCSM1"),
            ),
        )
    }

    @Test
    fun `query selectionne l ecu une fois puis bascule avec les commandes attendues`() = runBlocking {
        val transport = FakeObdTransport(
            elmHandlerWith(
                mapOf(
                    "22012C" to "62 01 2C 03\r\r>",
                    "229002" to "62 90 02 1F 40\r\r>",
                ),
            ),
        )
        val session = ObdElm327Session(transport, timeouts) {}
        transport.connect()
        session.initialize()
        transport.commands.clear()
        transport.timeouts.clear()

        val wake = session.query(ObdEcu.DA, 0x012C)
        assertEquals(ObdUdsResponse.Data(0x012C, listOf(0x03)), wake)
        assertEquals(
            listOf(
                "ATSH" + "DADAF1",
                "ATCRA18DAF1DA",
                "ATFCSH" + "18DADAF1",
                "22012C",
            ),
            transport.commands,
        )
        assertEquals(1_900L, transport.timeouts.last())

        transport.commands.clear()
        val soc = session.query(ObdEcu.DB, 0x9002)
        assertEquals(ObdUdsResponse.Data(0x9002, listOf(0x1F, 0x40)), soc)
        assertEquals(
            listOf(
                "ATSH" + "DADBF1",
                "ATCRA18DAF1DB",
                "ATFCSH" + "18DADBF1",
                "229002",
            ),
            transport.commands,
        )

        transport.commands.clear()
        session.query(ObdEcu.DB, 0x9002)
        assertEquals(listOf("229002"), transport.commands)
    }

    @Test
    fun `atfcsm1 refuse par le vlinker ne bloque pas l initialisation`() = runBlocking {
        val transport = FakeObdTransport(
            exchangeHandler = { command, _ ->
                when (command) {
                    "ATZ" -> "ELM327 v2.3\r\r>"
                    "ATFCSM1" -> "?\r\r>"
                    else -> "OK\r\r>"
                }
            },
        )
        val session = ObdElm327Session(transport, timeouts) {}
        transport.connect()

        session.initialize()

        assertEquals("ELM327 v2.3", session.adapterVersion)
        assertTrue(transport.commands.contains("ATFCSM1"))
    }

    @Test
    fun `reponse negative 7F 22 31 est retournee sans exception`() = runBlocking {
        val transport = FakeObdTransport(
            elmHandlerWith(mapOf("221234" to "7F 22 31\r\r>")),
        )
        val session = ObdElm327Session(transport, timeouts) {}
        transport.connect()
        session.initialize()

        val response = session.query(ObdEcu.DA, 0x1234)
        assertEquals(ObdUdsResponse.NegativeResponse(0x22, 0x31), response)
    }

    @Test
    fun `did bloque nest jamais envoye sur le bus`() = runBlocking {
        val transport = FakeObdTransport()
        val session = ObdElm327Session(transport, timeouts) {}
        transport.connect()
        session.initialize()
        transport.commands.clear()

        for (blocked in listOf(0xF802, 0x01C5, 0x5009, 0x9278)) {
            val response = session.query(ObdEcu.DA, blocked)
            assertTrue(response is ObdUdsResponse.Error)
            assertTrue((response as ObdUdsResponse.Error).reason.contains("bloqué"))
            assertFalse(transport.commands.any { it.startsWith("22") })
        }
    }

    @Test
    fun `timeout de requete est propage proprement`() = runBlocking {
        val transport = FakeObdTransport(
            exchangeHandler = { command, _ ->
                when {
                    command == "ATZ" -> "ELM327 v2.3\r\r>"
                    command.startsWith("AT") -> "OK\r\r>"
                    else -> throw ObdTransportException(ObdTransportFailure.TIMEOUT, "délai dépassé")
                }
            },
        )
        val session = ObdElm327Session(transport, timeouts) {}
        transport.connect()
        session.initialize()

        val error = runCatching { session.query(ObdEcu.DA, 0x012C) }.exceptionOrNull()
        assertTrue(error is ObdTransportException)
        assertEquals(ObdTransportFailure.TIMEOUT, (error as ObdTransportException).failure)
    }

    @Test
    fun `initialisation refusee remonte une erreur de protocole`() = runBlocking {
        val transport = FakeObdTransport(
            exchangeHandler = { command, _ ->
                when (command) {
                    "ATZ" -> "ELM327 v2.3\r\r>"
                    "ATSP7" -> "?\r\r>"
                    else -> "OK\r\r>"
                }
            },
        )
        val session = ObdElm327Session(transport, timeouts) {}
        transport.connect()

        val error = runCatching { session.initialize() }.exceptionOrNull()
        assertTrue(error is ObdTransportException)
        assertEquals(ObdTransportFailure.PROTOCOL_ERROR, (error as ObdTransportException).failure)
        assertTrue(error.message!!.contains("ATSP7"))
    }
}
