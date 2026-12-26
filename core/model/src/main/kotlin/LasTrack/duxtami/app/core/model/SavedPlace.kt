package LasTrack.duxtami.app.core.model

enum class PlaceCategory(val displayName: String) {
    PARKING("Bike / Parking"),
    FAVORITE("Favorite"),
    WORK("Work"),
    HOME("Home"),
    SCENIC("Scenic Point"),
    FOOD("Food & Cafe"),
    FUEL("Fuel Station"),
    CAMPING("Camping"),
    CUSTOM("Other");

    companion object {
        fun fromString(name: String?): PlaceCategory {
            return entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: CUSTOM
        }
    }
}

data class SavedPlace(
    val id: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val category: PlaceCategory = PlaceCategory.CUSTOM,
    val customLabel: String? = null,
    val description: String? = null,
    val imagePath: String? = null,
    val isReminderActive: Boolean = false,
    val reminderNote: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val iconKey: String? = null,
    val showOnMap: Boolean = true,
    val iconColor: Int? = null,
) {
    val displayCategory: String
        get() = if (!customLabel.isNullOrBlank()) customLabel else category.displayName
}

/** Reuse a nearby parking record, preserving all user media and custom fields. */
fun parkingUpdate(incoming: SavedPlace, existing: List<SavedPlace>, fromMap: Boolean): SavedPlace {
    require(incoming.category == PlaceCategory.PARKING)
    val nearby = existing.filter { it.category == PlaceCategory.PARKING }.map {
        val dy = (it.latitude - incoming.latitude) * 111_320
        val dx = (it.longitude - incoming.longitude) * 111_320 * kotlin.math.cos(Math.toRadians(incoming.latitude))
        it to kotlin.math.hypot(dx, dy)
    }.filter { it.second <= 15 }.minByOrNull { it.second }?.first
    val prior = nearby ?: existing.firstOrNull {
        fromMap && it.id.startsWith("lasttrack-current-parking-") && it.category == PlaceCategory.PARKING &&
            it.name == "Parked Bike"
    }
    return when {
        prior == null -> incoming.copy(isReminderActive = true)
        fromMap -> prior.copy(latitude = incoming.latitude, longitude = incoming.longitude,
            isReminderActive = true, reminderNote = incoming.reminderNote, showOnMap = true)
        else -> incoming.copy(id = prior.id, createdAt = prior.createdAt, isReminderActive = true,
            description = incoming.description ?: prior.description, imagePath = incoming.imagePath ?: prior.imagePath,
            iconKey = incoming.iconKey ?: prior.iconKey, iconColor = incoming.iconColor ?: prior.iconColor)
    }
}

fun SavedPlace.parkingWaypoint() = GeoWaypoint(latitude, longitude, "Parked Bike", reminderNote ?: description ?: name)
