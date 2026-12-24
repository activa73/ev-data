package com.activa73.evdata.domain.usecase

import com.activa73.evdata.domain.model.Charge
import com.activa73.evdata.domain.model.ChargeLocation
import com.activa73.evdata.domain.model.ElectricityTariffType
import com.activa73.evdata.domain.model.Trip
import com.activa73.evdata.domain.model.TripMetrics
import com.activa73.evdata.domain.model.TripSummary
import com.activa73.evdata.domain.model.UserSettings
import com.activa73.evdata.domain.model.VehicleProfilePreset
import com.activa73.evdata.domain.model.VehicleSpecs
import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class ComputeTripCostUseCaseTest {

    private val useCase = ComputeTripCostUseCase()
    private val settings = UserSettings(
        activeProfile = VehicleSpecs(
            id = "test",
            name = "Test",
            preset = VehicleProfilePreset.CUSTOM,
            batteryCapacityKwh = 52.0,
            massKg = 1500.0,
            frontalAreaDrag = 0.68,
            rollingResistance = 0.011,
            maxTractionPowerKw = 110.0,
            maxRegenPowerKw = -65.0,
        ),
        tariffType = ElectricityTariffType.HP_HC,
        tariffStandardEurPerKwh = 0.33,
        tariffHpEurPerKwh = 0.27,
    )

    private fun charge(
        id: String,
        end: String,
        energyKwh: Double,
        costEur: Double?,
        location: ChargeLocation = ChargeLocation.DOMICILE,
    ) = Charge(
        id = id,
        vehicleProfileId = "test",
        vehicleProfileName = "R5",
        batteryCapacityKwh = 52.0,
        startTime = Instant.parse(end),
        endTime = Instant.parse(end),
        locationType = location,
        energyAddedKwh = energyKwh,
        costEur = costEur,
    )

    private fun trip(
        id: String,
        start: String,
        energyKwh: Double,
        end: String? = null,
    ) = Trip(
        summary = TripSummary(
            id = id,
            vehicleProfileId = "test",
            vehicleProfileName = "R5",
            batteryCapacityKwh = 52.0,
            startTime = Instant.parse(start),
            endTime = end?.let { Instant.parse(it) },
        ),
        metrics = TripMetrics(energyConsumedKwh = energyKwh),
    )

    @Test
    fun `uses newest charge then spills over to previous charge`() {
        val current = trip("current", "2026-12-23T08:00:00Z", 15.0)
        val pricing = useCase(
            currentTrip = current,
            allTrips = emptyList(),
            charges = listOf(
                charge("c1", "2026-12-23T06:00:00Z", 20.0, 3.0),
                charge("c2", "2026-12-23T07:30:00Z", 10.0, 2.5),
            ),
            settings = settings,
        )

        assertEquals(3.25, pricing.costForEnergy(15.0), 1e-9)
    }

    @Test
    fun `previous trips consume the stack before current trip`() {
        val current = trip("current", "2026-12-23T08:00:00Z", 12.0)
        val previous = trip(
            id = "prev",
            start = "2026-12-23T07:10:00Z",
            energyKwh = 5.0,
            end = "2026-12-23T07:20:00Z",
        )
        val pricing = useCase(
            currentTrip = current,
            allTrips = listOf(previous),
            charges = listOf(
                charge("c1", "2026-12-23T06:00:00Z", 20.0, 3.0),
                charge("c2", "2026-12-23T07:30:00Z", 10.0, 2.5),
            ),
            settings = settings,
        )

        assertEquals(2.80, pricing.costForEnergy(12.0), 1e-9)
    }

    @Test
    fun `exhausted stock uses price of last known charge`() {
        val current = trip("current", "2026-12-23T08:00:00Z", 20.0)
        val pricing = useCase(
            currentTrip = current,
            allTrips = emptyList(),
            charges = listOf(
                charge("c1", "2026-12-23T06:00:00Z", 5.0, 0.75),
                charge("c2", "2026-12-23T07:30:00Z", 10.0, 2.5),
            ),
            settings = settings,
        )

        assertEquals(10.0 * 0.25 + 5.0 * 0.15 + 5.0 * 0.25, pricing.costForEnergy(20.0), 1e-9)
    }

    @Test
    fun `without known charges falls back to standard tariff`() {
        val current = trip("current", "2026-12-23T08:00:00Z", 10.0)
        val pricing = useCase(
            currentTrip = current,
            allTrips = emptyList(),
            charges = listOf(
                charge("missing-cost", "2026-12-23T07:00:00Z", 10.0, null),
            ),
            settings = settings,
        )

        assertEquals(3.30, pricing.costForEnergy(10.0), 1e-9)
    }

    @Test
    fun `all charge locations with known cost and energy are included`() {
        val current = trip("current", "2026-12-23T20:00:00Z", 10.0)
        val pricing = useCase(
            currentTrip = current,
            allTrips = emptyList(),
            charges = listOf(
                charge("c1", "2026-12-23T18:00:00Z", 10.0, 4.0, ChargeLocation.EXTERIEUR),
            ),
            settings = settings,
        )

        assertEquals(4.0, pricing.costForEnergy(10.0), 1e-9)
    }
}
