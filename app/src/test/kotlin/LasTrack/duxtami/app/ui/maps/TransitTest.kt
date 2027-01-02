package LasTrack.duxtami.app.ui.maps

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.Instant

class TransitTest {
    @Test fun kolkataAndNoCoverage() {
        val feed = LocalTimetable(File("src/main/assets/transit/kolkata.zip").inputStream())
        val now = Instant.parse("2026-11-02T05:10:00Z")
        val b = feed.search("Salt Lake").first()
        val trips = feed.plan(feed.search("Behala Chowrasta").first(),b,now)
        println(trips.firstOrNull())
        assertTrue(trips.isNotEmpty())
        assertTrue(trips.all { it.changes in 0..2 && it.legs.zipWithNext().all { (a,b) -> b.start >= a.end } })
        assertTrue(feed.plan(StopPin("Ocean",0.0,0.0), b, now).isEmpty())
    }
    @Test fun berlinTimesAndPlatform() {
        val a = StopPin("Hotel",52.525,13.369)
        val b = StopPin("Museum",52.508,13.454)
        val fixture = """{"itineraries":[{"legs":[{"mode":"SUBWAY","routeShortName":"U5","headsign":"Hönow",
            "from":{"name":"Berlin Hbf","track":"2","lat":52.525,"lon":13.369,"tz":"Europe/Berlin"},
            "to":{"name":"Museumsinsel","lat":52.518,"lon":13.39,"tz":"Europe/Berlin"},
            "startTime":"2026-11-02T09:00:00Z","endTime":"2026-11-02T09:05:00Z","realTime":true}]}]}"""
        val ride = Transit.parse(fixture,a,b).single().legs.single()
        assertEquals("2",ride.platform)
        assertTrue(ride.clock(ride.start,ride.zone).startsWith("10:00"))
        assertEquals("Realtime update",ride.source)
        assertTrue(Transit.parse(fixture.replace("realTime","cancelled"),a,b).isEmpty())
        assertTrue(Transit.parse("""{"itineraries":[]}""",a,b).isEmpty())
    }
}
