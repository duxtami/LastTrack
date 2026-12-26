package LasTrack.duxtami.app.core.model

import org.junit.Assert.*
import org.junit.Test

class RouteArrowsTest {
    @Test fun shortRetraceGetsTwoOpposingLanes() {
        val arrows = RouteArrows(0.0, 0.0, 36000.0, 500.0)
        val a = GeoPoint(0.0, 0.0)
        val b = GeoPoint(0.0, 0.84)
        arrows.add(sequenceOf(a, a, b, a))
        val result = arrows.result()
        assertEquals(2, result.size)
        assertEquals(90.0, result[0].bearing, 0.01)
        assertEquals(270.0, result[1].bearing, 0.01)
        assertTrue(result[0].latitude < 0 && result[1].latitude > 0)
    }

    @Test fun longSparseEdgesInterpolateAndReverseWithoutBridgingGaps() {
        fun arrows(scale: Double) = RouteArrows(0.0, 0.0, scale, 1500.0).apply {
            add(sequenceOf(GeoPoint(0.0, 5.0), GeoPoint(0.0, 0.0)))
            add(sequenceOf(GeoPoint(5.0, 5.0)))
        }.result()
        assertTrue(arrows(72000.0).size > arrows(36000.0).size)
        assertTrue(arrows(36000.0).all { it.bearing == 270.0 && it.longitude in 0.0..5.0 })
    }

    @Test fun parkingReusesNearbyPlaceAndPreservesExistingFields() {
        val old = SavedPlace("old", "Garage", 28.0, 77.0, PlaceCategory.PARKING, imagePath = "photo")
        val incoming = old.copy(id = "new", name = "Parked Bike", latitude = 28.00001,
            imagePath = null, reminderNote = "B2")
        val updated = parkingUpdate(incoming, listOf(old), true)
        assertEquals(old.id, updated.id)
        assertEquals(old.imagePath, updated.imagePath)
        assertEquals("B2", updated.parkingWaypoint().description)
        assertTrue(updated.isReminderActive)
        assertEquals(old.id, parkingUpdate(old.copy(id = "again"), listOf(updated), false).id)
        assertEquals("new", parkingUpdate(incoming.copy(latitude = 29.0), listOf(old), true).id)
    }
}
