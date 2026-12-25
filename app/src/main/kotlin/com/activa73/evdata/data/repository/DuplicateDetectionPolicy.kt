package com.activa73.evdata.data.repository

import com.activa73.evdata.domain.model.Charge
import com.activa73.evdata.domain.model.Trip
import kotlinx.datetime.Instant
import kotlin.math.abs
import kotlin.math.min

/**
 * Règles de dédoublonnage automatique des trajets et recharges créés par les deux téléphones.
 * Un doublon est détecté sur le chevauchement temporel, puis on conserve l'enregistrement le plus complet.
 */
internal object DuplicateDetectionPolicy {
    private const val TRIP_START_TOLERANCE_MS = 20 * 60_000L
    private const val CHARGE_START_TOLERANCE_MS = 30 * 60_000L
    private const val MIN_OVERLAP_RATIO = 0.5

    fun areDuplicateTrips(
        aStart: Instant,
        aEnd: Instant?,
        bStart: Instant,
        bEnd: Instant?,
        aDistanceKm: Double = 0.0,
        bDistanceKm: Double = 0.0,
        aDurationSec: Long = 0L,
        bDurationSec: Long = 0L,
    ): Boolean {
        val aEndMs = aEnd?.toEpochMilliseconds() ?: return false
        val bEndMs = bEnd?.toEpochMilliseconds() ?: return false
        val aStartMs = aStart.toEpochMilliseconds()
        val bStartMs = bStart.toEpochMilliseconds()
        if (aEndMs <= aStartMs || bEndMs <= bStartMs) return false
        if (abs(aStartMs - bStartMs) > TRIP_START_TOLERANCE_MS) return false
        if (overlapRatio(aStartMs, aEndMs, bStartMs, bEndMs) >= MIN_OVERLAP_RATIO) return true
        return similarTripProfile(
            aDistanceKm = aDistanceKm,
            bDistanceKm = bDistanceKm,
            aDurationSec = aDurationSec,
            bDurationSec = bDurationSec,
        )
    }

    private fun similarTripProfile(
        aDistanceKm: Double,
        bDistanceKm: Double,
        aDurationSec: Long,
        bDurationSec: Long,
    ): Boolean {
        if (aDurationSec <= 0L || bDurationSec <= 0L) return false
        if (aDistanceKm <= 0.0 || bDistanceKm <= 0.0) return false
        val shorterDuration = min(aDurationSec, bDurationSec)
        val durationTolerance = maxOf(300L, (shorterDuration * 0.30).toLong())
        if (abs(aDurationSec - bDurationSec) > durationTolerance) return false
        val longerDistance = maxOf(aDistanceKm, bDistanceKm)
        val distanceTolerance = maxOf(1.0, longerDistance * 0.20)
        return abs(aDistanceKm - bDistanceKm) <= distanceTolerance
    }

    fun areDuplicateCharges(
        aStart: Instant,
        aEnd: Instant?,
        bStart: Instant,
        bEnd: Instant?,
    ): Boolean {
        val aStartMs = aStart.toEpochMilliseconds()
        val bStartMs = bStart.toEpochMilliseconds()
        if (abs(aStartMs - bStartMs) > CHARGE_START_TOLERANCE_MS) return false
        val aEndMs = aEnd?.toEpochMilliseconds()
        val bEndMs = bEnd?.toEpochMilliseconds()
        if (aEndMs != null && aEndMs <= aStartMs) return false
        if (bEndMs != null && bEndMs <= bStartMs) return false
        // Une seule recharge active possible par véhicule : deux sessions ouvertes
        // démarrées dans la tolérance proviennent du même événement (autre téléphone).
        if (aEndMs == null && bEndMs == null) return true
        if (aEndMs == null) return bEndMs!! > aStartMs
        if (bEndMs == null) return aEndMs > bStartMs
        return overlapRatio(aStartMs, aEndMs, bStartMs, bEndMs) >= MIN_OVERLAP_RATIO
    }

    /** Retourne le trajet à conserver : trace la plus complète, puis complétude et ordre déterministe. */
    fun chooseTripWinner(
        first: Trip,
        firstPoints: Int,
        second: Trip,
        secondPoints: Int,
    ): Trip = if (compareTrips(first, firstPoints, second, secondPoints) >= 0) first else second

    fun compareTrips(
        first: Trip,
        firstPoints: Int,
        second: Trip,
        secondPoints: Int,
    ): Int {
        if (firstPoints != secondPoints) return firstPoints.compareTo(secondPoints)
        val firstHasEnd = if (first.summary.endTime != null) 1 else 0
        val secondHasEnd = if (second.summary.endTime != null) 1 else 0
        if (firstHasEnd != secondHasEnd) return firstHasEnd.compareTo(secondHasEnd)
        if (first.metrics.distanceKm != second.metrics.distanceKm) {
            return first.metrics.distanceKm.compareTo(second.metrics.distanceKm)
        }
        if (first.metrics.durationSec != second.metrics.durationSec) {
            return first.metrics.durationSec.compareTo(second.metrics.durationSec)
        }
        return second.summary.id.compareTo(first.summary.id)
    }

    /** Retourne la recharge à conserver : données les plus complètes, puis durée et ordre déterministe. */
    fun chooseChargeWinner(first: Charge, second: Charge): Charge =
        if (compareCharges(first, second) >= 0) first else second

    fun compareCharges(first: Charge, second: Charge): Int {
        val completenessDiff = chargeCompleteness(first).compareTo(chargeCompleteness(second))
        if (completenessDiff != 0) return completenessDiff
        val firstDuration = chargeDurationMs(first)
        val secondDuration = chargeDurationMs(second)
        if (firstDuration != secondDuration) return firstDuration.compareTo(secondDuration)
        return second.id.compareTo(first.id)
    }

    private fun chargeCompleteness(charge: Charge): Int = listOf(
        charge.endTime != null,
        charge.endBatteryPct != null,
        charge.energyAddedKwh != null,
        charge.avgPowerKw != null,
        charge.costEur != null,
        !charge.locationName.isNullOrBlank(),
        charge.latitude != null,
        charge.longitude != null,
        !charge.driverLabel.isNullOrBlank(),
    ).count { it }

    private fun chargeDurationMs(charge: Charge): Long {
        val end = charge.endTime ?: return 0L
        return (end.toEpochMilliseconds() - charge.startTime.toEpochMilliseconds()).coerceAtLeast(0L)
    }

    private fun overlapRatio(
        aStartMs: Long,
        aEndMs: Long,
        bStartMs: Long,
        bEndMs: Long,
    ): Double {
        val overlap = min(aEndMs, bEndMs) - maxOf(aStartMs, bStartMs)
        if (overlap <= 0L) return 0.0
        val shorter = min(aEndMs - aStartMs, bEndMs - bStartMs)
        if (shorter <= 0L) return 0.0
        return overlap.toDouble() / shorter.toDouble()
    }
}
