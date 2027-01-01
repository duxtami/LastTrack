package LasTrack.duxtami.app.ui.maps

import org.junit.Assert.assertEquals
import org.junit.Test

class MapboxReplayMathTest {
    @Test
    fun bearingCrossesNorthWithoutTurningThroughSouth() {
        assertEquals(0.0, replayBearingTowards(359.0, 1.0, 0.5), 0.000001)
        assertEquals(0.0, replayBearingTowards(1.0, 359.0, 0.5), 0.000001)
    }

    @Test
    fun bearingAcceptsEquivalentRotations() {
        assertEquals(355.0, replayBearingTowards(720.0, -10.0, 0.5), 0.000001)
    }

    @Test
    fun interpolationNeverOvershootsItsTarget() {
        assertEquals(10.0, replayBearingTowards(10.0, 30.0, -1.0), 0.000001)
        assertEquals(30.0, replayBearingTowards(10.0, 30.0, 2.0), 0.000001)
    }

    @Test
    fun longitudeFollowsShortPathAcrossDateLine() {
        assertEquals(179.9, replayLongitudeTowards(179.8, -179.8, 0.25), 0.000001)
        assertEquals(-179.9, replayLongitudeTowards(-179.8, 179.8, 0.25), 0.000001)
        assertEquals(-180.0, replayLongitudeTowards(179.8, -179.8, 0.5), 0.000001)
    }

    @Test
    fun longitudeInterpolatesOrdinaryRoute() {
        assertEquals(15.0, replayLongitudeTowards(10.0, 30.0, 0.25), 0.000001)
    }
}
