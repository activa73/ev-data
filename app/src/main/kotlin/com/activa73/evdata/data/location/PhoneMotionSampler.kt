package com.activa73.evdata.data.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.function.Consumer
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

private const val TAG = "PhoneMotionSampler"
private const val CURRENT_LOCATION_TIMEOUT_MS = 8_000L

/**
 * Fournit un relevé GPS frais et fiable pour détecter un démarrage de trajet
 * sans dépendre de la fraîcheur ou du statut de Kamereon.
 */
@Singleton
class PhoneMotionSampler @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    @SuppressLint("MissingPermission")
    internal suspend fun currentSample(minElapsedRealtimeNanos: Long? = null): PhoneMotionSample? {
        if (ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return null
        }
        if (isBootGraceActive(SystemClock.elapsedRealtime())) {
            Log.d(TAG, "Relevé GPS ignoré pendant le délai de grâce après démarrage")
            return null
        }
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE)
            as? LocationManager ?: return null

        val lastKnown = freshestLastKnownGps(locationManager)
            ?.toPhoneMotionSample(SystemClock.elapsedRealtimeNanos())
            ?.takeIf { sample ->
                minElapsedRealtimeNanos == null ||
                    sample.elapsedRealtimeNanos > minElapsedRealtimeNanos
            }
        if (lastKnown?.speedKmh != null) return lastKnown

        val current = requestCurrentSample(locationManager)
            ?.takeIf { sample ->
                minElapsedRealtimeNanos == null ||
                    sample.elapsedRealtimeNanos > minElapsedRealtimeNanos
            }
        return current ?: lastKnown
    }

    @SuppressLint("MissingPermission")
    private fun freshestLastKnownGps(locationManager: LocationManager): Location? =
        runCatching { locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER) }
            .getOrNull()

    @SuppressLint("MissingPermission")
    private suspend fun requestCurrentSample(
        locationManager: LocationManager,
    ): PhoneMotionSample? =
        withContext(Dispatchers.IO) {
            withTimeoutOrNull(CURRENT_LOCATION_TIMEOUT_MS) {
                suspendCancellableCoroutine { continuation ->
                    val cancellationSignal = CancellationSignal()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        val listener = Consumer<Location?> { location ->
                            if (continuation.isActive) {
                                continuation.resume(
                                    location?.toPhoneMotionSample(
                                        SystemClock.elapsedRealtimeNanos(),
                                    ),
                                )
                            }
                        }
                        continuation.invokeOnCancellation { cancellationSignal.cancel() }
                        runCatching {
                            locationManager.getCurrentLocation(
                                LocationManager.GPS_PROVIDER,
                                cancellationSignal,
                                ContextCompat.getMainExecutor(context),
                                listener,
                            )
                        }.onFailure {
                            if (continuation.isActive) continuation.resume(null)
                        }
                    } else {
                        @Suppress("DEPRECATION")
                        val listener = object : LocationListener {
                            override fun onLocationChanged(location: Location) {
                                if (continuation.isActive) {
                                    continuation.resume(
                                        location.toPhoneMotionSample(
                                            SystemClock.elapsedRealtimeNanos(),
                                        ),
                                    )
                                }
                            }

                            override fun onProviderEnabled(provider: String) = Unit
                            override fun onProviderDisabled(provider: String) = Unit

                            @Deprecated("Deprecated in Java")
                            override fun onStatusChanged(
                                provider: String?,
                                status: Int,
                                extras: Bundle?,
                            ) = Unit
                        }
                        continuation.invokeOnCancellation {
                            runCatching { locationManager.removeUpdates(listener) }
                        }
                        runCatching {
                            @Suppress("DEPRECATION")
                            locationManager.requestSingleUpdate(
                                LocationManager.GPS_PROVIDER,
                                listener,
                                Looper.getMainLooper(),
                            )
                        }.onFailure {
                            if (continuation.isActive) continuation.resume(null)
                        }
                    }
                }
            }
        }

    private fun Location.toPhoneMotionSample(nowElapsedRealtimeNanos: Long): PhoneMotionSample? {
        val ageMs = (nowElapsedRealtimeNanos - elapsedRealtimeNanos) / 1_000_000L
        if (!isPhoneLocationAgeAcceptable(ageMs)) {
            Log.d(
                TAG,
                "Localisation GPS ignorée : provider=$provider âge=${ageMs}ms",
            )
            return null
        }
        val speedAccuracy = if (hasSpeedAccuracy()) speedAccuracyMetersPerSecond else null
        if (!isPhoneSpeedAccuracyAcceptable(speedAccuracy)) {
            Log.d(
                TAG,
                "Localisation GPS ignorée : précision vitesse=$speedAccuracy m/s",
            )
            return null
        }
        val speedKmh = if (hasSpeed() && speed >= 0f) speed * 3.6 else null
        return PhoneMotionSample(
            provider = provider,
            speedKmh = speedKmh,
            speedAccuracyMps = speedAccuracy,
            accuracyMeters = if (hasAccuracy()) accuracy else null,
            latitude = latitude.takeIf { it.isFinite() },
            longitude = longitude.takeIf { it.isFinite() },
            ageMs = ageMs,
            elapsedRealtimeNanos = elapsedRealtimeNanos,
        )
    }
}
