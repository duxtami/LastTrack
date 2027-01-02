package LasTrack.duxtami.app.ui.maps

import org.junit.Assert.*
import org.junit.Test

class OfflineAreaTest {
    @Test fun idAndPolygonRoundTrip() {
        val area = Area(-33.86,151.21,2,15,IndependentSatelliteSources.MAPBOX_SATELLITE)
        assertEquals(area,Area.parse(area.id))
        assertTrue(area.uri.endsWith("satellite-v9"))
        val points = area.corners()
        assertEquals(points.first(),points.last())
        assertTrue(points[0].first < area.lon && points[0].second < area.lat)
        assertTrue(points[2].first > area.lon && points[2].second > area.lat)
        assertNull(Area.parse(area.copy(zoom=22).id))
        assertNull(Area.parse(area.copy(lat=89.0).id))
        assertNull(Area.parse(area.copy(lon=179.9999).id))
        assertNull(Area.parse("another-app"))
    }
}
