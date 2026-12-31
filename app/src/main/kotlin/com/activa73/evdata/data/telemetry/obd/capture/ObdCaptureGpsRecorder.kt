package com.activa73.evdata.data.telemetry.obd.capture

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Environment
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class ObdCaptureGpsPoint(
    val timestampMillis: Long,
    val latitude: Double,
    val longitude: Double,
    val altitudeM: Double? = null,
    val speedMps: Double? = null,
)

/** Génère une trace GPX 1.1 à partir des points capturés. */
object ObdCaptureGpx {
    fun build(points: List<ObdCaptureGpsPoint>): String = buildString {
        appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        appendLine(
            """<gpx version="1.1" creator="EV Data" """ +
                """xmlns="http://www.topografix.com/GPX/1/1">""",
        )
        appendLine("  <trk>")
        appendLine("    <name>EV Data OBD capture</name>")
        appendLine("    <trkseg>")
        points.forEach { point ->
            val lat = String.format(Locale.ROOT, "%.7f", point.latitude)
            val lon = String.format(Locale.ROOT, "%.7f", point.longitude)
            appendLine("""      <trkpt lat="$lat" lon="$lon">""")
            point.altitudeM?.let { altitude ->
                appendLine("        <ele>${String.format(Locale.ROOT, "%.2f", altitude)}</ele>")
            }
            appendLine("        <time>${Instant.ofEpochMilli(point.timestampMillis)}</time>")
            point.speedMps?.let { speed ->
                appendLine("        <speed>${String.format(Locale.ROOT, "%.3f", speed)}</speed>")
            }
            appendLine("      </trkpt>")
        }
        appendLine("    </trkseg>")
        appendLine("  </trk>")
        appendLine("</gpx>")
    }
}

/**
 * Capture GPS locale pendant la lecture continue OBD, exportable en GPX.
 * Aucun envoi cloud, fichier dans le stockage externe propre à l'application.
 */
class ObdCaptureGpsRecorder(
    private val context: Context,
    private val timeProvider: () -> Long = { System.currentTimeMillis() },
) {
    private var locationManager: LocationManager? = null
    private var listener: LocationListener? = null
    private var currentFile: File? = null
    private val points = mutableListOf<ObdCaptureGpsPoint>()

    var lastFilePath: String? = null
        private set

    val isRecording: Boolean get() = listener != null

    @SuppressLint("MissingPermission")
    fun start(): Result<String> {
        if (listener != null) {
            return Result.success(currentFile?.absolutePath.orEmpty())
        }
        lastFilePath = null
        val fineGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        val coarseGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        if (!fineGranted && !coarseGranted) {
            return Result.failure(SecurityException("permission de localisation absente"))
        }
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return Result.failure(IllegalStateException("service de localisation indisponible"))
        val provider = when {
            manager.isProviderEnabled(LocationManager.GPS_PROVIDER) ->
                LocationManager.GPS_PROVIDER
            manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) ->
                LocationManager.NETWORK_PROVIDER
            else -> return Result.failure(IllegalStateException("GPS désactivé"))
        }
        return runCatching {
            val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                ?: context.filesDir
            val directory = File(baseDir, "obd_capture").apply { mkdirs() }
            val stamp = fileNameFormatter.format(
                Instant.ofEpochMilli(timeProvider()).atZone(ZoneId.systemDefault()),
            )
            val file = File(directory, "${stamp}_ContinueGps.gpx")
            val newListener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    synchronized(points) {
                        points += ObdCaptureGpsPoint(
                            timestampMillis = location.time.takeIf { it > 0L }
                                ?: timeProvider(),
                            latitude = location.latitude,
                            longitude = location.longitude,
                            altitudeM = if (location.hasAltitude()) location.altitude else null,
                            speedMps = if (location.hasSpeed()) location.speed.toDouble() else null,
                        )
                    }
                }

                override fun onProviderEnabled(provider: String) = Unit

                override fun onProviderDisabled(provider: String) = Unit
            }
            synchronized(points) { points.clear() }
            manager.requestLocationUpdates(
                provider,
                MIN_INTERVAL_MS,
                0f,
                newListener,
                Looper.getMainLooper(),
            )
            val lastKnown = runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
            if (lastKnown != null) {
                val ageMs = (SystemClock.elapsedRealtimeNanos() -
                    lastKnown.elapsedRealtimeNanos) / 1_000_000L
                if (ageMs in 0..MAX_INITIAL_AGE_MS) {
                    newListener.onLocationChanged(lastKnown)
                }
            }
            locationManager = manager
            listener = newListener
            currentFile = file
            file.absolutePath
        }
    }

    /** Arrête la capture et écrit le GPX ; `null` si aucun point n'a été reçu. */
    fun stop(): String? {
        val activeListener = listener ?: return null
        val manager = locationManager
        listener = null
        locationManager = null
        if (manager != null) {
            runCatching { manager.removeUpdates(activeListener) }
        }
        val file = currentFile
        currentFile = null
        val captured = synchronized(points) { points.toList() }
        if (file == null || captured.isEmpty()) return null
        return runCatching {
            file.parentFile?.mkdirs()
            file.writeText(ObdCaptureGpx.build(captured), Charsets.UTF_8)
            lastFilePath = file.absolutePath
            file.absolutePath
        }.getOrNull()
    }

    companion object {
        private const val MIN_INTERVAL_MS = 1_000L
        private const val MAX_INITIAL_AGE_MS = 30_000L
        private val fileNameFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")
    }
}
