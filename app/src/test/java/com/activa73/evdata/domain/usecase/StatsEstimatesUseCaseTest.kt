package com.activa73.evdata.domain.usecase

import com.activa73.evdata.domain.model.Trip
import com.activa73.evdata.domain.model.TripMetrics
import com.activa73.evdata.domain.model.TripSummary
import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class StatsEstimatesUseCaseTest {

    @Test
    fun `estimates real range from net consumption`() {
        val trip1 = trip(
            id = "1",
            distanceKm = 20.0,
            energyKwh = 4.0,
            consumption = 20.0,
            batteryTempC = 8.0,
        )
        val trip2 = trip(
            id = "2",
            distanceKm = 30.0,
            energyKwh = 4.5,
            consumption = 15.0,
            batteryTempC = 18.0,
        )
        val estimate = EstimateRealRangeUseCase()(
            trips = listOf(trip1, trip2),
            batteryCapacityKwh = 50.0,
            currentBatteryPct = 80,
            displayedRangeKm = 300.0,
        )

        assertNotNull(estimate)
        estimate!!
        assertEquals(17.0, estimate.averageConsumptionKwh100Km, 1e-9)
        assertEquals(50.0 / 17.0 * 100.0, estimate.estimatedFullRangeKm, 1e-9)
        assertEquals(estimate.estimatedFullRangeKm * 0.8, estimate.estimatedRemainingRangeKm!!, 1e-9)
        assertEquals(300.0, estimate.displayedRangeKm!!, 0.0)
        assertEquals(2, estimate.tripCountUsed)
        assertEquals(50.0, estimate.distanceKmUsed, 1e-9)
    }

    @Test
    fun `returns null without enough consumption data`() {
        assertNull(
            EstimateRealRangeUseCase()(
                trips = emptyList(),
                batteryCapacityKwh = 50.0,
                currentBatteryPct = 80,
                displayedRangeKm = null,
            ),
        )
    }

    @Test
    fun `groups consumption by battery temperature bucket`() {
        val analysis = AnalyzeTemperatureConsumptionUseCase()(
            listOf(
                trip("cold", 10.0, 2.5, 25.0, batteryTempC = 5.0),
                trip("cold2", 20.0, 5.4, 27.0, batteryTempC = 9.0),
                trip("mild", 30.0, 4.5, 15.0, batteryTempC = 18.0, cabinTempC = null),
                trip("cabin", 40.0, 8.0, 20.0, batteryTempC = null, cabinTempC = 28.0),
                trip("no-temp", 50.0, 10.0, 20.0, batteryTempC = null),
            ),
        )

        assertEquals(4, analysis.tripCountWithTemperature)
        assertEquals(
            listOf(
                TemperatureBucket.COLD,
                TemperatureBucket.MILD,
                TemperatureBucket.HOT,
            ),
            analysis.buckets.map { it.bucket },
        )
        val cold = analysis.buckets.first { it.bucket == TemperatureBucket.COLD }
        assertEquals(2, cold.tripCount)
        assertEquals((25.0 * 10.0 + 27.0 * 20.0) / 30.0, cold.averageConsumptionKwh100Km, 1e-9)
        val hot = analysis.buckets.first { it.bucket == TemperatureBucket.HOT }
        assertEquals(1, hot.tripCount)
        assertEquals(20.0, hot.averageConsumptionKwh100Km, 1e-9)
    }

    private fun trip(
        id: String,
        distanceKm: Double,
        energyKwh: Double,
        consumption: Double,
        batteryTempC: Double?,
        cabinTempC: Double? = null,
    ) = Trip(
        summary = TripSummary(
            id = id,
            vehicleProfileId = "p1",
            vehicleProfileName = "R5 52 kWh",
            batteryCapacityKwh = 52.0,
            startTime = Instant.parse("2026-12-26T10:00:00Z"),
            endTime = Instant.parse("2026-12-26T10:30:00Z"),
        ),
        metrics = TripMetrics(
            distanceKm = distanceKm,
            durationSec = 1800,
            energyConsumedKwh = energyKwh,
            consumptionKwh100Km = consumption,
            avgBatteryTemperatureC = batteryTempC,
            avgCabinTemperatureC = cabinTempC,
        ),
    )
}
