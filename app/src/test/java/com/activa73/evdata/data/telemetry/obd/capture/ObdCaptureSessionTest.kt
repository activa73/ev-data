package com.activa73.evdata.data.telemetry.obd.capture

import com.activa73.evdata.data.telemetry.obd.FakeObdTransport
import com.activa73.evdata.data.telemetry.obd.ObdTransportTimeouts
import com.activa73.evdata.data.telemetry.obd.ObdUdsResponse
import com.activa73.evdata.data.telemetry.obd.elmHandlerWith
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ObdCaptureSessionTest {

    private val timeouts = ObdTransportTimeouts(
        resetTimeoutMs = 6_000L,
        atTimeoutMs = 1_500L,
        queryTimeoutMs = 1_900L,
    )

    @Test
    fun `session dediee initialise elm327 et lit uniquement uds 22`() = runBlocking {
        var now = 1_000L
        val transport = FakeObdTransport(
            exchangeHandler = { command, _ ->
                when {
                    command == "ATZ" -> "ELM327 v2.3\r\r>"
                    command.startsWith("AT") -> "OK\r\r>"
                    command == "22012C" -> {
                        now += 250L
                        "62 01 2C 03\r\r>"
                    }
                    else -> "NO DATA\r\r>"
                }
            },
        )
        val sleeps = mutableListOf<Long>()
        val session = ObdCaptureSession(
            transport = transport,
            timeouts = timeouts,
            sleep = { sleeps += it },
            nowMillis = { now },
        )
        session.connectAndInitialize()

        assertEquals("ELM327 v2.3", session.adapterVersion)
        assertEquals(listOf("ATZ") + ObdCaptureSession.INIT_COMMANDS, transport.commands)
        assertTrue(transport.commands.none { it == "ATMA" || it.startsWith("ATW") })
        assertEquals(listOf(300L), sleeps)

        transport.commands.clear()
        transport.timeouts.clear()
        val probe = session.query(0xDA, 0x012C)
        assertEquals(ObdUdsResponse.Data(0x012C, listOf(0x03)), probe.response)
        assertEquals("22 012C", probe.sentFrame)
        assertEquals("62 01 2C 03", probe.receivedFrame)
        assertEquals(250L, probe.durationMs)
        assertEquals(
            listOf(
                "ATSHDADAF1",
                "ATCRA18DAF1DA",
                "ATFCSH18DADAF1",
                "22012C",
            ),
            transport.commands,
        )
        assertEquals(1_900L, transport.timeouts.last())
    }

    @Test
    fun `atfcsm1 refuse par le vlinker ne bloque pas la session de capture`() = runBlocking {
        val transport = FakeObdTransport(
            exchangeHandler = { command, _ ->
                when (command) {
                    "ATZ" -> "ELM327 v2.3\r\r>"
                    "ATFCSM1" -> "?\r\r>"
                    else -> "OK\r\r>"
                }
            },
        )
        val session = ObdCaptureSession(transport, timeouts, sleep = {})
        session.connectAndInitialize()

        assertEquals("ELM327 v2.3", session.adapterVersion)
        assertTrue(transport.commands.contains("ATFCSM1"))
    }

    @Test
    fun `did bloque nest jamais envoye sur le bus`() = runBlocking {
        val transport = FakeObdTransport()
        val session = ObdCaptureSession(transport, timeouts, sleep = {})
        session.connectAndInitialize()
        transport.commands.clear()

        val probe = session.query(0xDA, 0xF802)

        assertTrue(probe.blocked)
        assertTrue(transport.commands.isEmpty())
        assertTrue(probe.response is ObdUdsResponse.Error)
    }

    @Test
    fun `reponse negative et absence de reponse sont journalisables`() = runBlocking {
        val transport = FakeObdTransport(
            elmHandlerWith(
                mapOf(
                    "22012C" to "7F 22 31\r\r>",
                    "220001" to "NO DATA\r\r>",
                ),
            ),
        )
        val session = ObdCaptureSession(transport, timeouts, sleep = {})
        session.connectAndInitialize()

        val negative = session.query(0xDA, 0x012C)
        assertEquals(
            ObdUdsResponse.NegativeResponse(0x22, 0x31),
            negative.response,
        )
        assertEquals("reponse_negative", ObdCaptureFormatting.resultOf(negative.response))
        assertEquals(0x31, ObdCaptureFormatting.nrcOf(negative.response))

        val noData = session.query(0xDA, 0x0001)
        assertEquals(ObdUdsResponse.NoData, noData.response)
        assertEquals("aucune_reponse", ObdCaptureFormatting.resultOf(noData.response))

        // Un second ECU doit reconfigurer les filtres avant la requête suivante.
        transport.commands.clear()
        session.query(0x2D, 0x0001)
        assertEquals(
            listOf(
                "ATSHDA2DF1",
                "ATCRA18DAF12D",
                "ATFCSH18DA2DF1",
                "220001",
            ),
            transport.commands,
        )
        assertFalse(transport.commands.any { it.contains("ATMA") })
    }
}
