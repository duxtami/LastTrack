package LasTrack.duxtami.app.core.parser

import LasTrack.duxtami.app.core.model.GeoSegmentBuilder
import LasTrack.duxtami.app.core.model.GeoWaypoint
import LasTrack.duxtami.app.core.model.SegmentKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class GpxWriterTest {
    @Test
    fun roundTripsMultipleSegmentsMetadataDescWaypointEleAndStripsControlChars() {
        val seg1 = GeoSegmentBuilder(2).apply {
            add(28.6139, 77.2090, 215.5, 1_700_000_000_000L)
            add(28.6145, 77.2100, 218.0, 1_700_000_005_000L)
        }.build(name = "Part 1", kind = SegmentKind.TRACK)
        val seg2 = GeoSegmentBuilder(2).apply {
            add(28.6200, 77.2200, 225.0, 1_700_000_100_000L)
            add(28.6210, 77.2210, 229.0, 1_700_000_105_000L)
        }.build(name = "Part 2", kind = SegmentKind.TRACK)

        val gpx = GpxWriter.writeToString(
            name = "Morning\u0007 Ride & <Cafe>",
            segments = listOf(seg1, seg2),
            waypoints = listOf(GeoWaypoint(28.6140, 77.2095, "Parked Bike", "Pillar B4", 216.0)),
            description = "Saved from test\u0000",
        )

        assertFalse(gpx.contains('\u0007'))
        assertFalse(gpx.contains('\u0000'))
        assertEquals(1, Regex("<trk>").findAll(gpx).count())
        assertEquals(2, Regex("<trkseg>").findAll(gpx).count())
        assertTrue(gpx.contains("<ele>216.0</ele>"))
        assertTrue(gpx.contains("<desc>Saved from test</desc>"))

        val parsed = gpxParser().parse(
            input = ByteArrayInputStream(gpx.toByteArray(Charsets.UTF_8)),
            sourceName = "test.gpx",
        )
        assertEquals("Morning Ride & <Cafe>", parsed.name)
        assertEquals("Saved from test", parsed.metadata.description)
        assertEquals(2, parsed.segments.size)
        assertEquals(1, parsed.waypoints.size)
        assertEquals(216.0, parsed.waypoints.first().elevation ?: 0.0, 0.01)
    }
}
