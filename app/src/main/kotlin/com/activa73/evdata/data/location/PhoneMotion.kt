package com.activa73.evdata.data.location

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

internal const val PHONE_GPS_START_SPEED_KMH = 10.0
internal const val PHONE_LOCATION_MAX_AGE_MS = 20_000L
internal const val PHONE_BOOT_GRACE_MS = 45_000L
internal const val PHONE_SPEED_ACCURACY_MAX_MPS = 5.0f
internal const val PHONE_MOVEMENT_CONFIRMATION_DELAY_MS = 3_000L
internal const val PHONE_MOVEMENT_MIN_INTERVAL_MS = 1_500L
internal const val PHONE_MOVEMENT_MIN_DISTANCE_METERS = 3.0
internal const val PHONE_MOVEMENT_MIN_DISTANCE_RATIO = 0.4

private const val EARTH_RADIUS_METERS = 6_371_000.0

/** Relevé GPS validé, utilisé pour confirmer un mouvement réel du téléphone. */
internal data class PhoneMotionSample(
    val provider: String?,
    val speedKmh: Double?,
    val speedAccuracyMps: Float?,
    val accuracyMeters: Float?,
    val latitude: Double?,
    val longitude: Double?,
    val ageMs: Long,
    val elapsedRealtimeNanos: Long,
)

internal fun isPhoneGpsMoving(speedKmh: Double?): Boolean =
    speedKmh != null && speedKmh >= PHONE_GPS_START_SPEED_KMH

internal fun isPhoneLocationAgeAcceptable(
    ageMs: Long,
    maxAgeMs: Long = PHONE_LOCATION_MAX_AGE_MS,
): Boolean = ageMs in 0..maxAgeMs

internal fun isBootGraceActive(
    elapsedRealtimeMs: Long,
    graceMs: Long = PHONE_BOOT_GRACE_MS,
): Boolean = elapsedRealtimeMs in 0 until graceMs

internal fun isPhoneSpeedAccuracyAcceptable(speedAccuracyMps: Float?): Boolean =
    speedAccuracyMps == null ||
        (
            speedAccuracyMps.isFinite() &&
                speedAccuracyMps >= 0f &&
                speedAccuracyMps <= PHONE_SPEED_ACCURACY_MAX_MPS
            )

/**
 * Exige deux relevés GPS frais, espacés dans le temps, avec une vitesse suffisante.
 * Lorsque les coordonnées sont disponibles, le déplacement réel doit être cohérent
 * avec la vitesse rapportée pour écarter les faux positifs d'un téléphone immobile.
 */
internal fun isConfirmedPhoneMovement(
    first: PhoneMotionSample,
    second: PhoneMotionSample,
    minIntervalMs: Long = PHONE_MOVEMENT_MIN_INTERVAL_MS,
): Boolean {
    if (!isPhoneLocationAgeAcceptable(first.ageMs) ||
        !isPhoneLocationAgeAcceptable(second.ageMs)
    ) {
        return false
    }
    if (!isPhoneSpeedAccuracyAcceptable(first.speedAccuracyMps) ||
        !isPhoneSpeedAccuracyAcceptable(second.speedAccuracyMps)
    ) {
        return false
    }
    if (!isPhoneGpsMoving(first.speedKmh) || !isPhoneGpsMoving(second.speedKmh)) {
        return false
    }
    val intervalMs = (second.elapsedRealtimeNanos - first.elapsedRealtimeNanos) / 1_000_000L
    if (intervalMs < minIntervalMs) return false

    val firstLatitude = first.latitude
    val firstLongitude = first.longitude
    val secondLatitude = second.latitude
    val secondLongitude = second.longitude
    if (firstLatitude == null || firstLongitude == null ||
        secondLatitude == null || secondLongitude == null
    ) {
        return true
    }

    val distanceMeters = haversineMeters(
        firstLatitude,
        firstLongitude,
        secondLatitude,
        secondLongitude,
    )
    val intervalSeconds = intervalMs / 1000.0
    val averageSpeedMps = (first.speedKmh!! + second.speedKmh!!) / 2.0 / 3.6
    val expectedDistanceMeters = averageSpeedMps * intervalSeconds
    val minimumDistanceMeters = max(
        PHONE_MOVEMENT_MIN_DISTANCE_METERS,
        expectedDistanceMeters * PHONE_MOVEMENT_MIN_DISTANCE_RATIO,
    )
    return distanceMeters >= minimumDistanceMeters
}

private fun haversineMeters(
    latitude1: Double,
    longitude1: Double,
    latitude2: Double,
    longitude2: Double,
): Double {
    val latitudeDelta = Math.toRadians(latitude2 - latitude1)
    val longitudeDelta = Math.toRadians(longitude2 - longitude1)
    val latitude1Rad = Math.toRadians(latitude1)
    val latitude2Rad = Math.toRadians(latitude2)
    val sinLatitude = sin(latitudeDelta / 2)
    val sinLongitude = sin(longitudeDelta / 2)
    val a = sinLatitude.pow(2) +
        cos(latitude1Rad) * cos(latitude2Rad) * sinLongitude.pow(2)
    return 2 * EARTH_RADIUS_METERS * asin(sqrt(a))
}
