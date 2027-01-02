package LasTrack.duxtami.app.core.model

import java.net.HttpURLConnection
import java.net.URI
import java.net.URLDecoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object CoordinateParser {

    data class ParsedCoordinates(
        val latitude: Double,
        val longitude: Double,
        val suggestedName: String? = null,
    )

    private const val NUMBER = """-?\d{1,3}(?:\.\d+)?"""
    private val pair = Regex("""($NUMBER)(?:\s*,\s*|\s+)($NUMBER)(?:\s*\(([^()]+)\))?""")
    private val pin = Regex("""!3d($NUMBER)!4d($NUMBER)(?=[!/?&#]|$)""")
    private val camera = Regex("""/@($NUMBER),($NUMBER)(?=[,/]|$)""")
    private val url = Regex("""https?://[^\s<>"]+""", RegexOption.IGNORE_CASE)
    private val coordinateParameterNames = setOf("q", "query", "daddr", "destination", "ll", "center")
    private val dms = Regex("""(\d{1,2})[°\s]+(\d{1,2})['\s]+(\d{1,2}(?:\.\d+)?)["\s]*([NSns])[,\s]+(\d{1,3})[°\s]+(\d{1,2})['\s]+(\d{1,2}(?:\.\d+)?)["\s]*([EWew])""")

    private val googleMapsHostRegex = Regex("""^(?:(?:www|maps)\.)?google\.(?:com|co\.[a-z]{2}|com\.[a-z]{2}|[a-z]{2,3})$""")
    private val htmlRedirectRegex = Regex(
        """(?:<meta[^>]+http-equiv=["']?refresh["']?[^>]+url=([^"'>\s]+)|<link[^>]+rel=["']canonical["'][^>]+href=["']([^"']+)["']|<meta[^>]+property=["']og:url["'][^>]+content=["']([^"']+)["'])""",
        RegexOption.IGNORE_CASE,
    )

    private fun trusted(uri: URI): Boolean {
        val host = uri.host?.lowercase() ?: return false
        if (uri.scheme != "https" || uri.rawAuthority?.lowercase() != host) return false
        val path = uri.rawPath ?: return false
        val mapsPath = path == "/maps" || path.startsWith("/maps/")
        return when {
            host == "maps.app.goo.gl" -> path.length > 1
            host == "goo.gl" || host == "g.co" -> path.startsWith("/maps/")
            host.startsWith("maps.google.") && googleMapsHostRegex.matches(host) -> mapsPath || path == "/" || path.isEmpty()
            googleMapsHostRegex.matches(host) -> mapsPath
            else -> false
        }
    }

    private fun checked(lat: Double, lon: Double, name: String?): ParsedCoordinates? {
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
        return ParsedCoordinates(lat, lon, name?.trim()?.take(120)?.ifBlank { null })
    }

    private fun MatchResult.point(name: String?) = checked(
        groupValues[1].toDouble(), groupValues[2].toDouble(), groupValues.getOrNull(3)?.ifBlank { null } ?: name,
    )

    private fun decode(raw: String) = URLDecoder.decode(raw, "UTF-8")

    private fun queryParameters(raw: String?): List<Pair<String, String>> =
        raw.orEmpty().split('&').filter { it.isNotEmpty() }.map { parameter ->
            decode(parameter.substringBefore('=')) to decode(parameter.substringAfter('=', ""))
        }

    private fun offlineMap(uri: URI, hint: String?): ParsedCoordinates? {
        val host = uri.host?.lowercase() ?: return null
        if (uri.scheme != "https" || uri.rawAuthority?.lowercase() != host) return null
        val values = queryParameters(uri.rawQuery).groupBy({ it.first }, { it.second })
        fun point(value: String?, name: String? = hint): ParsedCoordinates? =
            value?.trim()?.let { pair.matchEntire(it)?.point(name) }
        return when (host) {
            "maps.apple.com" -> {
                if (uri.path !in listOf("", "/", "/place", "/directions")) return null
                val destinations = values["daddr"].orEmpty() + values["destination"].orEmpty()
                if (destinations.isNotEmpty() || uri.path == "/directions" || values.containsKey("saddr") || values.containsKey("source")) {
                    return point(destinations.singleOrNull())
                }
                if (values.containsKey("coordinate")) {
                    return point(values["coordinate"]?.singleOrNull(), values["name"]?.singleOrNull() ?: hint)
                }
                if (values.containsKey("q")) return point(values["q"]?.singleOrNull())
                if (values.containsKey("address") || values.containsKey("auid") || values.containsKey("place-id")) return null
                point(values["ll"]?.singleOrNull())
            }
            "openstreetmap.org", "www.openstreetmap.org" -> {
                if (uri.path !in listOf("", "/")) return null
                if (values.containsKey("mlat") || values.containsKey("mlon")) {
                    val latitude = values["mlat"]?.singleOrNull()?.toDoubleOrNull() ?: return null
                    val longitude = values["mlon"]?.singleOrNull()?.toDoubleOrNull() ?: return null
                    return checked(latitude, longitude, hint)
                }
                if (values.containsKey("query") || values.containsKey("route")) return null
                val viewport = Regex("""map=\d+(?:\.\d+)?/($NUMBER)/($NUMBER)""").matchEntire(uri.rawFragment.orEmpty()) ?: return null
                viewport.point(hint)
            }
            else -> null
        }
    }

    private fun parameters(values: List<Pair<String, String>>, name: String?): ParsedCoordinates? {
        val choices = values.filter { it.first in coordinateParameterNames }
        val target = choices.filterNot { it.first == "ll" || it.first == "center" }.ifEmpty { choices }
        val value = target.singleOrNull()?.second ?: return null
        return pair.matchEntire(value.trim())?.point(name)
    }

    private fun fromMap(uri: URI, hint: String?, allowCamera: Boolean): ParsedCoordinates? {
        val path = decode(uri.rawPath)
        if (path.startsWith("/maps/dir/")) return null
        val label = path.substringAfter("/place/", "").substringBefore('/').ifBlank { null }
        val name = label?.takeUnless { pair.matches(it) } ?: hint
        val pins = pin.findAll(path + "?" + decode(uri.rawQuery.orEmpty())).take(2).toList()
        if (pins.isNotEmpty()) return pins.singleOrNull()?.point(name)
        // ll/center are often viewport hints accompanying a named place or an opaque place ID.
        val params = queryParameters(uri.rawQuery)
        val hasTarget = params.any { it.first == "query" || it.first == "q" }
        if (hasTarget || (label == null && params.none { it.first == "cid" || it.first == "ftid" })) {
            parameters(params, name)?.let { return it }
        }
        if (hasTarget) return null
        label?.let { pair.matchEntire(it)?.let { match -> return match.point(hint) } }
        // A named place's camera can be some distance from the actual POI.
        if (!allowCamera && (label != null || path.contains("/search/"))) return null
        return camera.find(path)?.point(name)
    }

    fun parse(input: String): ParsedCoordinates? = resolve(input, true) { null }

    private fun placeQuery(uri: URI): String? {
        val path = decode(uri.rawPath)
        if (path.startsWith("/maps/dir/")) return null
        val label = path.substringAfter("/place/", "").substringBefore('/')
        val query = uri.rawQuery.orEmpty().split('&').singleOrNull {
            it.startsWith("q=") || it.startsWith("query=")
        }?.substringAfter('=')?.let(::decode)
        return label.ifBlank { query.orEmpty() }.trim().takeIf {
            it.length in 2..240 && it.any(Char::isLetter) && !pair.matches(it) &&
                !it.contains("://") && !it.startsWith("place_id:") && !it.startsWith("loc:")
        }
    }

    internal fun resolve(
        input: String, allowCamera: Boolean = false, onPlaceQuery: (String) -> Unit = {},
        redirect: (URI) -> String?,
    ): ParsedCoordinates? {
        val text = input.trim()
        if (text.isEmpty() || text.length > 8192) return null
        try {
            val links = url.findAll(text).take(2).toList()
            if (links.isNotEmpty()) {
                val link = links.singleOrNull()?.value?.trimEnd('.', ',', ';', ')', ']') ?: return null
                val hint = text.replace(link, "").trim().lineSequence().firstOrNull()
                var uri = URI(link)
                offlineMap(uri, hint)?.let { return it }
                val visited = mutableSetOf<URI>()
                repeat(5) { hop ->
                    if (!trusted(uri) || !visited.add(uri)) return null
                    fromMap(uri, hint, allowCamera)?.let { return it }
                    if (uri.host?.lowercase() !in setOf("maps.app.goo.gl", "goo.gl", "g.co")) {
                        placeQuery(uri)?.let(onPlaceQuery)
                        return null
                    }
                    if (hop == 4) return null
                    val location = redirect(uri) ?: return null
                    if (location.length > 8192) return null
                    uri = uri.resolve(location)
                }
                return null
            }
            if (text.startsWith("geo:", true)) {
                val query = queryParameters(text.substringAfter('?', ""))
                if (query.isNotEmpty()) {
                    parameters(query, null)?.let { return it }
                    if (query.any { it.first in coordinateParameterNames }) return null
                }
                return pair.matchEntire(decode(text.substringAfter(':').substringBefore('?').substringBefore(';')))?.point(null)
            }
            pair.matchEntire(text)?.let { return it.point(null) }
            val fields = dms.matchEntire(text)?.groupValues ?: return null
            if (listOf(2, 3, 6, 7).any { fields[it].toDouble() >= 60 }) return null
            fun degrees(i: Int, negative: String): Double {
                val value = fields[i].toDouble() + fields[i+1].toDouble()/60 + fields[i+2].toDouble()/3600
                return if (fields[i+3].equals(negative, true)) -value else value
            }
            return checked(degrees(1, "S"), degrees(5, "W"), null)
        } catch (_: Exception) {
            return null
        }
    }

    /** Only request headers from allowlisted HTTPS map hosts. Validate every redirect before opening it. */
    suspend fun resolveAndParse(input: String, onPlaceQuery: (String) -> Unit = {}): ParsedCoordinates? =
        withContext(Dispatchers.IO) {
            resolve(input, onPlaceQuery = onPlaceQuery) { uri ->
                val connection = runCatching { uri.toURL().openConnection() as HttpURLConnection }.getOrNull()
                    ?: return@resolve null
                try {
                    connection.instanceFollowRedirects = false
                    connection.connectTimeout = 5000
                    connection.readTimeout = 5000
                    connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) LastTrack/1.0")
                    val code = connection.responseCode
                    if (code in listOf(301, 302, 303, 307, 308)) {
                        connection.getHeaderField("Location")
                    } else if (code == 200) {
                        val html = connection.inputStream.bufferedReader().use { r ->
                            val buf = CharArray(16_384)
                            val n = r.read(buf)
                            if (n > 0) String(buf, 0, n) else ""
                        }
                        htmlRedirectRegex.find(html)?.let { m ->
                            (m.groupValues[1].ifBlank { m.groupValues[2].ifBlank { m.groupValues[3] } })
                                .replace("&amp;", "&")
                                .takeIf { it.isNotBlank() }
                        }
                    } else null
                } catch (_: Exception) {
                    null
                } finally {
                    runCatching { connection.disconnect() }
                }
            }
        }
}
