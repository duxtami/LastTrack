package LasTrack.duxtami.app.ui.maps

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import java.util.Locale

data class PlaceRichInfo(
    val photoUrl: String? = null,
    val summary: String? = null,
    val wikipediaUrl: String? = null,
    val sourceLabel: String? = null,
)

/**
 * Fetches rich place photos and editorial descriptions from Wikipedia & Wikimedia Commons
 * (100% free, zero API keys required) so tapped places show Google-Maps / Vela-style cards.
 */
object PlaceMediaFetcher {
    private const val USER_AGENT = "LastTrack/1.0 (Android; LasTrack.duxtami.app)"

    private val infoCache = object : LinkedHashMap<String, PlaceRichInfo>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, PlaceRichInfo>?): Boolean = size > 48
    }
    private val bitmapCache = object : android.util.LruCache<String, Bitmap>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    suspend fun fetchRichInfo(title: String, latitude: Double, longitude: Double): PlaceRichInfo =
        withContext(Dispatchers.IO) {
            val cacheKey = "${title.lowercase(Locale.ROOT)}_${"%.4f".format(Locale.US, latitude)}_${"%.4f".format(Locale.US, longitude)}"
            synchronized(infoCache) { infoCache[cacheKey]?.let { return@withContext it } }

            // 1. Try direct Wikipedia page summary if title looks like a real place name
            val cleanTitle = title.trim()
            val looksLikeCoords = cleanTitle.matches(Regex("^-?\\d+\\.\\d+,\\s*-?\\d+\\.\\d+$")) ||
                cleanTitle.equals("Selected location", ignoreCase = true)

            var result = if (!looksLikeCoords && cleanTitle.length >= 3) {
                fetchWikipediaSummaryByTitle(cleanTitle)
            } else {
                null
            }

            // 2. Fallback: Wikipedia GeoSearch near the tapped coordinates (within 400m)
            if (result == null || (result.photoUrl == null && result.summary == null)) {
                val geoTitle = searchWikipediaNearby(latitude, longitude)
                if (geoTitle != null) {
                    val geoResult = fetchWikipediaSummaryByTitle(geoTitle)
                    if (geoResult != null) {
                        result = if (result == null) geoResult else result.copy(
                            photoUrl = result.photoUrl ?: geoResult.photoUrl,
                            summary = result.summary ?: geoResult.summary,
                            wikipediaUrl = result.wikipediaUrl ?: geoResult.wikipediaUrl,
                            sourceLabel = result.sourceLabel ?: geoResult.sourceLabel,
                        )
                    }
                }
            }

            val finalInfo = result ?: PlaceRichInfo()
            synchronized(infoCache) { infoCache[cacheKey] = finalInfo }
            finalInfo
        }

    suspend fun loadBitmap(url: String): Bitmap? = withContext(Dispatchers.IO) {
        bitmapCache.get(url)?.let { return@withContext it }
        try {
            val conn = (URI(url).toURL().openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 6000
                setRequestProperty("User-Agent", USER_AGENT)
            }
            if (conn.responseCode != 200) {
                conn.disconnect()
                return@withContext null
            }
            val bytes = conn.inputStream.use { it.readBytes() }
            conn.disconnect()
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@withContext null
            bitmapCache.put(url, bmp)
            bmp
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchWikipediaSummaryByTitle(title: String): PlaceRichInfo? {
        return try {
            val encoded = URLEncoder.encode(title.replace(" ", "_"), "UTF-8").replace("+", "%20")
            val url = "https://en.wikipedia.org/api/rest_v1/page/summary/$encoded"
            val conn = (URI(url).toURL().openConnection() as HttpURLConnection).apply {
                connectTimeout = 4000
                readTimeout = 4000
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/json")
            }
            if (conn.responseCode != 200) {
                conn.disconnect()
                return null
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()
            val json = JSONObject(body)
            if (json.optString("type") == "disambiguation") return null
            val extract = json.optString("extract").takeIf { it.isNotBlank() }
            val thumb = json.optJSONObject("thumbnail")?.optString("source")?.takeIf { it.isNotBlank() }
            val pageUrl = json.optJSONObject("content_urls")?.optJSONObject("mobile")?.optString("page")?.takeIf { it.isNotBlank() }
            if (extract == null && thumb == null) return null
            PlaceRichInfo(
                photoUrl = thumb,
                summary = extract,
                wikipediaUrl = pageUrl,
                sourceLabel = "Wikipedia",
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun searchWikipediaNearby(lat: Double, lon: Double): String? {
        return try {
            val url = "https://en.wikipedia.org/w/api.php?action=query&list=geosearch&gscoord=$lat|$lon&gsradius=400&gslimit=1&format=json"
            val conn = (URI(url).toURL().openConnection() as HttpURLConnection).apply {
                connectTimeout = 4000
                readTimeout = 4000
                setRequestProperty("User-Agent", USER_AGENT)
            }
            if (conn.responseCode != 200) {
                conn.disconnect()
                return null
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()
            val results = JSONObject(body).optJSONObject("query")?.optJSONArray("geosearch") ?: return null
            if (results.length() == 0) return null
            results.getJSONObject(0).optString("title").takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }
}
