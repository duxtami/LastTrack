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
        it to parkingDistanceMeters(it.latitude, it.longitude, incoming.latitude, incoming.longitude)
    }.filter { it.second <= 15.0 }.minByOrNull { it.second }?.first
    val prior = nearby ?: existing.firstOrNull {
        fromMap && it.id.startsWith("lasttrack-current-parking-") && it.category == PlaceCategory.PARKING
    }
    return when {
        prior == null -> incoming.copy(isReminderActive = true)
        fromMap -> prior.copy(
            latitude = incoming.latitude,
            longitude = incoming.longitude,
            isReminderActive = true,
            reminderNote = incoming.reminderNote,
            showOnMap = true,
            createdAt = incoming.createdAt,
        )
        else -> incoming.copy(
            id = prior.id,
            createdAt = prior.createdAt,
            isReminderActive = true,
            description = incoming.description ?: prior.description,
            imagePath = incoming.imagePath ?: prior.imagePath,
            iconKey = incoming.iconKey ?: prior.iconKey,
            iconColor = incoming.iconColor ?: prior.iconColor,
        )
    }
}

private fun parkingDistanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val dLat = Math.toRadians(lat2 - lat1)
    var rawDLon = lon2 - lon1
    while (rawDLon > 180.0) rawDLon -= 360.0
    while (rawDLon < -180.0) rawDLon += 360.0
    val dLon = Math.toRadians(rawDLon)
    val rLat1 = Math.toRadians(lat1)
    val rLat2 = Math.toRadians(lat2)
    val sinLat = kotlin.math.sin(dLat / 2.0)
    val sinLon = kotlin.math.sin(dLon / 2.0)
    val a = (sinLat * sinLat + kotlin.math.cos(rLat1) * kotlin.math.cos(rLat2) * sinLon * sinLon).coerceIn(0.0, 1.0)
    return 12_742_017.6 * kotlin.math.asin(kotlin.math.sqrt(a))
}

fun SavedPlace.parkingWaypoint() = GeoWaypoint(latitude, longitude, "Parked Bike", reminderNote ?: description ?: name)
