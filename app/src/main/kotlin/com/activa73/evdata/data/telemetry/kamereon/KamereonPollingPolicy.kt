package com.activa73.evdata.data.telemetry.kamereon

import com.activa73.evdata.domain.model.ChargingStatus
import com.activa73.evdata.domain.model.TelemetryFetchMode
import com.activa73.evdata.domain.model.TelemetrySnapshot
import com.activa73.evdata.domain.util.Geo
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/** Politique de polling Kamereon : 10 min au repos, 1 min en charge, 30 s actif, backoff sur HTTP 429. */
class KamereonPollingPolicy(
    private val defaultIntervalMs: Long = DEFAULT_POLL_INTERVAL_MS,
    private val chargingIntervalMs: Long = CHARGING_POLL_INTERVAL_MS,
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

    fun rateLimitRemainingMs(nowMs: Long): Long =
        (rateLimitedUntilMs - nowMs).coerceAtLeast(0L)

    fun nextDelayMs(nowMs: Long, charging: Boolean, active: Boolean): Long {
        val remainingBackoffMs = rateLimitRemainingMs(nowMs)
        if (remainingBackoffMs > 0L) return remainingBackoffMs
        return when {
            charging -> chargingIntervalMs
            active -> activeIntervalMs
            else -> defaultIntervalMs
        }
    }

    companion object {
        const val DEFAULT_POLL_INTERVAL_MS = 10 * 60_000L
        const val CHARGING_POLL_INTERVAL_MS = 60_000L
        const val ACTIVE_POLL_INTERVAL_MS = 30_000L
        const val INITIAL_RATE_LIMIT_BACKOFF_MS = 60_000L
        const val MAX_RATE_LIMIT_BACKOFF_MS = 60 * 60_000L
        private const val MAX_BACKOFF_EXPONENT = 10
    }
}

internal fun isVehicleCharging(snapshot: TelemetrySnapshot): Boolean =
    snapshot.chargingStatus == ChargingStatus.CHARGING ||
        (snapshot.chargingPowerKw ?: 0.0) > 0.0

/** Choisit le périmètre minimal utile : trajet > charge > repos. */
internal fun selectTelemetryFetchMode(activeTrip: Boolean, charging: Boolean): TelemetryFetchMode =
    when {
        activeTrip -> TelemetryFetchMode.LIGHTWEIGHT
        charging -> TelemetryFetchMode.BATTERY_ONLY
        else -> TelemetryFetchMode.FULL
    }

/** Trajet actif, vitesse > 0 ou déplacement odomètre/GPS entre deux snapshots. */
internal fun isVehicleActive(
    snapshot: TelemetrySnapshot,
    previous: TelemetrySnapshot?,
    activeTrip: Boolean,
): Boolean {
    if (activeTrip) return true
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
