package LasTrack.duxtami.app.ui.maps

import android.os.SystemClock
import android.os.Handler
import android.os.Looper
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
import androidx.compose.ui.graphics.asImageBitmap
import android.graphics.Bitmap
import android.content.ComponentCallbacks2
import android.content.res.Configuration
import android.view.View
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.TextButton
import androidx.compose.material3.CircularProgressIndicator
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
import com.mapbox.maps.plugin.Plugin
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
import com.mapbox.maps.renderer.RendererSetupErrorListener
import org.osmdroid.util.BoundingBox

class MapboxController(private val view: MapView) {
    private val mainHandler = Handler(Looper.getMainLooper())
    internal var replayActive = false
    internal var onCameraInteraction: (() -> Unit)? = null
    internal var disposed = false
    val center: Point get() = view.mapboxMap.cameraState.center
    val zoom: Double get() = view.mapboxMap.cameraState.zoom
    val bearing: Double get() = view.mapboxMap.cameraState.bearing
    val pitch: Double get() = view.mapboxMap.cameraState.pitch

    fun snapshot(onSnapshot: (Bitmap?) -> Unit) {
        if (disposed || !view.isAttachedToWindow || view.width == 0 || view.height == 0) {
            onSnapshot(null)
            return
        }
        runCatching {
            view.snapshot { bitmap ->
                mainHandler.post {
                    if (disposed) {
                        bitmap?.recycle()
                        onSnapshot(null)
                    } else {
                        onSnapshot(bitmap)
                    }
                }
            }
        }.onFailure { onSnapshot(null) }
    }

    fun move(latitude: Double, longitude: Double, zoom: Double = 17.0) {
        if (disposed) return
        onCameraInteraction?.invoke()
        runCatching {
            view.mapboxMap.easeTo(
                CameraOptions.Builder().center(Point.fromLngLat(longitude, latitude)).zoom(zoom).build(),
                MapAnimationOptions.mapAnimationOptions { duration(450L) },
            )
        }
    }

    fun zoomBy(amount: Double) {
        if (disposed) return
        onCameraInteraction?.invoke()
        runCatching {
            view.mapboxMap.easeTo(
                CameraOptions.Builder().zoom((zoom + amount).coerceIn(2.0, 21.0)).build(),
                MapAnimationOptions.mapAnimationOptions { duration(250L) },
            )
        }
    }

    fun resetNorth() {
        if (disposed) return
        onCameraInteraction?.invoke()
        runCatching {
            view.mapboxMap.easeTo(
                CameraOptions.Builder().bearing(0.0).build(),
                MapAnimationOptions.mapAnimationOptions { duration(300L) },
            )
        }
    }

    fun fit(geometry: RouteGeometry?) {
        if (disposed) return
        val points = geometry?.segments.orEmpty().flatMap { segment -> segment.points().map { Point.fromLngLat(it.longitude, it.latitude) }.toList() }
        if (points.isEmpty()) return
        view.post {
            if (!replayActive && !disposed) {
                runCatching {
                    val cam = view.mapboxMap.cameraForCoordinates(points, EdgeInsets(160.0, 70.0, 250.0, 70.0), null, null)
                    view.mapboxMap.setCamera(cam)
                }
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
    val completed = view.annotations.createPolylineAnnotationManager()
    val puck = view.annotations.createPointAnnotationManager().apply {
        iconAllowOverlap = true
        iconIgnorePlacement = true
        iconRotationAlignment = IconRotationAlignment.MAP
    }
    var position: com.mapbox.maps.plugin.annotation.generated.PointAnnotation? = null
    var hasHeading = false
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
        listOf(pinnedRoutes, routes, completed, puck, arrows, recording, places, markers, locations).forEach { manager ->
            view.annotations.removeAnnotationManager(manager)
        }
    }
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
    onCameraChanged: (lat: Double, lon: Double, zoom: Double, bearing: Double, pitch: Double) -> Unit,
    onAutoFitConsumed: (String) -> Unit,
    onViewportChanged: (BoundingBox, Double) -> Unit,
    onPoiClicked: (MapPoi) -> Unit,
    onSavedPlaceClicked: (SavedPlace) -> Unit,
    onMapClicked: (Double, Double) -> Unit,
    replaySample: RouteReplaySample? = null,
    replayCameraMode: ReplayCameraMode = ReplayCameraMode.FOLLOW,
    replayVehicle: ReplayVehicle = ReplayVehicle.ARROW,
    onFallbackProvider: (() -> Unit)? = null,
    liveCamera: LiveCamera = LiveCamera.FREE,
    liveBearing: Double? = null,
    onManualCamera: () -> Unit = {},
    travelled: Int = 0,
    mapOverlay: @Composable (MapView) -> Unit = {},
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val manualCallback by rememberUpdatedState(onManualCamera)
    val viewportCallback by rememberUpdatedState(onViewportChanged)
    val cameraCallback by rememberUpdatedState(onCameraChanged)
    val autoFitConsumedCallback by rememberUpdatedState(onAutoFitConsumed)
    val clickCallback by rememberUpdatedState(onMapClicked)
    val poiCallback by rememberUpdatedState(onPoiClicked)
    val savedCallback by rememberUpdatedState(onSavedPlaceClicked)
    val createdCallback by rememberUpdatedState(onCreated)
    val token = preferences.mapboxAccessToken.ifBlank { context.getString(R.string.mapbox_access_token) }.trim()
    val effectiveMap3d = (preferences.map3d && liveCamera != LiveCamera.NORTH) || replaySample != null && replayCameraMode != ReplayCameraMode.TOP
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

    var useTextureView by remember(token) { mutableStateOf(true) }
    var retryCount by remember(token) { mutableStateOf(0) }
    val mapView = remember(token, useTextureView) {
        MapboxOptions.accessToken = token
        OfflineAreas.attach()
        MapView(context, MapInitOptions(
            context,
            plugins = MapInitOptions.defaultPluginList.filterNot { it.id == Plugin.MAPBOX_LIFECYCLE_PLUGIN_ID },
            textureView = useTextureView,
            styleUri = null,
        )).apply {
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
    var lastGood by remember(mapView) { mutableStateOf<Bitmap?>(null) }
    var lastSnapshotAt by remember(mapView) { androidx.compose.runtime.mutableLongStateOf(-30000L) }
    var dismissStill by remember(mapView) { mutableStateOf(false) }
    var automaticAttempts by remember(mapView, basemapId) { mutableStateOf(0) }
    var styleRevision by remember(mapView) { mutableStateOf(0) }
    var loadingError by remember(mapView) { mutableStateOf<MapboxFailure?>(null) }
    var styleLoading by remember(mapView) { mutableStateOf(false) }
    val defaultPrefetch = remember(mapView) { mapView.mapboxMap.getPrefetchZoomDelta() }
    var cooldown by remember(mapView) { mutableStateOf(0L) }
    LaunchedEffect(cooldown) {
        if (cooldown > 0) {
            delay(1000)
            cooldown = MapboxRequests.remaining(token, SystemClock.elapsedRealtime())
        }
    }
    var lastLoadedStyleKey by remember(mapView) { mutableStateOf<String?>(null) }
    var styleLoadGeneration by remember(mapView) { mutableStateOf(0) }
    var mapDisposed by remember(mapView) { mutableStateOf(false) }
    var mapStarted by remember(mapView) { mutableStateOf(false) }
    var currentStyleLoaded by remember(mapView) { mutableStateOf(false) }

    val installStyle: (Style) -> Unit = { style ->
        layers?.dispose()
        layers = MapboxLayers(mapView)
        currentStyleLoaded = true
        loadingError = null
        apply3dIfNeeded(style, currentMap3d)
        replayRenderer.onStyleLoaded()
        styleRevision += 1
    }

    DisposableEffect(mapView, lifecycleOwner) {
        var isDisposed = false
        fun ensureStarted() {
            if (!isDisposed && !mapDisposed && !mapStarted && mapView.isAttachedToWindow &&
                lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                runCatching { mapView.onStart() }
                    .onSuccess { mapStarted = true }
                    .onFailure {
                        loadingError = MapboxFailure.RENDERER
                        AppLogger.w("Mapbox", "Map renderer could not start")
                    }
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
        val attachment = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(view: View) = ensureStarted()
            override fun onViewDetachedFromWindow(view: View) = ensureStopped()
        }
        mapView.addOnAttachStateChangeListener(attachment)
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) ensureStarted()
        onDispose {
            isDisposed = true
            mapView.removeOnAttachStateChangeListener(attachment)
            lifecycleOwner.lifecycle.removeObserver(observer)
            ensureStopped()
        }
    }

    DisposableEffect(mapView) {
        controller.disposed = false
        createdCallback(controller)
        val rendererErrorListener = RendererSetupErrorListener {
            if (!mapDisposed) {
                styleLoading = false
                loadingError = MapboxFailure.RENDERER
                AppLogger.w("Mapbox", "Map display initialization failed")
            }
        }
        mapView.addRendererSetupErrorListener(rendererErrorListener)
        val memoryCallbacks = object : ComponentCallbacks2 {
            override fun onConfigurationChanged(configuration: Configuration) = Unit
            override fun onLowMemory() {
                if (!mapDisposed) runCatching { mapView.onLowMemory() }
            }
            override fun onTrimMemory(level: Int) {
                if (level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
                    level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL) onLowMemory()
            }
        }
        context.registerComponentCallbacks(memoryCallbacks)
        replayRenderer.onManualCamera = { manualCallback() }
        replayRenderer.start()
        controller.onCameraInteraction = replayRenderer::onCameraInteraction
        mapView.mapboxMap.addOnMapClickListener { point -> clickCallback(point.latitude(), point.longitude()); true }
        mapView.mapboxMap.addOnMapLongClickListener { point -> clickCallback(point.latitude(), point.longitude()); true }
        val idleSubscription = mapView.mapboxMap.subscribeMapIdle {
            if (mapDisposed || replayRenderer.isActive) return@subscribeMapIdle
            val now = SystemClock.elapsedRealtime()
            if (currentStyleLoaded && loadingError == null && now - lastSnapshotAt > 30000L && mapStarted) {
                lastSnapshotAt = now
                controller.snapshot { bitmap ->
                    if (bitmap != null && !mapDisposed && loadingError == null) lastGood = bitmap
                }
            }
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
            // Ignore transient tile/DEM/sprite/glyph errors once the base style is loaded so the map stays usable.
            val isFatal = failure == MapboxFailure.AUTH ||
                failure == MapboxFailure.LIMIT ||
                errorType == "STYLE" ||
                (errorType == "SOURCE" && !currentStyleLoaded)
            if (!isFatal) {
                AppLogger.w("Mapbox", "Non-fatal resource warning ($errorType)")
                return@subscribeMapLoadingError
            }
            if (failure == MapboxFailure.LIMIT) {
                cooldown = MapboxRequests.limit(token, SystemClock.elapsedRealtime())
            }
            styleLoading = false
            if (loadingError == null || failure.ordinal > (loadingError?.ordinal ?: -1)) {
                AppLogger.w("Mapbox", "Load failed: $failure ($errorType)")
                loadingError = failure
            }
        }
        val loadedSubscription = mapView.mapboxMap.subscribeMapLoaded {
            if (!mapDisposed) {
                styleLoading = false
                if (loadingError == MapboxFailure.NETWORK) loadingError = null
            }
        }
        onDispose {
            if (mapStarted) {
                mapStarted = false
                runCatching { mapView.onStop() }
            }
            mapDisposed = true
            controller.disposed = true
            replayRenderer.dispose()
            controller.onCameraInteraction = null
            runCatching {
                val state = mapView.mapboxMap.cameraState
                cameraCallback(state.center.latitude(), state.center.longitude(), state.zoom, state.bearing, state.pitch)
            }
            runCatching { idleSubscription.cancel() }
            runCatching { errorSubscription.cancel() }
            runCatching { loadedSubscription.cancel() }
            runCatching { mapView.removeRendererSetupErrorListener(rendererErrorListener) }
            context.unregisterComponentCallbacks(memoryCallbacks)
            runCatching { layers?.dispose() }
            runCatching { mapView.onDestroy() }
        }
    }

    // Load Mapbox style only when style key actually changes (prevents redundant bursts & 429s)
    LaunchedEffect(mapView, mapStarted, basemapId, preferences.mapboxStyleUri, retryCount) {
        if (!mapStarted || mapDisposed) return@LaunchedEffect
        if (loadingError == MapboxFailure.RENDERER) return@LaunchedEffect
        val studioUri = preferences.mapboxStyleUri.trim()
        val safeStudioUri = if (studioUri.startsWith("mapbox://styles/") && MapboxRequests.validStyleUri(studioUri)) {
            studioUri
        } else {
            Style.STANDARD
        }
        val styleUri = IndependentSatelliteSources.mapboxSatelliteUri(basemapId) ?: when (basemapId) {
            "mapbox_dark" -> Style.DARK
            "mapbox_outdoors" -> Style.OUTDOORS
            "mapbox_studio" -> safeStudioUri
            else -> Style.STANDARD
        }
        val styleKey = "$styleUri|$retryCount"
        if (lastLoadedStyleKey == styleKey) return@LaunchedEffect
        cooldown = MapboxRequests.remaining(token, SystemClock.elapsedRealtime())
        if (cooldown > 0L) {
            loadingError = MapboxFailure.LIMIT
            styleLoading = false
            return@LaunchedEffect
        }
        dismissStill = false
        lastLoadedStyleKey = styleKey
        mapView.mapboxMap.setPrefetchZoomDelta(if (IndependentSatelliteSources.isMapboxSatellite(basemapId)) 0 else defaultPrefetch)
        loadingError = null
        currentStyleLoaded = false
        styleLoadGeneration += 1
        val generation = styleLoadGeneration
        styleLoading = true

        try {
            mapView.mapboxMap.loadStyle(styleUri) { style ->
                if (mapDisposed || loadingError == MapboxFailure.RENDERER ||
                    lastLoadedStyleKey != styleKey || styleLoadGeneration != generation) return@loadStyle
                installStyle(style)
            }
        } catch (failure: Exception) {
            styleLoading = false
            loadingError = MapboxRequests.classify(failure.message.orEmpty())
            AppLogger.w("Mapbox", "Style initialization failed")
        }
    }

    LaunchedEffect(mapView, mapStarted, styleLoading, styleLoadGeneration) {
        if (!mapStarted || !styleLoading) return@LaunchedEffect
        delay(25_000L)
        if (!mapDisposed && styleLoading) {
            styleLoading = false
            loadingError = MapboxFailure.NETWORK
        }
    }

    // One delayed retry for failed style initialization only.
    LaunchedEffect(mapStarted, loadingError, styleLoadGeneration) {
        if (!mapStarted || currentStyleLoaded || loadingError != MapboxFailure.NETWORK || automaticAttempts >= 1)
            return@LaunchedEffect
        delay(6000L)
        if (!mapDisposed && !currentStyleLoaded && loadingError == MapboxFailure.NETWORK) {
            automaticAttempts++
            retryCount++
        }
    }

    // Toggle 3D pitch & terrain smoothly without reloading style
    LaunchedEffect(mapView, effectiveMap3d, replaySample != null) {
        if (replaySample == null && liveCamera == LiveCamera.FREE) {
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

    // A separate annotation follows measured fixes. Display interpolation never enters the recorder.
    val directionArt = remember(context) { createReplayVehicleBitmap(ReplayVehicle.ARROW, context.resources.displayMetrics.density) }
    val dotArt = remember(context) { createPersonDotBitmap(context) }
    LaunchedEffect(layers, currentLocation, liveBearing, replaySample != null, mapStarted) {
        val overlay = layers ?: return@LaunchedEffect
        if (!mapStarted) return@LaunchedEffect
        val fix = currentLocation
        if (fix == null || replaySample != null) {
            overlay.puck.deleteAll()
            overlay.position = null
            return@LaunchedEffect
        }
        val target = Point.fromLngLat(fix.longitude,fix.latitude)
        val heading = liveBearing?.takeIf(Double::isFinite)
        val old = overlay.position
        if (old == null || overlay.hasHeading != (heading != null)) {
            overlay.puck.deleteAll()
            overlay.hasHeading = heading != null
            overlay.position = overlay.puck.create(PointAnnotationOptions().withPoint(target)
                .withIconImage(if (heading == null) dotArt else directionArt)
                .withIconSize(1.0 / context.resources.displayMetrics.density)
                .withIconRotate(heading ?: 0.0))
        } else {
            val from = old.point
            val bearing = old.iconRotate ?: 0.0
            val distance = LasTrack.duxtami.app.core.parser.GeoMath.haversineMeters(from.latitude(),from.longitude(),fix.latitude,fix.longitude)
            val frames = if (distance in 0.5..100.0) 15 else 1
            for (i in 1..frames) {
                val f = i.toDouble() / frames
                old.point = Point.fromLngLat(replayLongitudeTowards(from.longitude(),fix.longitude,f),
                    from.latitude() + (fix.latitude - from.latitude()) * f)
                old.iconRotate = replayBearingTowards(bearing,heading ?: 0.0,f)
                overlay.puck.update(old)
                if (frames > 1) delay(34)
            }
        }
    }
    LaunchedEffect(mapStarted, styleRevision, liveCamera, currentLocation, liveBearing, replaySample != null) {
        val fix = currentLocation ?: return@LaunchedEffect
        if (!mapStarted || styleRevision == 0 || replaySample != null || liveCamera == LiveCamera.FREE ||
            System.currentTimeMillis() - (fix.timestamp ?: 0) !in 0L..10000L) return@LaunchedEffect
        val bearing = if (liveCamera == LiveCamera.NORTH) 0.0 else liveBearing ?: controller.bearing
        mapView.mapboxMap.easeTo(CameraOptions.Builder().center(Point.fromLngLat(fix.longitude,fix.latitude))
            .pitch(liveCamera.pitch).zoom(liveCamera.zoom).bearing(bearing).build(),
            MapAnimationOptions.mapAnimationOptions { duration(600L) })
    }
    LaunchedEffect(layers, geometry, travelled, preferences.routeLineWidth) {
        val line = layers?.completed ?: return@LaunchedEffect
        line.deleteAll()
        var remaining = travelled + 1
        if (remaining <= 1) return@LaunchedEffect
        geometry?.segments?.forEach { segment ->
            if (remaining < 2) return@forEach
            val points = segment.points().take(remaining).map { Point.fromLngLat(it.longitude,it.latitude) }.toList()
            if (points.size >= 2) line.create(PolylineAnnotationOptions().withPoints(points)
                .withLineWidth(preferences.routeLineWidth.dp.toDouble()).withLineColor("#74879A"))
            remaining -= segment.size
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
        layers, styleRevision, selectedPlace, parkedBike,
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

    LaunchedEffect(preferences.showMapPlaces, mapView, mapStarted, styleRevision) {
        if (replaySample != null || !mapStarted || styleRevision == 0) return@LaunchedEffect
        runCatching { controller.viewport() }.onSuccess { (box, zoom) -> viewportCallback(box, zoom) }
    }

    Box(modifier) {
        key(mapView) { AndroidView(factory = { mapView }, modifier = Modifier.matchParentSize()) }
        if (!dismissStill && !currentStyleLoaded && loadingError != null && !replayRenderer.isActive) {
            lastGood?.let {
                androidx.compose.foundation.Image(it.asImageBitmap(), "Last successful view",Modifier.matchParentSize())
            }
        }
        if (styleLoading && loadingError == null) {
            Surface(
                modifier = Modifier.align(Alignment.Center),
                shape = MaterialTheme.shapes.large,
                tonalElevation = 6.dp,
            ) {
                Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator()
                    Text("Loading Mapbox…", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        if (styleRevision > 0) key(mapView, styleRevision) { mapOverlay(mapView) }
        loadingError?.let { message ->
            val colorScheme = MaterialTheme.colorScheme
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp, vertical = 104.dp),
                color = colorScheme.errorContainer,
                shadowElevation = 6.dp,
                shape = MaterialTheme.shapes.medium,
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Text(
                        text = message.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onErrorContainer,
                    )
                    if (lastGood != null && !dismissStill && !currentStyleLoaded) {
                        TextButton(onClick = { dismissStill = true }) { Text("Last saved view · dismiss still image") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (message != MapboxFailure.AUTH) {
                            TextButton(enabled = cooldown == 0L, onClick = {
                                if (message == MapboxFailure.RENDERER) {
                                    useTextureView = !useTextureView
                                } else {
                                    retryCount += 1
                                    loadingError = null
                                }
                            }) { Text(when {
                                cooldown > 0L -> "Retry in ${cooldown}s"
                                message == MapboxFailure.RENDERER -> "Restart map"
                                else -> "Retry Mapbox"
                            }) }
                        }
                        onFallbackProvider?.let { switch ->
                            TextButton(onClick = switch) { Text("Google Maps") }
                        }
                        TextButton(onClick = onSetup) { Text("Mapbox settings") }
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
    val standardConfiguration = runCatching {
        style.getStyleImportConfigProperties("basemap").value
    }.getOrNull()
    val hasStandard3dObjects = standardConfiguration?.containsKey("show3dObjects") == true
    if (hasStandard3dObjects) {
        runCatching {
            style.setStyleImportConfigProperty("basemap", "show3dObjects", Value(enabled))
        }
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
    if (!hasStandard3dObjects) {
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
