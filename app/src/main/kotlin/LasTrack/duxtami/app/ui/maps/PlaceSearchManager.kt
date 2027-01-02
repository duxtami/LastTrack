package LasTrack.duxtami.app.ui.maps

import LasTrack.duxtami.app.core.model.PlaceCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.roundToInt

enum class PoiCategoryGroup {
    FOOD,
    SHOP,
    HEALTH,
    FUEL_TRANSIT,
    PARK_SCENIC,
    LODGING_CIVIC,
}

data class PlaceSearchResult(
    val title: String,
    val subtitle: String,
    val categoryLabel: String?,
    val latitude: Double,
    val longitude: Double,
)

data class PlaceDetails(
    val name: String,
    val address: String,
    val latitude: Double,
    val longitude: Double,
    val categoryLabel: String? = null,
    val suggestedCategory: PlaceCategory = PlaceCategory.FAVORITE,
    val phone: String? = null,
    val website: String? = null,
    val openingHours: String? = null,
    val cuisine: String? = null,
    val operatorName: String? = null,
    val wheelchair: String? = null,
    val details: String? = null,
)

data class MapPoi(
    val id: Long,
    val name: String,
    val categoryLabel: String,
    val group: PoiCategoryGroup,
    val suggestedCategory: PlaceCategory,
    val latitude: Double,
    val longitude: Double,
    val address: String? = null,
    val phone: String? = null,
    val website: String? = null,
    val openingHours: String? = null,
    val cuisine: String? = null,
    val operatorName: String? = null,
    val wheelchair: String? = null,
    val details: String? = null,
)

object PlaceSearchManager {

    private const val USER_AGENT = "LastTrack/0.5.0 (https://github.com/duxtami/LastTrack)"

    private val overpassEndpoints = listOf(
        "https://overpass-api.de/api/interpreter",
        "https://overpass.kumi.systems/api/interpreter",
        "https://maps.mail.ru/osm/tools/overpass/api/interpreter",
    )

    // Simple in-memory LRU cache keyed by quantized viewport grid so panning stays snappy
    private val poiCacheLock = Any()
    private val poiCache = object : LinkedHashMap<String, Pair<Long, List<MapPoi>>>(24, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pair<Long, List<MapPoi>>>?): Boolean = size > 24
    }

    suspend fun search(
        query: String,
        biasLat: Double? = null,
        biasLon: Double? = null,
    ): List<PlaceSearchResult> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return@withContext emptyList()

        // Primary: Photon (fast fuzzy search with optional map-center proximity bias)
        val photonResults = searchPhoton(trimmed, biasLat, biasLon)
        if (photonResults.isNotEmpty()) return@withContext photonResults

        // Fallback: Nominatim
        searchNominatim(trimmed)
    }

    private fun searchPhoton(query: String, biasLat: Double?, biasLon: Double?): List<PlaceSearchResult> {
        return try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val biasPart = if (biasLat != null && biasLon != null) "&lat=$biasLat&lon=$biasLon" else ""
            val url = "https://photon.komoot.io/api/?q=$encoded&limit=8&lang=en$biasPart"
            val conn = (URI(url).toURL().openConnection() as HttpURLConnection).apply {
                connectTimeout = 4500
                readTimeout = 4500
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/json")
            }
            val response = try {
                if (conn.responseCode != 200) return emptyList()
                conn.inputStream.bufferedReader().use { it.readText() }
            } finally {
                runCatching { conn.disconnect() }
            }

            val features = JSONObject(response).optJSONArray("features") ?: return emptyList()
            val list = mutableListOf<PlaceSearchResult>()
            for (i in 0 until features.length()) {
                val f = features.getJSONObject(i)
                val coords = f.optJSONObject("geometry")?.optJSONArray("coordinates") ?: continue
                if (coords.length() < 2) continue
                val lon = coords.optDouble(0, Double.NaN)
                val lat = coords.optDouble(1, Double.NaN)
                if (lat.isNaN() || lon.isNaN()) continue

                val props = f.optJSONObject("properties") ?: continue
                val name = props.optString("name").ifBlank {
                    listOfNotNull(
                        props.optString("street").ifBlank { null },
                        props.optString("city").ifBlank { null },
                    ).joinToString(", ")
                }
                if (name.isBlank()) continue

                val subtitleParts = listOfNotNull(
                    props.optString("street").takeIf { it.isNotBlank() && it != name },
                    props.optString("district").ifBlank { null },
                    props.optString("city").takeIf { it.isNotBlank() && it != name },
                    props.optString("state").ifBlank { null },
                    props.optString("country").ifBlank { null },
                ).distinct()

                val rawValue = props.optString("osm_value").ifBlank { props.optString("type") }
                val catLabel = rawValue.takeIf { it.isNotBlank() }?.let(::formatTagLabel)

                list.add(
                    PlaceSearchResult(
                        title = name,
                        subtitle = subtitleParts.joinToString(", ").ifBlank {
                            String.format(Locale.US, "%.4f, %.4f", lat, lon)
                        },
                        categoryLabel = catLabel,
                        latitude = lat,
                        longitude = lon,
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun searchNominatim(query: String): List<PlaceSearchResult> {
        return try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val url = "https://nominatim.openstreetmap.org/search?format=json&q=$encoded&addressdetails=1&extratags=1&limit=8"
            val conn = (URI(url).toURL().openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept-Language", "en")
            }
            val response = try {
                if (conn.responseCode != 200) return emptyList()
                conn.inputStream.bufferedReader().use { it.readText() }
            } finally {
                runCatching { conn.disconnect() }
            }

            val array = JSONArray(response)
            val list = mutableListOf<PlaceSearchResult>()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val lat = obj.optDouble("lat", Double.NaN)
                val lon = obj.optDouble("lon", Double.NaN)
                if (lat.isNaN() || lon.isNaN()) continue

                val displayName = obj.optString("display_name", "")
                val parts = displayName.split(", ")
                val title = obj.optString("name").ifBlank { parts.firstOrNull() ?: displayName }
                val subtitle = if (parts.size > 1) parts.drop(1).joinToString(", ") else displayName
                val typeTag = obj.optString("type").takeIf { it.isNotBlank() && it != "yes" }

                list.add(
                    PlaceSearchResult(
                        title = title,
                        subtitle = subtitle,
                        categoryLabel = typeTag?.let(::formatTagLabel),
                        latitude = lat,
                        longitude = lon,
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * Fetches real named POIs inside the visible map bounding box from OpenStreetMap Overpass API.
     * Adapts query density by zoom level so Places works across both regional and street zooms.
     */
    suspend fun fetchNearbyPois(
        south: Double,
        west: Double,
        north: Double,
        east: Double,
        zoom: Double = 15.0,
    ): List<MapPoi> = withContext(Dispatchers.IO) {
        val latSpan = (north - south).coerceAtLeast(0.001)
        val lonSpan = (east - west).coerceAtLeast(0.001)
        if (latSpan > 0.65 || lonSpan > 0.65) return@withContext emptyList()

        val tier = if (zoom >= 14.2) "street" else "regional"
        val cacheScale = if (tier == "street") 200 else 50
        val cacheKey = "${tier}_${(south * cacheScale).roundToInt()}_${(west * cacheScale).roundToInt()}_${(north * cacheScale).roundToInt()}_${(east * cacheScale).roundToInt()}"
        synchronized(poiCacheLock) {
            poiCache[cacheKey]?.let { (cachedAt, places) ->
                if (System.currentTimeMillis() - cachedAt < 300_000L) return@withContext places
            }
        }

        val bbox = String.format(Locale.US, "%.5f,%.5f,%.5f,%.5f", south, west, north, east)
        val query = if (tier == "street") {
            "[out:json][timeout:7];(" +
                "nwr($bbox)[name][amenity];" +
                "nwr($bbox)[name][shop];" +
                "nwr($bbox)[name][tourism];" +
                "nwr($bbox)[name][historic];" +
                "nwr($bbox)[name][leisure];" +
                "nwr($bbox)[name][healthcare];" +
                "nwr($bbox)[name][railway~\"station|halt|subway_entrance\"];" +
                "nwr($bbox)[name][place~\"suburb|neighbourhood|quarter|village|town\"];" +
                ");out center 120;"
        } else {
            "[out:json][timeout:7];(" +
                "nwr($bbox)[name][place~\"city|town|suburb|village\"];" +
                "nwr($bbox)[name][tourism~\"attraction|museum|viewpoint|theme_park\"];" +
                "nwr($bbox)[name][railway~\"station\"];" +
                "nwr($bbox)[name][aeroway=\"aerodrome\"];" +
                "nwr($bbox)[name][amenity~\"hospital|university|fuel\"];" +
                ");out center 60;"
        }

        for (endpoint in overpassEndpoints) {
            currentCoroutineContext().ensureActive()
            val parsed = queryOverpass(endpoint, query)
            currentCoroutineContext().ensureActive()
            if (parsed != null) {
                synchronized(poiCacheLock) {
                    poiCache[cacheKey] = System.currentTimeMillis() to parsed
                }
                return@withContext parsed
            }
        }
        emptyList()
    }

    suspend fun roadInfo(lat: Double, lon: Double): List<MapPoi> = withContext(Dispatchers.IO) {
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return@withContext emptyList()
        val area = "(around:900,$lat,$lon)"
        val q = """[out:json][timeout:7];(
            node$area[highway~"^(traffic_signals|bus_stop)$"];
            nwr$area[amenity~"^(parking|bus_station|ferry_terminal)$"];
            nwr$area[railway~"^(station|halt|subway_entrance)$"];
            nwr$area[amenity=police][name~"Traffic (Guard|Police)",i];
            way$area[highway][oneway~"^(yes|-1)$"];
            way$area[highway][access~"^(no|private)$"];
            way$area[highway][motorcycle=no];
            way$area[highway=construction];
        );out center 100;"""
        queryOverpass(overpassEndpoints.first(),q).orEmpty()
            .sortedBy { LasTrack.duxtami.app.core.parser.GeoMath.haversineMeters(lat,lon,it.latitude,it.longitude) }
    }

    private fun queryOverpass(endpoint: String, overpassQl: String): List<MapPoi>? {
        return try {
            val conn = (URI(endpoint).toURL().openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 5000
                readTimeout = 7000
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            }
            val body = "data=" + URLEncoder.encode(overpassQl, "UTF-8")
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }

            if (conn.responseCode != 200) {
                conn.disconnect()
                return null
            }
            val json = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()

            val elements = JSONObject(json).optJSONArray("elements") ?: return emptyList()
            val results = mutableListOf<MapPoi>()
            val seenNames = HashSet<String>()

            for (i in 0 until elements.length()) {
                val el = elements.getJSONObject(i)
                val tags = el.optJSONObject("tags") ?: continue
                val restriction = when {
                    tags.optString("highway") == "construction" -> "Construction"
                    tags.optString("motorcycle") == "no" -> "No motorcycles"
                    tags.optString("access") in setOf("private","no") -> "Restricted access"
                    tags.optString("oneway") in setOf("yes","-1") -> "One-way road"
                    tags.optString("highway") == "traffic_signals" -> "Traffic signal"
                    tags.optString("highway") == "bus_stop" -> "Bus stop"
                    tags.optString("amenity") == "parking" -> "Parking"
                    tags.optString("amenity") == "police" -> "Public traffic office"
                    else -> ""
                }
                val name = tags.optString("name:en").ifBlank { tags.optString("name") }.trim().ifBlank { restriction }
                if (name.isBlank()) continue

                val center = el.optJSONObject("center")
                val lat = center?.optDouble("lat", Double.NaN) ?: el.optDouble("lat", Double.NaN)
                val lon = center?.optDouble("lon", Double.NaN) ?: el.optDouble("lon", Double.NaN)
                if (lat.isNaN() || lon.isNaN()) continue

                // Avoid cluttering identical overlapping tags
                val dedupKey = "${name.lowercase(Locale.US)}_${(lat * 1000).roundToInt()}_${(lon * 1000).roundToInt()}"
                if (!seenNames.add(dedupKey)) continue

                val (catLabel, group, suggestedCat) = classifyOsmTags(tags)
                val addrParts = listOfNotNull(
                    tags.optString("addr:housenumber").ifBlank { null },
                    tags.optString("addr:street").ifBlank { null },
                    tags.optString("addr:suburb").ifBlank { null },
                    tags.optString("addr:city").ifBlank { null },
                )

                results.add(
                    MapPoi(
                        id = el.optLong("id", i.toLong()),
                        name = name,
                        categoryLabel = restriction.ifBlank { catLabel },
                        group = group,
                        suggestedCategory = suggestedCat,
                        latitude = lat,
                        longitude = lon,
                        address = addrParts.takeIf { it.isNotEmpty() }?.joinToString(", "),
                        phone = tags.optString("phone").ifBlank { tags.optString("contact:phone") }.ifBlank { null },
                        website = tags.optString("website").ifBlank { tags.optString("contact:website") }.ifBlank { null },
                        openingHours = tags.optString("opening_hours").ifBlank { null },
                        cuisine = tags.optString("cuisine").ifBlank { null }?.replace(';', ',')?.let(::formatTagLabel),
                        operatorName = tags.optString("brand").ifBlank { tags.optString("operator") }.ifBlank { null },
                        wheelchair = tags.optString("wheelchair").ifBlank { null },
                        details = detailLines(tags),
                    )
                )
            }
            results
        } catch (_: Exception) {
            null
        }
    }

    suspend fun reverseGeocode(latitude: Double, longitude: Double): PlaceDetails = withContext(Dispatchers.IO) {
        val fallback = PlaceDetails(
            name = String.format(Locale.US, "Dropped Pin (%.4f, %.4f)", latitude, longitude),
            address = String.format(Locale.US, "%.5f, %.5f", latitude, longitude),
            latitude = latitude,
            longitude = longitude,
        )
        try {
            val url = "https://nominatim.openstreetmap.org/reverse?format=json&lat=$latitude&lon=$longitude&zoom=18&addressdetails=1&extratags=1&namedetails=1"
            val conn = (URI(url).toURL().openConnection() as HttpURLConnection).apply {
                connectTimeout = 4500
                readTimeout = 4500
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept-Language", "en")
            }
            if (conn.responseCode != 200) {
                conn.disconnect()
                return@withContext fallback
            }
            val response = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()

            val obj = JSONObject(response)
            val displayName = obj.optString("display_name", "")
            val addr = obj.optJSONObject("address")
            val extra = obj.optJSONObject("extratags")
            val nameDetails = obj.optJSONObject("namedetails")

            val name = nameDetails?.optString("name:en")?.ifBlank { null }
                ?: obj.optString("name").ifBlank { null }
                ?: addr?.optString("amenity")?.ifBlank { null }
                ?: addr?.optString("shop")?.ifBlank { null }
                ?: addr?.optString("building")?.ifBlank { null }
                ?: addr?.optString("road")?.ifBlank { null }
                ?: addr?.optString("suburb")?.ifBlank { null }
                ?: addr?.optString("city")?.ifBlank { null }
                ?: displayName.split(", ").firstOrNull()?.ifBlank { null }
                ?: fallback.name

            val categoryKey = obj.optString("category").ifBlank { obj.optString("class") }
            val typeKey = obj.optString("type").takeIf { it.isNotBlank() && it != "yes" }
            val categoryLabel = typeKey?.let(::formatTagLabel) ?: categoryKey.takeIf { it.isNotBlank() }?.let(::formatTagLabel)
            val suggested = mapToPlaceCategory(categoryKey, typeKey.orEmpty())

            PlaceDetails(
                name = name,
                address = displayName.ifBlank { fallback.address },
                latitude = latitude,
                longitude = longitude,
                categoryLabel = categoryLabel,
                suggestedCategory = suggested,
                phone = extra?.optString("phone")?.ifBlank { null } ?: extra?.optString("contact:phone")?.ifBlank { null },
                website = extra?.optString("website")?.ifBlank { null } ?: extra?.optString("contact:website")?.ifBlank { null },
                openingHours = extra?.optString("opening_hours")?.ifBlank { null },
                cuisine = extra?.optString("cuisine")?.ifBlank { null }?.let(::formatTagLabel),
                operatorName = extra?.optString("brand")?.ifBlank { null } ?: extra?.optString("operator")?.ifBlank { null },
                wheelchair = extra?.optString("wheelchair")?.ifBlank { null },
                details = extra?.let(::detailLines),
            )
        } catch (_: Exception) {
            fallback
        }
    }

    private fun detailLines(tags: JSONObject): String? {
        val fields = listOf(
            "description" to "About", "access" to "Access", "fee" to "Entry fee",
            "internet_access" to "Internet", "outdoor_seating" to "Outdoor seating",
            "takeaway" to "Takeaway", "delivery" to "Delivery", "toilets" to "Toilets",
            "drinking_water" to "Drinking water", "capacity" to "Capacity",
            "parking" to "Parking", "payment:cash" to "Cash", "payment:credit_cards" to "Cards",
        )
        return fields.mapNotNull { (key, label) ->
            tags.optString(key).takeIf { it.isNotBlank() }?.let { "$label: ${it.replace('_', ' ')}" }
        }.joinToString("\n").ifBlank { null }
    }

    private fun classifyOsmTags(tags: JSONObject): Triple<String, PoiCategoryGroup, PlaceCategory> {
        val amenity = tags.optString("amenity")
        val shop = tags.optString("shop")
        val tourism = tags.optString("tourism")
        val historic = tags.optString("historic")
        val leisure = tags.optString("leisure")
        val healthcare = tags.optString("healthcare")
        val railway = tags.optString("railway")
        val place = tags.optString("place")

        return when {
            amenity in setOf("restaurant", "cafe", "fast_food", "bakery", "ice_cream", "food_court", "pub", "bar") ->
                Triple(formatTagLabel(amenity), PoiCategoryGroup.FOOD, PlaceCategory.FOOD)

            amenity in setOf("hospital", "clinic", "pharmacy", "doctors", "dentist") || healthcare.isNotBlank() ->
                Triple(formatTagLabel(amenity.ifBlank { healthcare }), PoiCategoryGroup.HEALTH, PlaceCategory.CUSTOM)

            amenity in setOf("fuel", "charging_station", "parking", "bicycle_parking", "bus_station") || railway.isNotBlank() ->
                Triple(
                    formatTagLabel(amenity.ifBlank { railway }),
                    PoiCategoryGroup.FUEL_TRANSIT,
                    if (amenity == "parking" || amenity == "bicycle_parking") PlaceCategory.PARKING else PlaceCategory.FUEL,
                )

            shop.isNotBlank() || amenity in setOf("marketplace", "mall") ->
                Triple(formatTagLabel(shop.ifBlank { amenity }), PoiCategoryGroup.SHOP, PlaceCategory.CUSTOM)

            leisure in setOf("park", "garden", "nature_reserve", "playground", "stadium") ||
                tourism in setOf("attraction", "viewpoint", "museum", "gallery", "zoo", "theme_park", "camp_site") ||
                historic.isNotBlank() ->
                Triple(
                    formatTagLabel(tourism.ifBlank { leisure.ifBlank { historic } }),
                    PoiCategoryGroup.PARK_SCENIC,
                    if (tourism == "camp_site") PlaceCategory.CAMPING else PlaceCategory.SCENIC,
                )

            place.isNotBlank() ->
                Triple(formatTagLabel(place), PoiCategoryGroup.PARK_SCENIC, PlaceCategory.FAVORITE)

            else -> {
                val raw = amenity.ifBlank { tourism.ifBlank { "Place" } }
                Triple(formatTagLabel(raw), PoiCategoryGroup.LODGING_CIVIC, PlaceCategory.CUSTOM)
            }
        }
    }

    private fun mapToPlaceCategory(category: String, type: String): PlaceCategory = when {
        type in setOf("restaurant", "cafe", "fast_food", "bakery", "food_court") -> PlaceCategory.FOOD
        type in setOf("fuel", "charging_station") -> PlaceCategory.FUEL
        type in setOf("parking", "bicycle_parking") -> PlaceCategory.PARKING
        type in setOf("camp_site") -> PlaceCategory.CAMPING
        category == "leisure" || category == "tourism" || type in setOf("park", "viewpoint", "attraction", "museum") -> PlaceCategory.SCENIC
        else -> PlaceCategory.FAVORITE
    }

    private fun formatTagLabel(raw: String): String =
        raw.replace('_', ' ')
            .split(' ')
            .filter { it.isNotBlank() }
            .joinToString(" ") { word ->
                word.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() }
            }
}
