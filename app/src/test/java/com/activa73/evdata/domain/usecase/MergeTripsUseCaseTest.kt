package com.activa73.evdata.domain.usecase

import com.activa73.evdata.domain.model.Charge
import com.activa73.evdata.domain.model.ElectricityTariffType
import com.activa73.evdata.domain.model.HcTimeRange
import com.activa73.evdata.domain.model.InterfaceColor
import com.activa73.evdata.domain.model.TelemetrySource
import com.activa73.evdata.domain.model.Trip
import com.activa73.evdata.domain.model.TripMetrics
import com.activa73.evdata.domain.model.TripSummary
import com.activa73.evdata.domain.model.UserSettings
import com.activa73.evdata.domain.model.VehicleProfilePreset
import com.activa73.evdata.domain.model.VehicleSpecs
import com.activa73.evdata.domain.repository.ChargeRepository
import com.activa73.evdata.domain.repository.SettingsRepository
import com.activa73.evdata.domain.repository.TripRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MergeTripsUseCaseTest {

    private val profile = VehicleSpecs(
        id = "p1",
        name = "R5 52 kWh",
        preset = VehicleProfilePreset.R5_52_KWH,
        batteryCapacityKwh = 52.0,
        massKg = 1500.0,
        frontalAreaDrag = 0.6,
        rollingResistance = 0.01,
        maxTractionPowerKw = 110.0,
        maxRegenPowerKw = -60.0,
    )
    private val settings = UserSettings(
        activeProfile = profile,
        telemetrySource = TelemetrySource.KAMEREON,
        tariffStandardEurPerKwh = 0.20,
    )

    @Test
    fun `recalculates consumption and cost then merges trips atomically`() = runBlocking {
        val first = trip(
            id = "a",
            start = Instant.parse("2026-12-26T10:00:00Z"),
            end = Instant.parse("2026-12-26T10:20:00Z"),
            energyKwh = 2.0,
            startBattery = 80,
            endBattery = 70,
        )
        val second = trip(
            id = "b",
            start = Instant.parse("2026-12-26T10:40:00Z"),
            end = Instant.parse("2026-12-26T11:00:00Z"),
            energyKwh = 2.0,
            startBattery = 70,
            endBattery = 65,
        )
        val trips = FakeTripRepository(listOf(first, second))
        val useCase = MergeTripsUseCase(
            tripRepository = trips,
            chargeRepository = FakeChargeRepository(),
            settingsRepository = FakeSettingsRepository(settings),
            calibrationUseCase = CalibrateTripEnergyUseCase(),
            computeTripCostUseCase = ComputeTripCostUseCase(),
        )

        val result = useCase.merge("b", "a")

        assertTrue(result is MergeTripsResult.Success)
        assertEquals("a", (result as MergeTripsResult.Success).tripId)
        val (merged, removedId) = trips.merged.single()
        assertEquals("b", removedId)
        assertEquals("a", merged.summary.id)
        assertEquals(20.0, merged.metrics.distanceKm, 0.0)
        assertEquals(60 * 60L, merged.metrics.durationSec)
        assertEquals(36.0, merged.metrics.consumptionKwh100Km!!, 1e-6)
        assertEquals(1.44, merged.metrics.estimatedCostEur!!, 1e-6)
        assertEquals(80, merged.summary.startBatteryPct)
        assertEquals(65, merged.summary.endBatteryPct)
    }

    @Test
    fun `preview rejects active trip without touching repository`() = runBlocking {
        val active = trip(
            id = "active",
            start = Instant.parse("2026-12-26T10:00:00Z"),
            end = null,
            energyKwh = 1.0,
            startBattery = 80,
            endBattery = null,
        )
        val done = trip(
            id = "done",
            start = Instant.parse("2026-12-26T11:00:00Z"),
            end = Instant.parse("2026-12-26T11:20:00Z"),
            energyKwh = 1.0,
            startBattery = 80,
            endBattery = 75,
        )
        val trips = FakeTripRepository(listOf(active, done))
        val useCase = MergeTripsUseCase(
            tripRepository = trips,
            chargeRepository = FakeChargeRepository(),
            settingsRepository = FakeSettingsRepository(settings),
            calibrationUseCase = CalibrateTripEnergyUseCase(),
            computeTripCostUseCase = ComputeTripCostUseCase(),
        )

        val preview = useCase.preview("active", "done")

        assertTrue(preview.isFailure)
        assertTrue(useCase.merge("active", "done") is MergeTripsResult.Failure)
        assertTrue(trips.merged.isEmpty())
    }

    private fun trip(
        id: String,
        start: Instant,
        end: Instant?,
        energyKwh: Double,
        startBattery: Int?,
        endBattery: Int?,
    ) = Trip(
        summary = TripSummary(
            id = id,
            vehicleProfileId = "p1",
            vehicleProfileName = "R5 52 kWh",
            batteryCapacityKwh = 52.0,
            startTime = start,
            endTime = end,
            startBatteryPct = startBattery,
            endBatteryPct = endBattery,
        ),
        metrics = TripMetrics(
            distanceKm = 10.0,
            durationSec = 1_200,
            energyConsumedKwh = energyKwh,
        ),
    )

    private class FakeTripRepository(initial: List<Trip>) : TripRepository {
        private val trips = initial.associateBy { it.summary.id }.toMutableMap()
        val merged = mutableListOf<Pair<Trip, String>>()

        override fun observeTrips(): Flow<List<Trip>> =
            flowOf(trips.values.filter { it.summary.deletedAt == null && it.summary.duplicateOf == null })

        override suspend fun insertTrip(trip: Trip) {
            trips[trip.summary.id] = trip
        }

        override suspend fun insertPoint(tripId: String, point: com.activa73.evdata.domain.model.TripPoint) = Unit

        override suspend fun updateTrip(trip: Trip) {
            trips[trip.summary.id] = trip
        }

        override suspend fun findTrip(id: String): Trip? =
            trips[id]?.takeIf { it.summary.deletedAt == null && it.summary.duplicateOf == null }

        override suspend fun unsyncedTrips(): List<Trip> = emptyList()
        override suspend fun findActiveTrip(): Trip? = null
        override suspend fun closeOpenTrips(endTime: Instant) = Unit
        override suspend fun markSynced(id: String) = Unit
        override suspend fun deleteTrip(id: String) = Unit
        override suspend fun deleteTrips(ids: List<String>) = Unit
        override suspend fun discardEmptyActiveTrip(id: String) = Unit

        override suspend fun mergeTrips(mergedTrip: Trip, mergedAwayId: String) {
            merged.add(mergedTrip to mergedAwayId)
            trips[mergedTrip.summary.id] = mergedTrip
            trips[mergedAwayId]?.let { away ->
                trips[mergedAwayId] = away.copy(
                    summary = away.summary.copy(
                        deletedAt = mergedTrip.summary.updatedAt,
                        duplicateOf = mergedTrip.summary.id,
                    ),
                )
            }
        }
    }

    private class FakeChargeRepository : ChargeRepository {
        override fun observeCharges(): Flow<List<Charge>> = flowOf(emptyList())
        override fun observeCharge(id: String): Flow<Charge?> = flowOf(null)
        override suspend fun insertCharge(charge: Charge) = Unit
        override suspend fun updateCharge(charge: Charge) = Unit
        override suspend fun findActive(): Charge? = null
        override suspend fun unsyncedCharges(): List<Charge> = emptyList()
        override suspend fun markSynced(id: String) = Unit
        override suspend fun deleteCharge(id: String) = Unit
    }

    private class FakeSettingsRepository(private val current: UserSettings) : SettingsRepository {
        override val settings: Flow<UserSettings> = flowOf(current)
        override val activeVehicleSpecs: Flow<VehicleSpecs> = flowOf(current.activeProfile)
        override suspend fun activeProfile(): VehicleSpecs = current.activeProfile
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
        override suspend fun setThermalComparisonSettings(
            consumptionL100: Double,
            fuelEurPerL: Double,
        ) = Unit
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
}
