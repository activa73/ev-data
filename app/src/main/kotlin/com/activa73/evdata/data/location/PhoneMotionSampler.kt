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

internal const val PHONE_GPS_START_SPEED_KMH = 10.0
internal const val PHONE_LOCATION_MAX_AGE_MS = 20_000L
private const val CURRENT_LOCATION_TIMEOUT_MS = 8_000L

internal fun isPhoneGpsMoving(speedKmh: Double?): Boolean =
    speedKmh != null && speedKmh >= PHONE_GPS_START_SPEED_KMH

/**
 * Fournit une vitesse GPS ponctuelle pour détecter un démarrage de trajet
 * sans dépendre de la fraîcheur ou du statut de Kamereon.
 */
@Singleton
class PhoneMotionSampler @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    @SuppressLint("MissingPermission")
    suspend fun currentSpeedKmh(): Double? {
        if (ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return null
        }
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE)
            as? LocationManager ?: return null
        val lastKnown = freshestLastKnown(locationManager)
        if (lastKnown != null && lastKnown.ageMs() <= PHONE_LOCATION_MAX_AGE_MS) {
            lastKnown.speedKmhOrNull()?.let { return it }
        }
        val current = requestCurrentSpeed(locationManager)
        if (current != null) return current
        return lastKnown
            ?.takeIf { it.ageMs() <= PHONE_LOCATION_MAX_AGE_MS }
            ?.speedKmhOrNull()
    }

    @SuppressLint("MissingPermission")
    private fun freshestLastKnown(locationManager: LocationManager): Location? =
        listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER,
        ).mapNotNull { provider ->
            runCatching { locationManager.getLastKnownLocation(provider) }.getOrNull()
        }.maxByOrNull { it.elapsedRealtimeNanos }

    @SuppressLint("MissingPermission")
    private suspend fun requestCurrentSpeed(locationManager: LocationManager): Double? =
        withContext(Dispatchers.IO) {
            withTimeoutOrNull(CURRENT_LOCATION_TIMEOUT_MS) {
                suspendCancellableCoroutine { continuation ->
                    val cancellationSignal = CancellationSignal()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        val listener = Consumer<Location?> { location ->
                            if (continuation.isActive) {
                                continuation.resume(location?.speedKmhOrNull())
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
                                    continuation.resume(location?.speedKmhOrNull())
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

    private fun Location.speedKmhOrNull(): Double? =
        if (hasSpeed() && speed >= 0f) speed * 3.6 else null

    private fun Location.ageMs(): Long =
        (SystemClock.elapsedRealtimeNanos() - elapsedRealtimeNanos) / 1_000_000L
}
