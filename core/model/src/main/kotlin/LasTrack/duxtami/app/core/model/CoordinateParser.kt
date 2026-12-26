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
    private val dms = Regex("""(\d{1,2})[°\s]+(\d{1,2})['\s]+(\d{1,2}(?:\.\d+)?)["\s]*([NSns])[,\s]+(\d{1,3})[°\s]+(\d{1,2})['\s]+(\d{1,2}(?:\.\d+)?)["\s]*([EWew])""")

    private fun trusted(uri: URI): Boolean {
        if (uri.scheme != "https" || uri.rawAuthority != uri.host || uri.host == null) return false
        val path = uri.rawPath ?: return false
        val mapsPath = path == "/maps" || path.startsWith("/maps/")
        return when (uri.host) {
            "maps.app.goo.gl" -> path.length > 1
            "goo.gl" -> path.startsWith("/maps/")
            "maps.google.com" -> mapsPath || path == "/" || path.isEmpty()
            "google.com", "www.google.com", "www.google.co.in", "google.co.in" -> mapsPath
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

    private fun parameters(raw: String?, name: String?): ParsedCoordinates? {
        val choices = raw.orEmpty().split('&').filter {
            it.substringBefore('=') in listOf("q", "query", "daddr", "destination", "ll", "center")
        }
        val target = choices.filterNot { it.startsWith("ll=") || it.startsWith("center=") }.ifEmpty { choices }
        val value = target.singleOrNull()?.substringAfter('=') ?: return null
        return pair.matchEntire(decode(value).trim())?.point(name)
    }

    private fun fromMap(uri: URI, hint: String?, allowCamera: Boolean): ParsedCoordinates? {
        val path = decode(uri.rawPath)
        if (path.startsWith("/maps/dir/")) return null
        val label = path.substringAfter("/place/", "").substringBefore('/').ifBlank { null }
        val name = label?.takeUnless { pair.matches(it) } ?: hint
        val pins = pin.findAll(path + "?" + decode(uri.rawQuery.orEmpty())).take(2).toList()
        if (pins.isNotEmpty()) return pins.singleOrNull()?.point(name)
        // ll/center are often viewport hints accompanying a named place or an opaque place ID.
        val params = uri.rawQuery.orEmpty().split('&')
        val hasTarget = params.any { it.startsWith("query=") || it.startsWith("q=") }
        if (hasTarget || (label == null && params.none { it.startsWith("cid=") || it.startsWith("ftid=") })) {
            parameters(uri.rawQuery, name)?.let { return it }
        }
        if (uri.rawQuery.orEmpty().split('&').any { it.startsWith("q=") || it.startsWith("query=") }) return null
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
                val link = links.singleOrNull()?.value ?: return null
                val hint = text.replace(link, "").trim().lineSequence().firstOrNull()
                var uri = URI(link)
                val visited = mutableSetOf<URI>()
                repeat(5) { hop ->
                    if (!trusted(uri) || !visited.add(uri)) return null
                    fromMap(uri, hint, allowCamera)?.let { return it }
                    if (uri.host !in setOf("maps.app.goo.gl", "goo.gl")) {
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
                val query = text.substringAfter('?', "")
                if (query.isNotEmpty()) return parameters(query, null)
                return pair.matchEntire(decode(text.substringAfter(':').substringBefore(';')))?.point(null)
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
                val connection = uri.toURL().openConnection() as HttpURLConnection
                try {
                    connection.instanceFollowRedirects = false
                    connection.connectTimeout = 3500
                    connection.readTimeout = 3500
                    connection.setRequestProperty("User-Agent", "LastTrack/Android")
                    if (connection.responseCode in listOf(301, 302, 303, 307, 308))
                        connection.getHeaderField("Location") else null
                } finally {
                    connection.disconnect()
                }
            }
        }
}
