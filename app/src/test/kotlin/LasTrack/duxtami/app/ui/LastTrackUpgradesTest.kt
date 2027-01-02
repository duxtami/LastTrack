package LasTrack.duxtami.app.ui

import LasTrack.duxtami.app.ui.common.GoogleMapsLauncher
import LasTrack.duxtami.app.ui.glass.liquidLensScaleX
import LasTrack.duxtami.app.ui.glass.liquidLensScaleY
import LasTrack.duxtami.app.ui.glass.liquidNavigationIndex
import LasTrack.duxtami.app.ui.glass.liquidNavigationRawPosition
import LasTrack.duxtami.app.ui.glass.liquidNavigationRubberBand
import LasTrack.duxtami.app.ui.glass.liquidNavigationVisualIndex
import LasTrack.duxtami.app.ui.glass.liquidSwitchAmount
import LasTrack.duxtami.app.ui.glass.liquidSwitchLift
import LasTrack.duxtami.app.ui.glass.liquidSwitchStretch
import LasTrack.duxtami.app.ui.maps.MapboxRequests
import LasTrack.duxtami.app.ui.maps.PlaceWeatherFetcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LastTrackUpgradesTest {

    @Test
    fun liquidNavigationMapsPositionsAndRtlIndices() {
        assertEquals(0f, liquidNavigationRawPosition(50f, 300f, 3), 0.001f)
        assertEquals(1f, liquidNavigationRawPosition(150f, 300f, 3), 0.001f)
        assertEquals(2f, liquidNavigationRawPosition(250f, 300f, 3), 0.001f)
        assertEquals(0, liquidNavigationIndex(0.2f, 3, isRtl = false))
        assertEquals(2, liquidNavigationIndex(0.2f, 3, isRtl = true))
        assertEquals(2f, liquidNavigationVisualIndex(0, 3, isRtl = true), 0.001f)
        assertEquals(1f, liquidNavigationVisualIndex(1, 3, isRtl = true), 0.001f)
        assertEquals(0f, liquidNavigationVisualIndex(2, 3, isRtl = true), 0.001f)
        assertTrue(liquidNavigationRubberBand(-1.0f, 3) < 0f)
        assertTrue(liquidNavigationRubberBand(-1.0f, 3) > -0.18f)
        assertTrue(liquidNavigationRubberBand(3.0f, 3) > 2f)
        assertTrue(liquidNavigationRubberBand(3.0f, 3) < 2.18f)
    }

    @Test
    fun liquidSwitchPhysicsStayBounded() {
        assertEquals(0f, liquidSwitchAmount(0f, 0f), 0.001f)
        assertEquals(1f, liquidSwitchAmount(0.5f, 0f), 0.001f)
        assertEquals(1f, liquidSwitchAmount(1f, 1f), 0.001f)
        assertTrue(liquidSwitchStretch(1f, 0f) in -0.55f..0.65f)
        assertTrue(liquidSwitchLift(0.8f, 0.2f, 0f) >= 0.99f)
        assertTrue(liquidLensScaleX(1f, 0.5f) > 1.3f)
        assertTrue(liquidLensScaleY(1f, 0.5f) > 1.3f)
    }

    @Test
    fun mapboxValidationCatchesSecretTokensAndBadStyleUris() {
        assertTrue(MapboxRequests.validToken("pk.eyJ1IjoidGVzdCIsImEiOiJhYmMifQ.xyz"))
        assertFalse(MapboxRequests.validToken("sk.secretToken12345"))
        assertNotNull(MapboxRequests.tokenIssue("sk.secretToken12345"))
        assertNotNull(MapboxRequests.tokenIssue("pk.bad token"))
        assertNull(MapboxRequests.tokenIssue("pk.eyJ1IjoidGVzdCIsImEiOiJhYmMifQ.xyz"))
        assertNull(MapboxRequests.tokenIssue(""))

        assertTrue(MapboxRequests.validStyleUri(""))
        assertTrue(MapboxRequests.validStyleUri("mapbox://styles/mapbox/outdoors-v12"))
        assertFalse(MapboxRequests.validStyleUri("https://example.com/style.json"))
        assertFalse(MapboxRequests.validStyleUri("mapbox://styles/bad uri"))
    }

    @Test
    fun geoShareFormatsDecimalDmsAndUrls() {
        assertEquals("22.572600, 88.363900", GoogleMapsLauncher.formatDecimal(22.5726, 88.3639))
        val dms = GoogleMapsLauncher.formatDms(22.5726, 88.3639)
        assertTrue(dms.contains("N") && dms.contains("E"))
        assertTrue(GoogleMapsLauncher.formatDms(-33.8688, -70.6693).contains("S"))
        assertTrue(GoogleMapsLauncher.formatDms(-33.8688, -70.6693).contains("W"))
        assertTrue(GoogleMapsLauncher.osmUrl(22.5726, 88.3639).startsWith("https://www.openstreetmap.org/"))
        assertTrue(GoogleMapsLauncher.googleMapsUrl(22.5726, 88.3639).startsWith("https://www.google.com/maps/"))
    }

    @Test
    fun weatherWmoCodesMapToReadableConditions() {
        assertEquals("Clear", PlaceWeatherFetcher.wmoCondition(0, true).first)
        assertEquals("Rain", PlaceWeatherFetcher.wmoCondition(63, true).first)
        assertEquals("Thunderstorm", PlaceWeatherFetcher.wmoCondition(95, false).first)
        assertEquals("Foggy", PlaceWeatherFetcher.wmoCondition(45, true).first)
        assertEquals("Snow", PlaceWeatherFetcher.wmoCondition(73, true).first)
    }
}
