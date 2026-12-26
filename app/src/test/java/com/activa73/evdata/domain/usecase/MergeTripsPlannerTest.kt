package com.activa73.evdata.domain.usecase

import com.activa73.evdata.domain.model.Trip
import com.activa73.evdata.domain.model.TripMetrics
import com.activa73.evdata.domain.model.TripPoint
import com.activa73.evdata.domain.model.TripSummary
import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MergeTripsPlannerTest {

    private val base = Instant.parse("2026-12-26T10:00:00Z")

    @Test
    fun `keeps oldest trip, combines metrics and includes gap in duration`() {
        val tripA = trip(
            id = "a",
            startSec = 0,
            endSec = 20 * 60,
            distanceKm = 8.0,
            maxSpeedKmh = 50.0,
            elevationGainM = 10.0,
            elevationLossM = 5.0,
            energyKwh = 2.0,
            regeneratedKwh = 0.2,
            startBattery = 80,
            endBattery = 72,
            category = "PRO",
            driver = "Julie",
            points = listOf(
                point(0, 0, 48.00, 2.00, 20.0),
                point(1, 20 * 60, 48.10, 2.10, 30.0),
            ),
        )
        val tripB = trip(
            id = "b",
            startSec = 30 * 60,
            endSec = 45 * 60,
            distanceKm = 4.0,
            maxSpeedKmh = 70.0,
            elevationGainM = 5.0,
            elevationLossM = 8.0,
            energyKwh = 1.0,
            regeneratedKwh = 0.1,
            startBattery = 72,
            endBattery = 68,
            category = "PERSO",
            driver = "Cyprien",
            points = listOf(
                point(0, 20 * 60, 48.10, 2.10, 30.0),
                point(1, 30 * 60, 48.20, 2.20, 40.0),
                point(2, 45 * 60, 48.30, 2.30, 25.0),
            ),
        )

        val result = planTripMerge(tripB, tripA) as MergeTripsPlanResult.Success
        val plan = result.plan
        val merged = plan.mergedTrip

        assertEquals("a", plan.keptTripId)
        assertEquals("b", plan.removedTripId)
        assertEquals("a", merged.summary.id)
        assertEquals(base, merged.summary.startTime)
        assertEquals(instantAt(45 * 60), merged.summary.endTime)
        assertEquals(80, merged.summary.startBatteryPct)
        assertEquals(68, merged.summary.endBatteryPct)
        assertEquals("PRO", merged.summary.category)
        assertEquals("Julie", merged.summary.driverLabel)
        assertEquals(12.0, merged.metrics.distanceKm, 0.0)
        assertEquals(45 * 60L, merged.metrics.durationSec)
        assertEquals(16.0, merged.metrics.avgSpeedKmh, 0.0001)
        assertEquals(70.0, merged.metrics.maxSpeedKmh, 0.0)
        assertEquals(15.0, merged.metrics.elevationGainM, 0.0)
        assertEquals(13.0, merged.metrics.elevationLossM, 0.0)
        assertEquals(3.0, merged.metrics.energyConsumedKwh, 0.0)
        assertEquals(0.3, merged.metrics.regeneratedKwh, 1e-9)

        assertEquals(4, merged.points.size)
        assertEquals(listOf(0, 1, 2, 3), merged.points.map { it.sequence })
        assertEquals(
            listOf(48.00, 48.10, 48.20, 48.30),
            merged.points.map { it.latitude },
        )
        assertEquals(4, plan.preview.pointCount)
        assertEquals(10 * 60L, plan.preview.gapSec)
        assertFalse(plan.preview.requiresGapWarning)
    }

    @Test
    fun `flags important gap between trips`() {
        val tripA = trip(
            id = "a",
            startSec = 0,
            endSec = 20 * 60,
            distanceKm = 8.0,
        )
        val tripB = trip(
            id = "b",
            startSec = 55 * 60,
            endSec = 70 * 60,
            distanceKm = 4.0,
        )

        val plan = (planTripMerge(tripA, tripB) as MergeTripsPlanResult.Success).plan

        assertEquals(35 * 60L, plan.preview.gapSec)
        assertTrue(plan.preview.requiresGapWarning)
    }

    @Test
    fun `rejects active trip, same trip and different vehicle profiles`() {
        val active = trip(id = "active", startSec = 0, endSec = null, distanceKm = 1.0)
        val done = trip(id = "done", startSec = 100, endSec = 200, distanceKm = 1.0)
        val otherProfile = done.copy(summary = done.summary.copy(vehicleProfileId = "p2"))

        assertTrue(planTripMerge(active, done) is MergeTripsPlanResult.Failure)
        assertTrue(planTripMerge(done, done) is MergeTripsPlanResult.Failure)
        assertTrue(planTripMerge(done, otherProfile) is MergeTripsPlanResult.Failure)
    }

    private fun trip(
        id: String,
        startSec: Long,
        endSec: Long?,
        distanceKm: Double,
        maxSpeedKmh: Double = 0.0,
        elevationGainM: Double = 0.0,
        elevationLossM: Double = 0.0,
        energyKwh: Double = 0.0,
        regeneratedKwh: Double = 0.0,
        startBattery: Int? = null,
        endBattery: Int? = null,
        category: String = "PERSO",
        driver: String? = null,
        points: List<TripPoint> = emptyList(),
    ): Trip {
        val start = instantAt(startSec)
        val end = endSec?.let { instantAt(it) }
        val durationSec = endSec?.let { (it - startSec).coerceAtLeast(0L) } ?: 0L
        return Trip(
            summary = TripSummary(
                id = id,
                vehicleProfileId = "p1",
                vehicleProfileName = "R5 52 kWh",
                batteryCapacityKwh = 52.0,
                startTime = start,
                endTime = end,
                startBatteryPct = startBattery,
                endBatteryPct = endBattery,
                category = category,
                driverLabel = driver,
            ),
            metrics = TripMetrics(
                distanceKm = distanceKm,
                durationSec = durationSec,
                avgSpeedKmh = if (durationSec > 0) distanceKm / (durationSec / 3600.0) else 0.0,
                maxSpeedKmh = maxSpeedKmh,
                elevationGainM = elevationGainM,
                elevationLossM = elevationLossM,
                energyConsumedKwh = energyKwh,
                regeneratedKwh = regeneratedKwh,
            ),
            points = points,
        )
    }

    private fun point(
        sequence: Int,
        offsetSec: Long,
        latitude: Double,
        longitude: Double,
        speedKmh: Double,
    ) = TripPoint(
        sequence = sequence,
        latitude = latitude,
        longitude = longitude,
        speedKmh = speedKmh,
        altitudeMeters = null,
        powerKw = null,
        timestamp = instantAt(offsetSec),
    )

    private fun instantAt(offsetSec: Long): Instant =
        Instant.fromEpochMilliseconds(base.toEpochMilliseconds() + offsetSec * 1_000L)
}
