package com.activa73.evdata.data.telemetry.obd

import com.activa73.evdata.domain.model.ElectricityTariffType
import com.activa73.evdata.domain.model.HcTimeRange
import com.activa73.evdata.domain.model.InterfaceColor
import com.activa73.evdata.domain.model.ObdPlugType
import com.activa73.evdata.domain.model.ObdWakeState
import com.activa73.evdata.domain.model.TelemetrySource
import com.activa73.evdata.domain.model.UserSettings
import com.activa73.evdata.domain.model.VehicleProfilePreset
import com.activa73.evdata.domain.model.VehicleSpecs
import com.activa73.evdata.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ObdTelemetryProviderTest {

    private val mac = "AA:BB:CC:DD:EE:FF"
    private val fixedInstant = Instant.fromEpochSeconds(1_700_000_000)

    private val profile = VehicleSpecs(
        id = "test",
        name = "Test",
        preset = VehicleProfilePreset.R5_52_KWH,
        batteryCapacityKwh = 52.0,
        massKg = 1500.0,
        frontalAreaDrag = 0.6,
        rollingResistance = 0.01,
        maxTractionPowerKw = 110.0,
        maxRegenPowerKw = -60.0,
    )

    private class FakeSettingsRepository(
        enabled: Boolean,
        mac: String?,
        source: TelemetrySource = TelemetrySource.KAMEREON,
        profile: VehicleSpecs,
    ) : SettingsRepository {
        private val state = MutableStateFlow(
            UserSettings(
                activeProfile = profile,
                telemetrySource = source,
                obdEnabled = enabled,
                obdDeviceMacAddress = mac,
            ),
        )
        override val settings: Flow<UserSettings> = state
        override val activeVehicleSpecs: Flow<VehicleSpecs> = state.map { it.activeProfile }
        override suspend fun activeProfile(): VehicleSpecs = state.value.activeProfile
        override suspend fun setTelemetrySource(source: TelemetrySource) = Unit
        override suspend fun setActiveProfile(specs: VehicleSpecs) = Unit
        override suspend fun setBluetoothMacAddress(mac: String?) = Unit
        override suspend fun setInterfaceColor(color: InterfaceColor) = Unit
        override suspend fun setDriverName(name: String?) = Unit
        override suspend fun setElectricityTariffSettings(
            type: ElectricityTariffType,
            standardEurPerKwh: Double,
            hcEurPerKwh: Double,
            hpEurPerKwh: Double,
            hcRanges: List<HcTimeRange>,
        ) = Unit
        override suspend fun setThermalComparisonSettings(consumptionL100: Double, fuelEurPerL: Double) = Unit
        override suspend fun setIdleTimeoutMin(minutes: Long) = Unit
        override suspend fun setNotificationSettings(
            notifyChargeComplete: Boolean,
            notifyLowBattery: Boolean,
            lowBatteryThresholdPct: Int,
            notifyPlugReminder: Boolean,
            plugReminderHour: Int,
            plugReminderMinute: Int,
        ) = Unit
        override suspend fun setHomeLocation(latitude: Double?, longitude: Double?) = Unit
        override suspend fun setObdEnabled(enabled: Boolean) = Unit
        override suspend fun setObdDeviceMacAddress(mac: String?) = Unit
    }

    private fun elmResponses(responses: Map<String, String>): suspend (String, Long) -> String =
        { command, _ ->
            when {
                command == "ATZ" -> "ELM327 v2.3\r\r>"
                command.startsWith("AT") -> "OK\r\r>"
                else -> responses[command] ?: "NO DATA\r\r>"
            }
        }

    private fun supervisor(transport: FakeObdTransport): ObdConnectionSupervisor =
        ObdConnectionSupervisor(
            transportFactory = ObdTransportFactory { transport },
            policy = ObdBackoffPolicy(
                failureThreshold = 3,
                baseBackoffMs = 1_000L,
                maxBackoffMs = 30_000L,
                circuitOpenMs = 60_000L,
            ),
            timeProvider = ObdTimeProvider { 0L },
            sleep = {},
        )

    private fun provider(
        transport: FakeObdTransport,
        enabled: Boolean = true,
        macAddress: String? = mac,
        source: TelemetrySource = TelemetrySource.KAMEREON,
    ) = ObdTelemetryProvider(
        settingsRepository = FakeSettingsRepository(enabled, macAddress, source, profile),
        supervisor = supervisor(transport),
        nowProvider = { fixedInstant },
        pollIntervalMs = 1_000L,
    )

    private fun drivingResponses(): Map<String, String> = mapOf(
        "22012C" to "62 01 2C 03\r\r>",
        "223050" to "62 30 50 00\r\r>",
        "2201F0" to "62 01 F0 0B B8\r\r>",
        "229002" to "62 90 02 13 88\r\r>",
        "229005" to "62 90 05 0F A0\r\r>",
    )

    @Test
    fun `lit 012C en premier puis mappe le snapshot`() = runBlocking {
        val transport = FakeObdTransport(elmResponses(drivingResponses()))
        val provider = provider(transport)

        val snapshot = provider.currentTelemetry()

        assertEquals(TelemetrySource.OBD, snapshot.source)
        assertEquals(fixedInstant, snapshot.timestamp)
        assertEquals(50, snapshot.batteryPct)
        assertEquals(30.0, snapshot.speedKmh!!, 1e-9)
        val obd = snapshot.obd
        assertNotNull(obd)
        requireNotNull(obd)
        assertEquals(ObdWakeState.READY, obd.wakeState)
        assertEquals(400.0, obd.packVoltageV!!, 1e-9)
        assertEquals(50.0, obd.socUserPct!!, 1e-9)

        val queries = transport.commands.filter { it.startsWith("22") }
        assertEquals("22012C", queries.first())
        assertTrue(queries.indexOf("223050") < queries.indexOf("2201F0"))
        assertEquals(1, transport.connectCalls)
    }

    @Test
    fun `reponse negative 7F 22 31 ignoree et cycle poursuivi`() = runBlocking {
        val responses = drivingResponses().toMutableMap()
        responses["223050"] = "7F 22 31\r\r>"
        responses["2201F0"] = "7F 22 31\r\r>"
        val transport = FakeObdTransport(elmResponses(responses))
        val provider = provider(transport)

        val snapshot = provider.currentTelemetry()

        assertEquals(TelemetrySource.OBD, snapshot.source)
        assertEquals(50, snapshot.batteryPct)
        assertNull(snapshot.speedKmh)
        assertEquals(ObdWakeState.READY, snapshot.obd?.wakeState)
        assertTrue(transport.commands.contains("229002"))
        assertTrue(transport.connected)
    }

    @Test
    fun `vehicule endormi interroge les etats de charge`() = runBlocking {
        val transport = FakeObdTransport(
            elmResponses(
                mapOf(
                    "22012C" to "62 01 2C 00\r\r>",
                    "223050" to "62 30 50 01\r\r>",
                    "22305A" to "62 30 5A 01\r\r>",
                    "229002" to "62 90 02 13 88\r\r>",
                    "229005" to "62 90 05 0F A0\r\r>",
                    "229284" to "62 92 84 FF FF D8 F0\r\r>",
                ),
            ),
        )
        val provider = provider(transport)

        val snapshot = provider.currentTelemetry()

        val queries = transport.commands.filter { it.startsWith("22") }
        assertEquals("22012C", queries[0])
        assertEquals("223050", queries[1])
        val obd = snapshot.obd
        assertNotNull(obd)
        requireNotNull(obd)
        assertEquals(ObdWakeState.ASLEEP, obd.wakeState)
        assertEquals(true, obd.charging)
        assertEquals(ObdPlugType.AC, obd.plugType)
        assertNull(snapshot.speedKmh)
        assertEquals(50, snapshot.batteryPct)
    }

    @Test
    fun `timeout retourne un snapshot indisponible sans exception`() = runBlocking {
        val transport = FakeObdTransport(
            exchangeHandler = { command, _ ->
                when {
                    command == "ATZ" -> "ELM327 v2.3\r\r>"
                    command.startsWith("AT") -> "OK\r\r>"
                    else -> throw ObdTransportException(ObdTransportFailure.TIMEOUT, "délai dépassé")
                }
            },
        )
        val provider = provider(transport)

        val snapshot = provider.currentTelemetry()

        assertEquals(TelemetrySource.OBD, snapshot.source)
        assertNull(snapshot.obd)
        assertNull(snapshot.batteryPct)
        assertEquals(1, transport.disconnectCalls)
    }

    @Test
    fun `obd desactive ou mac absent ne contacte pas le transport`() = runBlocking {
        val disabledTransport = FakeObdTransport(elmResponses(drivingResponses()))
        val disabled = provider(disabledTransport, enabled = false)
        assertEquals(TelemetrySource.OBD, disabled.currentTelemetry().source)
        assertNull(disabled.currentTelemetry().obd)
        assertEquals(0, disabledTransport.connectCalls)

        val noMacTransport = FakeObdTransport(elmResponses(drivingResponses()))
        val noMac = provider(noMacTransport, enabled = true, macAddress = null)
        assertNull(noMac.currentTelemetry().obd)
        assertEquals(0, noMacTransport.connectCalls)
    }

    @Test
    fun `aucun did bloque nest envoye`() = runBlocking {
        val transport = FakeObdTransport(elmResponses(drivingResponses()))
        val provider = provider(transport)

        provider.currentTelemetry()

        val sent = transport.commands.filter { it.startsWith("22") }.map { it.removePrefix("22").toInt(16) }
        assertTrue(sent.none { ObdPrivacyPolicy.isBlocked(it) })
        assertTrue(sent.none { it == 0xF802 || it == 0xF190 || it == 0x9003 || it == 0x3048 })
    }

    @Test
    fun `snapshot observe emet immediatement`() = runBlocking {
        val transport = FakeObdTransport(elmResponses(drivingResponses()))
        val provider = provider(transport)

        val snapshot = provider.observeTelemetry().first()

        assertEquals(TelemetrySource.OBD, snapshot.source)
        assertEquals(50, snapshot.batteryPct)
    }

    @Test
    fun `diagnostic local diag_all ne lit que les did autorises`() = runBlocking {
        val responses = mapOf(
            "22012C" to "62 01 2C 03\r\r>",
            "229002" to "62 90 02 13 88\r\r>",
        )
        val transport = FakeObdTransport(elmResponses(responses))
        val provider = provider(transport)

        val diagnostic = provider.runLocalDiagnostic()

        val allowed = ObdPollingProfiles.build(ObdPollingProfileId.DIAG_ALL).pids
            .filterNot { ObdPrivacyPolicy.isBlocked(it.did) }
        assertTrue(diagnostic.isSuccess)
        assertEquals(allowed.size, diagnostic.totalCount)
        assertEquals(allowed.size, diagnostic.lines.size)
        assertEquals(2, diagnostic.readCount)
        assertTrue(diagnostic.lines.any { it.contains("012C") && it.contains("DA 012C: 03") })
        assertTrue(diagnostic.lines.any { it.contains("9002") && it.contains("50.0") })

        val sent = transport.commands
            .filter { it.startsWith("22") }
            .map { it.removePrefix("22").toInt(16) }
        assertEquals(allowed.map { it.did }, sent)
        assertTrue(sent.none { ObdPrivacyPolicy.isBlocked(it) })
        assertTrue(sent.none { it == 0xF802 || it == 0xF190 || it == 0x01C5 })
        assertTrue(diagnostic.lines.none { it.contains("F802") || it.contains("F190") })
    }

    @Test
    fun `diagnostic local sans mac retourne un motif sans contacter le transport`() = runBlocking {
        val transport = FakeObdTransport(elmResponses(drivingResponses()))
        val provider = provider(transport, enabled = true, macAddress = null)

        val diagnostic = provider.runLocalDiagnostic()

        assertFalse(diagnostic.isSuccess)
        assertTrue(diagnostic.unavailableReason.orEmpty().contains("MAC"))
        assertEquals(0, transport.connectCalls)
    }

    @Test
    fun `passerelle expose etat superviseur et reset circuit`() = runBlocking {
        val transport = FakeObdTransport(elmResponses(drivingResponses()))
        transport.connectFailures += ObdTransportException(
            ObdTransportFailure.CONNECT_FAILED,
            "dongle absent",
        )
        val provider = provider(transport)

        provider.currentTelemetry()
        assertEquals(ObdConnectionIssue.CONNECT_FAILED, provider.connectionState.value.issue)

        provider.resetCircuitBreaker()
        assertEquals(ObdConnectionStatus.DISCONNECTED, provider.connectionState.value.status)
        assertEquals(ObdConnectionIssue.NONE, provider.connectionState.value.issue)

        val snapshot = provider.currentTelemetry()
        assertEquals(TelemetrySource.OBD, snapshot.source)
        assertEquals(2, transport.connectCalls)
        assertEquals(ObdConnectionStatus.CONNECTED, provider.connectionState.value.status)
    }
}
