package LasTrack.duxtami.app.core.data.prefs

import LasTrack.duxtami.app.core.model.AppPreferences
import LasTrack.duxtami.app.core.model.MapProviderId
import LasTrack.duxtami.app.core.model.PreferencesRepository
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(
    name = "lasttrack_preferences",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

@Singleton
class DataStorePreferencesRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) : PreferencesRepository {

    private object Keys {
        val theme = stringPreferencesKey("theme_mode")
        val navBarStyle = stringPreferencesKey("nav_bar_style")
        val dynamicColor = booleanPreferencesKey("dynamic_color")
        val amoled = booleanPreferencesKey("amoled")
        val mapProvider = stringPreferencesKey("map_provider")
        val basemap = stringPreferencesKey("basemap")
        val showMapPlaces = booleanPreferencesKey("show_map_places")
        val showLiveTrains = booleanPreferencesKey("show_live_trains")
        val autoFit = booleanPreferencesKey("auto_fit")
        val startEnd = booleanPreferencesKey("start_end_markers")
        val waypoints = booleanPreferencesKey("show_waypoints")
        val compass = booleanPreferencesKey("show_compass")
        val scale = booleanPreferencesKey("show_scale")
        val lineWidth = stringPreferencesKey("route_line_width")
        val lineStyle = stringPreferencesKey("route_line_style")
        val routeColorMode = stringPreferencesKey("route_color_mode")
        val routeLineColor = intPreferencesKey("route_line_color")
        val parkingMarkerStyle = stringPreferencesKey("parking_marker_style")
        val startMarkerStyle = stringPreferencesKey("start_marker_style")
        val endMarkerStyle = stringPreferencesKey("end_marker_style")
        val waypointMarkerStyle = stringPreferencesKey("waypoint_marker_style")
        val routePreviewMode = stringPreferencesKey("route_preview_mode")
        val placePreviewMode = stringPreferencesKey("place_preview_mode")
        val hiddenPlaceCategories = stringSetPreferencesKey("hidden_place_categories")
        val customPlaceChips = stringSetPreferencesKey("custom_place_chips")
        val autoOpen = booleanPreferencesKey("auto_open_imported")
        val mapboxToken = stringPreferencesKey("mapbox_access_token")
        val mapboxStyle = stringPreferencesKey("mapbox_style_uri")
        val googlePlacesKey = stringPreferencesKey("google_places_api_key")
        val map3d = booleanPreferencesKey("map_3d")
        val visibleRouteIds = stringSetPreferencesKey("visible_route_ids")
        val lastMapLat = doublePreferencesKey("last_map_lat")
        val lastMapLon = doublePreferencesKey("last_map_lon")
        val lastMapZoom = doublePreferencesKey("last_map_zoom")
        val lastMapBearing = doublePreferencesKey("last_map_bearing")
        val lastMapPitch = doublePreferencesKey("last_map_pitch")
        val activeRouteId = stringPreferencesKey("active_route_id")
        val routeSortOrder = stringPreferencesKey("route_sort_order")
        val autoBackupEnabled = booleanPreferencesKey("auto_backup_enabled")
        val autoBackupTreeUri = stringPreferencesKey("auto_backup_tree_uri")
        val lastAutoBackupAt = longPreferencesKey("last_auto_backup_at")

        fun providerBasemap(id: MapProviderId) = stringPreferencesKey("basemap_provider_${id.name}")
    }

    override val preferences: Flow<AppPreferences> = context.dataStore.data
        .catch { if (it is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw it }
        .map { it.toAppPreferences() }

    override suspend fun update(transform: (AppPreferences) -> AppPreferences) {
        try {
            context.dataStore.edit { prefs ->
                val d = AppPreferences()
                val next = transform(prefs.toAppPreferences())
                prefs[Keys.theme] = next.themeMode.name
                prefs[Keys.navBarStyle] = next.navBarStyle.name
                prefs[Keys.dynamicColor] = next.dynamicColor
                prefs[Keys.amoled] = next.amoled
                prefs[Keys.mapProvider] = next.mapProvider.name
                prefs[Keys.basemap] = next.basemapId
                MapProviderId.entries.forEach { provider ->
                    val styleId = next.providerBasemaps[provider]
                    if (styleId != null) {
                        prefs[Keys.providerBasemap(provider)] = styleId
                    } else {
                        prefs.remove(Keys.providerBasemap(provider))
                    }
                }
                prefs[Keys.showMapPlaces] = next.showMapPlaces
                prefs[Keys.showLiveTrains] = next.showLiveTrains
                prefs[Keys.autoFit] = next.autoFitRoute
                prefs[Keys.startEnd] = next.showStartEndMarkers
                prefs[Keys.waypoints] = next.showWaypoints
                prefs[Keys.compass] = next.showCompass
                prefs[Keys.scale] = next.showScale
                prefs[Keys.lineWidth] = next.routeLineWidth.name
                prefs[Keys.lineStyle] = next.routeLineStyle.name
                prefs[Keys.routeColorMode] = next.routeColorMode.name
                prefs[Keys.routeLineColor] = next.routeLineColor
                prefs[Keys.parkingMarkerStyle] = next.parkingMarkerStyle.name
                prefs[Keys.startMarkerStyle] = next.startMarkerStyle.name
                prefs[Keys.endMarkerStyle] = next.endMarkerStyle.name
                prefs[Keys.waypointMarkerStyle] = next.waypointMarkerStyle.name
                prefs[Keys.routePreviewMode] = next.routePreviewMode.name
                prefs[Keys.placePreviewMode] = next.placePreviewMode.name
                prefs[Keys.hiddenPlaceCategories] = next.hiddenPlaceCategories
                prefs[Keys.customPlaceChips] = next.customPlaceChips
                prefs[Keys.autoOpen] = next.autoOpenImported
                prefs[Keys.mapboxToken] = next.mapboxAccessToken
                prefs[Keys.mapboxStyle] = next.mapboxStyleUri
                prefs[Keys.googlePlacesKey] = next.googlePlacesApiKey
                prefs[Keys.map3d] = next.map3d
                prefs[Keys.visibleRouteIds] = next.visibleRouteIds
                prefs[Keys.lastMapLat] = next.lastMapLat.takeIf { it.isFinite() && it in -90.0..90.0 } ?: d.lastMapLat
                prefs[Keys.lastMapLon] = next.lastMapLon.takeIf { it.isFinite() && it in -180.0..180.0 } ?: d.lastMapLon
                prefs[Keys.lastMapZoom] = next.lastMapZoom.takeIf { it.isFinite() && it in 1.0..22.0 } ?: d.lastMapZoom
                prefs[Keys.lastMapBearing] = next.lastMapBearing.takeIf { it.isFinite() } ?: d.lastMapBearing
                prefs[Keys.lastMapPitch] = next.lastMapPitch.takeIf { it.isFinite() && it in 0.0..85.0 } ?: d.lastMapPitch
                val activeRoute = next.activeRouteId
                if (activeRoute != null) {
                    prefs[Keys.activeRouteId] = activeRoute
                } else {
                    prefs.remove(Keys.activeRouteId)
                }
                prefs[Keys.routeSortOrder] = next.routeSortOrder.name
                prefs[Keys.autoBackupEnabled] = next.autoBackupEnabled
                prefs[Keys.autoBackupTreeUri] = next.autoBackupTreeUri
                prefs[Keys.lastAutoBackupAt] = next.lastAutoBackupAt
            }
        } catch (_: IOException) {
            // Avoid crashing the app on transient storage pressure
        }
    }

    private fun Preferences.toAppPreferences(): AppPreferences {
        val d = AppPreferences()
        val providerBasemaps = buildMap {
            MapProviderId.entries.forEach { provider ->
                val value = this@toAppPreferences[Keys.providerBasemap(provider)]
                if (!value.isNullOrBlank()) put(provider, value)
            }
        }
        return AppPreferences(
            themeMode = enumOrDefault(this[Keys.theme], d.themeMode),
            navBarStyle = enumOrDefault(this[Keys.navBarStyle], d.navBarStyle),
            dynamicColor = this[Keys.dynamicColor] ?: d.dynamicColor,
            amoled = this[Keys.amoled] ?: d.amoled,
            mapProvider = enumOrDefault(this[Keys.mapProvider], d.mapProvider),
            basemapId = this[Keys.basemap] ?: d.basemapId,
            providerBasemaps = providerBasemaps,
            showMapPlaces = this[Keys.showMapPlaces] ?: d.showMapPlaces,
            showLiveTrains = this[Keys.showLiveTrains] ?: d.showLiveTrains,
            autoFitRoute = this[Keys.autoFit] ?: d.autoFitRoute,
            showStartEndMarkers = this[Keys.startEnd] ?: d.showStartEndMarkers,
            showWaypoints = this[Keys.waypoints] ?: d.showWaypoints,
            showCompass = this[Keys.compass] ?: d.showCompass,
            showScale = this[Keys.scale] ?: d.showScale,
            routeLineWidth = enumOrDefault(this[Keys.lineWidth], d.routeLineWidth),
            routeLineStyle = enumOrDefault(this[Keys.lineStyle], d.routeLineStyle),
            routeColorMode = enumOrDefault(this[Keys.routeColorMode], d.routeColorMode),
            routeLineColor = this[Keys.routeLineColor] ?: d.routeLineColor,
            parkingMarkerStyle = enumOrDefault(this[Keys.parkingMarkerStyle], d.parkingMarkerStyle),
            startMarkerStyle = enumOrDefault(this[Keys.startMarkerStyle], d.startMarkerStyle),
            endMarkerStyle = enumOrDefault(this[Keys.endMarkerStyle], d.endMarkerStyle),
            waypointMarkerStyle = enumOrDefault(this[Keys.waypointMarkerStyle], d.waypointMarkerStyle),
            routePreviewMode = enumOrDefault(this[Keys.routePreviewMode], d.routePreviewMode),
            placePreviewMode = enumOrDefault(this[Keys.placePreviewMode], d.placePreviewMode),
            hiddenPlaceCategories = this[Keys.hiddenPlaceCategories].orEmpty(),
            customPlaceChips = this[Keys.customPlaceChips].orEmpty(),
            autoOpenImported = this[Keys.autoOpen] ?: d.autoOpenImported,
            mapboxAccessToken = this[Keys.mapboxToken].orEmpty(),
            mapboxStyleUri = this[Keys.mapboxStyle].orEmpty(),
            googlePlacesApiKey = this[Keys.googlePlacesKey].orEmpty(),
            map3d = this[Keys.map3d] ?: false,
            visibleRouteIds = this[Keys.visibleRouteIds].orEmpty(),
            lastMapLat = this[Keys.lastMapLat] ?: d.lastMapLat,
            lastMapLon = this[Keys.lastMapLon] ?: d.lastMapLon,
            lastMapZoom = this[Keys.lastMapZoom] ?: d.lastMapZoom,
            lastMapBearing = this[Keys.lastMapBearing] ?: d.lastMapBearing,
            lastMapPitch = this[Keys.lastMapPitch] ?: d.lastMapPitch,
            activeRouteId = this[Keys.activeRouteId],
            routeSortOrder = enumOrDefault(this[Keys.routeSortOrder], d.routeSortOrder),
            autoBackupEnabled = this[Keys.autoBackupEnabled] ?: d.autoBackupEnabled,
            autoBackupTreeUri = this[Keys.autoBackupTreeUri].orEmpty(),
            lastAutoBackupAt = this[Keys.lastAutoBackupAt] ?: d.lastAutoBackupAt,
        )
    }

    private inline fun <reified E : Enum<E>> enumOrDefault(name: String?, default: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: default
}
