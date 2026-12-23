package LasTrack.duxtami.app.ui.maps

import LasTrack.duxtami.app.core.map.BasemapStyle
import LasTrack.duxtami.app.core.map.MapAvailability
import LasTrack.duxtami.app.core.map.MapProvider
import LasTrack.duxtami.app.core.map.MapProviderRegistry
import LasTrack.duxtami.app.core.model.AppPreferences
import LasTrack.duxtami.app.core.model.DEFAULT_BASEMAP_ID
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
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.ensureActive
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
    val pinnedRoutes: List<RouteGeometry> = emptyList(),
    val preferences: AppPreferences = AppPreferences(),
    val recordingStatus: RecordingStatus = RecordingStatus.IDLE,
    val recordingStats: RecordingStats = RecordingStats(),
    val recordedPoints: List<GeoPoint> = emptyList(),
    val recordedSegmentStarts: List<Int> = listOf(0),
    val parkedBike: ParkedBikeReminder? = null,
    val currentLocation: GeoPoint? = null,
    val nearbyPois: List<MapPoi> = emptyList(),
    val savedPlaces: List<SavedPlace> = emptyList(),
    val isLoadingPois: Boolean = false,
)

@HiltViewModel
class MapsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val registry: MapProviderRegistry,
    private val preferences: PreferencesRepository,
    private val repository: RouteRepository,
    private val savedPlacesRepository: SavedPlacesRepository,
    val recordingManager: TrackRecordingManager,
) : ViewModel() {
    private val routeId: String? = savedStateHandle["routeId"]
    private val activeRouteDismissed = MutableStateFlow(false)
    private val nearbyPoisState = MutableStateFlow<List<MapPoi>>(emptyList())
    private val isLoadingPoisState = MutableStateFlow(false)
    private var poiFetchJob: Job? = null

    private val routeFlow: Flow<RouteSummary?> = combine(
        routeId?.let { repository.observeRoute(it) } ?: flowOf(null),
        activeRouteDismissed,
    ) { route: RouteSummary?, dismissed: Boolean -> if (dismissed) null else route }

    private val geometryFlow: Flow<RouteGeometry?> = combine(
        flow {
            if (routeId != null) {
                emit(repository.getRoutePoints(routeId))
            } else {
                emit(null)
            }
        },
        activeRouteDismissed,
    ) { geom: RouteGeometry?, dismissed: Boolean -> if (dismissed) null else geom }

    private val pinnedRoutesFlow: Flow<List<RouteGeometry>> = combine(
        preferences.preferences,
        repository.observeRoutes(),
    ) { prefs, allRoutes ->
        val validIds = allRoutes.map { it.id }.toSet()
        prefs.visibleRouteIds.filter { it in validIds && it != routeId }
    }.let { idsFlow ->
        flow {
            idsFlow.collect { ids ->
                val geometries = ids.mapNotNull { id ->
                    runCatching { repository.getRoutePoints(id) }.getOrNull()
                }
                emit(geometries)
            }
        }
    }

    private data class RecordStateBundle(
        val status: RecordingStatus,
        val stats: RecordingStats,
        val recPoints: List<GeoPoint>,
        val parkedBike: ParkedBikeReminder?,
        val curLoc: GeoPoint?,
    )

    private data class PoiStateBundle(
        val pois: List<MapPoi>,
        val saved: List<SavedPlace>,
        val loading: Boolean,
    )

    private val baseMapFlow = combine(
        preferences.preferences,
        routeFlow,
        geometryFlow,
        pinnedRoutesFlow,
    ) { prefs, route, geometry, pinned ->
        val provider: MapProvider? = registry.get(prefs.mapProvider)
        MapsUiState(
            providers = registry.all.map { ProviderOption(it.id, it.availability) },
            selected = prefs.mapProvider,
            selectedAvailability = provider?.availability ?: MapAvailability.Unavailable("unknown provider"),
            basemap = registry.resolveBasemap(prefs.mapProvider, prefs.basemapId),
            availableBasemaps = registry.basemapsFor(prefs.mapProvider),
            route = route,
            routeGeometry = geometry,
            pinnedRoutes = pinned,
            preferences = prefs,
        )
    }

    private val recordingStateFlow = combine(
        recordingManager.status,
        recordingManager.stats,
        recordingManager.recordedPoints,
        recordingManager.parkedBike,
        recordingManager.currentLocation,
    ) { status, stats, recPoints, parkedBike, curLoc ->
        RecordStateBundle(status, stats, recPoints, parkedBike, curLoc)
    }

    private val poiBundleFlow = combine(
        nearbyPoisState,
        savedPlacesRepository.observeAll(),
        isLoadingPoisState,
    ) { pois, saved, loading ->
        PoiStateBundle(pois, saved.filter { it.showOnMap }, loading)
    }

    val uiState: StateFlow<MapsUiState> = combine(baseMapFlow, recordingStateFlow, poiBundleFlow) { base, rec, poi ->
        base.copy(
            recordingStatus = rec.status,
            recordingStats = rec.stats,
            recordedPoints = rec.recPoints,
            recordedSegmentStarts = recordingManager.recordedSegmentStarts,
            parkedBike = rec.parkedBike,
            currentLocation = rec.curLoc,
            nearbyPois = if (base.preferences.showMapPlaces) poi.pois else emptyList(),
            savedPlaces = poi.saved,
            isLoadingPois = poi.loading,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MapsUiState())

    fun selectProvider(id: MapProviderId) {
        viewModelScope.launch {
            preferences.update { if (it.mapProvider == id) it else it.copy(mapProvider = id, basemapId = DEFAULT_BASEMAP_ID) }
        }
    }

    fun configureMapbox(token: String, style: String) {
        viewModelScope.launch {
            preferences.update { it.copy(mapboxAccessToken = token, mapboxStyleUri = style, mapProvider = MapProviderId.MAPBOX) }
        }
    }

    fun toggle3d() {
        viewModelScope.launch { preferences.update { it.copy(map3d = !it.map3d) } }
    }

    fun selectBasemap(id: String) {
        viewModelScope.launch {
            preferences.update { it.copy(basemapId = id) }
        }
    }

    fun toggleShowMapPlaces() {
        viewModelScope.launch {
            preferences.update { it.copy(showMapPlaces = !it.showMapPlaces) }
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

    fun startRecording(): Boolean = recordingManager.startRecording()

    fun pauseRecording() = recordingManager.pauseRecording()

    fun resumeRecording() = recordingManager.resumeRecording()

    fun stopAndDiscard() = recordingManager.stopAndDiscard()

    suspend fun stopAndSave(name: String? = null, desc: String? = null): GeoRoute? =
        recordingManager.stopAndSave(name, desc)

    fun setParkedBike(note: String = "Parked Bike"): ParkedBikeReminder? =
        recordingManager.setParkedBike(note)

    fun clearParkedBike() = recordingManager.clearParkedBike()

    fun addWaypoint(name: String, description: String? = null): Boolean =
        recordingManager.addWaypoint(name, description)

    fun clearActiveRoute() {
        activeRouteDismissed.value = true
    }

    fun savePlace(
        name: String,
        latitude: Double,
        longitude: Double,
        category: PlaceCategory = PlaceCategory.FAVORITE,
        description: String? = null,
    ) {
        viewModelScope.launch {
            savedPlacesRepository.savePlace(
                SavedPlace(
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
            )
        }
    }
}
