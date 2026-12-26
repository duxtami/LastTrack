package LasTrack.duxtami.app.ui.maps

internal enum class MapboxFailure(val description: String) {
    NETWORK("Some Mapbox resources failed. Check your connection or style."),
    AUTH("Mapbox denied access. Check the public token and style permissions."),
    LIMIT("Mapbox rate limit reached. Wait before retrying or choose another provider."),
}

internal object MapboxRequests {
    private val status = Regex("""(?i)(?:^|http(?:/\d(?:\.\d)?)?|response(?: code)?|status(?: code)?|error|code)[\s:=]*(401|403|429)\b""")
    private val blockedUntil = mutableMapOf<Int, Long>()

    fun validToken(token: String) = token.startsWith("pk.") && token.length > 10 && token.none { it.isWhitespace() }

    fun classify(message: String): MapboxFailure {
        val code = status.find(message)?.groupValues?.get(1)
        return when {
            code == "429" || message.contains("rate limit", true) ||
                message.contains("too many requests", true) -> MapboxFailure.LIMIT
            code in listOf("401", "403") || message.contains("unauthorized", true) ||
                message.contains("forbidden", true) -> MapboxFailure.AUTH
            else -> MapboxFailure.NETWORK
        }
    }

    fun limit(token: String, now: Long): Long {
        if (remaining(token, now) == 0L) blockedUntil[token.hashCode()] = now + 60_000
        return remaining(token, now)
    }

    fun remaining(token: String, now: Long): Long =
        (((blockedUntil[token.hashCode()] ?: 0L) - now + 999) / 1000).coerceAtLeast(0)
}
