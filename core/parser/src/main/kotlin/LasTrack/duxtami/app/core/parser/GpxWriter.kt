package LasTrack.duxtami.app.core.parser

import LasTrack.duxtami.app.core.model.GeoRoute
import LasTrack.duxtami.app.core.model.GeoSegment
import LasTrack.duxtami.app.core.model.GeoWaypoint
import java.io.Writer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Streaming GPX 1.1 writer shared by live recording and reversed-route exports.
 * Keeps a single [SimpleDateFormat] per call, emits proper `<trkseg>` blocks inside one `<trk>`,
 * preserves metadata `<desc>` and waypoint `<ele>`, and strips illegal XML 1.0 control characters.
 */
object GpxWriter {
    fun writeToString(
        name: String,
        segments: List<GeoSegment>,
        waypoints: List<GeoWaypoint>,
        description: String? = null,
    ): String {
        val out = java.io.StringWriter(segments.sumOf { it.size * 96 }.coerceAtLeast(512))
        write(out, name, segments, waypoints, description)
        return out.toString()
    }

    fun write(route: GeoRoute, writer: Writer) {
        write(writer, route.name, route.segments, route.waypoints, route.metadata.description)
    }

    fun write(
        writer: Writer,
        name: String,
        segments: List<GeoSegment>,
        waypoints: List<GeoWaypoint>,
        description: String? = null,
    ) {
        val isoFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        writer.append("""<?xml version="1.0" encoding="UTF-8"?>""").append('\n')
        writer.append("""<gpx version="1.1" creator="LastTrack" xmlns="http://www.topografix.com/GPX/1/1">""").append('\n')
        writer.append("  <metadata>\n")
        writer.append("    <name>").append(escapeXml(name)).append("</name>\n")
        description?.takeIf { it.isNotBlank() }?.let {
            writer.append("    <desc>").append(escapeXml(it)).append("</desc>\n")
        }
        writer.append("  </metadata>\n")

        waypoints.forEach { wp ->
            if (!wp.latitude.isFinite() || !wp.longitude.isFinite()) return@forEach
            writer.append("""  <wpt lat="${wp.latitude}" lon="${wp.longitude}">""").append('\n')
            wp.elevation?.takeIf { it.isFinite() }?.let {
                writer.append("    <ele>").append(it.toString()).append("</ele>\n")
            }
            writer.append("    <name>").append(escapeXml(wp.name ?: "Waypoint")).append("</name>\n")
            wp.description?.takeIf { it.isNotBlank() }?.let {
                writer.append("    <desc>").append(escapeXml(it)).append("</desc>\n")
            }
            writer.append("  </wpt>\n")
        }

        if (segments.any { it.size > 0 }) {
            writer.append("  <trk>\n")
            writer.append("    <name>").append(escapeXml(name)).append("</name>\n")
            segments.forEach { seg ->
                if (seg.size <= 0) return@forEach
                writer.append("    <trkseg>\n")
                for (i in 0 until seg.size) {
                    val lat = seg.latitude(i)
                    val lon = seg.longitude(i)
                    if (!lat.isFinite() || !lon.isFinite()) continue
                    writer.append("""      <trkpt lat="$lat" lon="$lon">""").append('\n')
                    if (seg.hasElevation) {
                        val ele = seg.elevationOrNaN(i)
                        if (ele.isFinite()) {
                            writer.append("        <ele>").append(ele.toString()).append("</ele>\n")
                        }
                    }
                    if (seg.hasTimestamps) {
                        val ts = seg.timestampOrUnknown(i)
                        if (ts != GeoSegment.TIME_UNKNOWN) {
                            writer.append("        <time>").append(isoFormat.format(Date(ts))).append("</time>\n")
                        }
                    }
                    writer.append("      </trkpt>\n")
                }
                writer.append("    </trkseg>\n")
            }
            writer.append("  </trk>\n")
        }

        writer.append("</gpx>\n")
    }

    internal fun escapeXml(input: String): String = buildString(input.length) {
        for (ch in input) {
            val code = ch.code
            val valid = code == 0x09 || code == 0x0A || code == 0x0D || code in 0x20..0xD7FF || code in 0xE000..0xFFFD
            if (!valid) continue
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(ch)
            }
        }
    }
}
