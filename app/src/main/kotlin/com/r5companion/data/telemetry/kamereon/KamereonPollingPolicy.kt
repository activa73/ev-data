package com.r5companion.data.telemetry.kamereon

import com.r5companion.domain.model.ChargingStatus
import com.r5companion.domain.model.TelemetrySnapshot
import com.r5companion.domain.util.Geo
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/** Politique de polling Kamereon : 10 min au repos, 1 min en charge/actif, backoff sur HTTP 429. */
class KamereonPollingPolicy(
    private val defaultIntervalMs: Long = DEFAULT_POLL_INTERVAL_MS,
    private val activeIntervalMs: Long = ACTIVE_POLL_INTERVAL_MS,
    private val initialRateLimitMs: Long = INITIAL_RATE_LIMIT_BACKOFF_MS,
    private val maxRateLimitMs: Long = MAX_RATE_LIMIT_BACKOFF_MS,
) {
    private var consecutiveRateLimits = 0
    private var rateLimitedUntilMs = 0L

    fun onRateLimited(nowMs: Long, retryAfterMs: Long? = null) {
        consecutiveRateLimits = (consecutiveRateLimits + 1).coerceAtMost(MAX_BACKOFF_EXPONENT)
        var backoffMs = initialRateLimitMs.coerceAtMost(maxRateLimitMs)
        repeat(consecutiveRateLimits - 1) {
            backoffMs = (backoffMs * 2L).coerceAtMost(maxRateLimitMs)
        }
        val delayMs = maxOf(backoffMs, retryAfterMs ?: 0L).coerceAtMost(maxRateLimitMs)
        rateLimitedUntilMs = nowMs + delayMs
    }

    fun onSuccess() {
        consecutiveRateLimits = 0
        rateLimitedUntilMs = 0L
    }

    fun nextDelayMs(nowMs: Long, active: Boolean): Long {
        val remainingBackoffMs = (rateLimitedUntilMs - nowMs).coerceAtLeast(0L)
        if (remainingBackoffMs > 0L) return remainingBackoffMs
        return if (active) activeIntervalMs else defaultIntervalMs
    }

    companion object {
        const val DEFAULT_POLL_INTERVAL_MS = 10 * 60_000L
        const val ACTIVE_POLL_INTERVAL_MS = 60_000L
        const val INITIAL_RATE_LIMIT_BACKOFF_MS = 60_000L
        const val MAX_RATE_LIMIT_BACKOFF_MS = 60 * 60_000L
        private const val MAX_BACKOFF_EXPONENT = 10
    }
}

/** Charge en cours, trajet actif, vitesse > 0 ou déplacement odomètre/GPS entre deux snapshots. */
internal fun isVehicleActive(
    snapshot: TelemetrySnapshot,
    previous: TelemetrySnapshot?,
    activeTrip: Boolean,
): Boolean {
    if (activeTrip) return true
    if (snapshot.chargingStatus == ChargingStatus.CHARGING) return true
    if ((snapshot.chargingPowerKw ?: 0.0) > 0.0) return true
    if ((snapshot.speedKmh ?: 0.0) > 0.0) return true

    val odometerMoved = snapshot.odometerKm?.let { current ->
        previous?.odometerKm?.let { before -> current - before > ODOMETER_DELTA_KM }
    } ?: false
    if (odometerMoved) return true

    return if (
        snapshot.latitude != null && snapshot.longitude != null &&
        previous?.latitude != null && previous.longitude != null
    ) {
        Geo.distanceMeters(
            snapshot.latitude,
            snapshot.longitude,
            previous.latitude,
            previous.longitude,
        ) > GPS_DELTA_M
    } else {
        false
    }
}

internal fun parseRetryAfterMs(raw: String?): Long? {
    val value = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    value.toLongOrNull()?.let { seconds ->
        return (seconds.coerceAtLeast(0L) * 1_000L)
    }
    return try {
        val target = ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME)
        (target.toInstant().toEpochMilli() - System.currentTimeMillis()).coerceAtLeast(0L)
    } catch (_: DateTimeParseException) {
        null
    }
}

private const val ODOMETER_DELTA_KM = 0.02
private const val GPS_DELTA_M = 30.0
