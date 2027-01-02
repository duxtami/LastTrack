package LasTrack.duxtami.app.ui.trains

import LasTrack.duxtami.app.core.model.GeoPoint
import org.junit.Assert.*
import org.junit.Test

class OnboardProgressTest {
    @Test fun localFixMustBeRecentAccurateAndNearDestination() {
        val a = TrainStop("AA","A",coordinates=TrainCoordinates(22.5,88.31))
        val b = TrainStop("BB","B",coordinates=TrainCoordinates(22.5,88.33))
        val fix = GeoPoint(22.5,88.32,timestamp=10000)
        assertEquals(0.5,stationProgress(listOf(a,b),fix)!!.fraction,0.001)
        assertNull(stationProgress(listOf(a,b),fix.copy(latitude=23.5)))
        assertFalse(nearStation(fix,5f,11000,b))
        val close = fix.copy(longitude=88.329)
        assertTrue(nearStation(close,5f,11000,b))
        assertFalse(nearStation(close,5f,22000,b))
        assertFalse(nearStation(close,42f,11000,b))
        assertFalse(nearStation(close,5f,11000,b.copy(cancelled = true)))
    }
}
