package LasTrack.duxtami.app.ui.maps

internal enum class MapboxFailure(val description: String) {
    NETWORK("Some Mapbox resources failed. Check your connection or style."),
    RENDERER("The map renderer could not start. Restart the map to try a compatible display mode."),
    AUTH("Mapbox denied access. Check the public token and style permissions."),
    LIMIT("Mapbox rate limit reached. Your map selection is unchanged."),
}

internal object MapboxRequests {
    private val status = Regex("""(?i)(?:^|http(?:/\d(?:\.\d)?)?|response(?: code)?|status(?: code)?|error|code)[\s:=]*(401|403|429)\b""")
    private val styleUri = Regex("mapbox://styles/[A-Za-z0-9_-]+/[A-Za-z0-9_-]+")
    private val blockedUntil = mutableMapOf<String, Long>()

    fun validToken(token: String) = token.startsWith("pk.") && token.length > 10 && token.none { it.isWhitespace() }

    fun validStyleUri(uri: String) = validStyle(uri)

    fun tokenIssue(token: String): String? {
        val trimmed = token.trim()
        return when {
            trimmed.isEmpty() -> null
            trimmed.startsWith("sk.") -> "Use a public token starting with pk., not a secret sk. token."
            !trimmed.startsWith("pk.") -> "Public Mapbox tokens always start with pk."
            trimmed.any { it.isWhitespace() } -> "Token must not contain spaces or line breaks."
            trimmed.length <= 10 -> "Token looks incomplete."
            else -> null
        }
    }
    fun validStyle(style: String) = style.isBlank() || styleUri.matches(style.trim())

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

    @Synchronized
    fun limit(token: String, now: Long): Long {
        blockedUntil.entries.removeAll { it.value <= now }
        if (remaining(token, now) == 0L) blockedUntil[token] = now + 60_000
        return remaining(token, now)
    }

    @Synchronized
    fun remaining(token: String, now: Long): Long {
        val deadline = blockedUntil[token] ?: return 0L
        if (deadline <= now) {
            blockedUntil.remove(token)
            return 0L
        }
        return (deadline - now + 999) / 1000
    }
}
