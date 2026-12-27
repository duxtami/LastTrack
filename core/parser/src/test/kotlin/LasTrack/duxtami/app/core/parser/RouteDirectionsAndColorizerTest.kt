package LasTrack.duxtami.app.core.parser

import LasTrack.duxtami.app.core.model.AppPreferences
import LasTrack.duxtami.app.core.model.GeoSegment
import LasTrack.duxtami.app.core.model.GeoSegmentBuilder
import LasTrack.duxtami.app.core.model.GeoWaypoint
import LasTrack.duxtami.app.core.model.MapProviderId
import LasTrack.duxtami.app.core.model.RouteColorMode
import LasTrack.duxtami.app.core.model.RouteGeometry
import LasTrack.duxtami.app.core.model.SegmentKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteDirectionsAndColorizerTest {

    private fun buildLShapedRoute(): RouteGeometry {
        val builder = GeoSegmentBuilder(10)
        // Walk ~111m North along lon 77.2090
        builder.add(28.6100, 77.2090, 210.0, 1000L)
        builder.add(28.6105, 77.2090, 215.0, 20000L)
        builder.add(28.6110, 77.2090, 220.0, 40000L)
        // Sharp 90° RIGHT turn -> East along lat 28.6110
        builder.add(28.6110, 77.2096, 225.0, 60000L)
        builder.add(28.6110, 77.2102, 232.0, 80000L)
        return RouteGeometry(
            segments = listOf(builder.build("Test L Route", SegmentKind.TRACK)),
            waypoints = listOf(GeoWaypoint(28.6110, 77.2096, "Water Stop", null)),
        )
    }

    @Test fun segmentReversedFlipsCoordinatesAndKeepsDuration() {
        val seg = buildLShapedRoute().segments.first()
        val rev = seg.reversed()
        assertEquals(seg.size, rev.size)
        assertEquals(seg.latitude(0), rev.latitude(rev.size - 1), 1e-9)
        assertEquals(seg.longitude(0), rev.longitude(rev.size - 1), 1e-9)
        assertEquals(seg.latitude(seg.size - 1), rev.latitude(0), 1e-9)
        assertEquals(seg.elevationOrNaN(0), rev.elevationOrNaN(rev.size - 1), 1e-9)
        assertTrue(rev.timestampOrUnknown(0) < rev.timestampOrUnknown(rev.size - 1))
        val origDur = seg.timestampOrUnknown(seg.size - 1) - seg.timestampOrUnknown(0)
        val revDur = rev.timestampOrUnknown(rev.size - 1) - rev.timestampOrUnknown(0)
        assertEquals(origDur, revDur)
    }

    @Test fun directionsDetectsExactRightTurnAndArrive() {
        val plan = RouteDirectionsEngine.buildPlan(buildLShapedRoute())
        assertTrue(plan.steps.isNotEmpty())
        assertEquals(TurnManeuver.DEPART, plan.steps.first().maneuver)
        assertEquals(TurnManeuver.ARRIVE, plan.steps.last().maneuver)
        assertTrue(plan.steps.any { it.maneuver == TurnManeuver.TURN_RIGHT || it.maneuver == TurnManeuver.SHARP_RIGHT })
        assertTrue(plan.steps.any { it.maneuver == TurnManeuver.WAYPOINT && it.instruction.contains("Water Stop") })
        assertTrue(plan.totalDistanceMeters > 180.0)
    }

    @Test fun reversedDirectionsFlipsTurnLeft() {
        val orig = buildLShapedRoute()
        val flipped = RouteGeometry(orig.segments.reversed().map { it.reversed() }, orig.waypoints.reversed())
        val plan = RouteDirectionsEngine.buildPlan(flipped)
        assertTrue(plan.steps.any { it.maneuver == TurnManeuver.TURN_LEFT || it.maneuver == TurnManeuver.SHARP_LEFT })
    }

    @Test fun snapToRouteTracksOnRouteAndOffRoute() {
        val plan = RouteDirectionsEngine.buildPlan(buildLShapedRoute())
        val onRoute = RouteDirectionsEngine.snapToRoute(28.6105, 77.20902, plan)
        assertNotNull(onRoute)
        assertFalse(onRoute!!.isOffRoute)
        assertTrue(onRoute.progressFraction in 0.1f..0.6f)

        val offRoute = RouteDirectionsEngine.snapToRoute(28.6105, 77.2115, plan)
        assertNotNull(offRoute)
        assertTrue(offRoute!!.isOffRoute)
        assertTrue(offRoute.offRouteDistanceMeters > RouteDirectionsEngine.OFF_ROUTE_THRESHOLD_METERS)
    }

    @Test fun colorizerSupportsAllModes() {
        val geom = buildLShapedRoute()
        RouteColorMode.entries.forEach { mode ->
            val runs = RouteColorizer.colorize(geom, mode, 0xFF1E88E5.toInt())
            assertTrue("Expected non-empty colored runs for $mode", runs.isNotEmpty())
            val legend = RouteColorizer.legendFor(mode, 0xFF1E88E5.toInt())
            assertTrue(legend.gradientArgb.size >= 2)
        }
    }

    @Test fun perProviderBasemapsPersistIndependently() {
        val prefs = AppPreferences()
            .withProviderBasemap(MapProviderId.GOOGLE_MAPS, "google_dark")
            .withProviderBasemap(MapProviderId.OPEN_STREET_MAP, "osm_satellite")
            .withSelectedProvider(MapProviderId.OPEN_STREET_MAP)

        assertEquals(MapProviderId.OPEN_STREET_MAP, prefs.mapProvider)
        assertEquals("osm_satellite", prefs.basemapId)
        assertEquals("google_dark", prefs.basemapFor(MapProviderId.GOOGLE_MAPS))
        assertEquals("osm_satellite", prefs.basemapFor(MapProviderId.OPEN_STREET_MAP))
    }

    @Test fun legacyParkingPinAndNoteSurviveSavingAndReopening() {
        val geometry = buildLShapedRoute()
        val parking = GeoWaypoint(28.611, 77.209, "Parked Bike", "B2")
        val bytes = java.io.ByteArrayOutputStream()
        RouteBinaryCodec.write(bytes, geometry.segments, geometry.waypoints + parking)
        val restored = RouteBinaryCodec.read(bytes.toByteArray().inputStream())
        assertEquals(geometry.waypoints + parking, restored.waypoints)
    }

    @Test fun snapToRouteSupportsHysteresisArrivalAndEtaModes() {
        val plan = RouteDirectionsEngine.buildPlan(buildLShapedRoute())
        assertTrue(plan.totalElevationGainMeters > 15.0)
        assertTrue(plan.estimateTotalDurationSeconds(RouteTravelMode.WALK) > plan.estimateTotalDurationSeconds(RouteTravelMode.CYCLE))
        assertTrue(plan.estimateTotalDurationSeconds(RouteTravelMode.CYCLE) > plan.estimateTotalDurationSeconds(RouteTravelMode.DRIVE))
        assertTrue(plan.estimateTotalDurationSeconds(RouteTravelMode.DRIVE) > plan.estimateTotalDurationSeconds(RouteTravelMode.BIKE))

        val startProgress = RouteDirectionsEngine.snapToRoute(28.6100, 77.2090, plan)!!
        assertFalse(startProgress.hasArrived)
        assertFalse(startProgress.isOffRoute)

        // Near destination -> arrived
        val endProgress = RouteDirectionsEngine.snapToRoute(
            userLat = 28.6110,
            userLon = 77.2102,
            plan = plan,
            previousPointIndex = plan.points.lastIndex - 2,
            userBearingDegrees = 90.0,
            wasOffRoute = false,
        )!!
        assertTrue(endProgress.hasArrived)
        assertEquals(0L, endProgress.estimateRemainingSeconds(RouteTravelMode.BIKE))

        // Hysteresis keeps off-route sticky at 35m (between 30m ON_ROUTE_HYSTERESIS_METERS and 45m OFF_ROUTE_THRESHOLD_METERS)
        val midOff = RouteDirectionsEngine.snapToRoute(
            userLat = 28.6105,
            userLon = 77.20936, // ~35m east of vertical leg
            plan = plan,
            previousPointIndex = 1,
            userBearingDegrees = 0.0,
            wasOffRoute = true,
        )!!
        assertTrue(midOff.isOffRoute)
        val midOn = RouteDirectionsEngine.snapToRoute(
            userLat = 28.6105,
            userLon = 77.20936,
            plan = plan,
            previousPointIndex = 1,
            userBearingDegrees = 0.0,
            wasOffRoute = false,
        )!!
        assertFalse(midOn.isOffRoute)
    }

    @Test fun directionsWithLiveOriginStartsFromUserLocationAndJoinsRouteStart() {
        val origin = LasTrack.duxtami.app.core.model.GeoPoint(28.6050, 77.2090)
        val plan = RouteDirectionsEngine.buildPlan(buildLShapedRoute(), userOrigin = origin)
        assertTrue(plan.hasApproachLeg)
        assertTrue(plan.approachDistanceMeters > 400.0)
        assertTrue(plan.totalDistanceMeters > plan.routeDistanceMeters + 400.0)
        assertEquals(TurnManeuver.DEPART, plan.steps.first().maneuver)
        assertTrue(plan.steps.first().isApproach)
        assertTrue(plan.steps.any { it.instruction.startsWith("Start route") })
        assertEquals(TurnManeuver.ARRIVE, plan.steps.last().maneuver)
    }
}
