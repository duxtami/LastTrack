package LasTrack.duxtami.app.ui.maps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MapboxRequestsTest {
    @Test fun credentialHashCollisionsDoNotShareRateLimits() {
        val first = "pk.mapbox-collision-Aa"
        val second = "pk.mapbox-collision-BB"
        assertEquals(first.hashCode(), second.hashCode())
        assertEquals(60L, MapboxRequests.limit(first, 100_000L))
        assertEquals(0L, MapboxRequests.remaining(second, 100_000L))
        assertEquals(0L, MapboxRequests.remaining(first, 160_000L))
    }

    @Test fun repeatedRateLimitsDoNotExtendTheExistingCooldown() {
        val token = "pk.cooldown-regression"
        assertEquals(60L, MapboxRequests.limit(token, 200_000L))
        assertEquals(1L, MapboxRequests.limit(token, 259_999L))
        assertEquals(0L, MapboxRequests.remaining(token, 260_000L))
        assertEquals(60L, MapboxRequests.limit(token, 260_000L))
        assertEquals(0L, MapboxRequests.remaining(token, 320_000L))
    }

    @Test fun studioStylesRequireBothOwnerAndPublishedStyle() {
        assertTrue(MapboxRequests.validStyle(""))
        assertTrue(MapboxRequests.validStyle(" mapbox://styles/my-account/style_123 "))
        assertFalse(MapboxRequests.validStyle("mapbox://styles/"))
        assertFalse(MapboxRequests.validStyle("mapbox://styles/account"))
        assertFalse(MapboxRequests.validStyleUri("mapbox://styles/account"))
        assertTrue(MapboxRequests.validStyleUri("mapbox://styles/my-account/style_123"))
        assertFalse(MapboxRequests.validStyle("mapbox://styles/account/style/extra"))
        assertFalse(MapboxRequests.validStyle("https://example.com/style.json"))
    }

    @Test fun privateAndWhitespaceTokensAreRejected() {
        assertTrue(MapboxRequests.validToken("pk.public-token-value"))
        assertFalse(MapboxRequests.validToken("sk.private-token-value"))
        assertFalse(MapboxRequests.validToken("pk.public token"))
        assertFalse(MapboxRequests.validToken("pk."))
    }

    @Test fun tileCoordinatesAreNotMistakenForHttpFailures() {
        assertEquals(MapboxFailure.NETWORK, MapboxRequests.classify("Tile 12/401/429 unavailable"))
        assertEquals(MapboxFailure.AUTH, MapboxRequests.classify("HTTP/2 403 Forbidden"))
        assertEquals(MapboxFailure.LIMIT, MapboxRequests.classify("response code: 429"))
    }
}
