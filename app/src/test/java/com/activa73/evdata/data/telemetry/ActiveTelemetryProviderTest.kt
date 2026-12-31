package com.activa73.evdata.data.telemetry

import com.activa73.evdata.data.telemetry.obd.ObdDeviceAccess
import com.activa73.evdata.domain.model.ElectricityTariffType
import com.activa73.evdata.domain.model.HcTimeRange
import com.activa73.evdata.domain.model.InterfaceColor
import com.activa73.evdata.domain.model.ObdTelemetry
import com.activa73.evdata.domain.model.RenaultCredentials
import com.activa73.evdata.domain.model.TelemetryFetchMode
import com.activa73.evdata.domain.model.TelemetrySnapshot
import com.activa73.evdata.domain.model.TelemetrySource
import com.activa73.evdata.domain.model.UserSettings
import com.activa73.evdata.domain.model.VehicleProfilePreset
import com.activa73.evdata.domain.model.VehicleSpecs
import com.activa73.evdata.domain.repository.RenaultCredentialsRepository
import com.activa73.evdata.domain.repository.SettingsRepository
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.Clock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ActiveTelemetryProviderTest {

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
        source: TelemetrySource,
        obdEnabled: Boolean = false,
        obdMac: String? = null,
    ) : SettingsRepository {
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
                telemetrySource = source,
                obdEnabled = obdEnabled,
                obdDeviceMacAddress = obdMac,
            ),
        )
        override val settings: Flow<UserSettings> = state
        override val activeVehicleSpecs: Flow<VehicleSpecs> = state.map { it.activeProfile }
        override suspend fun activeProfile(): VehicleSpecs = state.value.activeProfile
        override suspend fun setTelemetrySource(source: TelemetrySource) {
            state.value = state.value.copy(telemetrySource = source)
        }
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

    private class FakeCredentialsRepository(configured: Boolean) : RenaultCredentialsRepository {
        private val state = MutableStateFlow(
            RenaultCredentials(
                email = if (configured) "conducteur-test" else "",
                password = if (configured) "secret" else "",
            ),
        )
        override val credentials = state
        override fun currentCredentials(): RenaultCredentials = state.value
        override suspend fun saveCredentials(credentials: RenaultCredentials) {
            state.value = credentials
        }
        override suspend fun clearCredentials() {
            state.value = RenaultCredentials()
        }
        override suspend fun testConnection(): Result<String> = Result.success("ok")
    }

    private class FakeTelemetryProvider(
        private val snapshot: TelemetrySnapshot,
    ) : TelemetryProvider {
        var currentCalls = 0
        var observeCalls = 0
        override fun observeTelemetry(): Flow<TelemetrySnapshot> = flow {
            observeCalls++
            emit(snapshot)
        }
        override suspend fun currentTelemetry(mode: TelemetryFetchMode): TelemetrySnapshot {
            currentCalls++
            return snapshot
        }
    }

    private fun snapshot(source: TelemetrySource, batteryPct: Int? = null) = TelemetrySnapshot(
        timestamp = Clock.System.now(),
        batteryPct = batteryPct,
        source = source,
    )

    private fun obdSnapshot(
        batteryPct: Int = 80,
        timestamp: kotlinx.datetime.Instant = Clock.System.now(),
        withMeasurement: Boolean = true,
    ) = TelemetrySnapshot(
        timestamp = timestamp,
        batteryPct = batteryPct,
        source = TelemetrySource.OBD,
        obd = if (withMeasurement) {
            ObdTelemetry(
                updatedAt = timestamp,
                socUserPct = batteryPct.toDouble(),
                socDisplayPct = batteryPct,
                packVoltageV = 400.0,
            )
        } else {
            null
        },
    )

    private fun provider(
        source: TelemetrySource,
        configured: Boolean,
        mock: TelemetryProvider,
        kamereon: TelemetryProvider,
        obd: TelemetryProvider = FakeTelemetryProvider(obdSnapshot()),
        obdEnabled: Boolean = false,
        obdMac: String? = null,
        obdMaxAgeMs: Long = OBD_SNAPSHOT_MAX_AGE_MS,
        obdDeviceAccess: ObdDeviceAccess = ObdDeviceAccess(),
    ) = ActiveTelemetryProvider(
        settingsRepository = FakeSettingsRepository(source, obdEnabled, obdMac),
        renaultCredentialsRepository = FakeCredentialsRepository(configured),
        mockProvider = mock,
        kamereonProvider = kamereon,
        obdProvider = obd,
        obdMaxAgeMs = obdMaxAgeMs,
        obdDeviceAccess = obdDeviceAccess,
    )

    @Test
    fun `kamereon non configure renvoie indisponible sans repli mock`() = runBlocking {
        val mock = FakeTelemetryProvider(snapshot(TelemetrySource.MOCK, batteryPct = 78))
        val kamereon = FakeTelemetryProvider(snapshot(TelemetrySource.KAMEREON, batteryPct = 100))
        val active = provider(TelemetrySource.KAMEREON, configured = false, mock, kamereon)

        val current = active.currentTelemetry()
        assertEquals(TelemetrySource.KAMEREON, current.source)
        assertNull(current.batteryPct)

        val observed = active.observeTelemetry().first()
        assertEquals(TelemetrySource.KAMEREON, observed.source)
        assertNull(observed.batteryPct)
        assertEquals(0, mock.currentCalls)
        assertEquals(0, mock.observeCalls)
        assertEquals(0, kamereon.currentCalls)
        assertEquals(0, kamereon.observeCalls)
    }

    @Test
    fun `mock selecte explicitement utilise le provider mock`() = runBlocking {
        val mock = FakeTelemetryProvider(snapshot(TelemetrySource.MOCK, batteryPct = 78))
        val kamereon = FakeTelemetryProvider(snapshot(TelemetrySource.KAMEREON, batteryPct = 100))
        val active = provider(TelemetrySource.MOCK, configured = true, mock, kamereon)

        val current = active.currentTelemetry()
        assertEquals(TelemetrySource.MOCK, current.source)
        assertEquals(78, current.batteryPct)
        assertEquals(1, mock.currentCalls)
        assertEquals(0, kamereon.currentCalls)

        val observed = active.observeTelemetry().first()
        assertEquals(TelemetrySource.MOCK, observed.source)
        assertEquals(1, mock.observeCalls)
        assertEquals(0, kamereon.observeCalls)
    }

    @Test
    fun `kamereon configure utilise le provider kamereon`() = runBlocking {
        val mock = FakeTelemetryProvider(snapshot(TelemetrySource.MOCK, batteryPct = 78))
        val kamereon = FakeTelemetryProvider(snapshot(TelemetrySource.KAMEREON, batteryPct = 100))
        val active = provider(TelemetrySource.KAMEREON, configured = true, mock, kamereon)

        val current = active.currentTelemetry()
        assertEquals(TelemetrySource.KAMEREON, current.source)
        assertEquals(100, current.batteryPct)
        assertEquals(0, mock.currentCalls)
        assertEquals(1, kamereon.currentCalls)

        val observed = active.observeTelemetry().first()
        assertEquals(TelemetrySource.KAMEREON, observed.source)
        assertEquals(0, mock.observeCalls)
        assertEquals(1, kamereon.observeCalls)
    }

    @Test
    fun `source non implementee ne repli pas sur mock`() = runBlocking {
        val mock = FakeTelemetryProvider(snapshot(TelemetrySource.MOCK, batteryPct = 78))
        val kamereon = FakeTelemetryProvider(snapshot(TelemetrySource.KAMEREON, batteryPct = 100))
        val active = provider(TelemetrySource.MQTT, configured = true, mock, kamereon)

        val current = active.currentTelemetry()
        assertEquals(TelemetrySource.MQTT, current.source)
        assertNull(current.batteryPct)
        assertEquals(0, mock.currentCalls)
        assertEquals(0, kamereon.currentCalls)

        val observed = active.observeTelemetry().first()
        assertEquals(TelemetrySource.MQTT, observed.source)
        assertNull(observed.batteryPct)
        assertEquals(0, mock.observeCalls)
        assertEquals(0, kamereon.observeCalls)
    }

    @Test
    fun `obd actif frais et valide est prioritaire sur kamereon`() = runBlocking {
        val mock = FakeTelemetryProvider(snapshot(TelemetrySource.MOCK, batteryPct = 78))
        val kamereon = FakeTelemetryProvider(snapshot(TelemetrySource.KAMEREON, batteryPct = 100))
        val obd = FakeTelemetryProvider(obdSnapshot(batteryPct = 81))
        val active = provider(
            TelemetrySource.KAMEREON,
            configured = true,
            mock,
            kamereon,
            obd = obd,
            obdEnabled = true,
            obdMac = "AA:BB:CC:DD:EE:FF",
        )

        val current = active.currentTelemetry()
        assertEquals(TelemetrySource.OBD, current.source)
        assertEquals(81, current.batteryPct)
        assertEquals(1, obd.currentCalls)
        assertEquals(0, kamereon.currentCalls)
        assertEquals(0, mock.currentCalls)

        val observed = active.observeTelemetry().first()
        assertEquals(TelemetrySource.OBD, observed.source)
        assertEquals(81, observed.batteryPct)
        assertEquals(1, obd.observeCalls)
        assertEquals(0, kamereon.observeCalls)
        assertEquals(0, mock.observeCalls)
    }

    @Test
    fun `obd invalide ou perime repli sur kamereon sans mock`() = runBlocking {
        val mock = FakeTelemetryProvider(snapshot(TelemetrySource.MOCK, batteryPct = 78))
        val kamereon = FakeTelemetryProvider(snapshot(TelemetrySource.KAMEREON, batteryPct = 100))
        val stale = FakeTelemetryProvider(
            obdSnapshot(
                batteryPct = 55,
                timestamp = kotlinx.datetime.Instant.fromEpochMilliseconds(
                    Clock.System.now().toEpochMilliseconds() - 120_000L,
                ),
            ),
        )
        val active = provider(
            TelemetrySource.KAMEREON,
            configured = true,
            mock,
            kamereon,
            obd = stale,
            obdEnabled = true,
            obdMac = "AA:BB:CC:DD:EE:FF",
        )

        val current = active.currentTelemetry()
        assertEquals(TelemetrySource.KAMEREON, current.source)
        assertEquals(100, current.batteryPct)
        assertEquals(1, kamereon.currentCalls)
        assertEquals(0, mock.currentCalls)

        val observed = active.observeTelemetry().first()
        assertEquals(TelemetrySource.KAMEREON, observed.source)
        assertEquals(100, observed.batteryPct)
        assertEquals(1, kamereon.observeCalls)
        assertEquals(0, mock.observeCalls)
    }

    @Test
    fun `obd sans mesure et sans kamereon reste indisponible`() = runBlocking {
        val mock = FakeTelemetryProvider(snapshot(TelemetrySource.MOCK, batteryPct = 78))
        val kamereon = FakeTelemetryProvider(snapshot(TelemetrySource.KAMEREON, batteryPct = 100))
        val emptyObd = FakeTelemetryProvider(obdSnapshot(withMeasurement = false))
        val active = provider(
            TelemetrySource.KAMEREON,
            configured = false,
            mock,
            kamereon,
            obd = emptyObd,
            obdEnabled = true,
            obdMac = "AA:BB:CC:DD:EE:FF",
        )

        val current = active.currentTelemetry()
        assertEquals(TelemetrySource.KAMEREON, current.source)
        assertNull(current.batteryPct)
        assertEquals(0, kamereon.currentCalls)
        assertEquals(0, mock.currentCalls)

        val observed = active.observeTelemetry().first()
        assertEquals(TelemetrySource.KAMEREON, observed.source)
        assertNull(observed.batteryPct)
        assertEquals(0, mock.observeCalls)
    }

    @Test
    fun `obd desactive ou mac absent laisse kamereon actif`() = runBlocking {
        val mock = FakeTelemetryProvider(snapshot(TelemetrySource.MOCK, batteryPct = 78))
        val kamereon = FakeTelemetryProvider(snapshot(TelemetrySource.KAMEREON, batteryPct = 100))
        val obd = FakeTelemetryProvider(obdSnapshot(batteryPct = 81))

        val disabled = provider(
            TelemetrySource.KAMEREON,
            configured = true,
            mock,
            kamereon,
            obd = obd,
            obdEnabled = false,
            obdMac = "AA:BB:CC:DD:EE:FF",
        )
        assertEquals(TelemetrySource.KAMEREON, disabled.currentTelemetry().source)
        assertEquals(0, obd.currentCalls)

        val macMissing = provider(
            TelemetrySource.KAMEREON,
            configured = true,
            mock,
            kamereon,
            obd = obd,
            obdEnabled = true,
            obdMac = null,
        )
        assertEquals(TelemetrySource.KAMEREON, macMissing.currentTelemetry().source)
        assertEquals(0, obd.currentCalls)
    }

    @Test
    fun `ttl obd bascule sur kamereon meme si le flux obd reste fige`() = runBlocking {
        val mock = FakeTelemetryProvider(snapshot(TelemetrySource.MOCK, batteryPct = 78))
        val kamereon = FakeTelemetryProvider(snapshot(TelemetrySource.KAMEREON, batteryPct = 100))
        val frozenObd = object : TelemetryProvider {
            override fun observeTelemetry(): Flow<TelemetrySnapshot> = flow {
                emit(obdSnapshot(batteryPct = 81))
                delay(60_000L)
            }
            override suspend fun currentTelemetry(mode: TelemetryFetchMode): TelemetrySnapshot =
                obdSnapshot(batteryPct = 81)
        }
        val active = provider(
            TelemetrySource.KAMEREON,
            configured = true,
            mock,
            kamereon,
            obd = frozenObd,
            obdEnabled = true,
            obdMac = "AA:BB:CC:DD:EE:FF",
            obdMaxAgeMs = 100L,
        )

        val first = active.observeTelemetry().first()
        assertEquals(TelemetrySource.OBD, first.source)
        assertEquals(81, first.batteryPct)

        val fallback = withTimeout(2_000L) {
            active.observeTelemetry().drop(1).first()
        }
        assertEquals(TelemetrySource.KAMEREON, fallback.source)
        assertEquals(100, fallback.batteryPct)
    }

    @Test
    fun `changement de source annule le minuteur ttl en cours`() = runBlocking {
        val mock = FakeTelemetryProvider(snapshot(TelemetrySource.MOCK, batteryPct = 78))
        val kamereon = FakeTelemetryProvider(snapshot(TelemetrySource.KAMEREON, batteryPct = 100))
        val obd = object : TelemetryProvider {
            override fun observeTelemetry(): Flow<TelemetrySnapshot> = flow {
                emit(obdSnapshot(batteryPct = 81))
                awaitCancellation()
            }
            override suspend fun currentTelemetry(mode: TelemetryFetchMode): TelemetrySnapshot =
                obdSnapshot(batteryPct = 81)
        }
        val settings = FakeSettingsRepository(
            source = TelemetrySource.KAMEREON,
            obdEnabled = true,
            obdMac = "AA:BB:CC:DD:EE:FF",
        )
        val active = ActiveTelemetryProvider(
            settingsRepository = settings,
            renaultCredentialsRepository = FakeCredentialsRepository(configured = true),
            mockProvider = mock,
            kamereonProvider = kamereon,
            obdProvider = obd,
            obdMaxAgeMs = 60_000L,
        )
        val emitted = mutableListOf<TelemetrySnapshot>()
        val collector = launch {
            active.observeTelemetry().collect { emitted += it }
        }
        try {
            withTimeout(2_000L) {
                while (emitted.isEmpty()) delay(10L)
            }
            assertEquals(TelemetrySource.OBD, emitted.first().source)

            settings.setTelemetrySource(TelemetrySource.MOCK)

            withTimeout(2_000L) {
                while (emitted.none { it.source == TelemetrySource.MOCK }) delay(10L)
            }
            assertEquals(TelemetrySource.MOCK, emitted.last().source)
            assertEquals(78, emitted.last().batteryPct)
            assertEquals(0, kamereon.observeCalls)
        } finally {
            collector.cancelAndJoin()
        }
    }

    @Test
    fun `source obd explicite prioritaire sur kamereon sans mock`() = runBlocking {
        val mock = FakeTelemetryProvider(snapshot(TelemetrySource.MOCK, batteryPct = 78))
        val kamereon = FakeTelemetryProvider(snapshot(TelemetrySource.KAMEREON, batteryPct = 100))
        val obd = FakeTelemetryProvider(obdSnapshot(batteryPct = 81))
        val active = provider(
            TelemetrySource.OBD,
            configured = true,
            mock,
            kamereon,
            obd = obd,
            obdEnabled = false,
            obdMac = "AA:BB:CC:DD:EE:FF",
        )

        val current = active.currentTelemetry()
        assertEquals(TelemetrySource.OBD, current.source)
        assertEquals(81, current.batteryPct)
        assertEquals(0, kamereon.currentCalls)
        assertEquals(0, mock.currentCalls)

        val observed = active.observeTelemetry().first()
        assertEquals(TelemetrySource.OBD, observed.source)
        assertEquals(81, observed.batteryPct)
        assertEquals(0, kamereon.observeCalls)
        assertEquals(0, mock.observeCalls)
    }

    @Test
    fun `source obd explicite sans obd valide repli kamereon sans mock`() = runBlocking {
        val mock = FakeTelemetryProvider(snapshot(TelemetrySource.MOCK, batteryPct = 78))
        val kamereon = FakeTelemetryProvider(snapshot(TelemetrySource.KAMEREON, batteryPct = 100))
        val emptyObd = FakeTelemetryProvider(obdSnapshot(withMeasurement = false))
        val active = provider(
            TelemetrySource.OBD,
            configured = true,
            mock,
            kamereon,
            obd = emptyObd,
            obdEnabled = false,
            obdMac = "AA:BB:CC:DD:EE:FF",
        )

        val current = active.currentTelemetry()
        assertEquals(TelemetrySource.KAMEREON, current.source)
        assertEquals(100, current.batteryPct)
        assertEquals(1, kamereon.currentCalls)
        assertEquals(0, mock.currentCalls)

        val observed = active.observeTelemetry().first()
        assertEquals(TelemetrySource.KAMEREON, observed.source)
        assertEquals(100, observed.batteryPct)
        assertEquals(1, kamereon.observeCalls)
        assertEquals(0, mock.observeCalls)
    }

    @Test
    fun `source obd explicite sans kamereon reste indisponible sans mock`() = runBlocking {
        val mock = FakeTelemetryProvider(snapshot(TelemetrySource.MOCK, batteryPct = 78))
        val kamereon = FakeTelemetryProvider(snapshot(TelemetrySource.KAMEREON, batteryPct = 100))
        val emptyObd = FakeTelemetryProvider(obdSnapshot(withMeasurement = false))
        val active = provider(
            TelemetrySource.OBD,
            configured = false,
            mock,
            kamereon,
            obd = emptyObd,
            obdEnabled = false,
            obdMac = "AA:BB:CC:DD:EE:FF",
        )

        val current = active.currentTelemetry()
        assertEquals(TelemetrySource.OBD, current.source)
        assertNull(current.batteryPct)
        assertEquals(0, kamereon.currentCalls)
        assertEquals(0, mock.currentCalls)

        val observed = active.observeTelemetry().first()
        assertEquals(TelemetrySource.OBD, observed.source)
        assertNull(observed.batteryPct)
        assertEquals(0, kamereon.observeCalls)
        assertEquals(0, mock.observeCalls)
    }

    @Test
    fun `capture obd active utilise kamereon sans interroger obd`() = runBlocking {
        val access = ObdDeviceAccess()
        access.beginCapture("AA:BB:CC:DD:EE:FF")
        try {
            val mock = FakeTelemetryProvider(snapshot(TelemetrySource.MOCK, batteryPct = 78))
            val kamereon = FakeTelemetryProvider(snapshot(TelemetrySource.KAMEREON, batteryPct = 100))
            val obd = FakeTelemetryProvider(obdSnapshot(batteryPct = 81))
            val active = provider(
                TelemetrySource.KAMEREON,
                configured = true,
                mock,
                kamereon,
                obd = obd,
                obdEnabled = true,
                obdMac = "AA:BB:CC:DD:EE:FF",
                obdDeviceAccess = access,
            )

            val current = active.currentTelemetry()
            assertEquals(TelemetrySource.KAMEREON, current.source)
            assertEquals(100, current.batteryPct)
            assertEquals(0, obd.currentCalls)
            assertEquals(1, kamereon.currentCalls)

            val observed = active.observeTelemetry().first()
            assertEquals(TelemetrySource.KAMEREON, observed.source)
            assertEquals(100, observed.batteryPct)
            assertEquals(0, obd.observeCalls)
            assertEquals(1, kamereon.observeCalls)
        } finally {
            access.endCapture()
        }
    }

    @Test
    fun `capture obd active avec source obd explicite replie sur kamereon`() = runBlocking {
        val access = ObdDeviceAccess()
        access.beginCapture("AA:BB:CC:DD:EE:FF")
        try {
            val mock = FakeTelemetryProvider(snapshot(TelemetrySource.MOCK, batteryPct = 78))
            val kamereon = FakeTelemetryProvider(snapshot(TelemetrySource.KAMEREON, batteryPct = 100))
            val obd = FakeTelemetryProvider(obdSnapshot(batteryPct = 81))
            val active = provider(
                TelemetrySource.OBD,
                configured = true,
                mock,
                kamereon,
                obd = obd,
                obdEnabled = true,
                obdMac = "AA:BB:CC:DD:EE:FF",
                obdDeviceAccess = access,
            )

            val current = active.currentTelemetry()
            assertEquals(TelemetrySource.KAMEREON, current.source)
            assertEquals(0, obd.currentCalls)

            val observed = active.observeTelemetry().first()
            assertEquals(TelemetrySource.KAMEREON, observed.source)
            assertEquals(0, obd.observeCalls)
        } finally {
            access.endCapture()
        }
    }

    @Test
    fun `capture obd active sans kamereon reste indisponible`() = runBlocking {
        val access = ObdDeviceAccess()
        access.beginCapture("AA:BB:CC:DD:EE:FF")
        try {
            val mock = FakeTelemetryProvider(snapshot(TelemetrySource.MOCK, batteryPct = 78))
            val kamereon = FakeTelemetryProvider(snapshot(TelemetrySource.KAMEREON, batteryPct = 100))
            val obd = FakeTelemetryProvider(obdSnapshot(batteryPct = 81))
            val active = provider(
                TelemetrySource.KAMEREON,
                configured = false,
                mock,
                kamereon,
                obd = obd,
                obdEnabled = true,
                obdMac = "AA:BB:CC:DD:EE:FF",
                obdDeviceAccess = access,
            )

            val current = active.currentTelemetry()
            assertEquals(TelemetrySource.KAMEREON, current.source)
            assertNull(current.batteryPct)
            assertEquals(0, obd.currentCalls)
            assertEquals(0, kamereon.currentCalls)

            val observed = active.observeTelemetry().first()
            assertEquals(TelemetrySource.KAMEREON, observed.source)
            assertNull(observed.batteryPct)
            assertEquals(0, obd.observeCalls)
            assertEquals(0, kamereon.observeCalls)
        } finally {
            access.endCapture()
        }
    }

    @Test
    fun `fin de capture rebascule automatiquement sur obd`() = runBlocking {
        val access = ObdDeviceAccess()
        access.beginCapture("AA:BB:CC:DD:EE:FF")
        val mock = FakeTelemetryProvider(snapshot(TelemetrySource.MOCK, batteryPct = 78))
        val kamereon = object : TelemetryProvider {
            override fun observeTelemetry(): Flow<TelemetrySnapshot> = flow {
                while (true) {
                    emit(snapshot(TelemetrySource.KAMEREON, batteryPct = 100))
                    delay(60_000L)
                }
            }
            override suspend fun currentTelemetry(mode: TelemetryFetchMode): TelemetrySnapshot =
                snapshot(TelemetrySource.KAMEREON, batteryPct = 100)
        }
        val obd = FakeTelemetryProvider(obdSnapshot(batteryPct = 81))
        val active = provider(
            TelemetrySource.KAMEREON,
            configured = true,
            mock,
            kamereon,
            obd = obd,
            obdEnabled = true,
            obdMac = "AA:BB:CC:DD:EE:FF",
            obdDeviceAccess = access,
        )
        val emitted = mutableListOf<TelemetrySnapshot>()
        val collector = launch {
            active.observeTelemetry().collect { emitted += it }
        }
        try {
            withTimeout(2_000L) {
                while (emitted.none { it.source == TelemetrySource.KAMEREON }) delay(10L)
            }
            assertEquals(0, obd.observeCalls)

            access.endCapture()

            withTimeout(2_000L) {
                while (emitted.none { it.source == TelemetrySource.OBD }) delay(10L)
            }
            assertEquals(81, emitted.last().batteryPct)
            assertTrue(obd.observeCalls >= 1)
        } finally {
            access.endCapture()
            collector.cancelAndJoin()
        }
    }

    @Test
    fun `fraicheur obd rejette les snapshots perimes ou sans mesure`() {
        val now = 1_700_000_000_000L
        val valid = TelemetrySnapshot(
            timestamp = kotlinx.datetime.Instant.fromEpochMilliseconds(now),
            source = TelemetrySource.OBD,
            obd = ObdTelemetry(
                updatedAt = kotlinx.datetime.Instant.fromEpochMilliseconds(now),
                packVoltageV = 400.0,
            ),
        )
        assertTrue(valid.isFreshValidObd(now))
        assertTrue(valid.isFreshValidObd(now + OBD_SNAPSHOT_MAX_AGE_MS))
        assertFalse(valid.isFreshValidObd(now + OBD_SNAPSHOT_MAX_AGE_MS + 1))
        assertFalse(valid.copy(obd = null).isFreshValidObd(now))
        assertFalse(
            valid.copy(
                obd = ObdTelemetry(
                    updatedAt = kotlinx.datetime.Instant.fromEpochMilliseconds(now),
                ),
            ).isFreshValidObd(now),
        )
    }

    @Test
    fun `temps restant ttl est calcule sur la meme base que la fraicheur`() {
        val now = 1_700_000_000_000L
        val snapshot = TelemetrySnapshot(
            timestamp = kotlinx.datetime.Instant.fromEpochMilliseconds(now),
            source = TelemetrySource.OBD,
            obd = ObdTelemetry(
                updatedAt = kotlinx.datetime.Instant.fromEpochMilliseconds(now),
                packVoltageV = 400.0,
            ),
        )
        val maxAgeMs = OBD_SNAPSHOT_MAX_AGE_MS

        assertEquals(maxAgeMs, snapshot.obdFreshnessRemainingMs(now, maxAgeMs))
        assertEquals(1_000L, snapshot.obdFreshnessRemainingMs(now + maxAgeMs - 1_000L, maxAgeMs))
        assertEquals(0L, snapshot.obdFreshnessRemainingMs(now + maxAgeMs, maxAgeMs))
        assertNull(snapshot.obdFreshnessRemainingMs(now + maxAgeMs + 1L, maxAgeMs))
        assertNull(snapshot.copy(obd = null).obdFreshnessRemainingMs(now, maxAgeMs))
    }
}
