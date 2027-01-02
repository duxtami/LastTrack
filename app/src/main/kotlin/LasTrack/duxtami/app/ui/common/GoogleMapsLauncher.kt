package LasTrack.duxtami.app.ui.common

import LasTrack.duxtami.app.core.model.RouteGeometry
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import java.util.Locale
import kotlin.math.abs

object GoogleMapsLauncher {
    /** Pure formatter: decimal degrees (6 places). */
    fun formatDecimal(latitude: Double, longitude: Double): String =
        String.format(Locale.US, "%.6f, %.6f", latitude, longitude)

    /** Pure formatter: degrees / minutes / seconds (geoshare-style). */
    fun formatDms(latitude: Double, longitude: Double): String =
        "${toDms(latitude, 'N', 'S')}, ${toDms(longitude, 'E', 'W')}"

    private fun toDms(value: Double, pos: Char, neg: Char): String {
        val dir = if (value >= 0.0) pos else neg
        val absVal = abs(value)
        val deg = absVal.toInt()
        val minFloat = (absVal - deg) * 60.0
        val min = minFloat.toInt()
        val sec = (minFloat - min) * 60.0
        return String.format(Locale.US, "%d°%02d'%04.1f\"%c", deg, min, sec, dir)
    }

    fun googleMapsUrl(latitude: Double, longitude: Double): String =
        String.format(Locale.US, "https://www.google.com/maps/search/?api=1&query=%.6f,%.6f", latitude, longitude)

    fun osmUrl(latitude: Double, longitude: Double, zoom: Int = 16): String =
        String.format(Locale.US, "https://www.openstreetmap.org/?mlat=%.6f&mlon=%.6f#map=%d/%.6f/%.6f", latitude, longitude, zoom, latitude, longitude)

    fun geoUriString(latitude: Double, longitude: Double, label: String? = null): String {
        val sanitized = label?.replace('(', ' ')?.replace(')', ' ')?.trim()?.ifEmpty { null }
        val q = if (sanitized != null) {
            String.format(Locale.US, "%.6f,%.6f(%s)", latitude, longitude, Uri.encode(sanitized))
        } else {
            String.format(Locale.US, "%.6f,%.6f", latitude, longitude)
        }
        return String.format(Locale.US, "geo:%.6f,%.6f?q=%s", latitude, longitude, q)
    }

    fun copyToClipboard(context: Context, label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
    }

    /** Opens a geo: chooser so users can pick any installed map app (OSM, Organic Maps, Google Maps, etc.). */
    fun openInOtherMapApp(context: Context, latitude: Double, longitude: Double, label: String? = null) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(geoUriString(latitude, longitude, label))).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Open location with…").apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            })
        }.onFailure {
            Toast.makeText(context, "No compatible map app found", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Opens the route directly in the official Google Maps app on the device.
     * Uses directions (origin -> destination) if available, or location search.
     */
    fun openRoute(context: Context, routeName: String, geometry: RouteGeometry?) {
        val allPoints = geometry?.segments.orEmpty().flatMap { it.points() }
        val uri = if (allPoints.isNotEmpty()) {
            val start = allPoints.first()
            val end = allPoints.last()
            if (allPoints.size > 1 && (start.latitude != end.latitude || start.longitude != end.longitude)) {
                val waypoints = geometry?.waypoints.orEmpty().take(8)
                val waypointsParam = if (waypoints.isNotEmpty()) {
                    "&waypoints=" + waypoints.joinToString("%7C") { "${it.latitude},${it.longitude}" }
                } else ""
                Uri.parse("https://www.google.com/maps/dir/?api=1&origin=${start.latitude},${start.longitude}&destination=${end.latitude},${end.longitude}$waypointsParam")
            } else {
                Uri.parse("https://www.google.com/maps/search/?api=1&query=${start.latitude},${start.longitude}")
            }
        } else {
            Uri.parse("https://www.google.com/maps/search/?api=1&query=" + Uri.encode(routeName))
        }

        launchIntent(context, uri)
    }

    /**
     * Opens specific coordinates directly in official Google Maps app.
     */
    fun openCoordinates(context: Context, latitude: Double, longitude: Double, label: String? = null) {
        val sanitizedLabel = label?.replace('(', ' ')?.replace(')', ' ')?.trim()?.ifEmpty { null }
        val query = if (sanitizedLabel != null) {
            "$latitude,$longitude(${Uri.encode(sanitizedLabel)})"
        } else {
            "$latitude,$longitude"
        }
        val uri = Uri.parse("geo:$latitude,$longitude?q=$query")
        val fallbackQuery = if (sanitizedLabel != null) {
            Uri.encode("$latitude,$longitude ($sanitizedLabel)")
        } else {
            "$latitude,$longitude"
        }
        val webFallback = Uri.parse("https://www.google.com/maps/search/?api=1&query=$fallbackQuery")
        launchIntent(context, uri, webFallback)
    }

    private fun launchIntent(context: Context, primaryUri: Uri, fallbackUri: Uri = primaryUri) {
        val mapIntent = Intent(Intent.ACTION_VIEW, primaryUri).apply {
            setPackage("com.google.android.apps.maps")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        try {
            context.startActivity(mapIntent)
        } catch (_: ActivityNotFoundException) {
            val fallbackIntent = Intent(Intent.ACTION_VIEW, fallbackUri).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            runCatching { context.startActivity(fallbackIntent) }
        }
    }
}
