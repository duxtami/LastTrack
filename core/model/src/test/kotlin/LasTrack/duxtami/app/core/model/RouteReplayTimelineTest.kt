package LasTrack.duxtami.app.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class RouteReplayTimelineTest {
    @Test fun emptyGeometryHasNoSample() {
        val timeline = timeline()
        assertEquals(0L, timeline.durationMillis)
        assertEquals(0.0, timeline.totalDistanceMeters, 0.0)
        assertFalse(timeline.hasRecordedTiming)
        assertNull(timeline.sampleAt(0L))
        assertNull(timeline.sampleAt(Long.MAX_VALUE))
    }

    @Test fun singlePointAndUntimedStationaryTrackAreFinite() {
        val point = GeoPoint(28.6, 77.2, 215.0)
        listOf(timeline(segment(point)), timeline(segment(point, point, point))).forEach { timeline ->
            assertEquals(0L, timeline.durationMillis)
            val sample = timeline.sampleAt(Long.MAX_VALUE)!!
            assertEquals(point.latitude, sample.latitude, 0.0)
            assertEquals(point.longitude, sample.longitude, 0.0)
            assertEquals(point.elevation!!, sample.elevationMeters!!, 0.0)
            assertEquals(0L, sample.elapsedMillis)
            assertEquals(1.0, sample.progress, 0.0)
            assertTrue(sample.bearing.isFinite())
        }
    }

    @Test fun fallbackUsesChosenDurationAndDistanceProportions() {
        val timeline = timeline(segment(GeoPoint(0.0, 0.0), GeoPoint(0.0, 1.0), GeoPoint(0.0, 3.0)), duration = 12_000L)
        assertFalse(timeline.hasRecordedTiming)
        assertEquals(12_000L, timeline.durationMillis)
        assertEquals(333_585.24, timeline.totalDistanceMeters, 1.0)
        val sample = timeline.sampleAt(6_000L)!!
        assertEquals(1.5, sample.longitude, 0.000001)
        assertEquals(timeline.totalDistanceMeters / 2, sample.distanceMeters, 0.000001)
        assertEquals(0.5, sample.progress, 0.0)
        assertEquals(90.0, sample.bearing, 0.000001)
    }

    @Test fun validRecordedTimestampsPreserveUnevenSpeed() {
        val timeline = timeline(segment(
            GeoPoint(0.0, 0.0, timestamp = 1_000L),
            GeoPoint(0.0, 1.0, timestamp = 2_000L),
            GeoPoint(0.0, 2.0, timestamp = 5_000L),
        ))
        assertTrue(timeline.hasRecordedTiming)
        assertEquals(4_000L, timeline.durationMillis)
        assertEquals(1.0, timeline.sampleAt(1_000L)!!.longitude, 0.000001)
        assertEquals(4.0 / 3, timeline.sampleAt(2_000L)!!.longitude, 0.000001)
        assertEquals(0.5, timeline.sampleAt(2_000L)!!.progress, 0.0)
    }

    @Test fun missingDuplicateOrDecreasingTimestampsUseFallback() {
        val endings = listOf(null, 1_000L, 999L, GeoSegment.TIME_UNKNOWN)
        endings.forEach { timestamp ->
            val timeline = timeline(segment(
                GeoPoint(0.0, 0.0, timestamp = 1_000L),
                GeoPoint(0.0, 1.0, timestamp = timestamp),
            ), duration = 7_000L)
            assertFalse(timeline.hasRecordedTiming)
            assertEquals(7_000L, timeline.durationMillis)
            assertEquals(0.5, timeline.sampleAt(3_500L)!!.longitude, 0.000001)
        }
    }

    @Test fun overflowingTimestampSpanUsesFallback() {
        val timeline = timeline(segment(
            GeoPoint(0.0, 0.0, timestamp = Long.MIN_VALUE + 1L),
            GeoPoint(0.0, 1.0, timestamp = Long.MAX_VALUE),
        ), duration = 4_000L)
        assertFalse(timeline.hasRecordedTiming)
        assertEquals(4_000L, timeline.durationMillis)
        assertEquals(0.5, timeline.sampleAt(2_000L)!!.longitude, 0.000001)
    }

    @Test fun timestampValidationIncludesEverySegmentBoundary() {
        listOf(null, 500L, 2_000L).forEach { nextTimestamp ->
            val timeline = timeline(
                segment(GeoPoint(0.0, 0.0, timestamp = 1_000L), GeoPoint(0.0, 1.0, timestamp = 2_000L)),
                segment(GeoPoint(0.0, 50.0, timestamp = nextTimestamp), GeoPoint(0.0, 51.0, timestamp = 4_000L)),
                duration = 10_000L,
            )
            assertFalse(timeline.hasRecordedTiming)
            assertEquals(10_000L, timeline.durationMillis)
            assertEquals(50.0, timeline.sampleAt(5_000L)!!.longitude, 0.000001)
        }
    }

    @Test fun segmentGapsAreExcludedFromDistanceAndNeverInterpolated() {
        val timeline = timeline(
            segment(GeoPoint(0.0, 0.0), GeoPoint(0.0, 1.0)),
            segment(),
            segment(GeoPoint(0.0, 50.0), GeoPoint(0.0, 51.0)),
            duration = 20_000L,
        )
        assertEquals(222_390.16, timeline.totalDistanceMeters, 1.0)
        assertTrue(timeline.sampleAt(9_999L)!!.longitude < 1.0)
        val boundary = timeline.sampleAt(10_000L)!!
        assertEquals(50.0, boundary.longitude, 0.000001)
        assertEquals(2, boundary.segmentIndex)
        assertEquals(50.5, timeline.sampleAt(15_000L)!!.longitude, 0.000001)
        assertEquals(0, timeline.sampleAt(5_000L)!!.segmentIndex)
    }

    @Test fun recordedGapHoldsPreviousEndpointUntilNextSegmentStarts() {
        val timeline = timeline(
            segment(GeoPoint(0.0, 0.0, timestamp = 1_000L), GeoPoint(0.0, 1.0, timestamp = 2_000L)),
            segment(GeoPoint(0.0, 50.0, timestamp = 5_000L), GeoPoint(0.0, 51.0, timestamp = 6_000L)),
        )
        assertTrue(timeline.hasRecordedTiming)
        assertEquals(5_000L, timeline.durationMillis)
        val gap = timeline.sampleAt(3_000L)!!
        assertEquals(1.0, gap.longitude, 0.0)
        assertEquals(0, gap.segmentIndex)
        assertEquals(timeline.totalDistanceMeters / 2, gap.distanceMeters, 0.000001)
        assertEquals(50.0, timeline.sampleAt(4_000L)!!.longitude, 0.0)
        assertEquals(1, timeline.sampleAt(4_000L)!!.segmentIndex)
    }

    @Test fun invalidCoordinatesSplitRunsRatherThanJoiningAcrossThem() {
        val timeline = timeline(segment(
            GeoPoint(0.0, 0.0),
            GeoPoint(Double.NaN, 4.0),
            GeoPoint(0.0, 10.0),
            GeoPoint(0.0, 11.0),
        ), duration = 8_000L)
        assertEquals(111_195.08, timeline.totalDistanceMeters, 1.0)
        assertEquals(10.25, timeline.sampleAt(2_000L)!!.longitude, 0.000001)
        assertEquals(0, timeline.sampleAt(2_000L)!!.segmentIndex)
    }

    @Test fun outOfRangeAndInfiniteCoordinatesDoNotProduceSamples() {
        val timeline = timeline(segment(
            GeoPoint(91.0, 0.0), GeoPoint(-91.0, 0.0), GeoPoint(0.0, 181.0),
            GeoPoint(0.0, -181.0), GeoPoint(Double.POSITIVE_INFINITY, 0.0),
            GeoPoint(0.0, Double.NEGATIVE_INFINITY),
        ))
        assertNull(timeline.sampleAt(0L))
        assertEquals(0L, timeline.durationMillis)
        assertEquals(0.0, timeline.totalDistanceMeters, 0.0)
    }

    @Test fun timedStationaryPointsPreserveTheirRecordedPause() {
        val timeline = timeline(segment(
            GeoPoint(28.6, 77.2, timestamp = 1_000L),
            GeoPoint(28.6, 77.2, timestamp = 11_000L),
        ))
        assertTrue(timeline.hasRecordedTiming)
        assertEquals(10_000L, timeline.durationMillis)
        val sample = timeline.sampleAt(5_000L)!!
        assertEquals(28.6, sample.latitude, 0.0)
        assertEquals(0.0, sample.distanceMeters, 0.0)
        assertEquals(0.5, sample.progress, 0.0)
        assertTrue(sample.bearing.isFinite())
    }

    @Test fun bearingInterpolationTakesShortestTurnAcrossNorth() {
        val timeline = timeline(segment(
            GeoPoint(0.0, 0.0), GeoPoint(1.0, -0.17632698), GeoPoint(2.0, 0.0),
        ), duration = 10_000L)
        for (elapsed in 0L..10_000L step 250L) {
            val bearing = timeline.sampleAt(elapsed)!!.bearing
            assertTrue("Unexpected bearing $bearing at $elapsed", bearing < 20.0 || bearing > 340.0)
            assertTrue(bearing >= 0.0 && bearing < 360.0)
        }
    }

    @Test fun antimeridianUsesShortDistanceAndWrappedLongitude() {
        val timeline = timeline(segment(GeoPoint(0.0, 179.0), GeoPoint(0.0, -179.0)), duration = 10_000L)
        assertEquals(222_390.16, timeline.totalDistanceMeters, 1.0)
        val midpoint = timeline.sampleAt(5_000L)!!
        assertEquals(180.0, abs(midpoint.longitude), 0.000001)
        assertEquals(90.0, midpoint.bearing, 0.000001)
        assertEquals(-179.0, timeline.sampleAt(10_000L)!!.longitude, 0.0)
    }

    @Test fun elevationInterpolatesOnlyAcrossKnownFiniteValues() {
        val known = timeline(segment(GeoPoint(0.0, 0.0, 100.0), GeoPoint(0.0, 1.0, 300.0)), duration = 10_000L)
        assertEquals(200.0, known.sampleAt(5_000L)!!.elevationMeters!!, 0.0)
        val incomplete = timeline(segment(
            GeoPoint(0.0, 0.0, 100.0), GeoPoint(0.0, 1.0, Double.POSITIVE_INFINITY),
        ), duration = 10_000L)
        assertEquals(100.0, incomplete.sampleAt(0L)!!.elevationMeters!!, 0.0)
        assertNull(incomplete.sampleAt(5_000L)!!.elevationMeters)
        assertNull(incomplete.sampleAt(10_000L)!!.elevationMeters)
    }

    @Test fun elapsedTimesClampToExactEndpoints() {
        val timeline = timeline(segment(GeoPoint(0.0, 0.0), GeoPoint(0.0, 1.0)), duration = 10_000L)
        val start = timeline.sampleAt(Long.MIN_VALUE)!!
        assertEquals(0L, start.elapsedMillis)
        assertEquals(0.0, start.progress, 0.0)
        assertEquals(0.0, start.longitude, 0.0)
        val finish = timeline.sampleAt(Long.MAX_VALUE)!!
        assertEquals(10_000L, finish.elapsedMillis)
        assertEquals(1.0, finish.progress, 0.0)
        assertEquals(1.0, finish.longitude, 0.0)
        assertEquals(timeline.totalDistanceMeters, finish.distanceMeters, 0.0)
    }

    @Test fun nonpositiveDisplayDurationIsSafeForMovingRoute() {
        listOf(0L, -1L, Long.MIN_VALUE).forEach { duration ->
            val timeline = timeline(segment(GeoPoint(0.0, 0.0), GeoPoint(0.0, 1.0)), duration = duration)
            assertEquals(1L, timeline.durationMillis)
            assertNotNull(timeline.sampleAt(0L))
            assertEquals(1.0, timeline.sampleAt(1L)!!.progress, 0.0)
        }
    }

    @Test fun repeatedCoordinatesKeepMovingHeadingFinite() {
        val timeline = timeline(segment(
            GeoPoint(0.0, 0.0), GeoPoint(0.0, 0.0), GeoPoint(0.0, 1.0),
            GeoPoint(0.0, 1.0), GeoPoint(0.0, 2.0), GeoPoint(0.0, 2.0),
        ), duration = 10_000L)
        for (elapsed in 0L..10_000L step 100L) {
            assertEquals(90.0, timeline.sampleAt(elapsed)!!.bearing, 0.000001)
        }
    }

    private fun timeline(vararg segments: GeoSegment, duration: Long = 30_000L): RouteReplayTimeline =
        RouteReplayTimeline(RouteGeometry(segments.toList(), emptyList()), duration)

    private fun segment(vararg points: GeoPoint): GeoSegment = GeoSegmentBuilder().apply {
        points.forEach { point ->
            add(
                latitude = point.latitude,
                longitude = point.longitude,
                elevation = point.elevation ?: Double.NaN,
                timestamp = point.timestamp ?: GeoSegment.TIME_UNKNOWN,
            )
        }
    }.build(null, SegmentKind.TRACK)
}
