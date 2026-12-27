package LasTrack.duxtami.app.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SavedPlaceParkingTest {
    @Test
    fun parkingUpdateReusesRenamedCurrentParkingAndRefreshesTimestamp() {
        val old = SavedPlace(
            id = "lasttrack-current-parking-123",
            name = "My Royal Enfield",
            latitude = 28.6139,
            longitude = 77.2090,
            category = PlaceCategory.PARKING,
            isReminderActive = false,
            createdAt = 1_000L,
            imagePath = "/files/bike.jpg",
        )
        val incoming = SavedPlace(
            id = "lasttrack-current-parking-456",
            name = "Parked Bike",
            latitude = 28.6200,
            longitude = 77.2100,
            category = PlaceCategory.PARKING,
            reminderNote = "Near Gate 2",
            createdAt = 9_999L,
        )

        val updated = parkingUpdate(incoming, listOf(old), fromMap = true)
        assertEquals(old.id, updated.id)
        assertEquals("My Royal Enfield", updated.name)
        assertEquals("/files/bike.jpg", updated.imagePath)
        assertEquals(9_999L, updated.createdAt)
        assertTrue(updated.isReminderActive)
        assertTrue(updated.showOnMap)
    }

    @Test
    fun parkingUpdateMatchesNearbyAcrossAntimeridian() {
        val old = SavedPlace(
            id = "p1",
            name = "West side",
            latitude = 0.0,
            longitude = 179.99998,
            category = PlaceCategory.PARKING,
            createdAt = 500L,
        )
        val incoming = SavedPlace(
            id = "p2",
            name = "East side",
            latitude = 0.0,
            longitude = -179.99998,
            category = PlaceCategory.PARKING,
            createdAt = 1_000L,
        )
        val updated = parkingUpdate(incoming, listOf(old), fromMap = true)
        assertEquals("p1", updated.id)
    }
}
