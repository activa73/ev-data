package com.activa73.evdata.data.telemetry

import com.activa73.evdata.domain.model.ElectricityTariffType
import com.activa73.evdata.domain.model.HcTimeRange
import com.activa73.evdata.domain.model.InterfaceColor
import com.activa73.evdata.domain.model.RenaultCredentials
import com.activa73.evdata.domain.model.TelemetryFetchMode
import com.activa73.evdata.domain.model.TelemetrySnapshot
import com.activa73.evdata.domain.model.TelemetrySource
import com.activa73.evdata.domain.model.UserSettings
import com.activa73.evdata.domain.model.VehicleProfilePreset
import com.activa73.evdata.domain.model.VehicleSpecs
import com.activa73.evdata.domain.repository.RenaultCredentialsRepository
import com.activa73.evdata.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.Clock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
    private class FakeSettingsRepository(source: TelemetrySource) : SettingsRepository {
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
    }

    private class FakeCredentialsRepository(configured: Boolean) : RenaultCredentialsRepository {
        private val state = MutableStateFlow(
            RenaultCredentials(
                email = if (configured) "conducteur@example.com" else "",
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

    private fun provider(
        source: TelemetrySource,
        configured: Boolean,
        mock: FakeTelemetryProvider,
        kamereon: FakeTelemetryProvider,
    ) = ActiveTelemetryProvider(
        settingsRepository = FakeSettingsRepository(source),
        renaultCredentialsRepository = FakeCredentialsRepository(configured),
        mockProvider = mock,
        kamereonProvider = kamereon,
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
}
