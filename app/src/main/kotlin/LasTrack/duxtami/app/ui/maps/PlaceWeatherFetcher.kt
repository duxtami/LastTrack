package LasTrack.duxtami.app.ui.maps

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.util.Locale
import kotlin.math.roundToInt

data class PlaceWeather(
    val temperatureC: Double,
    val windSpeedKmh: Double,
    val weatherCode: Int,
    val conditionLabel: String,
    val symbol: String,
    val isDay: Boolean,
    val precipitationProbPercent: Int? = null,
)

/**
 * Lightweight, zero-API-key current weather fetcher backed by Open-Meteo (inspired by
 * starred weather projects Weathernaut / expressive-weather). Uses a 15-minute LRU cache
 * and short timeouts so place sheets remain instantaneous and never fail loudly offline.
 */
object PlaceWeatherFetcher {
    private const val CACHE_TTL_MS = 15 * 60_000L
    private const val USER_AGENT = "LastTrack/1.0 (Android; LasTrack.duxtami.app)"

    private val lock = Any()
    private val cache = object : LinkedHashMap<String, Pair<Long, PlaceWeather>>(24, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pair<Long, PlaceWeather>>?): Boolean = size > 24
    }

    internal fun wmoCondition(code: Int, isDay: Boolean = true): Pair<String, String> = when (code) {
        0 -> "Clear" to if (isDay) "☀" else "☾"
        1 -> "Mostly clear" to if (isDay) "🌤" else "☾"
        2 -> "Partly cloudy" to "⛅"
        3 -> "Cloudy" to "☁"
        45, 48 -> "Foggy" to "🌫"
        51, 53, 55, 56, 57 -> "Drizzle" to "🌦"
        61, 63, 65, 66, 67 -> "Rain" to "🌧"
        71, 73, 75, 77 -> "Snow" to "❄"
        80, 81, 82 -> "Showers" to "🌦"
        85, 86 -> "Snow showers" to "🌨"
        95, 96, 99 -> "Thunderstorm" to "⛈"
        else -> "Weather" to "☁"
    }

    suspend fun fetchCurrent(latitude: Double, longitude: Double): PlaceWeather? = withContext(Dispatchers.IO) {
        if (!latitude.isFinite() || !longitude.isFinite() ||
            latitude !in -90.0..90.0 || longitude !in -180.0..180.0
        ) return@withContext null

        val key = "${(latitude * 20).roundToInt()}_${(longitude * 20).roundToInt()}"
        val now = System.currentTimeMillis()
        synchronized(lock) {
            cache[key]?.let { (ts, value) ->
                if (now - ts < CACHE_TTL_MS) return@withContext value
            }
        }

        val url = String.format(
            Locale.US,
            "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f&current=temperature_2m,wind_speed_10m,weather_code,is_day&hourly=precipitation_probability&forecast_hours=1&timezone=auto",
            latitude,
            longitude,
        )
        runCatching {
            val conn = (URI(url).toURL().openConnection() as HttpURLConnection).apply {
                connectTimeout = 4000
                readTimeout = 4000
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/json")
            }
            val body = try {
                if (conn.responseCode != 200) return@runCatching null
                conn.inputStream.bufferedReader().use { it.readText() }
            } finally {
                runCatching { conn.disconnect() }
            }

            val root = JSONObject(body)
            val current = root.optJSONObject("current") ?: return@runCatching null
            val temp = current.optDouble("temperature_2m", Double.NaN)
            val wind = current.optDouble("wind_speed_10m", Double.NaN)
            if (temp.isNaN() || wind.isNaN()) return@runCatching null
            val code = current.optInt("weather_code", -1)
            val isDay = current.optInt("is_day", 1) == 1
            val rainProb = root.optJSONObject("hourly")
                ?.optJSONArray("precipitation_probability")
                ?.takeIf { it.length() > 0 && !it.isNull(0) }
                ?.optInt(0)

            val (label, symbol) = wmoCondition(code, isDay)
            PlaceWeather(
                temperatureC = temp,
                windSpeedKmh = wind,
                weatherCode = code,
                conditionLabel = label,
                symbol = symbol,
                isDay = isDay,
                precipitationProbPercent = rainProb,
            ).also { parsed ->
                synchronized(lock) { cache[key] = now to parsed }
            }
        }.getOrNull()
    }
}
