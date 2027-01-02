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
import LasTrack.duxtami.app.core.parser.GeoMath
import LasTrack.duxtami.app.core.parser.RouteDirectionsEngine
import LasTrack.duxtami.app.core.parser.RouteDirectionsPlan
import LasTrack.duxtami.app.core.parser.RouteNavigationProgress
import LasTrack.duxtami.app.core.parser.RouteTravelMode
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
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
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.abs

data class ProviderOption(val id: MapProviderId, val availability: MapAvailability)

data class MapsUiState(
    val providers: List<ProviderOption> = emptyList(),
    val selected: MapProviderId = MapProviderId.MAPBOX,
    val selectedAvailability: MapAvailability = MapAvailability.Unavailable("loading"),
    val basemap: BasemapStyle? = null,
    val availableBasemaps: List<BasemapStyle> = emptyList(),
    val route: RouteSummary? = null,
    val routeGeometry: RouteGeometry? = null,
    val autoFitPendingRouteId: String? = null,
    val pendingMapTarget: PendingMapTarget? = null,
    val isNavigating: Boolean = false,
    val streetDestination: String? = null,
    val travelMode: RouteTravelMode = RouteTravelMode.DRIVE,
    val directionsPlan: RouteDirectionsPlan? = null,
    val navigationProgress: RouteNavigationProgress? = null,
    val isLoadingApproach: Boolean = false,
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
    private val travelModeState = MutableStateFlow(RouteTravelMode.DRIVE)
    private val approachPathState = MutableStateFlow<Pair<String, List<GeoPoint>>?>(null)
    private val isLoadingApproachState = MutableStateFlow(false)
    private val approachOriginState = MutableStateFlow<GeoPoint?>(null)
    private var poiFetchJob: Job? = null
    private var cameraPersistJob: Job? = null
    private var onlineApproach = false
    private var approachFetchJob: Job? = null
    private var lastGeometry: RouteGeometry? = null

    // Track last persisted camera so tiny pans never hammer DataStore or re-emit prefs
    private var lastPersistedLat = Double.NaN
    private var lastPersistedLon = Double.NaN
    private var lastPersistedZoom = Double.NaN
    private var lastPersistedBearing = Double.NaN
    private var lastPersistedPitch = Double.NaN

    // Track previous snap state for O(1) windowed loop-safe snapping + off-route hysteresis
    private var lastSnapRouteId: String? = null
    private var lastSnapIndex: Int? = null
    private var lastWasOffRoute = false
    private var lastLocForBearing: GeoPoint? = null
    private var lastMovingBearing: Double? = null

    init {
        viewModelScope.launch {
            val prefs = preferences.preferences.first()
            lastPersistedLat = prefs.lastMapLat
            lastPersistedLon = prefs.lastMapLon
            lastPersistedZoom = prefs.lastMapZoom
            lastPersistedBearing = prefs.lastMapBearing
            lastPersistedPitch = prefs.lastMapPitch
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

    private val loadedGeometryFlow: Flow<Pair<String?, RouteGeometry?>> = combine(
        sessionState.activeRouteId,
        geometryRevision,
    ) { id, rev -> id to rev }
        .distinctUntilChanged()
        .flatMapLatest { (id, _) ->
            flow {
                val geom = if (id != null) runCatching { repository.getRoutePoints(id) }.getOrNull() else null
                lastGeometry = geom
                emit(id to geom)
            }.flowOn(Dispatchers.IO)
        }

    private val geometryFlow: Flow<RouteGeometry?> = loadedGeometryFlow.map { it.second }

    // Build directions plan strictly when geometry or live-location approach changes, off the main thread
    private val directionsPlanFlow: Flow<RouteDirectionsPlan?> = combine(
        geometryFlow.distinctUntilChanged(),
        sessionState.activeRouteId,
        approachOriginState,
        approachPathState,
    ) { geom, activeId, origin, approachPair ->
        if (geom == null) return@combine null
        val path = approachPair?.takeIf { it.first == activeId }?.second.orEmpty()
        RouteDirectionsEngine.buildPlan(
            geometry = geom,
            userOrigin = origin.takeIf { path.size >= 2 },
            approachPath = path,
        )
    }.flowOn(Dispatchers.Default)

    // Only reload pinned route files from disk when the actual list of pinned IDs or revision changes
    private val pinnedRoutesFlow: Flow<List<RouteGeometry>> = combine(
        preferences.preferences.map { it.visibleRouteIds }.distinctUntilChanged(),
        repository.observeRoutes().map { list -> list.map { it.id }.toSet() }.distinctUntilChanged(),
        sessionState.activeRouteId,
        geometryRevision,
    ) { visibleIds, validIds, activeId, rev ->
        visibleIds.filter { it in validIds && it != activeId } to rev
    }
        .distinctUntilChanged()
        .flatMapLatest { (ids, _) ->
            flow {
                if (ids.isEmpty()) {
                    emit(emptyList())
                } else {
                    val geometries = ids.mapNotNull { id ->
                        runCatching { repository.getRoutePoints(id) }.getOrNull()
                    }
                    emit(geometries)
                }
            }.flowOn(Dispatchers.IO)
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
        val pendingTarget: PendingMapTarget?,
        val travelMode: RouteTravelMode,
        val camera: MapCameraState,
    )

    private val baseMapFlow = combine(
        preferences.preferences,
        routeFlow,
        loadedGeometryFlow,
        directionsPlanFlow,
        pinnedRoutesFlow,
    ) { prefs, route, geometryRecord, plan, pinned ->
        val geometry = geometryRecord.second.takeIf { geometryRecord.first == route?.id }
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
            directionsPlan = plan,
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
        savedPlacesRepository.observeAll().distinctUntilChanged(),
        isLoadingPoisState,
    ) { pois, saved, loading ->
        PoiStateBundle(
            pois = pois,
            saved = saved.filter { it.showOnMap && !(it.category == PlaceCategory.PARKING && it.isReminderActive) },
            loading = loading,
        )
    }

    private val navBundleFlow = combine(
        sessionState.navigatingRouteId,
        sessionState.autoFitPendingRouteId,
        sessionState.pendingMapTarget,
        travelModeState,
        sessionState.camera,
    ) { navId, autoFitId, pendingTarget, mode, cam ->
        NavBundle(navId, autoFitId, pendingTarget, mode, cam)
    }

    // Compute live route snapping strictly when route plan, nav status, or GPS location changes — NEVER on map pan!
    private val navProgressFlow: Flow<RouteNavigationProgress?> = combine(
        directionsPlanFlow,
        sessionState.activeRouteId,
        sessionState.navigatingRouteId,
        recordingManager.currentLocation,
    ) { plan, activeId, navId, loc ->
        val isNavActive = navId != null && navId == activeId && plan != null
        if (!isNavActive || loc == null || plan == null) {
            if (lastSnapRouteId != activeId) {
                lastSnapRouteId = activeId
                lastSnapIndex = null
                lastWasOffRoute = false
            }
            return@combine null
        }

        if (lastSnapRouteId != activeId) {
            lastSnapRouteId = activeId
            lastSnapIndex = null
            lastWasOffRoute = false
            lastLocForBearing = null
            lastMovingBearing = null
        }

        // Compute reliable movement bearing only when user moved at least ~6m
        val prevLoc = lastLocForBearing
        if (prevLoc != null) {
            val moved = GeoMath.haversineMeters(prevLoc.latitude, prevLoc.longitude, loc.latitude, loc.longitude)
            if (moved >= 6.0) {
                lastMovingBearing = GeoMath.bearingDegrees(prevLoc.latitude, prevLoc.longitude, loc.latitude, loc.longitude)
                lastLocForBearing = loc
            }
        } else {
            lastLocForBearing = loc
        }

        val progress = RouteDirectionsEngine.snapToRoute(
            userLat = loc.latitude,
            userLon = loc.longitude,
            plan = plan,
            previousPointIndex = lastSnapIndex,
            userBearingDegrees = lastMovingBearing,
            wasOffRoute = lastWasOffRoute,
        )
        lastSnapIndex = progress?.closestPointIndex
        lastWasOffRoute = progress?.isOffRoute == true
        progress
    }.flowOn(Dispatchers.Default)

    private class StreetTrip(
        val name: String, val mode: RouteTravelMode, val geometry: RouteGeometry, val plan: RouteDirectionsPlan,
    )
    private val streetTrip = MutableStateFlow<StreetTrip?>(null)
    private val streetProgress: Flow<Pair<StreetTrip?, RouteNavigationProgress?>> = streetTrip.flatMapLatest { route ->
        var previous: RouteNavigationProgress? = null
        recordingManager.currentLocation.map { fix ->
            val snap = if (route == null || fix == null) null else RouteDirectionsEngine.snapToRoute(
                userLat = fix.latitude, userLon = fix.longitude, plan = route.plan,
                previousPointIndex = previous?.closestPointIndex,
                userBearingDegrees = recordingManager.stats.value.liveBearingDegrees?.toDouble(),
                wasOffRoute = previous?.isOffRoute == true,
            )
            previous = snap
            route to snap
        }
    }.flowOn(Dispatchers.Default)

    // A one-off directions request stays in memory and never changes a saved recording.
    internal suspend fun directionsTo(target: StopPin, mode: RouteTravelMode): Boolean {
        val origin = recordingManager.currentLocation.value ?: return false
        if (System.currentTimeMillis() - (origin.timestamp ?: 0L) !in 0L..10000L ||
            (recordingManager.stats.value.accuracyMeters ?: 100f) > 35f) return false
        val points = ApproachRouteFetcher.fetchApproachPath(origin, GeoPoint(target.lat,target.lon),mode)
        if (points.size < 2) return false
        val trip = kotlinx.coroutines.withContext(Dispatchers.Default) {
            val segment = LasTrack.duxtami.app.core.model.GeoSegmentBuilder(points.size)
            points.forEach { segment.add(it.latitude,it.longitude) }
            val geometry = RouteGeometry(listOf(segment.build(target.name,LasTrack.duxtami.app.core.model.SegmentKind.ROUTE)),emptyList())
            StreetTrip(target.name,mode,geometry,RouteDirectionsEngine.buildPlan(geometry))
        }
        sessionState.stopNavigation()
        streetTrip.value = trip
        return true
    }

    val uiState: StateFlow<MapsUiState> = combine(
        baseMapFlow,
        recordingStateFlow,
        poiBundleFlow,
        navBundleFlow,
        navProgressFlow,
    ) { base, rec, poi, nav, navProgress ->
        val isNavActive = nav.navRouteId != null && nav.navRouteId == base.route?.id && base.directionsPlan != null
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
            isLoadingApproach = isLoadingApproachState.value,
            autoFitPendingRouteId = nav.autoFitRouteId,
            pendingMapTarget = nav.pendingTarget,
            isNavigating = isNavActive,
            travelMode = nav.travelMode,
            navigationProgress = navProgress,
            cameraState = nav.camera,
        )
    }.combine(streetProgress) { state, (route, progress) ->
        if (route == null) state else state.copy(
            route = null, routeGeometry = route.geometry, directionsPlan = route.plan,
            travelMode = route.mode, navigationProgress = progress, isNavigating = true,
            streetDestination = route.name, autoFitPendingRouteId = null,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MapsUiState())

    fun handleIncomingRoute(routeId: String?, startNavigation: Boolean) {
        if (routeId.isNullOrBlank()) return
        streetTrip.value = null
        val changed = sessionState.activeRouteId.value != routeId
        if (changed) {
            onlineApproach = false
            approachPathState.value = null
            approachOriginState.value = recordingManager.currentLocation.value
        }
        sessionState.openRoute(routeId, requestAutoFit = changed)
        if (startNavigation) {
            sessionState.startNavigation(routeId)
            if (onlineApproach) refreshApproachFromLiveLocation()
        }
        viewModelScope.launch {
            preferences.update { if (it.activeRouteId == routeId) it else it.copy(activeRouteId = routeId) }
        }
    }

    fun consumeAutoFit(routeId: String) {
        sessionState.consumeAutoFit(routeId)
    }

    fun consumePendingMapTarget(id: Long) {
        sessionState.consumeTargetLocation(id)
    }

    fun selectTravelMode(mode: RouteTravelMode) {
        if (travelModeState.value == mode) return
        travelModeState.value = mode
        if (sessionState.activeRouteId.value != null) {
            if (onlineApproach) refreshApproachFromLiveLocation()
        }
    }

    /**
     * Computes road-following approach directions from the user's ACTUAL LIVE GPS location
     * to the start of the active route (only after opting into online approach directions).
     */
    fun refreshApproachFromLiveLocation(explicitOrigin: GeoPoint? = null) {
        val routeId = sessionState.activeRouteId.value ?: return
        val origin = (explicitOrigin ?: recordingManager.currentLocation.value)?.takeIf {
            System.currentTimeMillis() - (it.timestamp ?: 0) in 0..15000L
        }
        if (origin == null) {
            approachOriginState.value = null
            approachPathState.value = null
            isLoadingApproachState.value = false
            return
        }
        onlineApproach = true
        approachOriginState.value = origin
        approachPathState.value = null
        approachFetchJob?.cancel()
        approachFetchJob = viewModelScope.launch {
            val geom = lastGeometry ?: runCatching { repository.getRoutePoints(routeId) }.getOrNull() ?: return@launch
            val routeStart = geom.segments.firstOrNull()?.points()?.firstOrNull() ?: return@launch
            val dist = GeoMath.haversineMeters(
                origin.latitude, origin.longitude,
                routeStart.latitude, routeStart.longitude,
            )
            if (dist <= LasTrack.duxtami.app.core.parser.RouteDirectionsEngine.MIN_APPROACH_DISTANCE_METERS) {
                approachPathState.value = null
                isLoadingApproachState.value = false
                return@launch
            }
            isLoadingApproachState.value = true
            val path = try {
                ApproachRouteFetcher.fetchApproachPath(origin, routeStart, travelModeState.value)
            } finally {
                isLoadingApproachState.value = false
            }
            if (sessionState.activeRouteId.value == routeId) {
                approachPathState.value = routeId to path
            }
        }
    }

    fun onCameraMoved(lat: Double, lon: Double, zoom: Double, bearing: Double = 0.0, pitch: Double = 0.0) {
        sessionState.updateCamera(lat, lon, zoom, bearing, pitch)
        cameraPersistJob?.cancel()
        cameraPersistJob = viewModelScope.launch {
            delay(1_200L)
            val movedEnough = lastPersistedLat.isNaN() ||
                abs(lat - lastPersistedLat) > 0.00005 ||
                abs(lon - lastPersistedLon) > 0.00005 ||
                abs(zoom - lastPersistedZoom) > 0.05 ||
                abs(bearing - lastPersistedBearing) > 1.0 ||
                abs(pitch - lastPersistedPitch) > 1.0
            if (!movedEnough) return@launch
            lastPersistedLat = lat
            lastPersistedLon = lon
            lastPersistedZoom = zoom
            lastPersistedBearing = bearing
            lastPersistedPitch = pitch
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
        lastSnapIndex = null
        lastWasOffRoute = false
        sessionState.startNavigation(routeId)
        if (onlineApproach && approachPathState.value == null && !isLoadingApproachState.value) refreshApproachFromLiveLocation()
    }

    fun stopRouteNavigation() {
        streetTrip.value = null
        lastSnapIndex = null
        lastWasOffRoute = false
        sessionState.stopNavigation()
    }

    fun flipActiveRoute() {
        if (streetTrip.value != null) return
        val routeId = sessionState.activeRouteId.value ?: return
        lastSnapIndex = null
        lastWasOffRoute = false
        lastLocForBearing = null
        lastMovingBearing = null
        approachPathState.value = null
        viewModelScope.launch {
            runCatching { repository.reverseRoute(routeId) }
            geometryRevision.value += 1
            delay(120L)
            if (onlineApproach) refreshApproachFromLiveLocation()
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

    fun setShowTrains(enabled: Boolean) {
        viewModelScope.launch { preferences.update { it.copy(showLiveTrains = enabled) } }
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
        lastSnapIndex = null
        lastWasOffRoute = false
        sessionState.openRoute(null)
        viewModelScope.launch {
            preferences.update { if (it.activeRouteId == null) it else it.copy(activeRouteId = null) }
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
