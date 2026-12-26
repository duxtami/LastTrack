package LasTrack.duxtami.app.ui.maps

import LasTrack.duxtami.app.core.map.BasemapStyle
import LasTrack.duxtami.app.core.map.MapAvailability
import LasTrack.duxtami.app.core.map.MapProvider
import LasTrack.duxtami.app.core.map.MapProviderRegistry
import LasTrack.duxtami.app.core.model.AppPreferences
import LasTrack.duxtami.app.core.model.GeoPoint
import LasTrack.duxtami.app.core.model.GeoRoute
import LasTrack.duxtami.app.core.model.MapProviderId
import LasTrack.duxtami.app.core.model.PlaceCategory
import LasTrack.duxtami.app.core.model.PreferencesRepository
import LasTrack.duxtami.app.core.model.RouteGeometry
import LasTrack.duxtami.app.core.model.RouteRepository
import LasTrack.duxtami.app.core.model.RouteSummary
import LasTrack.duxtami.app.core.model.SavedPlace
import LasTrack.duxtami.app.core.model.SavedPlacesRepository
import LasTrack.duxtami.app.core.parser.RouteDirectionsEngine
import LasTrack.duxtami.app.core.parser.RouteDirectionsPlan
import LasTrack.duxtami.app.core.parser.RouteNavigationProgress
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ProviderOption(val id: MapProviderId, val availability: MapAvailability)

data class MapsUiState(
    val providers: List<ProviderOption> = emptyList(),
    val selected: MapProviderId = MapProviderId.GOOGLE_MAPS,
    val selectedAvailability: MapAvailability = MapAvailability.Unavailable("loading"),
    val basemap: BasemapStyle? = null,
    val availableBasemaps: List<BasemapStyle> = emptyList(),
    val route: RouteSummary? = null,
    val routeGeometry: RouteGeometry? = null,
    val autoFitPendingRouteId: String? = null,
    val isNavigating: Boolean = false,
    val directionsPlan: RouteDirectionsPlan? = null,
    val navigationProgress: RouteNavigationProgress? = null,
    val pinnedRoutes: List<RouteGeometry> = emptyList(),
    val preferences: AppPreferences = AppPreferences(),
    val recordingStatus: RecordingStatus = RecordingStatus.IDLE,
    val recordingStats: RecordingStats = RecordingStats(),
    val recordedPoints: List<GeoPoint> = emptyList(),
    val recordedSegmentStarts: List<Int> = listOf(0),
    val isRecordingMinimized: Boolean = false,
    val parkedBike: ParkedBikeReminder? = null,
    val currentLocation: GeoPoint? = null,
    val nearbyPois: List<MapPoi> = emptyList(),
    val savedPlaces: List<SavedPlace> = emptyList(),
    val isLoadingPois: Boolean = false,
    val cameraState: MapCameraState = MapCameraState(),
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class MapsViewModel @Inject constructor(
    private val registry: MapProviderRegistry,
    private val preferences: PreferencesRepository,
    private val repository: RouteRepository,
    private val savedPlacesRepository: SavedPlacesRepository,
    val recordingManager: TrackRecordingManager,
    val sessionState: MapSessionState,
) : ViewModel() {

    private val nearbyPoisState = MutableStateFlow<List<MapPoi>>(emptyList())
    private val isLoadingPoisState = MutableStateFlow(false)
    private val geometryRevision = MutableStateFlow(0)
    private var poiFetchJob: Job? = null
    private var cameraPersistJob: Job? = null

    init {
        viewModelScope.launch {
            val prefs = preferences.preferences.first()
            sessionState.seedCameraIfUnset(
                lat = prefs.lastMapLat,
                lon = prefs.lastMapLon,
                zoom = prefs.lastMapZoom,
                bearing = prefs.lastMapBearing,
                pitch = prefs.lastMapPitch,
            )
            // Restore last opened route if session doesn't already hold one
            if (sessionState.activeRouteId.value == null && prefs.activeRouteId != null) {
                sessionState.openRoute(prefs.activeRouteId, requestAutoFit = false)
            }
        }
    }

    private val routeFlow: Flow<RouteSummary?> = sessionState.activeRouteId
        .flatMapLatest { id -> id?.let { repository.observeRoute(it) } ?: flowOf(null) }

    private val geometryFlow: Flow<RouteGeometry?> = combine(
        sessionState.activeRouteId,
        geometryRevision,
    ) { id, rev -> id to rev }
        .distinctUntilChanged()
        .flatMapLatest { (id, _) ->
            flow {
                if (id != null) emit(runCatching { repository.getRoutePoints(id) }.getOrNull())
                else emit(null)
            }
        }

    private val pinnedRoutesFlow: Flow<List<RouteGeometry>> = combine(
        preferences.preferences,
        repository.observeRoutes(),
        sessionState.activeRouteId,
        geometryRevision,
    ) { prefs, allRoutes, activeId, _ ->
        val validIds = allRoutes.map { it.id }.toSet()
        prefs.visibleRouteIds.filter { it in validIds && it != activeId }
    }.flatMapLatest { ids ->
        flow {
            val geometries = ids.mapNotNull { id ->
                runCatching { repository.getRoutePoints(id) }.getOrNull()
            }
            emit(geometries)
        }
    }

    private data class RecordStateBundle(
        val status: RecordingStatus,
        val stats: RecordingStats,
        val recPoints: List<GeoPoint>,
        val parkedBike: ParkedBikeReminder?,
        val curLoc: GeoPoint?,
        val minimized: Boolean,
    )

    private data class PoiStateBundle(
        val pois: List<MapPoi>,
        val saved: List<SavedPlace>,
        val loading: Boolean,
    )

    private data class NavBundle(
        val navRouteId: String?,
        val autoFitRouteId: String?,
        val camera: MapCameraState,
    )

    private val baseMapFlow = combine(
        preferences.preferences,
        routeFlow,
        geometryFlow,
        pinnedRoutesFlow,
    ) { prefs, route, geometry, pinned ->
        val provider: MapProvider? = registry.get(prefs.mapProvider)
        val activeBasemapId = prefs.basemapFor(prefs.mapProvider)
        MapsUiState(
            providers = registry.all.map { ProviderOption(it.id, it.availability) },
            selected = prefs.mapProvider,
            selectedAvailability = provider?.availability ?: MapAvailability.Unavailable("unknown provider"),
            basemap = registry.resolveBasemap(prefs.mapProvider, activeBasemapId),
            availableBasemaps = registry.basemapsFor(prefs.mapProvider),
            route = route,
            routeGeometry = geometry,
            directionsPlan = geometry?.let { RouteDirectionsEngine.buildPlan(it) },
            pinnedRoutes = pinned,
            preferences = prefs,
        )
    }

    private val recordingStateFlow = combine(
        combine(
            recordingManager.status,
            recordingManager.stats,
            recordingManager.recordedPoints,
        ) { s, st, pts -> Triple(s, st, pts) },
        combine(
            recordingManager.parkedBike,
            recordingManager.currentLocation,
            sessionState.isRecordingMinimized,
        ) { bike, loc, min -> Triple(bike, loc, min) },
    ) { (status, stats, recPoints), (parkedBike, curLoc, minimized) ->
        RecordStateBundle(status, stats, recPoints, parkedBike, curLoc, minimized)
    }

    private val poiBundleFlow = combine(
        nearbyPoisState,
        savedPlacesRepository.observeAll(),
        isLoadingPoisState,
    ) { pois, saved, loading ->
        PoiStateBundle(pois, saved.filter { it.showOnMap && !(it.category == PlaceCategory.PARKING && it.isReminderActive) }, loading)
    }

    private val navBundleFlow = combine(
        sessionState.navigatingRouteId,
        sessionState.autoFitPendingRouteId,
        sessionState.camera,
    ) { navId, autoFitId, cam -> NavBundle(navId, autoFitId, cam) }

    val uiState: StateFlow<MapsUiState> = combine(
        baseMapFlow,
        recordingStateFlow,
        poiBundleFlow,
        navBundleFlow,
    ) { base, rec, poi, nav ->
        val isNavActive = nav.navRouteId != null && nav.navRouteId == base.route?.id && base.directionsPlan != null
        val navProgress = if (isNavActive && rec.curLoc != null && base.directionsPlan != null) {
            RouteDirectionsEngine.snapToRoute(rec.curLoc.latitude, rec.curLoc.longitude, base.directionsPlan)
        } else null
        base.copy(
            recordingStatus = rec.status,
            recordingStats = rec.stats,
            recordedPoints = rec.recPoints,
            recordedSegmentStarts = recordingManager.recordedSegmentStarts,
            isRecordingMinimized = rec.minimized,
            parkedBike = rec.parkedBike,
            currentLocation = rec.curLoc,
            nearbyPois = if (base.preferences.showMapPlaces) poi.pois else emptyList(),
            savedPlaces = poi.saved,
            isLoadingPois = poi.loading,
            autoFitPendingRouteId = nav.autoFitRouteId,
            isNavigating = isNavActive,
            navigationProgress = navProgress,
            cameraState = nav.camera,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MapsUiState())

    fun handleIncomingRoute(routeId: String?, startNavigation: Boolean) {
        if (routeId.isNullOrBlank()) return
        val changed = sessionState.activeRouteId.value != routeId
        sessionState.openRoute(routeId, requestAutoFit = changed)
        if (startNavigation) {
            sessionState.startNavigation(routeId)
        }
        viewModelScope.launch {
            preferences.update { it.copy(activeRouteId = routeId) }
        }
    }

    fun consumeAutoFit(routeId: String) {
        sessionState.consumeAutoFit(routeId)
    }

    fun onCameraMoved(lat: Double, lon: Double, zoom: Double, bearing: Double = 0.0, pitch: Double = 0.0) {
        sessionState.updateCamera(lat, lon, zoom, bearing, pitch)
        cameraPersistJob?.cancel()
        cameraPersistJob = viewModelScope.launch {
            delay(500L)
            preferences.update {
                it.copy(
                    lastMapLat = lat,
                    lastMapLon = lon,
                    lastMapZoom = zoom,
                    lastMapBearing = bearing,
                    lastMapPitch = pitch,
                )
            }
        }
    }

    fun updateMapSurfaceBrightness(topDark: Boolean?, bottomDark: Boolean?) {
        sessionState.updateMapSurfaceBrightness(topDark, bottomDark)
    }

    fun setRecordingMinimized(minimized: Boolean) {
        sessionState.setRecordingMinimized(minimized)
    }

    fun startRouteNavigation() {
        val routeId = sessionState.activeRouteId.value ?: return
        sessionState.startNavigation(routeId)
    }

    fun stopRouteNavigation() {
        sessionState.stopNavigation()
    }

    fun flipActiveRoute() {
        val routeId = sessionState.activeRouteId.value ?: return
        viewModelScope.launch {
            runCatching { repository.reverseRoute(routeId) }
            geometryRevision.value += 1
        }
    }

    fun selectProvider(id: MapProviderId) {
        viewModelScope.launch {
            preferences.update { if (it.mapProvider == id) it else it.withSelectedProvider(id) }
        }
    }

    fun configureMapbox(token: String, style: String) {
        viewModelScope.launch {
            preferences.update {
                it.copy(mapboxAccessToken = token, mapboxStyleUri = style)
                    .withSelectedProvider(MapProviderId.MAPBOX)
            }
        }
    }

    fun toggle3d() {
        viewModelScope.launch { preferences.update { it.copy(map3d = !it.map3d) } }
    }

    fun selectBasemap(id: String) {
        viewModelScope.launch {
            preferences.update { it.withProviderBasemap(it.mapProvider, id) }
        }
    }

    fun setShowMapPlaces(enabled: Boolean) {
        viewModelScope.launch {
            preferences.update { it.copy(showMapPlaces = enabled) }
        }
    }

    fun refreshVisiblePois(
        south: Double,
        west: Double,
        north: Double,
        east: Double,
        zoom: Double,
        showPlaces: Boolean,
        immediate: Boolean = false,
    ) {
        if (!showPlaces || zoom < 11.5) {
            poiFetchJob?.cancel()
            isLoadingPoisState.value = false
            if (!showPlaces || zoom < 10.5) {
                if (nearbyPoisState.value.isNotEmpty()) {
                    nearbyPoisState.value = emptyList()
                }
            }
            return
        }

        poiFetchJob?.cancel()
        poiFetchJob = viewModelScope.launch {
            if (!immediate) delay(450)
            isLoadingPoisState.value = true
            val pois = PlaceSearchManager.fetchNearbyPois(south, west, north, east, zoom)
            ensureActive()
            nearbyPoisState.value = pois
            isLoadingPoisState.value = false
        }
    }

    fun startRecording(): Boolean {
        sessionState.setRecordingMinimized(false)
        return recordingManager.startRecording()
    }

    fun pauseRecording() = recordingManager.pauseRecording()

    fun resumeRecording() = recordingManager.resumeRecording()

    fun stopAndDiscard() {
        sessionState.setRecordingMinimized(false)
        recordingManager.stopAndDiscard()
    }

    suspend fun stopAndSave(name: String? = null, desc: String? = null): GeoRoute? {
        sessionState.setRecordingMinimized(false)
        return recordingManager.stopAndSave(name, desc)
    }

    suspend fun setParkedBike(note: String): Boolean =
        recordingManager.setParkedBike(note)

    fun clearParkedBike() = recordingManager.clearParkedBike()

    fun addWaypoint(name: String, description: String? = null): Boolean =
        recordingManager.addWaypoint(name, description)

    fun clearActiveRoute() {
        sessionState.openRoute(null)
        viewModelScope.launch {
            preferences.update { it.copy(activeRouteId = null) }
        }
    }

    fun savePlace(
        name: String,
        latitude: Double,
        longitude: Double,
        category: PlaceCategory = PlaceCategory.FAVORITE,
        description: String? = null,
    ) {
        viewModelScope.launch {
            val place = SavedPlace(
                    id = java.util.UUID.randomUUID().toString(),
                    name = name.trim().ifEmpty { "Saved Location" },
                    latitude = latitude,
                    longitude = longitude,
                    category = category,
                    description = description?.trim()?.ifEmpty { null },
                    imagePath = null,
                    isReminderActive = false,
                    reminderNote = null,
                    createdAt = System.currentTimeMillis(),
                    showOnMap = true,
                )
            if (category == PlaceCategory.PARKING) recordingManager.markParking(place)
            else savedPlacesRepository.savePlace(place)
        }
    }
}
