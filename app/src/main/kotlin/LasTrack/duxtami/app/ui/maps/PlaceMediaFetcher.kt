package LasTrack.duxtami.app.ui.maps

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import java.util.Locale

data class PlaceReview(
    val authorName: String,
    val rating: Double,
    val relativeTime: String? = null,
    val text: String,
)

data class PlaceRichInfo(
    val photoUrls: List<String> = emptyList(),
    val summary: String? = null,
    val rating: Double? = null,
    val userRatingCount: Int? = null,
    val priceLevel: String? = null,
    val openNow: Boolean? = null,
    val weekdayHours: List<String> = emptyList(),
    val phone: String? = null,
    val website: String? = null,
    val reviews: List<PlaceReview> = emptyList(),
    val googleMapsUri: String? = null,
    val wikipediaUrl: String? = null,
    val sourceLabel: String? = null,
    val errorBanner: String? = null,
) {
    val photoUrl: String? get() = photoUrls.firstOrNull()
}

/**
 * Fetches rich place photos, ratings, reviews, and summaries:
 * 1. Google Places API (New) when an API key is configured (official photos, ratings, reviews, hours).
 * 2. Free keyless Wikipedia + Wikimedia Commons geosearch photos as fallback (never fabricates ratings/reviews).
 */
object PlaceMediaFetcher {
    private const val USER_AGENT = "LastTrack/1.0 (Android; LasTrack.duxtami.app)"

    private val infoCache = object : LinkedHashMap<String, PlaceRichInfo>(24, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, PlaceRichInfo>?): Boolean = size > 32
    }
    private val bitmapCache = object : android.util.LruCache<String, Bitmap>(10 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    suspend fun fetchRichInfo(
        title: String,
        latitude: Double,
        longitude: Double,
        googlePlacesApiKey: String = "",
    ): PlaceRichInfo = withContext(Dispatchers.IO) {
        val hasGoogleKey = googlePlacesApiKey.isNotBlank()
        val keyTag = if (hasGoogleKey) "gp:${googlePlacesApiKey.hashCode()}" else "free"
        val cacheKey = "${keyTag}_${title.lowercase(Locale.ROOT)}_${"%.4f".format(Locale.US, latitude)}_${"%.4f".format(Locale.US, longitude)}"
        synchronized(infoCache) { infoCache[cacheKey]?.let { return@withContext it } }

        val cleanTitle = title.trim()
        val looksLikeCoords = cleanTitle.matches(Regex("^-?\\d+\\.\\d+,\\s*-?\\d+\\.\\d+$")) ||
            cleanTitle.equals("Selected location", ignoreCase = true) ||
            cleanTitle.startsWith("Dropped Pin", ignoreCase = true)

        var googleError: String? = null
        if (hasGoogleKey) {
            val (googleResult, error) = fetchGooglePlacesNew(cleanTitle, latitude, longitude, looksLikeCoords, googlePlacesApiKey.trim())
            if (googleResult != null) {
                synchronized(infoCache) { infoCache[cacheKey] = googleResult }
                return@withContext googleResult
            }
            googleError = error
        }

        // Keyless fallback: Wikipedia direct summary + nearby geosearch + Wikimedia Commons photos.
        val collectedPhotos = LinkedHashSet<String>()
        var wikiSummary: String? = null
        var wikiUrl: String? = null
        var sourceLabel: String? = null

        val direct = if (!looksLikeCoords && cleanTitle.length >= 3) {
            fetchWikipediaSummaryByTitle(cleanTitle)
        } else null

        if (direct != null) {
            direct.photoUrls.forEach(collectedPhotos::add)
            wikiSummary = direct.summary
            wikiUrl = direct.wikipediaUrl
            sourceLabel = direct.sourceLabel
        }

        if (wikiSummary == null || collectedPhotos.isEmpty()) {
            val nearbyTitles = searchWikipediaNearby(latitude, longitude, limit = 3)
            for (geoTitle in nearbyTitles) {
                val geoResult = fetchWikipediaSummaryByTitle(geoTitle) ?: continue
                geoResult.photoUrls.forEach(collectedPhotos::add)
                if (wikiSummary == null && geoResult.summary != null) {
                    wikiSummary = geoResult.summary
                    wikiUrl = geoResult.wikipediaUrl
                    sourceLabel = geoResult.sourceLabel
                }
                if (collectedPhotos.size >= 4 && wikiSummary != null) break
            }
        }

        if (collectedPhotos.size < 6) {
            val commonsPhotos = searchWikimediaCommonsPhotos(latitude, longitude, limit = 8)
            commonsPhotos.forEach {
                if (collectedPhotos.size < 8) collectedPhotos.add(it)
            }
            if (sourceLabel == null && commonsPhotos.isNotEmpty()) {
                sourceLabel = "Wikimedia Commons"
            }
        }

        val finalInfo = PlaceRichInfo(
            photoUrls = collectedPhotos.toList(),
            summary = wikiSummary,
            wikipediaUrl = wikiUrl,
            sourceLabel = sourceLabel,
            errorBanner = googleError,
        )
        synchronized(infoCache) { infoCache[cacheKey] = finalInfo }
        finalInfo
    }

    suspend fun loadBitmap(url: String): Bitmap? = withContext(Dispatchers.IO) {
        bitmapCache.get(url)?.let { return@withContext it }
        try {
            val conn = (URI(url).toURL().openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 8000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", USER_AGENT)
            }
            val bytes = try {
                if (conn.responseCode != 200) return@withContext null
                conn.inputStream.use { it.readBytes() }
            } finally {
                runCatching { conn.disconnect() }
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            val maxDim = 960
            while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
                sample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts) ?: return@withContext null
            bitmapCache.put(url, bmp)
            bmp
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchGooglePlacesNew(
        title: String,
        lat: Double,
        lon: Double,
        looksLikeCoords: Boolean,
        apiKey: String,
    ): Pair<PlaceRichInfo?, String?> {
        return try {
            val endpoint = "https://places.googleapis.com/v1/places:searchText"
            val payload = JSONObject().apply {
                put("textQuery", if (looksLikeCoords) "$lat, $lon" else title)
                put("maxResultCount", 1)
                put("languageCode", "en")
                put(
                    "locationBias",
                    JSONObject().put(
                        "circle",
                        JSONObject()
                            .put("center", JSONObject().put("latitude", lat).put("longitude", lon))
                            .put("radius", 300.0),
                    ),
                )
            }
            val fieldMask = listOf(
                "places.displayName",
                "places.formattedAddress",
                "places.rating",
                "places.userRatingCount",
                "places.priceLevel",
                "places.reviews",
                "places.photos",
                "places.editorialSummary",
                "places.regularOpeningHours",
                "places.nationalPhoneNumber",
                "places.websiteUri",
                "places.googleMapsUri",
            ).joinToString(",")

            val conn = (URI(endpoint).toURL().openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 6000
                readTimeout = 8000
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("X-Goog-Api-Key", apiKey)
                setRequestProperty("X-Goog-FieldMask", fieldMask)
            }
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }

            val code = conn.responseCode
            if (code != 200) {
                val errBody = runCatching { conn.errorStream?.bufferedReader()?.use { it.readText() } }.getOrNull().orEmpty()
                conn.disconnect()
                val msg = when (code) {
                    401, 403 -> "Google Places key rejected (HTTP $code). Check Places API (New) & key restrictions."
                    429 -> "Google Places quota limit reached (HTTP 429)."
                    else -> runCatching { JSONObject(errBody).optJSONObject("error")?.optString("message") }
                        .getOrNull()?.takeIf { it.isNotBlank() }
                        ?.let { "Google Places: $it" }
                        ?: "Google Places request failed (HTTP $code)."
                }
                return null to msg
            }

            val body = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()
            val places = JSONObject(body).optJSONArray("places") ?: return null to null
            if (places.length() == 0) return null to null
            val p = places.getJSONObject(0)

            val photos = mutableListOf<String>()
            val photosArr = p.optJSONArray("photos") ?: JSONArray()
            val encodedKey = URLEncoder.encode(apiKey, "UTF-8")
            for (i in 0 until minOf(photosArr.length(), 6)) {
                val name = photosArr.optJSONObject(i)?.optString("name")?.takeIf { it.isNotBlank() } ?: continue
                photos.add("https://places.googleapis.com/v1/$name/media?maxWidthPx=960&key=$encodedKey")
            }

            val reviews = mutableListOf<PlaceReview>()
            val reviewsArr = p.optJSONArray("reviews") ?: JSONArray()
            for (i in 0 until minOf(reviewsArr.length(), 5)) {
                val r = reviewsArr.optJSONObject(i) ?: continue
                val text = r.optJSONObject("text")?.optString("text")
                    ?.ifBlank { r.optJSONObject("originalText")?.optString("text").orEmpty() }
                    .orEmpty()
                    .trim()
                if (text.isBlank()) continue
                val author = r.optJSONObject("authorAttribution")?.optString("displayName").orEmpty().ifBlank { "Google User" }
                val rating = r.optDouble("rating", 0.0)
                val relTime = r.optString("relativePublishTimeDescription").takeIf { it.isNotBlank() }
                reviews.add(PlaceReview(authorName = author, rating = rating, relativeTime = relTime, text = text))
            }

            val openingHours = p.optJSONObject("regularOpeningHours")
            val openNow = if (openingHours != null && openingHours.has("openNow")) openingHours.optBoolean("openNow") else null
            val weekday = mutableListOf<String>()
            val wdArr = openingHours?.optJSONArray("weekdayDescriptions")
            if (wdArr != null) {
                for (i in 0 until wdArr.length()) {
                    wdArr.optString(i).takeIf { it.isNotBlank() }?.let(weekday::add)
                }
            }

            val priceLabel = when (p.optString("priceLevel")) {
                "PRICE_LEVEL_FREE" -> "Free"
                "PRICE_LEVEL_INEXPENSIVE" -> "₹"
                "PRICE_LEVEL_MODERATE" -> "₹₹"
                "PRICE_LEVEL_EXPENSIVE" -> "₹₹₹"
                "PRICE_LEVEL_VERY_EXPENSIVE" -> "₹₹₹₹"
                else -> null
            }

            PlaceRichInfo(
                photoUrls = photos,
                summary = p.optJSONObject("editorialSummary")?.optString("text")?.takeIf { it.isNotBlank() },
                rating = if (p.has("rating")) p.optDouble("rating") else null,
                userRatingCount = if (p.has("userRatingCount")) p.optInt("userRatingCount") else null,
                priceLevel = priceLabel,
                openNow = openNow,
                weekdayHours = weekday,
                phone = p.optString("nationalPhoneNumber").takeIf { it.isNotBlank() },
                website = p.optString("websiteUri").takeIf { it.isNotBlank() },
                reviews = reviews,
                googleMapsUri = p.optString("googleMapsUri").takeIf { it.isNotBlank() },
                sourceLabel = "Google Places",
            ) to null
        } catch (e: Exception) {
            null to "Google Places lookup failed: ${e.message ?: "network error"}"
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
                photoUrls = listOfNotNull(thumb),
                summary = extract,
                wikipediaUrl = pageUrl,
                sourceLabel = "Wikipedia",
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun searchWikipediaNearby(lat: Double, lon: Double, limit: Int): List<String> {
        return try {
            val url = "https://en.wikipedia.org/w/api.php?action=query&list=geosearch&gscoord=$lat|$lon&gsradius=600&gslimit=$limit&format=json"
            val conn = (URI(url).toURL().openConnection() as HttpURLConnection).apply {
                connectTimeout = 4000
                readTimeout = 4000
                setRequestProperty("User-Agent", USER_AGENT)
            }
            if (conn.responseCode != 200) {
                conn.disconnect()
                return emptyList()
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()
            val results = JSONObject(body).optJSONObject("query")?.optJSONArray("geosearch") ?: return emptyList()
            buildList {
                for (i in 0 until results.length()) {
                    results.optJSONObject(i)?.optString("title")?.takeIf { it.isNotBlank() }?.let(::add)
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun searchWikimediaCommonsPhotos(lat: Double, lon: Double, limit: Int): List<String> {
        return try {
            val url = "https://commons.wikimedia.org/w/api.php?action=query&generator=geosearch&ggscoord=$lat|$lon&ggsradius=500&ggsnamespace=6&ggslimit=$limit&prop=imageinfo&iiprop=url|mime&iiurlwidth=960&format=json"
            val conn = (URI(url).toURL().openConnection() as HttpURLConnection).apply {
                connectTimeout = 4500
                readTimeout = 5000
                setRequestProperty("User-Agent", USER_AGENT)
            }
            if (conn.responseCode != 200) {
                conn.disconnect()
                return emptyList()
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()
            val pages = JSONObject(body).optJSONObject("query")?.optJSONObject("pages") ?: return emptyList()
            val photos = mutableListOf<String>()
            val keys = pages.keys()
            while (keys.hasNext()) {
                val page = pages.optJSONObject(keys.next()) ?: continue
                val title = page.optString("title").lowercase(Locale.ROOT)
                if (title.contains("map") || title.contains("logo") || title.contains("flag") || title.contains("icon")) continue
                val info = page.optJSONArray("imageinfo")?.optJSONObject(0) ?: continue
                val mime = info.optString("mime").lowercase(Locale.ROOT)
                if (mime != "image/jpeg" && mime != "image/png") continue
                val thumbUrl = info.optString("thumburl").ifBlank { info.optString("url") }.takeIf { it.isNotBlank() } ?: continue
                photos.add(thumbUrl)
            }
            photos
        } catch (_: Exception) {
            emptyList()
        }
    }
}
