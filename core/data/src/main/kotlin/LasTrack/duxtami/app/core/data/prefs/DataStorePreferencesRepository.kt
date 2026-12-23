package LasTrack.duxtami.app.core.data.prefs

import LasTrack.duxtami.app.core.model.AppPreferences
import LasTrack.duxtami.app.core.model.PreferencesRepository
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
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

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "lasttrack_preferences")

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
        val autoFit = booleanPreferencesKey("auto_fit")
        val startEnd = booleanPreferencesKey("start_end_markers")
        val waypoints = booleanPreferencesKey("show_waypoints")
        val compass = booleanPreferencesKey("show_compass")
        val scale = booleanPreferencesKey("show_scale")
        val lineWidth = stringPreferencesKey("route_line_width")
        val lineStyle = stringPreferencesKey("route_line_style")
        val autoOpen = booleanPreferencesKey("auto_open_imported")
        val mapboxToken = stringPreferencesKey("mapbox_access_token")
        val mapboxStyle = stringPreferencesKey("mapbox_style_uri")
        val map3d = booleanPreferencesKey("map_3d")
        val visibleRouteIds = stringSetPreferencesKey("visible_route_ids")
    }

    override val preferences: Flow<AppPreferences> = context.dataStore.data
        .catch { if (it is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw it }
        .map { it.toAppPreferences() }

    override suspend fun update(transform: (AppPreferences) -> AppPreferences) {
        context.dataStore.edit { prefs ->
            val next = transform(prefs.toAppPreferences())
            prefs[Keys.theme] = next.themeMode.name
            prefs[Keys.navBarStyle] = next.navBarStyle.name
            prefs[Keys.dynamicColor] = next.dynamicColor
            prefs[Keys.amoled] = next.amoled
            prefs[Keys.mapProvider] = next.mapProvider.name
            prefs[Keys.basemap] = next.basemapId
            prefs[Keys.showMapPlaces] = next.showMapPlaces
            prefs[Keys.autoFit] = next.autoFitRoute
            prefs[Keys.startEnd] = next.showStartEndMarkers
            prefs[Keys.waypoints] = next.showWaypoints
            prefs[Keys.compass] = next.showCompass
            prefs[Keys.scale] = next.showScale
            prefs[Keys.lineWidth] = next.routeLineWidth.name
            prefs[Keys.lineStyle] = next.routeLineStyle.name
            prefs[Keys.autoOpen] = next.autoOpenImported
            prefs[Keys.mapboxToken] = next.mapboxAccessToken
            prefs[Keys.mapboxStyle] = next.mapboxStyleUri
            prefs[Keys.map3d] = next.map3d
            prefs[Keys.visibleRouteIds] = next.visibleRouteIds
        }
    }

    private fun Preferences.toAppPreferences(): AppPreferences {
        val d = AppPreferences()
        return AppPreferences(
            themeMode = enumOrDefault(this[Keys.theme], d.themeMode),
            navBarStyle = enumOrDefault(this[Keys.navBarStyle], d.navBarStyle),
            dynamicColor = this[Keys.dynamicColor] ?: d.dynamicColor,
            amoled = this[Keys.amoled] ?: d.amoled,
            mapProvider = enumOrDefault(this[Keys.mapProvider], d.mapProvider),
            basemapId = this[Keys.basemap] ?: d.basemapId,
            showMapPlaces = this[Keys.showMapPlaces] ?: d.showMapPlaces,
            autoFitRoute = this[Keys.autoFit] ?: d.autoFitRoute,
            showStartEndMarkers = this[Keys.startEnd] ?: d.showStartEndMarkers,
            showWaypoints = this[Keys.waypoints] ?: d.showWaypoints,
            showCompass = this[Keys.compass] ?: d.showCompass,
            showScale = this[Keys.scale] ?: d.showScale,
            routeLineWidth = enumOrDefault(this[Keys.lineWidth], d.routeLineWidth),
            routeLineStyle = enumOrDefault(this[Keys.lineStyle], d.routeLineStyle),
            autoOpenImported = this[Keys.autoOpen] ?: d.autoOpenImported,
            mapboxAccessToken = this[Keys.mapboxToken].orEmpty(),
            mapboxStyleUri = this[Keys.mapboxStyle].orEmpty(),
            map3d = this[Keys.map3d] ?: false,
            visibleRouteIds = this[Keys.visibleRouteIds].orEmpty(),
        )
    }

    private inline fun <reified E : Enum<E>> enumOrDefault(name: String?, default: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: default
}
