package LasTrack.duxtami.app.ui.trains

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class TrainMapTest {
    private val updated = Instant.parse("2026-12-31T19:00:00Z")
    private val origin = LocalDate.of(2026, 12, 31)
    private val start = TrainCoordinates(20.0, 80.0)
    private val bend = TrainCoordinates(20.01, 80.0)
    private val end = TrainCoordinates(20.01, 80.01)
    private val track = listOf(start, bend, end)
    private val stops = listOf(
        TrainStop("AAA", "From", coordinates = start),
        TrainStop("BBB", "To", coordinates = end, arrival = TrainStopTime(expected = updated.plusSeconds(120))),
    )
    private val report = TrainReport("Express", "running", "AAA", 0, updated, start, false, stops, null, departed = true)
    private val journey = TrainJourney(TrainSearchResult("00442", "Express"), origin, stops, report, updated, null)
    private val network = parseTrainNetwork(JSONObject("""{
        "data":[["12345",8,0,0,0],["00442",8,1,20,80,90,15,1,1,"AAA",10,"BBB",10.5,72]],
        "meta":{"timestamp":"2026-12-31T19:00:00Z","observedAtMs":[0,${updated.toEpochMilli()}]}
    }"""))

    @Test fun networkMatchesObservationsByRowAndUsesIstForDeparture() {
        val train = network.trains.single()
        assertEquals("00442", train.number)
        assertEquals(origin, train.originDate)
        assertEquals(start, train.coordinates)
        assertEquals(updated, train.observedAt)
        assertEquals(train, network.nearest(20.0, 80.0, 8.0))
        assertNull(network.nearest(19.0, 79.0, 8.0))
    }

    @Test fun networkProjectionIsBoundedAndRequiresFreshMovementData() {
        val train = network.trains.single()
        val next = updated.plusSeconds(10)
        assertTrue(train.positionAt(next).longitude > start.longitude)
        assertEquals(train.positionAt(updated.plusSeconds(25)), train.positionAt(updated.plusSeconds(80)))
        assertEquals(start, train.copy(live = false).positionAt(next))
        assertEquals(start, train.copy(departed = false).positionAt(next))
        assertEquals(start, train.copy(observedAt = null).positionAt(next))
        assertEquals(start, train.positionAt(updated.plusSeconds(1801)))
    }

    @Test fun zoomedInTapSelectionFollowsTheMovingMarkerRatherThanItsPreviousStation() {
        val train = network.trains.single().copy(segmentKm = 5.0)
        val snapshot = network.copy(trains = listOf(train))
        val now = updated.plusSeconds(30)
        val displayed = train.positionAt(now)
        assertEquals(train, snapshot.nearest(displayed.latitude, displayed.longitude, 13.0, now))
        assertNull(snapshot.nearest(start.latitude, start.longitude, 13.0, now))
        assertEquals(train, snapshot.nearest(start.latitude, start.longitude, 8.0, now))
    }

    @Test fun displayedMarkerAndHitTestShareTheSameZoomPolicy() {
        val train = network.trains.single().copy(segmentKm = 5.0)
        val snapshot = network.copy(trains = listOf(train))
        val now = updated.plusSeconds(30)
        for (zoom in listOf(8.99, 9.0, 13.0)) {
            val position = train.mapPositionAt(now, animate = zoom >= 9.0)
            assertEquals(train, snapshot.nearest(position.latitude, position.longitude, zoom, now))
            if (zoom < 9.0) assertEquals(start, position) else assertTrue(position != start)
        }
    }

    @Test fun staleTrainTapSelectionReturnsToTheLastReportedMarker() {
        val train = network.trains.single().copy(segmentKm = 5.0)
        val snapshot = network.copy(trains = listOf(train))
        val estimate = train.positionAt(updated.plusSeconds(30))
        val stale = updated.plusSeconds(1801)
        assertEquals(train, snapshot.nearest(start.latitude, start.longitude, 13.0, stale))
        assertNull(snapshot.nearest(estimate.latitude, estimate.longitude, 13.0, stale))
    }

    @Test fun geoJsonKeepsRouteOrderAndRejectsOtherTrainsAndBrokenLines() {
        val payload = JSONObject("""{"type":"FeatureCollection","features":[
            {"geometry":{"type":"Point","coordinates":[80,20]}},
            {"properties":{"train_number":"00442"},"geometry":{"type":"LineString","coordinates":[[80,20],[80,20.01],[80.01,20.01]]}}
        ]}""")
        assertEquals(track, parseTrainRoute(payload, "00442"))
        assertTrue(parseTrainRoute(payload, "12841").isEmpty())
        val broken = JSONObject(payload.toString().replace("[80,20.01]", "[0,0]"))
        assertTrue(parseTrainRoute(broken, "00442").isEmpty())
    }

    @Test fun estimateFollowsTheBendAndStopsAtNextStation() {
        val motion = TrainMotion(journey, track)
        val early = motion.positionAt(updated.plusSeconds(30))!!
        val late = motion.positionAt(updated.plusSeconds(90))!!
        assertTrue(early.estimated)
        assertTrue(early.point.latitude > start.latitude)
        assertEquals(start.longitude, early.point.longitude, 0.000001)
        assertEquals(bend.latitude, late.point.latitude, 0.000001)
        assertTrue(late.point.longitude > bend.longitude)
        assertEquals(90.0, late.bearing!!, 0.00001)
        assertEquals(end, motion.positionAt(updated.plusSeconds(200))?.point)
    }

    @Test fun missingOrUntrustworthyMotionInputsNeverCreateMovement() {
        val time = updated.plusSeconds(40)
        for (invalid in listOf(report.copy(departed = false), report.copy(updatedAt = null), report.copy(status = "end"),
            report.copy(departed = null), report.copy(serviceNotice = "Diverted"))) {
            val position = TrainMotion(journey.copy(report = invalid), track).positionAt(time)!!
            assertEquals(start, position.point)
            assertFalse(position.estimated)
        }
        assertNull(TrainMotion(journey.copy(report = report.copy(status = "cancelled")), track).positionAt(time))
        assertNull(TrainMotion(journey.copy(report = null), track).positionAt(time))
        assertEquals(start, TrainMotion(journey, emptyList()).positionAt(time)?.point)
        assertEquals(start, TrainMotion(journey, track).positionAt(updated.plusSeconds(1801))?.point)
        assertEquals(start, TrainMotion(journey, track.reversed()).positionAt(time)?.point)
    }

    @Test fun stationOnlyFallbackStaysStillAndEstimatedUntilAReportedPositionArrives() {
        val stationReport = report.copy(estimated = true, stationLocationOnly = true)
        val motion = TrainMotion(journey.copy(report = stationReport), track)
        val position = motion.positionAt(updated.plusSeconds(90))!!
        assertEquals(start, position.point)
        assertTrue(position.estimated)
    }
}
