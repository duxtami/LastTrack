package LasTrack.duxtami.app.core.model

import kotlinx.coroutines.flow.Flow

enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class NavBarStyle { LIQUID_GLASS, NORMAL }

enum class MapProviderId { GOOGLE_MAPS, OPEN_STREET_MAP, ARCGIS, MAPBOX }

enum class RouteLineStyle { SOLID, DASHED, ARROWS }

enum class RouteLineWidth(val dp: Float) { THIN(3f), MEDIUM(5f), THICK(8f) }

enum class RouteColorMode(val label: String, val subtitle: String) {
    SOLID("Solid Color", "Single custom color along the entire route"),
    SPEED("Speed", "Fast sections are red, slow sections are blue"),
    ELEVATION("Elevation", "Colored by height above sea level"),
    ACCURACY("Accuracy", "Colored by how precise each position was"),
    GRADE("Slope / Grade", "Climbs warm red, flat green, descents cool blue"),
    BEARING("Heading", "Colored by compass direction of travel"),
    PROGRESS("Progress", "Smooth gradient from Start (A) to Finish (B)"),
}

enum class ParkingMarkerStyle(val label: String) {
    TEARDROP_P("Blue Pin P"),
    BIKE_BADGE("Bike Badge"),
    CIRCLE_P("Circle P"),
    CAR_BADGE("Car Badge"),
    PARKING_SHIELD("P Shield"),
    PARKING_HEX("P Hex"),
    PARKING_GARAGE("Garage"),
    PARKING_SIGN("P Sign"),
}

enum class StartMarkerStyle(val label: String) {
    PLAY_CIRCLE("Play Circle"),
    GREEN_FLAG("Green Flag"),
    PIN_A("Pin A"),
    CHEVRON("Arrow Dot"),
    START_RING("Start Ring"),
    START_HEX("A Hex"),
    START_ROCKET("Lift Off"),
    START_TILE("Start Tile"),
}

enum class EndMarkerStyle(val label: String) {
    CHECKERED_CIRCLE("Checkered"),
    RED_FLAG("Red Flag"),
    PIN_B("Pin B"),
    STOP_SQUARE("Stop Square"),
    FINISH_RING("Finish Ring"),
    FINISH_HEX("B Hex"),
    FINISH_TARGET("Finish Target"),
    FINISH_TILE("Finish Tile"),
}

enum class WaypointMarkerStyle(val label: String) {
    PURPLE_DOT("Dot"),
    STAR_BADGE("Star"),
    DIAMOND("Diamond"),
    PIN_DOT("Small Pin"),
    WAYPOINT_RING("Ring"),
    WAYPOINT_HEX("Hex Dot"),
    WAYPOINT_CROSS("Crosshair"),
    WAYPOINT_TILE("Waypoint Tile"),
}

enum class ListPreviewMode(val label: String) {
    MINI_MAP("Mini Map"),
    CUSTOM_IMAGE("Custom Image"),
}

enum class RouteSortOrder(val label: String) {
    NEWEST("Newest"),
    OLDEST("Oldest"),
    LONGEST("Longest"),
    SHORTEST("Shortest"),
    NAME_ASC("Name A–Z"),
    HIGHEST_GAIN("Elevation Gain"),
}

const val DEFAULT_BASEMAP_ID = "default"
const val DEFAULT_ROUTE_COLOR = 0xFF1E88E5.toInt()

data class AppPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val navBarStyle: NavBarStyle = NavBarStyle.LIQUID_GLASS,
    val dynamicColor: Boolean = true,
    val amoled: Boolean = false,
    val mapProvider: MapProviderId = MapProviderId.MAPBOX,
    val basemapId: String = DEFAULT_BASEMAP_ID,
    val providerBasemaps: Map<MapProviderId, String> = emptyMap(),
    val showMapPlaces: Boolean = true,
    val showLiveTrains: Boolean = true,
    val autoFitRoute: Boolean = true,
    val showStartEndMarkers: Boolean = true,
    val showWaypoints: Boolean = true,
    val showCompass: Boolean = true,
    val showScale: Boolean = true,
    val routeLineWidth: RouteLineWidth = RouteLineWidth.MEDIUM,
    val routeLineStyle: RouteLineStyle = RouteLineStyle.SOLID,
    val routeColorMode: RouteColorMode = RouteColorMode.SOLID,
    val routeLineColor: Int = DEFAULT_ROUTE_COLOR,
    val parkingMarkerStyle: ParkingMarkerStyle = ParkingMarkerStyle.TEARDROP_P,
    val startMarkerStyle: StartMarkerStyle = StartMarkerStyle.PLAY_CIRCLE,
    val endMarkerStyle: EndMarkerStyle = EndMarkerStyle.CHECKERED_CIRCLE,
    val waypointMarkerStyle: WaypointMarkerStyle = WaypointMarkerStyle.PURPLE_DOT,
    val routePreviewMode: ListPreviewMode = ListPreviewMode.MINI_MAP,
    val placePreviewMode: ListPreviewMode = ListPreviewMode.CUSTOM_IMAGE,
    val hiddenPlaceCategories: Set<String> = emptySet(),
    val customPlaceChips: Set<String> = emptySet(),
    val autoOpenImported: Boolean = true,
    val mapboxAccessToken: String = "",
    val mapboxStyleUri: String = "",
    val googlePlacesApiKey: String = "",
    val map3d: Boolean = false,
    val visibleRouteIds: Set<String> = emptySet(),
    val lastMapLat: Double = 20.5937,
    val lastMapLon: Double = 78.9629,
    val lastMapZoom: Double = 5.0,
    val lastMapBearing: Double = 0.0,
    val lastMapPitch: Double = 0.0,
    val activeRouteId: String? = null,
    val routeSortOrder: RouteSortOrder = RouteSortOrder.NEWEST,
    val autoBackupEnabled: Boolean = false,
    val autoBackupTreeUri: String = "",
    val lastAutoBackupAt: Long = 0L,
) {
    fun basemapFor(provider: MapProviderId): String =
        providerBasemaps[provider] ?: if (provider == mapProvider) basemapId else DEFAULT_BASEMAP_ID

    fun withProviderBasemap(provider: MapProviderId, styleId: String): AppPreferences {
        val updated = providerBasemaps + (provider to styleId)
        return copy(
            providerBasemaps = updated,
            basemapId = if (provider == mapProvider) styleId else basemapId,
        )
    }

    fun withSelectedProvider(provider: MapProviderId): AppPreferences {
        val rememberedStyle = providerBasemaps[provider] ?: if (provider == mapProvider) basemapId else DEFAULT_BASEMAP_ID
        return copy(
            mapProvider = provider,
            basemapId = rememberedStyle,
        )
    }
}

interface PreferencesRepository {
    val preferences: Flow<AppPreferences>

    /** Atomically reads the current preferences, applies [transform] and persists the result. */
    suspend fun update(transform: (AppPreferences) -> AppPreferences)
}
