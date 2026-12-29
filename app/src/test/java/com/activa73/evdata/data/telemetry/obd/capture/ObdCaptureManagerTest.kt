package com.activa73.evdata.data.telemetry.obd.capture

import com.activa73.evdata.data.telemetry.obd.FakeObdTransport
import com.activa73.evdata.data.telemetry.obd.ObdConnectionIssue
import com.activa73.evdata.data.telemetry.obd.ObdConnectionSupervisor
import com.activa73.evdata.data.telemetry.obd.ObdDeviceAccess
import com.activa73.evdata.data.telemetry.obd.ObdSupervisorResult
import com.activa73.evdata.data.telemetry.obd.ObdTransportException
import com.activa73.evdata.data.telemetry.obd.ObdTransportFactory
import com.activa73.evdata.data.telemetry.obd.ObdTransportFailure
import com.activa73.evdata.domain.model.ElectricityTariffType
import com.activa73.evdata.domain.model.HcTimeRange
import com.activa73.evdata.domain.model.InterfaceColor
import com.activa73.evdata.domain.model.TelemetrySource
import com.activa73.evdata.domain.model.UserSettings
import com.activa73.evdata.domain.model.VehicleProfilePreset
import com.activa73.evdata.domain.model.VehicleSpecs
import com.activa73.evdata.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ObdCaptureManagerTest {

    private val mac = "AA:BB:CC:DD:EE:FF"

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

    private class FakeSettingsRepository(mac: String?) : SettingsRepository {
        private val state = MutableStateFlow(
            UserSettings(
                activeProfile = VehicleSpecs(
                    id = "test",
                    name = "Test",
                    preset = VehicleProfilePreset.R5_52_KWH,
                    batteryCapacityKwh = 52.0,
                    massKg = 1500.0,
                    frontalAreaDrag = 0.6,
                    rollingResistance = 0.01,
                    maxTractionPowerKw = 110.0,
                    maxRegenPowerKw = -60.0,
                ),
                telemetrySource = TelemetrySource.KAMEREON,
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

    @Test
    fun `scan complet couvre 00 a FF avec une ligne par adresse`() = runBlocking {
        var selected = ""
        val transport = FakeObdTransport(
            exchangeHandler = { command, _ ->
                when {
                    command == "ATZ" -> "ELM327 v2.3\r\r>"
                    command.startsWith("ATSH") -> {
                        selected = command.removePrefix("ATSH")
                        "OK\r\r>"
                    }
                    command.startsWith("AT") -> "OK\r\r>"
                    command == "22012C" -> when (selected) {
                        "DADAF1" -> "62 01 2C 03\r\r>"
                        "DADBF1" -> "7F 22 31\r\r>"
                        else -> "NO DATA\r\r>"
                    }
                    else -> "NO DATA\r\r>"
                }
            },
        )
        val access = ObdDeviceAccess()
        val supervisor = ObdConnectionSupervisor(
            transportFactory = ObdTransportFactory { transport },
            sleep = {},
            deviceAccess = access,
        )
        val manager = ObdCaptureManager(
            transportFactory = ObdTransportFactory { transport },
            settingsRepository = FakeSettingsRepository("aa:bb:cc:dd:ee:ff"),
            deviceAccess = access,
            timeProvider = { 1_700_000_000_000L },
            sleep = {},
        )

        assertEquals("AA:BB:CC:DD:EE:FF", manager.readConfiguredMac())
        manager.connect(mac)
        assertTrue(manager.state.value.connected)
        assertTrue(access.isCaptureActive())
        manager.scanAll()

        val state = manager.state.value
        assertFalse(state.scanning)
        assertEquals(256, state.scanProgress)
        assertEquals(257, state.logs.size)
        val scanLogs = state.logs.filter { it.event == ObdCaptureEvent.SCAN_ADDRESS }
        assertEquals((0..255).toList(), scanLogs.mapNotNull { it.ecuAddress })
        assertEquals("reponse_positive", scanLogs.first { it.ecuAddress == 0xDA }.result)
        assertEquals("62 01 2C 03", scanLogs.first { it.ecuAddress == 0xDA }.receivedFrame)
        assertEquals("reponse_negative", scanLogs.first { it.ecuAddress == 0xDB }.result)
        assertEquals(0x31, scanLogs.first { it.ecuAddress == 0xDB }.nrc)
        assertEquals("aucune_reponse", scanLogs.first { it.ecuAddress == 0x00 }.result)
        assertTrue(transport.commands.none { it == "ATMA" || it.startsWith("ATW") })

        // Le mode standard ne peut pas se connecter pendant la capture.
        val blocked = supervisor.withConnection(mac) { error("ne doit pas se connecter") }
        assertTrue(blocked is ObdSupervisorResult.Unavailable)
        assertEquals(ObdConnectionIssue.CAPTURE_ACTIVE, supervisor.state.value.issue)

        manager.disconnect()
        assertFalse(access.isCaptureActive())
    }

    @Test
    fun `did bloque et vin sont filtres avant journal et export`() = runBlocking {
        val transport = FakeObdTransport(
            exchangeHandler = { command, _ ->
                when {
                    command == "ATZ" -> "ELM327 v2.3\r\r>"
                    command.startsWith("AT") -> "OK\r\r>"
                    else -> "62 F8 02 56 46 31\r\r>"
                }
            },
        )
        val access = ObdDeviceAccess()
        val manager = ObdCaptureManager(
            transportFactory = ObdTransportFactory { transport },
            settingsRepository = FakeSettingsRepository(mac),
            deviceAccess = access,
            timeProvider = { 1_700_000_000_000L },
            sleep = {},
        )
        manager.connect(mac)
        transport.commands.clear()

        manager.queryManual("DA", "F802")

        assertFalse(transport.commands.any { it.contains("F802", ignoreCase = true) })
        val last = manager.state.value.logs.last()
        assertEquals("bloque", last.result)
        assertNull(last.did)
        assertNull(last.request)
        assertNull(last.receivedFrame)
        assertFalse(manager.state.value.logs.any { it.message?.contains("VF1") == true })

        val csv = ObdCaptureCsv.build(manager.state.value.logs)
        assertFalse(csv.contains("F802"))
        assertFalse(csv.contains("VF1"))
        assertFalse(csv.contains("56 46 31"))

        manager.close()
        assertFalse(access.isCaptureActive())
    }

    @Test
    fun `timeout de scan interrompt proprement et libere le verrou`() = runBlocking {
        val transport = FakeObdTransport(
            exchangeHandler = { command, _ ->
                when {
                    command == "ATZ" -> "ELM327 v2.3\r\r>"
                    command.startsWith("AT") -> "OK\r\r>"
                    else -> throw ObdTransportException(ObdTransportFailure.TIMEOUT, "délai dépassé")
                }
            },
        )
        val access = ObdDeviceAccess()
        val manager = ObdCaptureManager(
            transportFactory = ObdTransportFactory { transport },
            settingsRepository = FakeSettingsRepository(mac),
            deviceAccess = access,
            timeProvider = { 1_700_000_000_000L },
            sleep = {},
        )
        manager.connect(mac)

        manager.scanAll()

        assertFalse(manager.state.value.connected)
        assertFalse(manager.state.value.scanning)
        assertFalse(access.isCaptureActive())
        val last = manager.state.value.logs.last()
        assertEquals("timeout", last.result)
        assertEquals(0, last.ecuAddress)
    }

    @Test
    fun `adresse ou did invalide ne declenche aucune requete`() = runBlocking {
        val transport = FakeObdTransport()
        val access = ObdDeviceAccess()
        val manager = ObdCaptureManager(
            transportFactory = ObdTransportFactory { transport },
            settingsRepository = FakeSettingsRepository(mac),
            deviceAccess = access,
            timeProvider = { 0L },
            sleep = {},
        )
        manager.connect(mac)
        transport.commands.clear()

        manager.queryManual("ZZ", "012C")
        manager.queryManual("DA", "XYZ")

        assertTrue(transport.commands.isEmpty())
        assertEquals(1, manager.state.value.logs.size)
    }
}
