package LasTrack.duxtami.app.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class CoordinateParserTest {
    @Test fun encodedGoogleTargetsCannotFallBackToCameraCoordinates() {
        assertNull(CoordinateParser.parse("https://maps.google.com/maps/@28.5,77.1,15z?%71=Cafe"))
        val parsed = CoordinateParser.parse("https://maps.google.com/maps/@28.5,77.1,15z?%71=28.6,77.2")!!
        assertEquals(28.6, parsed.latitude, 0.00001)
        assertEquals(77.2, parsed.longitude, 0.00001)
    }

    @Test fun choosesPlaceCoordinatesOverCameraCenter() {
        val parsed = CoordinateParser.parse("https://www.google.com/maps/place/Test/@28.5,77.1,15z/data=!3d28.6129!4d77.2295")!!
        assertEquals(28.6129, parsed.latitude, 0.00001)
        assertEquals(77.2295, parsed.longitude, 0.00001)
    }

    @Test fun parsesEncodedQueriesAndGeoSearch() {
        val encoded = CoordinateParser.parse("https://www.google.com/maps?query=28.6129%2C%2077.2295")!!
        assertEquals(28.6129, encoded.latitude, 0.00001)
        val geo = CoordinateParser.parse("geo:0,0?q=28.6129,77.2295(India+Gate)")!!
        assertEquals(28.6129, geo.latitude, 0.00001)
        assertEquals(77.2295, geo.longitude, 0.00001)
    }

    @Test
    fun parsesDecimalPairWithComma() {
        val parsed = CoordinateParser.parse("28.6139, 77.2090")
        assertNotNull(parsed)
        assertEquals(28.6139, parsed!!.latitude, 0.0001)
        assertEquals(77.2090, parsed.longitude, 0.0001)
    }

    @Test
    fun parsesDecimalPairWithSpace() {
        val parsed = CoordinateParser.parse("-33.8688 151.2093")
        assertNotNull(parsed)
        assertEquals(-33.8688, parsed!!.latitude, 0.0001)
        assertEquals(151.2093, parsed.longitude, 0.0001)
    }

    @Test
    fun parsesGoogleMapsUrlWithAt() {
        val url = "https://www.google.com/maps/place/India+Gate/@28.612912,77.2295097,17z/data=!3m1!4b1"
        val parsed = CoordinateParser.parse(url)
        assertNotNull(parsed)
        assertEquals(28.612912, parsed!!.latitude, 0.0001)
        assertEquals(77.2295097, parsed.longitude, 0.0001)
        assertEquals("India Gate", parsed.suggestedName)
    }

    @Test
    fun parsesGoogleMapsQueryUrl() {
        val url = "https://maps.google.com/?q=19.0760,72.8777"
        val parsed = CoordinateParser.parse(url)
        assertNotNull(parsed)
        assertEquals(19.0760, parsed!!.latitude, 0.0001)
        assertEquals(72.8777, parsed.longitude, 0.0001)
    }

    @Test
    fun parsesGeoUri() {
        val uri = "geo:37.7749,-122.4194"
        val parsed = CoordinateParser.parse(uri)
        assertNotNull(parsed)
        assertEquals(37.7749, parsed!!.latitude, 0.0001)
        assertEquals(-122.4194, parsed.longitude, 0.0001)
    }

    @Test
    fun parsesDmsCoordinates() {
        val dms = "28°36'50.0\"N 77°12'32.4\"E"
        val parsed = CoordinateParser.parse(dms)
        assertNotNull(parsed)
        assertEquals(28.61388, parsed!!.latitude, 0.001)
        assertEquals(77.20900, parsed.longitude, 0.001)
    }

    @Test
    fun parsesSharedGoogleMapsText() {
        val shared = "Check out India Gate https://www.google.com/maps/place/India+Gate/@28.612912,77.2295097,17z"
        val parsed = CoordinateParser.parse(shared)
        assertNotNull(parsed)
        assertEquals(28.612912, parsed!!.latitude, 0.0001)
        assertEquals(77.2295097, parsed.longitude, 0.0001)
        assertEquals("India Gate", parsed.suggestedName)
    }

    @Test
    fun parsesGoogleMaps3d4dUrl() {
        val url = "https://www.google.com/maps/place/Taj+Mahal/data=!4m2!3m1!1s0x0:0x0!8m2!3d27.1751448!4d78.0421422"
        val parsed = CoordinateParser.parse(url)
        assertNotNull(parsed)
        assertEquals(27.1751448, parsed!!.latitude, 0.0001)
        assertEquals(78.0421422, parsed.longitude, 0.0001)
        assertEquals("Taj Mahal", parsed.suggestedName)
    }

    @Test
    fun parsesGoogleMapsDestinationUrl() {
        val url = "https://www.google.com/maps?daddr=28.6129,77.2295"
        val parsed = CoordinateParser.parse(url)
        assertNotNull(parsed)
        assertEquals(28.6129, parsed!!.latitude, 0.0001)
        assertEquals(77.2295, parsed.longitude, 0.0001)
    }

    @Test fun shortLinkResolvesOnlyTrustedRedirects() {
        val short = "https://maps.app.goo.gl/xyz"
        val parsed = CoordinateParser.resolve("The park\n$short") {
            "https://google.com/maps/place/City+Park/@20,20,16z/data=!3d28.7!4d77.1"
        }!!
        assertEquals("City Park", parsed.suggestedName)
        assertEquals(28.7, parsed.latitude, 0.0001)
        for (unsafe in listOf("http://maps.google.com", "https://maps.google.com.evil.org",
            "https://maps.google.com@localhost", "https://maps.google.com:8443", "//127.0.0.1/")) {
            var calls = 0
            assertEquals(null, CoordinateParser.resolve(short) { calls++; unsafe })
            assertEquals(1, calls)
        }
        assertEquals(null, CoordinateParser.resolve(short) { throw java.io.IOException() })
        assertEquals(null, CoordinateParser.resolve(short) { short })
    }

    @Test fun rejectsAmbiguousTargetsAndNamesWithoutPins() {
        for (text in listOf("geo:0,0?q=Cafe", "geo:91,22", "https://google.com/maps/dir/1,2/3,4",
            "https://google.com/maps/place/Shop/@1,2,15z", "https://google.com/maps?q=%zz",
            "https://google.com/maps?q=1,2&query=3,4", "https://example.org/?q=1,2", "1,2 or 3,4")) {
            assertEquals(text, null, CoordinateParser.resolve(text) { null })
        }
        assertEquals("India Gate", CoordinateParser.parse("geo:0,0?q=28.6,77.2(India+Gate)")?.suggestedName)
    }

    @Test fun shortShareWithAddressAndOpaqueIdOffersSearchWithoutInventingAPin() {
        var query: String? = null
        var calls = 0
        val result = CoordinateParser.resolve("https://maps.app.goo.gl/test", onPlaceQuery = { query = it }) {
            calls++
            "https://www.google.com/maps/place/City+Museum,+Main+St/data=!4m2!3m1!1s0x11:0x22?ll=1,2"
        }
        assertEquals(null, result)
        assertEquals(1, calls)
        assertEquals("City Museum, Main St", query)
    }

    @Test fun resolvesRegionalGoogleMapsAndGcoLinks() {
        val uk = CoordinateParser.resolve("https://g.co/maps/abc123") {
            "https://www.google.co.uk/maps/place/Test/@51.5,-0.1,16z/data=!3d51.5007!4d-0.1246"
        }!!
        assertEquals(51.5007, uk.latitude, 0.0001)
        assertEquals(-0.1246, uk.longitude, 0.0001)
        val india = CoordinateParser.parse("https://maps.google.co.in/?q=22.48039,88.34567")!!
        assertEquals(22.48039, india.latitude, 0.0001)
        assertEquals(88.34567, india.longitude, 0.0001)
    }

    @Test fun appleMapsCoordinatesAndDestinationsImportWithoutNetwork() {
        val place = CoordinateParser.resolve(
            "https://maps.apple.com/place?coordinate=28.6129%2C77.2295&name=India+Gate&ll=1,2",
        ) { throw AssertionError("Offline Apple Maps links must not request redirects") }!!
        assertEquals(28.6129, place.latitude, 0.00001)
        assertEquals(77.2295, place.longitude, 0.00001)
        assertEquals("India Gate", place.suggestedName)
        val destination = CoordinateParser.parse("https://maps.apple.com/?saddr=Current+Location&daddr=19.0760,72.8777&ll=1,2")!!
        assertEquals(19.0760, destination.latitude, 0.00001)
        assertEquals(72.8777, destination.longitude, 0.00001)
        val query = CoordinateParser.parse("https://maps.apple.com/?q=28.6,77.2&ll=1,2")!!
        assertEquals(28.6, query.latitude, 0.00001)
        assertEquals(77.2, query.longitude, 0.00001)
        assertNotNull(CoordinateParser.parse("https://maps.apple.com/?ll=28.6,77.2"))
    }

    @Test fun openStreetMapMarkerWinsOverViewportAndPlainViewportImportsOffline() {
        val marked = CoordinateParser.resolve("https://www.openstreetmap.org/?mlat=28.6129&mlon=77.2295#map=15/1/2") {
            throw AssertionError("Offline OpenStreetMap links must not request redirects")
        }!!
        assertEquals(28.6129, marked.latitude, 0.00001)
        assertEquals(77.2295, marked.longitude, 0.00001)
        val viewport = CoordinateParser.resolve("https://openstreetmap.org/#map=12/-33.8688/151.2093") {
            throw AssertionError("Offline OpenStreetMap links must not request redirects")
        }!!
        assertEquals(-33.8688, viewport.latitude, 0.00001)
        assertEquals(151.2093, viewport.longitude, 0.00001)
    }

    @Test fun externalMapImportRejectsAmbiguousTargetsAndSpoofedHosts() {
        for (input in listOf(
            "http://maps.apple.com/?ll=1,2",
            "https://maps.apple.com.evil.org/?ll=1,2",
            "https://maps.apple.com@localhost/?ll=1,2",
            "https://maps.apple.com:8443/?ll=1,2",
            "https://maps.apple.com/?ll=1,2&ll=3,4",
            "https://maps.apple.com/?daddr=Cafe&ll=1,2",
            "https://maps.apple.com/?q=Cafe&ll=1,2",
            "https://maps.apple.com/?auid=12345&ll=1,2",
            "https://maps.apple.com/place?coordinate=91,2&ll=1,2",
            "https://openstreetmap.org/?mlat=1#map=15/3/4",
            "https://openstreetmap.org/?mlat=1&mlat=2&mlon=3#map=15/3/4",
            "https://openstreetmap.org/?mlat=NaN&mlon=2",
            "https://openstreetmap.org/?mlat=1&mlon=181",
            "https://openstreetmap.org/?query=Cafe#map=15/1/2",
            "https://openstreetmap.org/directions?route=1,2;3,4#map=15/1/2",
            "https://openstreetmap.org/node/123#map=15/1/2",
            "https://openstreetmap.org.evil.org/?mlat=1&mlon=2",
        )) {
            assertEquals(input, null, CoordinateParser.resolve(input) { throw AssertionError("Unexpected request") })
        }
    }

    @Test fun geoCoordinatesRetainTheirPinWithZoomAndUncertaintyParameters() {
        val point = CoordinateParser.parse("geo:28.6129,77.2295;u=12?z=17")!!
        assertEquals(28.6129, point.latitude, 0.00001)
        assertEquals(77.2295, point.longitude, 0.00001)
        assertEquals(point, CoordinateParser.parse("geo:28.6129,77.2295?z=17"))
        assertEquals(null, CoordinateParser.parse("geo:0,0?q=Cafe&z=17"))
        assertEquals(null, CoordinateParser.parse("geo:1,2?q=3,4&q=5,6"))
        assertEquals(null, CoordinateParser.parse("geo:91,2?z=17"))
    }

    @Test fun encodedGeoTargetNamesNeverFallBackToThePlaceholderCoordinates() {
        val point = CoordinateParser.parse("geo:0,0?%71=28.6%2C77.2")!!
        assertEquals(28.6, point.latitude, 0.00001)
        assertEquals(77.2, point.longitude, 0.00001)
        assertEquals(null, CoordinateParser.parse("geo:0,0?%71=Cafe"))
        assertEquals(null, CoordinateParser.parse("geo:0,0?%71=28.6,77.2&q=19.1,72.8"))
        assertEquals(null, CoordinateParser.parse("geo:0,0?%71=28.6,77.2&%71=19.1,72.8"))
        assertEquals(null, CoordinateParser.parse("geo:0,0?%71=91,77.2"))
    }
}
