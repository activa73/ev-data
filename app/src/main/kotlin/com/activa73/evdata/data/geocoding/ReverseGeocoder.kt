package com.activa73.evdata.data.geocoding

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import kotlin.coroutines.resume

/** Géocodage inverse Android avec cache mémoire et repli silencieux en cas d'échec. */
class ReverseGeocoder @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val geocoder by lazy { Geocoder(context, Locale.getDefault()) }
    private val cache = ConcurrentHashMap<String, String>()

    suspend fun resolve(latitude: Double, longitude: Double): String? {
        val key = String.format(Locale.US, "%.4f,%.4f", latitude, longitude)
        cache[key]?.let { return it.ifEmpty { null } }

        val resolved = withContext(Dispatchers.IO) {
            runCatching {
                if (!Geocoder.isPresent()) return@runCatching null
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    suspendCancellableCoroutine<String?> { continuation ->
                        geocoder.getFromLocation(
                            latitude,
                            longitude,
                            1,
                            object : Geocoder.GeocodeListener {
                                override fun onGeocode(addresses: MutableList<Address>) {
                                    if (continuation.isActive) {
                                        continuation.resume(formatAddress(addresses.firstOrNull()))
                                    }
                                }

                                override fun onError(errorMessage: String?) {
                                    if (continuation.isActive) {
                                        continuation.resume(null)
                                    }
                                }
                            },
                        )
                    }
                } else {
                    @Suppress("DEPRECATION")
                    val addresses = geocoder.getFromLocation(latitude, longitude, 1)
                    formatAddress(addresses?.firstOrNull())
                }
            }.getOrNull()
        }
        cache[key] = resolved.orEmpty()
        return resolved
    }

    private fun formatAddress(address: Address?): String? {
        if (address == null) return null
        val line = address.getAddressLine(0)?.takeIf { it.isNotBlank() }
        if (line != null) return line
        return listOfNotNull(
            address.thoroughfare,
            address.postalCode,
            address.locality,
        ).joinToString(" ").takeIf { it.isNotBlank() }
    }
}
