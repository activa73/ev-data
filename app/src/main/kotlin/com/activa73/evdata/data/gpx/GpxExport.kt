package com.activa73.evdata.data.gpx

import java.time.Instant
import java.util.Locale

data class GpxPoint(
    val timestampMillis: Long,
    val latitude: Double,
    val longitude: Double,
    val altitudeM: Double? = null,
    val speedMps: Double? = null,
)

/** Génère une trace GPX 1.1 commune aux captures OBD et aux trajets. */
object GpxExport {
    fun build(points: List<GpxPoint>, trackName: String): String = buildString {
        appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        appendLine(
            """<gpx version="1.1" creator="EV Data" """ +
                """xmlns="http://www.topografix.com/GPX/1/1">""",
        )
        appendLine("  <trk>")
        appendLine("    <name>${escapeXml(trackName)}</name>")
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

    private fun escapeXml(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
}
