package com.activa73.evdata.data.repository

import com.activa73.evdata.domain.model.Charge
import com.activa73.evdata.domain.model.ChargeLocation
import com.activa73.evdata.domain.model.Trip
import com.activa73.evdata.domain.model.TripMetrics
import com.activa73.evdata.domain.model.TripSummary
import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DuplicateDetectionPolicyTest {

    private fun at(minute: Int): Instant = Instant.fromEpochMilliseconds(1_800_000_000_000 + minute * 60_000L)

    private fun trip(
        id: String,
        startMin: Int,
        endMin: Int?,
        distanceKm: Double = 10.0,
        durationSec: Long = 600L,
    ): Trip = Trip(
        summary = TripSummary(
            id = id,
            vehicleProfileId = "r5-52",
            vehicleProfileName = "R5 52",
            batteryCapacityKwh = 52.0,
            startTime = at(startMin),
            endTime = endMin?.let { at(it) },
        ),
        metrics = TripMetrics(distanceKm = distanceKm, durationSec = durationSec),
    )

    private fun charge(
        id: String,
        startMin: Int,
        endMin: Int?,
        energyAddedKwh: Double? = null,
        costEur: Double? = null,
        endBatteryPct: Int? = null,
    ): Charge = Charge(
        id = id,
        vehicleProfileId = "r5-52",
        vehicleProfileName = "R5 52",
        batteryCapacityKwh = 52.0,
        startTime = at(startMin),
        endTime = endMin?.let { at(it) },
        locationType = ChargeLocation.DOMICILE,
        energyAddedKwh = energyAddedKwh,
        costEur = costEur,
        endBatteryPct = endBatteryPct,
    )

    @Test
    fun `deux trajets tres proches et chevauchants sont des doublons`() {
        assertTrue(
            DuplicateDetectionPolicy.areDuplicateTrips(
                at(0), at(30),
                at(2), at(32),
            ),
        )
        assertTrue(
            DuplicateDetectionPolicy.areDuplicateTrips(
                at(0), at(30),
                at(1), at(29),
            ),
        )
    }

    @Test
    fun `deux trajets eloignes sans chevauchement suffisant ne sont pas des doublons`() {
        assertFalse(
            DuplicateDetectionPolicy.areDuplicateTrips(
                at(0), at(30),
                at(25), at(55),
            ),
        )
        assertFalse(
            DuplicateDetectionPolicy.areDuplicateTrips(
                at(0), at(4),
                at(3), at(20),
            ),
        )
    }

    @Test
    fun `deux trajets decales mais de duree et distance similaires sont des doublons`() {
        assertTrue(
            DuplicateDetectionPolicy.areDuplicateTrips(
                aStart = at(0),
                aEnd = at(10),
                bStart = at(16),
                bEnd = at(26),
                aDistanceKm = 5.0,
                bDistanceKm = 5.2,
                aDurationSec = 600L,
                bDurationSec = 620L,
            ),
        )
        assertFalse(
            DuplicateDetectionPolicy.areDuplicateTrips(
                aStart = at(0),
                aEnd = at(10),
                bStart = at(16),
                bEnd = at(26),
                aDistanceKm = 5.0,
                bDistanceKm = 20.0,
                aDurationSec = 600L,
                bDurationSec = 620L,
            ),
        )
    }

    @Test
    fun `un trajet non termine ne participe pas au dedoublonnage`() {
        assertFalse(
            DuplicateDetectionPolicy.areDuplicateTrips(
                at(0), null,
                at(0), at(20),
            ),
        )
    }

    @Test
    fun `deux recharges chevauchantes dans la tolerance sont des doublons`() {
        assertTrue(
            DuplicateDetectionPolicy.areDuplicateCharges(
                at(0), at(60),
                at(10), at(62),
            ),
        )
        assertFalse(
            DuplicateDetectionPolicy.areDuplicateCharges(
                at(0), at(60),
                at(35), at(95),
            ),
        )
        assertFalse(
            DuplicateDetectionPolicy.areDuplicateCharges(
                at(0), at(0),
                at(0), at(60),
            ),
        )
    }

    @Test
    fun `deux recharges en cours demarrees dans la tolerance sont des doublons`() {
        assertTrue(
            DuplicateDetectionPolicy.areDuplicateCharges(
                at(0), null,
                at(5), null,
            ),
        )
        assertFalse(
            DuplicateDetectionPolicy.areDuplicateCharges(
                at(0), null,
                at(31), null,
            ),
        )
    }

    @Test
    fun `une recharge en cours chevauchant une recharge terminee est un doublon`() {
        assertTrue(
            DuplicateDetectionPolicy.areDuplicateCharges(
                at(0), null,
                at(5), at(60),
            ),
        )
        assertTrue(
            DuplicateDetectionPolicy.areDuplicateCharges(
                at(0), at(60),
                at(5), null,
            ),
        )
        assertFalse(
            DuplicateDetectionPolicy.areDuplicateCharges(
                at(0), at(10),
                at(20), null,
            ),
        )
    }

    @Test
    fun `le trajet avec le plus de points GPS est conserve`() {
        val fewPoints = trip("a", 0, 30, distanceKm = 50.0)
        val richTrace = trip("b", 0, 30, distanceKm = 10.0)
        val winner = DuplicateDetectionPolicy.chooseTripWinner(
            first = fewPoints,
            firstPoints = 5,
            second = richTrace,
            secondPoints = 120,
        )
        assertEquals("b", winner.summary.id)
    }

    @Test
    fun `a trace egale le trajet le plus complet puis ordre deterministe gagne`() {
        val shorter = trip("a", 0, 30, distanceKm = 10.0)
        val longer = trip("b", 0, 30, distanceKm = 12.0)
        assertEquals(
            "b",
            DuplicateDetectionPolicy.chooseTripWinner(shorter, 20, longer, 20).summary.id,
        )

        val firstId = trip("a", 0, 30, distanceKm = 10.0)
        val secondId = trip("b", 0, 30, distanceKm = 10.0)
        assertEquals(
            "a",
            DuplicateDetectionPolicy.chooseTripWinner(firstId, 20, secondId, 20).summary.id,
        )

        val open = trip("z", 0, null, distanceKm = 12.0, durationSec = 900L)
        val closed = trip("a", 0, 30, distanceKm = 10.0, durationSec = 600L)
        assertEquals(
            "a",
            DuplicateDetectionPolicy.chooseTripWinner(open, 20, closed, 20).summary.id,
        )
    }

    @Test
    fun `la recharge la plus complete est conservee`() {
        val partial = charge("partial", 0, 60)
        val complete = charge(
            id = "complete",
            startMin = 0,
            endMin = 60,
            energyAddedKwh = 32.0,
            costEur = 5.2,
            endBatteryPct = 80,
        )
        assertEquals(
            "complete",
            DuplicateDetectionPolicy.chooseChargeWinner(partial, complete).id,
        )
        assertEquals(
            "complete",
            DuplicateDetectionPolicy.chooseChargeWinner(complete, partial).id,
        )
    }

    @Test
    fun `la recharge avec conducteur renseigne est preferee a completude egale`() {
        val noDriver = charge("a", 0, null)
        val withDriver = charge("b", 0, null).copy(driverLabel = "Cyprien")
        assertEquals(
            "b",
            DuplicateDetectionPolicy.chooseChargeWinner(noDriver, withDriver).id,
        )
    }
}
