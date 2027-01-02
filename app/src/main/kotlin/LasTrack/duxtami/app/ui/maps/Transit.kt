// SPDX-License-Identifier: GPL-3.0-or-later
package LasTrack.duxtami.app.ui.maps

import LasTrack.duxtami.app.core.parser.GeoMath
import java.net.HttpURLConnection
import java.net.URI
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.json.JSONObject

internal data class StopPin(val name: String, val lat: Double, val lon: Double) {
    fun distance(other: StopPin) = GeoMath.haversineMeters(lat, lon, other.lat, other.lon).toInt()
    fun query() = String.format(Locale.US, "%.5f,%.5f", lat, lon)
}

internal data class Ride(
    val from: StopPin, val to: StopPin, val line: String, val direction: String,
    val start: Long, val end: Long, val source: String, val walk: Int = 0,
    val platform: String = "", val fare: String = "", val zone: String = "Asia/Kolkata",
    val endZone: String = zone,
) {
    fun clock(seconds: Long, tz: String) = DateTimeFormatter.ofPattern("HH:mm z", Locale.US)
        .withZone(runCatching { ZoneId.of(tz) }.getOrDefault(ZoneId.of("UTC"))).format(Instant.ofEpochSecond(seconds))
}

internal data class Trip(val legs: List<Ride>) {
    val walking = legs.sumOf { it.walk }
    val changes = (legs.count { it.line != "Walk" } - 1).coerceAtLeast(0)
    val finish = legs.last().end
    fun rank(comfort: Boolean) = finish + if (comfort) changes * 900L + walking * 2L else 0L
}

internal object Transit {
    private fun JSONObject.field(name: String) = if (isNull(name)) "" else optString(name)
    private fun JSONObject.time(name: String) = Instant.parse(getString(name)).epochSecond
    private fun JSONObject.place(fallback: StopPin): StopPin {
        val lat = optDouble("lat")
        val lon = optDouble("lon")
        require(lat in -90.0..90.0 && lon in -180.0..180.0)
        val name = field("name").takeUnless { it.isBlank() || it in setOf("START","END") } ?: fallback.name
        return StopPin(name, lat, lon)
    }
    fun parse(body: String, origin: StopPin, target: StopPin): List<Trip> {
        val data = JSONObject(body)
        require(!data.has("error"))
        val trips = data.getJSONArray("itineraries")
        return (0 until trips.length()).mapNotNull { i ->
            runCatching {
                val itinerary = trips.getJSONObject(i)
                require(!itinerary.optBoolean("cancelled"))
                val legs = itinerary.getJSONArray("legs")
                val rides = (0 until legs.length()).map { j ->
                    val leg = legs.getJSONObject(j)
                    val a = leg.getJSONObject("from")
                    val b = leg.getJSONObject("to")
                    require(listOf(leg,a,b).none { it.optBoolean("cancelled") })
                    val walk = leg.getString("mode") == "WALK"
                    val mode = if (walk) "Walk" else listOf(leg.getString("mode").replace('_',' '),
                        leg.field("routeShortName").ifBlank { leg.field("displayName") }).joinToString(" ").trim()
                    Ride(a.place(origin), b.place(target), mode, leg.field("headsign"),
                        leg.time("startTime"), leg.time("endTime"),
                        when {
                            walk -> "Estimated"
                            leg.optBoolean("realTime") -> "Realtime update"
                            else -> "Scheduled"
                        }, if (walk) leg.optInt("distance") else 0,
                        if (walk) "" else a.field("track").ifBlank { a.field("scheduledTrack") },
                        zone = a.field("tz"), endZone = b.field("tz"))
                }
                Trip(rides).takeIf { rides.any { it.line != "Walk" } }
            }.getOrNull()
        }
    }

    private var cached: Pair<String, List<Trip>>? = null
    private var last = 0L

    // Called only by the explicit online plan button. No polling or automatic retries.
    @Synchronized fun request(a: StopPin, b: StopPin, version: String): List<Trip> {
        val url = "https://api.transitous.org/api/v5/plan?fromPlace=" + a.query() +
            "&toPlace=" + b.query() + "&numItineraries=4"
        val now = System.nanoTime() / 1_000_000
        if (now - last in 0..59999 && cached?.first == url) return cached!!.second
        check(last == 0L || now - last >= 5000)
        last = now
        cached = null
        val c = URI(url).toURL().openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 7000
            c.readTimeout = 12000
            c.instanceFollowRedirects = false
            c.setRequestProperty("User-Agent", "LastTrack/" + version + " (https://github.com/duxtami/LastTrack)")
            check(c.responseCode == 200)
            return parse(c.inputStream.bufferedReader().use { it.readText() },a,b).also { cached = url to it }
        } finally { c.disconnect() }
    }
}
