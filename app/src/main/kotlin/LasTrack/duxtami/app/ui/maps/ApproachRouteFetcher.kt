package LasTrack.duxtami.app.ui.maps

import LasTrack.duxtami.app.core.model.GeoPoint
import LasTrack.duxtami.app.core.parser.GeoMath
import LasTrack.duxtami.app.core.parser.RouteDirectionsEngine
import LasTrack.duxtami.app.core.parser.RouteTravelMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.util.Locale

/**
 * Fetches a real road-following approach path from the user's live GPS location
 * to the start of a saved/imported route via public OSRM, with graceful straight-line fallback.
 */
object ApproachRouteFetcher {
    private const val USER_AGENT = "LastTrack/1.0 (Android; LasTrack.duxtami.app)"

    suspend fun fetchApproachPath(
        origin: GeoPoint,
        routeStart: GeoPoint,
        mode: RouteTravelMode,
    ): List<GeoPoint> = withContext(Dispatchers.IO) {
        val straightDist = GeoMath.haversineMeters(
            origin.latitude, origin.longitude,
            routeStart.latitude, routeStart.longitude,
        )
        if (straightDist <= RouteDirectionsEngine.MIN_APPROACH_DISTANCE_METERS) {
            return@withContext emptyList()
        }
        val profile = mode.osrmProfile
        val url = String.format(
            Locale.US,
            "https://router.project-osrm.org/route/v1/%s/%.6f,%.6f;%.6f,%.6f?overview=full&geometries=geojson",
            profile,
            origin.longitude,
            origin.latitude,
            routeStart.longitude,
            routeStart.latitude,
        )
        val roadPoints = runCatching {
            val conn = (URI(url).toURL().openConnection() as HttpURLConnection).apply {
                connectTimeout = 4500
                readTimeout = 4500
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/json")
            }
            val body = try {
                if (conn.responseCode != 200) return@runCatching emptyList<GeoPoint>()
                conn.inputStream.bufferedReader().use { it.readText() }
            } finally {
                runCatching { conn.disconnect() }
            }
            val coords = JSONObject(body)
                .optJSONArray("routes")
                ?.optJSONObject(0)
                ?.optJSONObject("geometry")
                ?.optJSONArray("coordinates")
                ?: return@runCatching emptyList<GeoPoint>()

            buildList(coords.length() + 1) {
                for (i in 0 until coords.length()) {
                    val pair = coords.optJSONArray(i) ?: continue
                    val lon = pair.optDouble(0, Double.NaN)
                    val lat = pair.optDouble(1, Double.NaN)
                    if (!lat.isNaN() && !lon.isNaN()) add(GeoPoint(lat, lon))
                }
            }
        }.getOrDefault(emptyList())

        if (roadPoints.size >= 2) {
            roadPoints
        } else {
            // Offline / unreachable fallback: direct line from live location -> route start
            listOf(origin, routeStart)
        }
    }
}
