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
import kotlinx.coroutines.launch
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
    fun `requetes manuelles sur ecus connus journalisees et verrou partage avec le standard`() = runBlocking {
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
        val waits = mutableListOf<Long>()
        val manager = ObdCaptureManager(
            transportFactory = ObdTransportFactory { transport },
            settingsRepository = FakeSettingsRepository("aa:bb:cc:dd:ee:ff"),
            deviceAccess = access,
            timeProvider = { 1_700_000_000_000L },
            sleep = { waits += it },
        )

        assertEquals("AA:BB:CC:DD:EE:FF", manager.readConfiguredMac())
        assertEquals(
            listOf("DA", "DB", "DC", "DD", "DF", "2D", "98", "D4"),
            ObdCaptureFormatting.ecuOptions.map { it.ecu.code },
        )
        manager.connect(mac)
        assertTrue(manager.state.value.connected)
        assertTrue(access.isCaptureActive())

        manager.queryManual("DA", "012C")
        assertEquals("22 01 2C", manager.state.value.manualSentFrame)
        assertEquals("62 01 2C 03", manager.state.value.manualReceivedFrame)
        manager.queryManual("DB", "012C")
        assertEquals(listOf(250L, 300L, 500L, 500L), waits)

        val state = manager.state.value
        assertEquals("22 01 2C", state.manualSentFrame)
        assertEquals("7F 22 31", state.manualReceivedFrame)
        assertEquals(3, state.logs.size)
        val queries = state.logs.filter { it.event == ObdCaptureEvent.QUERY }
        assertEquals(2, queries.size)
        val da = queries.first { it.ecuAddress == 0xDA }
        assertEquals("reponse_positive", da.result)
        assertEquals("62 01 2C 03", da.receivedFrame)
        assertEquals("22 012C", da.request)
        val db = queries.first { it.ecuAddress == 0xDB }
        assertEquals("reponse_negative", db.result)
        assertEquals(0x31, db.nrc)
        assertTrue(transport.commands.none { it == "ATMA" || it.startsWith("ATW") })

        // Le mode standard ne peut pas se connecter pendant la capture.
        val blocked = supervisor.withConnection(mac) { error("ne doit pas se connecter") }
        assertTrue(blocked is ObdSupervisorResult.Unavailable)
        assertEquals(ObdConnectionIssue.CAPTURE_ACTIVE, supervisor.state.value.issue)

        manager.disconnect()
        assertFalse(access.isCaptureActive())
    }

    @Test
    fun `ouverture capture reutilise le socket deja connecte sans reconnecter`() = runBlocking {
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
        val standard = supervisor.withConnection(mac) { "ok" }
        assertTrue(standard is ObdSupervisorResult.Success)
        assertEquals(1, transport.connectCalls)
        assertEquals(0, transport.disconnectCalls)

        val manager = ObdCaptureManager(
            transportFactory = ObdTransportFactory { error("ne doit pas recréer le transport") },
            settingsRepository = FakeSettingsRepository(mac),
            deviceAccess = access,
            timeProvider = { 1_700_000_000_000L },
            sleep = {},
        )
        manager.connect(mac)

        assertTrue(manager.state.value.connected)
        assertEquals(1, transport.connectCalls)
        assertEquals(0, transport.disconnectCalls)
        manager.queryManual("DA", "012C")
        assertEquals("reponse_positive", manager.state.value.logs.last().result)

        manager.disconnect()
        assertFalse(manager.state.value.connected)
        assertEquals(1, transport.disconnectCalls)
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
    fun `timeout de requete manuelle interrompt proprement et libere le verrou`() = runBlocking {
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

        manager.queryManual("DA", "012C")

        assertFalse(manager.state.value.connected)
        assertFalse(access.isCaptureActive())
        val last = manager.state.value.logs.last()
        assertEquals(ObdCaptureEvent.QUERY, last.event)
        assertEquals("timeout", last.result)
        assertEquals(0xDA, last.ecuAddress)
    }

    @Test
    fun `lecture continue lit les parametres selectionnes sans decodage et remplit la serie`() = runBlocking {
        val transport = FakeObdTransport(
            exchangeHandler = { command, _ ->
                when {
                    command == "ATZ" -> "ELM327 v2.3\r\r>"
                    command.startsWith("AT") -> "OK\r\r>"
                    command == "220001" -> "62 00 01 0B B8\r\r>"
                    command == "229001" -> "62 90 01 03\r\r>"
                    else -> "NO DATA\r\r>"
                }
            },
        )
        val access = ObdDeviceAccess()
        lateinit var manager: ObdCaptureManager
        val waits = mutableListOf<Long>()
        manager = ObdCaptureManager(
            transportFactory = ObdTransportFactory { transport },
            settingsRepository = FakeSettingsRepository(mac),
            deviceAccess = access,
            timeProvider = { 1_700_000_000_000L },
            sleep = { wait ->
                waits += wait
                if (manager.state.value.seriesCount >= 2) manager.stopContinuous()
            },
        )
        manager.connect(mac)
        manager.importParametersCsv(
            "ecu,request_id,did,length_bytes,status,confidence,evidence,meaning_en,meaning_fr\n" +
                "DB,18DADBF1,9001,2,identified,5,measured,BSOC,Charge réelle\n" +
                "DA,18DADAF1,0001,2,identified,5,measured,Tension,Tension pack\n" +
                "DA,18DADAF1,F802,17,identified,5,measured,VIN,VIN\n",
        )
        val stateAfterImport = manager.state.value
        assertEquals(2, stateAfterImport.parameters.size)
        assertTrue(stateAfterImport.importMessage?.contains("1 filtré(s)") == true)
        assertEquals(
            setOf("DA-0001", "DB-9001"),
            stateAfterImport.selectedParameterKeys,
        )

        manager.setIntervalMs(40L)
        assertEquals(80L, manager.state.value.intervalMs)
        assertTrue(manager.state.value.message?.contains("80") == true)
        manager.setIntervalMs(80L)
        assertEquals(80L, manager.state.value.intervalMs)
        manager.setIntervalMs(200L)

        manager.runContinuous()

        val state = manager.state.value
        assertFalse(state.continuous)
        assertEquals(2, state.seriesCount)
        assertEquals(listOf(250L, 300L, 500L, 200L), waits)
        val entries = manager.seriesSnapshot()
        assertEquals(
            listOf("DA-0001", "DB-9001"),
            manager.acquisitionParametersSnapshot().map { it.key },
        )
        assertEquals(listOf("DA", "DB"), entries.map { it.ecuCode })
        assertEquals("Tension pack", entries[0].parameterName)
        assertEquals("62 00 01 0B B8", entries[0].rawFrame)
        assertEquals("Charge réelle", entries[1].parameterName)
        assertEquals("62 90 01 03", entries[1].rawFrame)
        assertEquals("3", state.latestReadings["DB-9001"]?.rawValue)
        assertEquals("3000", state.latestReadings["DA-0001"]?.rawValue)

        val seriesCsv = ObdCaptureCsv.buildSeries(entries)
        assertTrue(seriesCsv.startsWith("\uFEFF${ObdCaptureCsv.HEADER}\n"))
        assertTrue(
            seriesCsv.contains(
                ";lecture_continue;EVC-HCM-VCM;DA;00 01;Tension pack;;0;" +
                    "22 00 01;62 00 01 0B B8;;0B B8",
            ),
        )
        assertTrue(
            seriesCsv.contains(
                ";lecture_continue;LBC (HEV);DB;90 01;Charge réelle;;0;" +
                    "22 90 01;62 90 01 03;;03",
            ),
        )
        assertFalse(seriesCsv.contains("F802"))

        manager.close()
        assertFalse(access.isCaptureActive())
    }

    @Test
    fun `lecture continue accepte une cible ecu did saisie sans import`() = runBlocking {
        val transport = FakeObdTransport(
            exchangeHandler = { command, _ ->
                when {
                    command == "ATZ" -> "ELM327 v2.3\r\r>"
                    command.startsWith("AT") -> "OK\r\r>"
                    command == "22012C" -> "62 01 2C 03\r\r>"
                    else -> "NO DATA\r\r>"
                }
            },
        )
        val access = ObdDeviceAccess()
        lateinit var manager: ObdCaptureManager
        manager = ObdCaptureManager(
            transportFactory = ObdTransportFactory { transport },
            settingsRepository = FakeSettingsRepository(mac),
            deviceAccess = access,
            timeProvider = { 1_700_000_000_000L },
            sleep = {
                if (manager.state.value.seriesCount >= 1) manager.stopContinuous()
            },
        )
        manager.connect(mac)

        manager.runContinuous(manualEcuCode = "DA", manualDid = "012C")

        val state = manager.state.value
        assertFalse(state.continuous)
        assertEquals(1, state.seriesCount)
        val entry = manager.seriesSnapshot().single()
        assertEquals(
            listOf("DA-012C"),
            manager.acquisitionParametersSnapshot().map { it.key },
        )
        assertEquals("DA", entry.ecuCode)
        assertEquals(0x012C, entry.did)
        assertEquals("62 01 2C 03", entry.rawFrame)
        assertEquals("3", state.latestReadings["DA-012C"]?.rawValue)
        manager.close()
        assertFalse(access.isCaptureActive())
    }

    @Test
    fun `timeout en lecture continue arrete la boucle libere le verrou et journalise`() = runBlocking {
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
        manager.importParametersCsv(
            "ecu,request_id,did,length_bytes,status,confidence,evidence,meaning_en,meaning_fr\n" +
                "DA,18DADAF1,0001,2,identified,5,measured,Tension,Tension pack\n",
        )

        manager.runContinuous()

        val state = manager.state.value
        assertFalse(state.connected)
        assertFalse(state.continuous)
        assertFalse(access.isCaptureActive())
        assertEquals(0, state.seriesCount)
        val last = state.logs.last()
        assertEquals(ObdCaptureEvent.QUERY, last.event)
        assertEquals("timeout", last.result)
        assertEquals("Lecture continue interrompue : délai dépassé", state.message)
    }

    @Test
    fun `coupure SPP en lecture continue reconnecte une fois et reprend`() = runBlocking {
        var failOnce = true
        val transport = FakeObdTransport(
            exchangeHandler = { command, _ ->
                when {
                    command == "ATZ" -> "ELM327 v2.3\r\r>"
                    command.startsWith("AT") -> "OK\r\r>"
                    command == "220001" -> {
                        if (failOnce) {
                            failOnce = false
                            throw ObdTransportException(
                                ObdTransportFailure.IO_ERROR,
                                "Erreur d'échange SPP : bt socket closed, read return -1",
                            )
                        }
                        "62 00 01 03\r\r>"
                    }
                    else -> "NO DATA\r\r>"
                }
            },
        )
        val access = ObdDeviceAccess()
        lateinit var manager: ObdCaptureManager
        manager = ObdCaptureManager(
            transportFactory = ObdTransportFactory { transport },
            settingsRepository = FakeSettingsRepository(mac),
            deviceAccess = access,
            timeProvider = { 1_700_000_000_000L },
            sleep = {
                if (manager.state.value.seriesCount >= 1) manager.stopContinuous()
            },
        )
        manager.connect(mac)
        manager.importParametersCsv(
            "ecu,request_id,did,length_bytes,status,confidence,evidence,meaning_en,meaning_fr\n" +
                "DA,18DADAF1,0001,2,identified,5,measured,Tension,Tension pack\n",
        )

        manager.runContinuous()

        val state = manager.state.value
        assertFalse(state.continuous)
        assertTrue(state.connected)
        assertEquals(1, state.seriesCount)
        assertEquals(2, transport.connectCalls)
        assertEquals("62 00 01 03", manager.seriesSnapshot().single().rawFrame)
        assertEquals(
            "Liaison Bluetooth rétablie — lecture continue reprise",
            state.message,
        )
        assertTrue(state.logs.any { it.message == "liaison Bluetooth perdue" })
        manager.close()
        assertFalse(access.isCaptureActive())
    }

    @Test
    fun `coupure SPP persistante apres reconnexion s arrete avec message clair`() = runBlocking {
        val transport = FakeObdTransport(
            exchangeHandler = { command, _ ->
                when {
                    command == "ATZ" -> "ELM327 v2.3\r\r>"
                    command.startsWith("AT") -> "OK\r\r>"
                    else -> throw ObdTransportException(
                        ObdTransportFailure.IO_ERROR,
                        "Erreur d'échange SPP : bt socket closed, read return -1",
                    )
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
        manager.importParametersCsv(
            "ecu,request_id,did,length_bytes,status,confidence,evidence,meaning_en,meaning_fr\n" +
                "DA,18DADAF1,0001,2,identified,5,measured,Tension,Tension pack\n",
        )

        manager.runContinuous()

        val state = manager.state.value
        assertFalse(state.connected)
        assertFalse(state.continuous)
        assertFalse(access.isCaptureActive())
        assertEquals(0, state.seriesCount)
        assertEquals(2, transport.connectCalls)
        assertEquals("Lecture interrompue : liaison Bluetooth perdue", state.message)
    }

    @Test
    fun `requete manuelle refusee pendant la lecture continue`() = runBlocking {
        val transport = FakeObdTransport(
            exchangeHandler = { command, _ ->
                when {
                    command == "ATZ" -> "ELM327 v2.3\r\r>"
                    command.startsWith("AT") -> "OK\r\r>"
                    command == "220001" -> "62 00 01 03\r\r>"
                    else -> "NO DATA\r\r>"
                }
            },
        )
        val access = ObdDeviceAccess()
        val releaseSleep = kotlinx.coroutines.CompletableDeferred<Unit>()
        val sleepEntered = kotlinx.coroutines.CompletableDeferred<Unit>()
        lateinit var manager: ObdCaptureManager
        manager = ObdCaptureManager(
            transportFactory = ObdTransportFactory { transport },
            settingsRepository = FakeSettingsRepository(mac),
            deviceAccess = access,
            timeProvider = { 1_700_000_000_000L },
            sleep = { waitMs ->
                if (waitMs != 250L && waitMs != 300L && waitMs != 500L) {
                    sleepEntered.complete(Unit)
                    releaseSleep.await()
                    manager.stopContinuous()
                }
            },
        )
        manager.connect(mac)
        manager.importParametersCsv(
            "ecu,request_id,did,length_bytes,status,confidence,evidence,meaning_en,meaning_fr\n" +
                "DA,18DADAF1,0001,2,identified,5,measured,Tension,Tension pack\n",
        )
        transport.commands.clear()

        val job = launch { manager.runContinuous() }
        kotlinx.coroutines.withTimeout(5_000L) { sleepEntered.await() }
        val logsBefore = manager.state.value.logs.size
        manager.queryManual("DA", "012C")
        assertEquals(logsBefore, manager.state.value.logs.size)
        assertEquals("Lecture continue en cours.", manager.state.value.manualResult)
        releaseSleep.complete(Unit)
        kotlinx.coroutines.withTimeout(5_000L) { job.join() }
        assertFalse(manager.state.value.continuous)
    }

    @Test
    fun `import d une liste exportee coche automatiquement les did`() = runBlocking {
        val transport = FakeObdTransport()
        val manager = ObdCaptureManager(
            transportFactory = ObdTransportFactory { transport },
            settingsRepository = FakeSettingsRepository(mac),
            deviceAccess = ObdDeviceAccess(),
            timeProvider = { 1_700_000_000_000L },
            sleep = {},
        )
        val source = "ecu,request_id,did,length_bytes,status,confidence,evidence,meaning_en,meaning_fr\n" +
            "DA,18DADAF1,0001,2,identified,5,measured,Tension,Tension pack\n" +
            "DB,18DADBF1,9001,2,identified,5,measured,BSOC,Charge réelle\n"
        val exported = ObdCaptureCsv.buildParameterSelection(
            ObdCaptureParametersCsv.parse(source).parameters,
        )

        manager.importParametersFile("20261230-120000_Input_liste.csv", exported)

        assertEquals(
            setOf("DA-0001", "DB-9001"),
            manager.state.value.selectedParameterKeys,
        )
        assertEquals(2, manager.selectedParametersSnapshot().size)

        manager.clearParameterSelection()
        assertTrue(manager.state.value.selectedParameterKeys.isEmpty())

        manager.selectAllParameters()
        assertEquals(setOf("DA-0001", "DB-9001"), manager.state.value.selectedParameterKeys)
    }

    @Test
    fun `ecu inconnu ou did invalide ne declenchent aucune requete`() = runBlocking {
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
        manager.queryManual("00", "012C")
        manager.queryManual("DA", "XYZ")

        assertTrue(transport.commands.isEmpty())
        assertEquals(1, manager.state.value.logs.size)
    }
}
