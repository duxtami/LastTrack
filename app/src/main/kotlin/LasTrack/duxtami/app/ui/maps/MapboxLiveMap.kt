package LasTrack.duxtami.app.ui.maps

import android.os.SystemClock
import com.mapbox.maps.MapInitOptions
import androidx.compose.runtime.key
import kotlinx.coroutines.delay
import LasTrack.duxtami.app.R
import LasTrack.duxtami.app.core.model.AppPreferences
import LasTrack.duxtami.app.core.model.GeoPoint
import LasTrack.duxtami.app.core.model.RouteGeometry
import LasTrack.duxtami.app.core.model.RouteLineStyle
import LasTrack.duxtami.app.core.model.ReplayCameraMode
import LasTrack.duxtami.app.core.model.ReplayVehicle
import LasTrack.duxtami.app.core.model.RouteReplaySample
import com.mapbox.maps.extension.style.layers.properties.generated.IconRotationAlignment
import LasTrack.duxtami.app.core.parser.RouteColorizer
import LasTrack.duxtami.app.core.model.SavedPlace
import LasTrack.duxtami.app.ui.logs.AppLogger
import LasTrack.duxtami.app.ui.places.PlaceIcons
import android.graphics.Color
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.mapbox.common.MapboxOptions
import com.mapbox.bindgen.Value
import com.mapbox.geojson.Point
import com.mapbox.maps.CameraOptions
import com.mapbox.maps.EdgeInsets
import com.mapbox.maps.MapView
import com.mapbox.maps.Style
import com.mapbox.maps.extension.style.expressions.generated.Expression.Companion.get
import com.mapbox.maps.extension.style.layers.addLayer
import com.mapbox.maps.extension.style.layers.generated.fillExtrusionLayer
import com.mapbox.maps.extension.style.sources.addSource
import com.mapbox.maps.extension.style.sources.generated.rasterDemSource
import com.mapbox.maps.extension.style.sources.generated.vectorSource
import com.mapbox.maps.extension.style.terrain.generated.removeTerrain
import com.mapbox.maps.extension.style.terrain.generated.setTerrain
import com.mapbox.maps.extension.style.terrain.generated.terrain
import com.mapbox.maps.plugin.animation.MapAnimationOptions
import com.mapbox.maps.plugin.animation.easeTo
import com.mapbox.maps.plugin.annotation.annotations
import com.mapbox.maps.plugin.annotation.generated.CircleAnnotationOptions
import com.mapbox.maps.plugin.annotation.generated.PointAnnotationOptions
import com.mapbox.maps.plugin.annotation.generated.PolylineAnnotationOptions
import com.mapbox.maps.plugin.annotation.generated.createCircleAnnotationManager
import com.mapbox.maps.plugin.annotation.generated.createPointAnnotationManager
import com.mapbox.maps.plugin.annotation.generated.createPolylineAnnotationManager
import com.mapbox.maps.plugin.compass.compass
import com.mapbox.maps.plugin.gestures.addOnMapClickListener
import com.mapbox.maps.plugin.gestures.addOnMapLongClickListener
import com.mapbox.maps.plugin.gestures.gestures
import com.mapbox.maps.plugin.scalebar.scalebar
import org.osmdroid.util.BoundingBox

class MapboxController(private val view: MapView) {
    internal var replayActive = false
    internal var onCameraInteraction: (() -> Unit)? = null
    val center: Point get() = view.mapboxMap.cameraState.center
    val zoom: Double get() = view.mapboxMap.cameraState.zoom
    val bearing: Double get() = view.mapboxMap.cameraState.bearing
    val pitch: Double get() = view.mapboxMap.cameraState.pitch

    fun move(latitude: Double, longitude: Double, zoom: Double = 17.0) {
        onCameraInteraction?.invoke()
        view.mapboxMap.easeTo(
            CameraOptions.Builder().center(Point.fromLngLat(longitude, latitude)).zoom(zoom).build(),
            MapAnimationOptions.mapAnimationOptions { duration(450L) },
        )
    }

    fun zoomBy(amount: Double) {
        onCameraInteraction?.invoke()
        view.mapboxMap.easeTo(
            CameraOptions.Builder().zoom((zoom + amount).coerceIn(2.0, 21.0)).build(),
            MapAnimationOptions.mapAnimationOptions { duration(250L) },
        )
    }

    fun fit(geometry: RouteGeometry?) {
        val points = geometry?.segments.orEmpty().flatMap { segment -> segment.points().map { Point.fromLngLat(it.longitude, it.latitude) }.toList() }
        if (points.isEmpty()) return
        view.post {
            if (!replayActive) {
                view.mapboxMap.setCamera(view.mapboxMap.cameraForCoordinates(points, EdgeInsets(160.0, 70.0, 250.0, 70.0), null, null))
            }
        }
    }

    fun viewport(): Pair<BoundingBox, Double> {
        val state = view.mapboxMap.cameraState
        val camera = CameraOptions.Builder().center(state.center).zoom(state.zoom).bearing(state.bearing).pitch(state.pitch).build()
        val bounds = view.mapboxMap.coordinateBoundsForCamera(camera)
        return BoundingBox(bounds.northeast.latitude(), bounds.northeast.longitude(), bounds.southwest.latitude(), bounds.southwest.longitude()) to state.zoom
    }
}

private class MapboxLayers(private val view: MapView) {
    val pinnedRoutes = view.annotations.createPolylineAnnotationManager()
    val routes = view.annotations.createPolylineAnnotationManager()
    val arrows = view.annotations.createPointAnnotationManager()
    val recording = view.annotations.createPolylineAnnotationManager()
    val places = view.annotations.createPointAnnotationManager()
    val markers = view.annotations.createPointAnnotationManager()
    val locations = view.annotations.createCircleAnnotationManager()
    val actions = mutableMapOf<String, () -> Unit>()

    init {
        places.iconAllowOverlap = false
        arrows.iconRotationAlignment = IconRotationAlignment.MAP
        arrows.iconAllowOverlap = true
        arrows.iconIgnorePlacement = true
        markers.iconAllowOverlap = true
        markers.iconIgnorePlacement = true
        places.addClickListener { annotation -> actions[annotation.id]?.invoke(); true }
    }

    fun dispose() {
        actions.clear()
        listOf(pinnedRoutes, routes, arrows, recording, places, markers, locations).forEach { manager ->
            view.annotations.removeAnnotationManager(manager)
        }
    }
}

private fun buildSatelliteFallbackStyleJson(includeLabels: Boolean): String {
    val labelSources = if (includeLabels) {
        """,
    "esri-labels": {
      "type": "raster",
      "tiles": ["https://server.arcgisonline.com/ArcGIS/rest/services/Reference/World_Boundaries_and_Places/MapServer/tile/{z}/{y}/{x}"],
      "tileSize": 256,
      "maxzoom": 19
    },
    "esri-roads": {
      "type": "raster",
      "tiles": ["https://server.arcgisonline.com/ArcGIS/rest/services/Reference/World_Transportation/MapServer/tile/{z}/{y}/{x}"],
      "tileSize": 256,
      "maxzoom": 19
    }"""
    } else ""
    val labelLayers = if (includeLabels) {
        """,
    {"id": "esri-roads-layer", "type": "raster", "source": "esri-roads"},
    {"id": "esri-labels-layer", "type": "raster", "source": "esri-labels"}"""
    } else ""
    return """
{
  "version": 8,
  "name": "Satellite Fallback",
  "sources": {
    "esri-sat": {
      "type": "raster",
      "tiles": ["https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}"],
      "tileSize": 256,
      "maxzoom": 19
    }$labelSources
  },
  "layers": [
    {"id": "esri-sat-layer", "type": "raster", "source": "esri-sat"}$labelLayers
  ]
}
""".trimIndent()
}

@Composable
fun MapboxLiveMap(
    modifier: Modifier,
    basemapId: String?,
    initialCamera: MapCameraState,
    autoFitRouteId: String?,
    geometry: RouteGeometry?,
    pinnedRoutes: List<RouteGeometry>,
    recordedPoints: List<GeoPoint>,
    recordedSegmentStarts: List<Int>,
    recordedAccuracies: FloatArray? = null,
    currentLocation: GeoPoint?,
    parkedBike: ParkedBikeReminder?,
    nearbyPois: List<MapPoi>,
    savedPlaces: List<SavedPlace>,
    selectedPlace: SelectedMapPlace?,
    preferences: AppPreferences,
    onCreated: (MapboxController) -> Unit,
    onSetup: () -> Unit,
    onSwitchFallbackProvider: () -> Unit = {},
    onCameraChanged: (lat: Double, lon: Double, zoom: Double, bearing: Double, pitch: Double) -> Unit,
    onAutoFitConsumed: (String) -> Unit,
    onViewportChanged: (BoundingBox, Double) -> Unit,
    onPoiClicked: (MapPoi) -> Unit,
    onSavedPlaceClicked: (SavedPlace) -> Unit,
    onMapClicked: (Double, Double) -> Unit,
    replaySample: RouteReplaySample? = null,
    replayCameraMode: ReplayCameraMode = ReplayCameraMode.FOLLOW,
    replayVehicle: ReplayVehicle = ReplayVehicle.ARROW,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val viewportCallback by rememberUpdatedState(onViewportChanged)
    val cameraCallback by rememberUpdatedState(onCameraChanged)
    val autoFitConsumedCallback by rememberUpdatedState(onAutoFitConsumed)
    val clickCallback by rememberUpdatedState(onMapClicked)
    val poiCallback by rememberUpdatedState(onPoiClicked)
    val savedCallback by rememberUpdatedState(onSavedPlaceClicked)
    val token = preferences.mapboxAccessToken.ifBlank { context.getString(R.string.mapbox_access_token) }.trim()
    val effectiveMap3d = preferences.map3d || replaySample != null && replayCameraMode != ReplayCameraMode.TOP
    val currentMap3d by rememberUpdatedState(effectiveMap3d)

    val startBmp = remember(context, preferences.startMarkerStyle) {
        MapMarkerArt.createStartMarker(context, preferences.startMarkerStyle)
    }
    val endBmp = remember(context, preferences.endMarkerStyle) {
        MapMarkerArt.createEndMarker(context, preferences.endMarkerStyle)
    }
    val parkingBmp = remember(context, preferences.parkingMarkerStyle) {
        MapMarkerArt.createParkingMarker(context, preferences.parkingMarkerStyle)
    }
    val pinBmp = remember(context) { MapMarkerArt.createSelectedPin(context) }
    val waypointBmp = remember(context, preferences.waypointMarkerStyle) {
        MapMarkerArt.createWaypointMarker(context, preferences.waypointMarkerStyle)
    }
    val recHeadBmp = remember(context) { MapMarkerArt.createRecordingHead(context) }

    val mapView = remember(token) {
        MapboxOptions.accessToken = token
        // Use TextureView so Mapbox renders reliably inside Compose overlays, sheets, and edge-to-edge layouts.
        MapView(context, MapInitOptions(context, textureView = true, styleUri = null)).apply {
            mapboxMap.setCamera(
                CameraOptions.Builder()
                    .center(Point.fromLngLat(initialCamera.longitude, initialCamera.latitude))
                    .zoom(initialCamera.zoom.coerceIn(2.0, 21.0))
                    .bearing(initialCamera.bearing)
                    .pitch(if (preferences.map3d) initialCamera.pitch.coerceAtLeast(45.0) else 0.0)
                    .build()
            )
            gestures.updateSettings {
                scrollEnabled = true
                pinchToZoomEnabled = true
                rotateEnabled = true
                pitchEnabled = true
                doubleTapToZoomInEnabled = true
                doubleTouchToZoomOutEnabled = true
                quickZoomEnabled = true
                simultaneousRotateAndPinchToZoomEnabled = true
                increasePinchToZoomThresholdWhenRotating = false
            }
        }
    }
    val controller = remember(mapView) { MapboxController(mapView) }
    val replayRenderer = remember(mapView) { MapboxReplayRenderer(mapView, context) }
    var layers by remember(mapView) { mutableStateOf<MapboxLayers?>(null) }
    var styleRevision by remember(mapView) { mutableStateOf(0) }
    var loadingError by remember(mapView) { mutableStateOf<MapboxFailure?>(null) }
    var usingSatelliteFallback by remember(mapView) { mutableStateOf(false) }
    var cooldown by remember(mapView) { mutableStateOf(0L) }
    LaunchedEffect(cooldown) {
        if (cooldown > 0) {
            delay(1000)
            cooldown = MapboxRequests.remaining(token, SystemClock.elapsedRealtime())
        }
    }
    var lastLoadedStyleKey by remember(mapView) { mutableStateOf<String?>(null) }
    var retryCount by remember(mapView) { mutableStateOf(0) }
    val currentBasemapId by rememberUpdatedState(basemapId)
    var styleLoadGeneration by remember(mapView) { mutableStateOf(0) }
    var mapDisposed by remember(mapView) { mutableStateOf(false) }
    var mapStarted by remember(mapView) { mutableStateOf(false) }

    val installStyle: (Style) -> Unit = { style ->
        layers?.dispose()
        layers = MapboxLayers(mapView)
        apply3dIfNeeded(style, currentMap3d)
        replayRenderer.onStyleLoaded()
        styleRevision += 1
    }

    val applySatelliteFallback: (Boolean) -> Unit = { includeLabels ->
        val json = buildSatelliteFallbackStyleJson(includeLabels)
        usingSatelliteFallback = true
        styleLoadGeneration += 1
        val generation = styleLoadGeneration
        runCatching {
            mapView.mapboxMap.loadStyle(json) { style ->
                if (!mapDisposed && styleLoadGeneration == generation) installStyle(style)
            }
        }.onFailure { AppLogger.e("Mapbox", "Satellite fallback style failed", it) }
    }

    DisposableEffect(mapView, lifecycleOwner) {
        var isDisposed = false
        fun ensureStarted() {
            if (!isDisposed && !mapDisposed && !mapStarted) {
                mapStarted = true
                runCatching { mapView.onStart() }
            }
        }
        fun ensureStopped() {
            if (mapStarted) {
                mapStarted = false
                runCatching { if (!mapDisposed) mapView.onStop() }
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            if (isDisposed) return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_START -> ensureStarted()
                Lifecycle.Event.ON_STOP -> ensureStopped()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) ensureStarted()
        onDispose {
            isDisposed = true
            lifecycleOwner.lifecycle.removeObserver(observer)
            ensureStopped()
        }
    }

    DisposableEffect(mapView) {
        onCreated(controller)
        replayRenderer.start()
        controller.onCameraInteraction = replayRenderer::onCameraInteraction
        mapView.mapboxMap.addOnMapClickListener { point -> clickCallback(point.latitude(), point.longitude()); true }
        mapView.mapboxMap.addOnMapLongClickListener { point -> clickCallback(point.latitude(), point.longitude()); true }
        val idleSubscription = mapView.mapboxMap.subscribeMapIdle {
            if (mapDisposed || replayRenderer.isActive) return@subscribeMapIdle
            runCatching {
                val state = mapView.mapboxMap.cameraState
                cameraCallback(state.center.latitude(), state.center.longitude(), state.zoom, state.bearing, state.pitch)
                val (box, zoom) = controller.viewport()
                viewportCallback(box, zoom)
            }.onFailure { AppLogger.w("Mapbox", "Idle callback error", it) }
        }
        val errorSubscription = mapView.mapboxMap.subscribeMapLoadingError { event ->
            if (mapDisposed) return@subscribeMapLoadingError
            val errorType = runCatching { event.type.name }.getOrDefault("")
            val failure = MapboxRequests.classify(event.message)
            val isFatal = failure == MapboxFailure.AUTH ||
                failure == MapboxFailure.LIMIT ||
                errorType == "STYLE" ||
                errorType == "SOURCE"
            // Ignore transient single-tile/sprite/glyph failures unless the style or credentials failed.
            if (!isFatal) {
                AppLogger.w("Mapbox", "Non-fatal resource warning ($errorType)")
                return@subscribeMapLoadingError
            }
            if (failure == MapboxFailure.LIMIT) {
                cooldown = MapboxRequests.limit(token, SystemClock.elapsedRealtime())
            }
            val activeBasemap = currentBasemapId
            if (IndependentSatelliteSources.isMapboxSatellite(activeBasemap) &&
                !usingSatelliteFallback &&
                failure != MapboxFailure.AUTH
            ) {
                AppLogger.w("Mapbox", "Falling back to Esri satellite imagery after $failure ($errorType)")
                loadingError = failure
                applySatelliteFallback(activeBasemap == IndependentSatelliteSources.MAPBOX_SATELLITE_STREETS)
                return@subscribeMapLoadingError
            }
            if (loadingError == null || failure.ordinal > (loadingError?.ordinal ?: -1)) {
                AppLogger.w("Mapbox", "Load failed: $failure ($errorType)")
                loadingError = failure
            }
        }
        onDispose {
            if (mapStarted) {
                mapStarted = false
                runCatching { mapView.onStop() }
            }
            mapDisposed = true
            replayRenderer.dispose()
            controller.onCameraInteraction = null
            runCatching {
                val state = mapView.mapboxMap.cameraState
                cameraCallback(state.center.latitude(), state.center.longitude(), state.zoom, state.bearing, state.pitch)
            }
            runCatching { idleSubscription.cancel() }
            runCatching { errorSubscription.cancel() }
            runCatching { layers?.dispose() }
            runCatching { mapView.onDestroy() }
        }
    }

    // Load Mapbox style only when style key actually changes (prevents redundant bursts & 429s)
    LaunchedEffect(mapView, basemapId, preferences.mapboxStyleUri, retryCount) {
        val styleUri = IndependentSatelliteSources.mapboxSatelliteUri(basemapId) ?: when (basemapId) {
            "mapbox_dark" -> Style.DARK
            "mapbox_outdoors" -> Style.OUTDOORS
            "mapbox_studio" -> preferences.mapboxStyleUri.ifBlank { Style.STANDARD }
            else -> Style.STANDARD
        }
        val styleKey = "$styleUri|$retryCount"
        if (lastLoadedStyleKey == styleKey) return@LaunchedEffect
        lastLoadedStyleKey = styleKey
        cooldown = MapboxRequests.remaining(token, SystemClock.elapsedRealtime())
        if (cooldown > 0L) {
            loadingError = MapboxFailure.LIMIT
            if (IndependentSatelliteSources.isMapboxSatellite(basemapId)) {
                applySatelliteFallback(basemapId == IndependentSatelliteSources.MAPBOX_SATELLITE_STREETS)
            }
            return@LaunchedEffect
        }
        usingSatelliteFallback = false
        loadingError = null
        styleLoadGeneration += 1
        val generation = styleLoadGeneration

        mapView.mapboxMap.loadStyle(styleUri) { style ->
            if (mapDisposed || lastLoadedStyleKey != styleKey || styleLoadGeneration != generation) return@loadStyle
            installStyle(style)
        }
    }

    // Toggle 3D pitch & terrain smoothly without reloading style
    LaunchedEffect(mapView, effectiveMap3d, replaySample != null) {
        if (replaySample == null) {
            mapView.mapboxMap.easeTo(
                CameraOptions.Builder().pitch(if (preferences.map3d) 48.0 else 0.0).build(),
                MapAnimationOptions.mapAnimationOptions { duration(400L) },
            )
        }
        mapView.mapboxMap.getStyle { style ->
            apply3dIfNeeded(style, currentMap3d)
        }
    }

    LaunchedEffect(mapView, styleRevision, replaySample, replayCameraMode, replayVehicle, effectiveMap3d) {
        controller.replayActive = replaySample != null
        replayRenderer.update(replaySample, replayCameraMode, replayVehicle, effectiveMap3d)
        if (replaySample != null) {
            delay(140L)
            replayRenderer.settleCamera()
        }
    }

    LaunchedEffect(mapView, preferences.showCompass, preferences.showScale) {
        mapView.compass.enabled = preferences.showCompass
        mapView.scalebar.enabled = preferences.showScale
    }

    // Pinned routes
    LaunchedEffect(layers, styleRevision, pinnedRoutes, preferences.routeLineWidth) {
        val manager = layers?.pinnedRoutes ?: return@LaunchedEffect
        manager.deleteAll()
        pinnedRoutes.forEach { pinned ->
            pinned.segments.forEach { segment ->
                val points = segment.points().map { Point.fromLngLat(it.longitude, it.latitude) }.toList()
                if (points.size >= 2) {
                    manager.create(
                        PolylineAnnotationOptions()
                            .withPoints(points)
                            .withLineColor("#00897B")
                            .withLineWidth((preferences.routeLineWidth.dp * 0.9f).toDouble()),
                    )
                }
            }
        }
    }

    // Active route with RouteColorizer modes & Arrows!
    LaunchedEffect(
        layers, styleRevision, geometry,
        preferences.routeLineWidth, preferences.routeLineStyle,
        preferences.routeColorMode, preferences.routeLineColor,
    ) {
        val overlays = layers ?: return@LaunchedEffect
        overlays.routes.deleteAll()
        val geom = geometry ?: return@LaunchedEffect

        val runs = RouteColorizer.colorize(geom, preferences.routeColorMode, preferences.routeLineColor)
        runs.forEach { run ->
            val pts = run.points.map { Point.fromLngLat(it.longitude, it.latitude) }
            if (pts.size >= 2) {
                overlays.routes.create(
                    PolylineAnnotationOptions()
                        .withPoints(pts)
                        .withLineColor(String.format("#%06X", 0xFFFFFF and run.argb))
                        .withLineWidth(preferences.routeLineWidth.dp.toDouble()),
                )
            }
        }

    }

    LaunchedEffect(layers, styleRevision, initialCamera, geometry, pinnedRoutes, recordedPoints,
        recordedSegmentStarts, preferences.routeLineStyle, preferences.routeLineColor) {
        val manager = layers?.arrows ?: return@LaunchedEffect
        val dm = context.resources.displayMetrics
        val heads = if (preferences.routeLineStyle == RouteLineStyle.ARROWS) visibleArrows(
            initialCamera, 512.0, maxOf(dm.widthPixels, dm.heightPixels).toDouble() / dm.density,
            geometry, pinnedRoutes, recordedPoints, recordedSegmentStarts,
        ) else emptyList()
        manager.deleteAll()
        if (heads.isNotEmpty()) {
            val bitmap = MapMarkerArt.createDirectionArrow(context, preferences.routeLineColor)
            manager.create(heads.map {
                PointAnnotationOptions()
                    .withPoint(Point.fromLngLat(it.longitude, it.latitude))
                    .withIconImage(bitmap)
                    .withIconRotate(it.bearing)
                    .withIconSize(1.0 / dm.density)
            })
        }
    }

    // Auto-fit ONLY ONCE when a new route is explicitly opened (never hijacks camera on tab switch!)
    LaunchedEffect(mapView, geometry, autoFitRouteId, preferences.autoFitRoute, replaySample != null) {
        if (autoFitRouteId != null && geometry != null) {
            if (preferences.autoFitRoute && replaySample == null) controller.fit(geometry)
            autoFitConsumedCallback(autoFitRouteId)
        }
    }

    LaunchedEffect(layers, styleRevision, recordedPoints, recordedSegmentStarts) {
        val manager = layers?.recording ?: return@LaunchedEffect
        manager.deleteAll()
        (recordedSegmentStarts + recordedPoints.size).zipWithNext().forEach { (start, end) ->
            if (start >= 0 && end <= recordedPoints.size && end - start >= 2) {
                manager.create(
                    PolylineAnnotationOptions()
                        .withPoints(recordedPoints.subList(start, end).map { Point.fromLngLat(it.longitude, it.latitude) })
                        .withLineColor("#FF1744")
                        .withLineWidth(5.0),
                )
            }
        }
    }

    LaunchedEffect(layers, styleRevision, nearbyPois, savedPlaces, preferences.showMapPlaces, basemapId) {
        val overlays = layers ?: return@LaunchedEffect
        runCatching {
            overlays.places.deleteAll()
            overlays.actions.clear()
        }
        val density = context.resources.displayMetrics.density.toDouble()
        val dark = basemapId == "mapbox_dark" || IndependentSatelliteSources.isMapboxSatellite(basemapId)
        if (preferences.showMapPlaces) nearbyPois.forEach { poi ->
            val annotation = overlays.places.create(
                PointAnnotationOptions()
                    .withPoint(Point.fromLngLat(poi.longitude, poi.latitude))
                    .withIconImage(createPoiBadgeBitmap(context, poi.name, poi.group, dark))
                    .withIconSize(1.0 / density),
            )
            overlays.actions[annotation.id] = { poiCallback(poi) }
        }
        savedPlaces.forEach { place ->
            val annotation = overlays.places.create(
                PointAnnotationOptions()
                    .withPoint(Point.fromLngLat(place.longitude, place.latitude))
                    .withIconImage(createSavedPlaceBadgeBitmap(context, place, PlaceIcons.resolve(place.iconKey, place.category), dark))
                    .withIconSize(1.0 / density),
            )
            overlays.actions[annotation.id] = { savedCallback(place) }
        }
    }

    LaunchedEffect(
        layers, styleRevision, currentLocation, selectedPlace, parkedBike,
        geometry, pinnedRoutes, recordedPoints,
        preferences.showStartEndMarkers, preferences.showWaypoints,
        startBmp, endBmp, parkingBmp, waypointBmp,
    ) {
        val overlays = layers ?: return@LaunchedEffect
        val circleManager = overlays.locations
        val markerManager = overlays.markers
        circleManager.deleteAll()
        markerManager.deleteAll()
        val density = context.resources.displayMetrics.density.toDouble()

        currentLocation?.let {
            circleManager.create(
                CircleAnnotationOptions()
                    .withPoint(Point.fromLngLat(it.longitude, it.latitude))
                    .withCircleColor(Color.rgb(41, 121, 255))
                    .withCircleRadius(7.0)
                    .withCircleStrokeColor(Color.WHITE)
                    .withCircleStrokeWidth(2.5),
            )
        }

        if (preferences.showStartEndMarkers) {
            (listOfNotNull(geometry) + pinnedRoutes).forEach { route ->
                route.segments.firstOrNull { it.size > 0 }?.get(0)?.let {
                    markerManager.create(
                        PointAnnotationOptions()
                            .withPoint(Point.fromLngLat(it.longitude, it.latitude))
                            .withIconImage(startBmp)
                            .withIconSize(1.0 / density),
                    )
                }
                route.segments.lastOrNull { it.size > 0 }?.let { it[it.size - 1] }?.let {
                    markerManager.create(
                        PointAnnotationOptions()
                            .withPoint(Point.fromLngLat(it.longitude, it.latitude))
                            .withIconImage(endBmp)
                            .withIconSize(1.0 / density),
                    )
                }
            }
        }

        if (recordedPoints.isNotEmpty()) {
            val recStart = recordedPoints.first()
            markerManager.create(
                PointAnnotationOptions()
                    .withPoint(Point.fromLngLat(recStart.longitude, recStart.latitude))
                    .withIconImage(startBmp)
                    .withIconSize(1.0 / density),
            )
            if (recordedPoints.size >= 2) {
                val recLast = recordedPoints.last()
                markerManager.create(
                    PointAnnotationOptions()
                        .withPoint(Point.fromLngLat(recLast.longitude, recLast.latitude))
                        .withIconImage(recHeadBmp)
                        .withIconSize(1.0 / density),
                )
            }
        }

        if (preferences.showWaypoints) {
            geometry?.waypoints.orEmpty().forEach {
                markerManager.create(
                    PointAnnotationOptions()
                        .withPoint(Point.fromLngLat(it.longitude, it.latitude))
                        .withIconImage(if (it.name == "Parked Bike") parkingBmp else waypointBmp)
                        .withIconSize(1.0 / density),
                )
            }
        }

        parkedBike?.let {
            markerManager.create(
                PointAnnotationOptions()
                    .withPoint(Point.fromLngLat(it.longitude, it.latitude))
                    .withIconImage(parkingBmp)
                    .withIconSize(1.0 / density),
            )
        }

        selectedPlace?.let {
            markerManager.create(
                PointAnnotationOptions()
                    .withPoint(Point.fromLngLat(it.longitude, it.latitude))
                    .withIconImage(pinBmp)
                    .withIconSize(1.0 / density),
            )
        }
    }

    LaunchedEffect(preferences.showMapPlaces, mapView) {
        if (replaySample != null) return@LaunchedEffect
        val (box, zoom) = controller.viewport()
        viewportCallback(box, zoom)
    }

    Box(modifier) {
        key(mapView) { AndroidView(factory = { mapView }, modifier = Modifier.matchParentSize()) }
        loadingError?.let { message ->
            val colorScheme = MaterialTheme.colorScheme
            val isFallback = usingSatelliteFallback
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp, vertical = 104.dp),
                color = if (isFallback) colorScheme.surfaceContainerHighest.copy(alpha = 0.94f) else colorScheme.errorContainer,
                shadowElevation = 6.dp,
                shape = MaterialTheme.shapes.medium,
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Text(
                        text = if (isFallback) {
                            "Showing backup satellite imagery · ${message.description}"
                        } else {
                            message.description
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isFallback) colorScheme.onSurface else colorScheme.onErrorContainer,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (message == MapboxFailure.AUTH) {
                            TextButton(onClick = onSetup) { Text("Check token") }
                        } else {
                            TextButton(enabled = cooldown == 0L, onClick = {
                                retryCount += 1
                                loadingError = null
                            }) { Text(if (cooldown > 0L) "Retry in ${cooldown}s" else "Retry Mapbox") }
                        }
                        TextButton(onClick = onSwitchFallbackProvider) { Text("OpenStreetMap") }
                    }
                }
            }
        }
    }
}

private fun apply3dIfNeeded(style: Style, enabled: Boolean) {
    val demSourceId = "lasttrack-dem"
    val buildingsLayerId = "lasttrack-buildings"
    val buildingsSourceId = "lasttrack-buildings-source"
    val standardConfiguration = style.getStyleImportConfigProperties("basemap").value
    if (standardConfiguration?.containsKey("show3dObjects") == true) {
        style.setStyleImportConfigProperty("basemap", "show3dObjects", Value(enabled))
    }
    if (!enabled) {
        runCatching { style.removeTerrain() }
        runCatching { if (style.styleLayerExists(buildingsLayerId)) style.removeStyleLayer(buildingsLayerId) }
        runCatching { if (style.styleSourceExists(buildingsSourceId)) style.removeStyleSource(buildingsSourceId) }
        runCatching { if (style.styleSourceExists(demSourceId)) style.removeStyleSource(demSourceId) }
        return
    }
    runCatching {
        if (!style.styleSourceExists(demSourceId)) {
            style.addSource(rasterDemSource(demSourceId) {
                url("mapbox://mapbox.mapbox-terrain-dem-v1")
                tileSize(514)
            })
        }
        style.setTerrain(terrain(demSourceId) { exaggeration(1.0) })
    }.onFailure { AppLogger.w("Mapbox", "3D terrain could not be applied", it) }
    if (standardConfiguration?.containsKey("show3dObjects") != true) {
        runCatching {
            if (!style.styleLayerExists(buildingsLayerId)) {
                val sourceId = if (style.styleSourceExists("composite")) "composite" else buildingsSourceId
                if (!style.styleSourceExists(sourceId)) {
                    style.addSource(vectorSource(sourceId) { url("mapbox://mapbox.mapbox-streets-v8") })
                }
                style.addLayer(fillExtrusionLayer(buildingsLayerId, sourceId) {
                    sourceLayer("building")
                    minZoom(15.0)
                    fillExtrusionColor("#82958d")
                    fillExtrusionHeight(get("height"))
                    fillExtrusionBase(get("min_height"))
                    fillExtrusionOpacity(0.75)
                })
            }
        }.onFailure { AppLogger.w("Mapbox", "3D buildings could not be applied", it) }
    }
}
