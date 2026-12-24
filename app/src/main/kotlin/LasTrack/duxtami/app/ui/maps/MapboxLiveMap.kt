package LasTrack.duxtami.app.ui.maps

import LasTrack.duxtami.app.R
import LasTrack.duxtami.app.core.model.AppPreferences
import LasTrack.duxtami.app.core.model.GeoPoint
import LasTrack.duxtami.app.core.model.RouteGeometry
import LasTrack.duxtami.app.core.model.RouteLineStyle
import LasTrack.duxtami.app.core.parser.GeoMath
import LasTrack.duxtami.app.core.parser.RouteColorizer
import LasTrack.duxtami.app.core.model.SavedPlace
import LasTrack.duxtami.app.ui.logs.AppLogger
import LasTrack.duxtami.app.ui.places.PlaceIcons
import android.graphics.Color
import androidx.compose.foundation.layout.Box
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
import com.mapbox.geojson.Point
import com.mapbox.maps.CameraOptions
import com.mapbox.maps.EdgeInsets
import com.mapbox.maps.MapView
import com.mapbox.maps.Style
import com.mapbox.maps.extension.style.expressions.generated.Expression.Companion.get
import com.mapbox.maps.extension.style.layers.addLayer
import com.mapbox.maps.extension.style.layers.addLayerAt
import com.mapbox.maps.extension.style.layers.generated.fillExtrusionLayer
import com.mapbox.maps.extension.style.layers.generated.rasterLayer
import com.mapbox.maps.extension.style.sources.addSource
import com.mapbox.maps.extension.style.sources.generated.rasterDemSource
import com.mapbox.maps.extension.style.sources.generated.rasterSource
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
    val center: Point get() = view.mapboxMap.cameraState.center
    val zoom: Double get() = view.mapboxMap.cameraState.zoom
    val bearing: Double get() = view.mapboxMap.cameraState.bearing
    val pitch: Double get() = view.mapboxMap.cameraState.pitch

    fun move(latitude: Double, longitude: Double, zoom: Double = 17.0) {
        view.mapboxMap.easeTo(
            CameraOptions.Builder().center(Point.fromLngLat(longitude, latitude)).zoom(zoom).build(),
            MapAnimationOptions.mapAnimationOptions { duration(450L) },
        )
    }

    fun zoomBy(amount: Double) {
        view.mapboxMap.easeTo(
            CameraOptions.Builder().zoom((zoom + amount).coerceIn(2.0, 21.0)).build(),
            MapAnimationOptions.mapAnimationOptions { duration(250L) },
        )
    }

    fun fit(geometry: RouteGeometry?) {
        val points = geometry?.segments.orEmpty().flatMap { segment -> segment.points().map { Point.fromLngLat(it.longitude, it.latitude) }.toList() }
        if (points.isEmpty()) return
        view.post {
            view.mapboxMap.setCamera(view.mapboxMap.cameraForCoordinates(points, EdgeInsets(160.0, 70.0, 250.0, 70.0), null, null))
        }
    }

    fun viewport(): Pair<BoundingBox, Double> {
        val state = view.mapboxMap.cameraState
        val camera = CameraOptions.Builder().center(state.center).zoom(state.zoom).bearing(state.bearing).pitch(state.pitch).build()
        val bounds = view.mapboxMap.coordinateBoundsForCamera(camera)
        return BoundingBox(bounds.northeast.latitude(), bounds.northeast.longitude(), bounds.southwest.latitude(), bounds.southwest.longitude()) to state.zoom
    }
}

private class MapboxLayers(view: MapView) {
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
        arrows.iconAllowOverlap = true
        arrows.iconIgnorePlacement = true
        markers.iconAllowOverlap = true
        markers.iconIgnorePlacement = true
        places.addClickListener { annotation -> actions[annotation.id]?.invoke(); true }
    }
}

private const val SATELLITE_FALLBACK_STYLE_JSON = """
{
  "version": 8,
  "name": "Satellite Fallback",
  "sources": {
    "esri-sat": {
      "type": "raster",
      "tiles": ["https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}"],
      "tileSize": 256,
      "maxzoom": 19
    },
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
    }
  },
  "layers": [
    {"id": "esri-sat-layer", "type": "raster", "source": "esri-sat"},
    {"id": "esri-roads-layer", "type": "raster", "source": "esri-roads"},
    {"id": "esri-labels-layer", "type": "raster", "source": "esri-labels"}
  ]
}
"""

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
    onCameraChanged: (lat: Double, lon: Double, zoom: Double, bearing: Double, pitch: Double) -> Unit,
    onAutoFitConsumed: (String) -> Unit,
    onViewportChanged: (BoundingBox, Double) -> Unit,
    onPoiClicked: (MapPoi) -> Unit,
    onSavedPlaceClicked: (SavedPlace) -> Unit,
    onMapClicked: (Double, Double) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val viewportCallback by rememberUpdatedState(onViewportChanged)
    val cameraCallback by rememberUpdatedState(onCameraChanged)
    val autoFitConsumedCallback by rememberUpdatedState(onAutoFitConsumed)
    val clickCallback by rememberUpdatedState(onMapClicked)
    val poiCallback by rememberUpdatedState(onPoiClicked)
    val savedCallback by rememberUpdatedState(onSavedPlaceClicked)
    val token = preferences.mapboxAccessToken.ifBlank { context.getString(R.string.mapbox_access_token) }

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
        MapView(context).apply {
            mapboxMap.setCamera(
                CameraOptions.Builder()
                    .center(Point.fromLngLat(initialCamera.longitude, initialCamera.latitude))
                    .zoom(initialCamera.zoom.coerceIn(2.0, 21.0))
                    .bearing(initialCamera.bearing)
                    .pitch(if (preferences.map3d) initialCamera.pitch.coerceAtLeast(45.0) else initialCamera.pitch)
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
    var layers by remember(mapView) { mutableStateOf<MapboxLayers?>(null) }
    var styleRevision by remember(mapView) { mutableStateOf(0) }
    var loadingError by remember(mapView) { mutableStateOf<String?>(null) }
    var lastLoadedStyleKey by remember(mapView) { mutableStateOf<String?>(null) }
    var satelliteFallbackApplied by remember(mapView) { mutableStateOf(false) }

    DisposableEffect(mapView, lifecycleOwner) {
        onCreated(controller)
        mapView.mapboxMap.addOnMapClickListener { point -> clickCallback(point.latitude(), point.longitude()); true }
        mapView.mapboxMap.addOnMapLongClickListener { point -> clickCallback(point.latitude(), point.longitude()); true }
        var isDisposed = false
        val idleSubscription = mapView.mapboxMap.subscribeMapIdle {
            if (isDisposed) return@subscribeMapIdle
            runCatching {
                val state = mapView.mapboxMap.cameraState
                cameraCallback(state.center.latitude(), state.center.longitude(), state.zoom, state.bearing, state.pitch)
                val (box, zoom) = controller.viewport()
                viewportCallback(box, zoom)
            }.onFailure { AppLogger.w("Mapbox", "Idle callback error", it) }
        }
        val errorSubscription = mapView.mapboxMap.subscribeMapLoadingError { event ->
            if (isDisposed) return@subscribeMapLoadingError
            val msg = event.message
            // Automatically recover from HTTP 429 rate-limit errors on Mapbox Satellite tiles
            // by seamlessly switching to keyless high-res Esri Satellite Imagery + labels!
            val isRateLimited = msg.contains("429") || msg.contains("rate limit", ignoreCase = true)
            AppLogger.w("Mapbox", "Map loading error (rateLimited=$isRateLimited): $msg")
            if (isRateLimited && basemapId == "mapbox_satellite" && !satelliteFallbackApplied) {
                satelliteFallbackApplied = true
                loadingError = null
                runCatching {
                    mapView.mapboxMap.loadStyle(SATELLITE_FALLBACK_STYLE_JSON) {
                        if (isDisposed) return@loadStyle
                        if (layers == null) layers = MapboxLayers(mapView)
                        styleRevision += 1
                    }
                }.onFailure { AppLogger.e("Mapbox", "Satellite fallback style failed", it) }
            } else if (!isRateLimited) {
                loadingError = "Mapbox: $msg"
            } else {
                loadingError = null
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            if (isDisposed) return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_START -> runCatching { mapView.onStart() }
                Lifecycle.Event.ON_STOP -> runCatching { mapView.onStop() }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) runCatching { mapView.onStart() }
        onDispose {
            isDisposed = true
            runCatching {
                val state = mapView.mapboxMap.cameraState
                cameraCallback(state.center.latitude(), state.center.longitude(), state.zoom, state.bearing, state.pitch)
            }
            runCatching { idleSubscription.cancel() }
            runCatching { errorSubscription.cancel() }
            runCatching { lifecycleOwner.lifecycle.removeObserver(observer) }
            runCatching { mapView.onStop() }
            runCatching { mapView.onDestroy() }
        }
    }

    // Load Mapbox style only when style key actually changes (prevents redundant bursts & 429s)
    LaunchedEffect(mapView, basemapId, preferences.mapboxStyleUri) {
        val styleUri = when (basemapId) {
            "mapbox_dark" -> Style.DARK
            "mapbox_outdoors" -> Style.OUTDOORS
            "mapbox_satellite" -> Style.SATELLITE
            "mapbox_studio" -> preferences.mapboxStyleUri.ifBlank { Style.STANDARD }
            else -> Style.STANDARD
        }
        val styleKey = "$basemapId|$styleUri"
        if (lastLoadedStyleKey == styleKey) return@LaunchedEffect
        lastLoadedStyleKey = styleKey
        satelliteFallbackApplied = false
        loadingError = null

        mapView.mapboxMap.loadStyle(styleUri) { style ->
            if (layers == null) layers = MapboxLayers(mapView)
            // Avoid attaching extra DEM tiles onto satellite unless user explicitly enabled 3D
            if (preferences.map3d && basemapId != "mapbox_satellite") {
                apply3dIfNeeded(style, basemapId, true)
            }
            if (basemapId == "mapbox_satellite") {
                // Add lightweight open transportation + boundary labels over Mapbox Satellite
                // so we avoid double-charging Mapbox vector streets tiles (major cause of 429s!)
                runCatching {
                    if (!style.styleSourceExists("lasttrack-sat-labels")) {
                        style.addSource(rasterSource("lasttrack-sat-labels") {
                            tiles(listOf("https://server.arcgisonline.com/ArcGIS/rest/services/Reference/World_Boundaries_and_Places/MapServer/tile/{z}/{y}/{x}"))
                            tileSize(256)
                        })
                        style.addLayer(rasterLayer("lasttrack-sat-labels-layer", "lasttrack-sat-labels") {})
                    }
                }
            }
            styleRevision += 1
            loadingError = null
        }
    }

    // Toggle 3D pitch & terrain smoothly without reloading style
    LaunchedEffect(mapView, preferences.map3d) {
        mapView.mapboxMap.easeTo(
            CameraOptions.Builder().pitch(if (preferences.map3d) 48.0 else 0.0).build(),
            MapAnimationOptions.mapAnimationOptions { duration(400L) },
        )
        mapView.mapboxMap.getStyle { style ->
            if (!satelliteFallbackApplied) {
                apply3dIfNeeded(style, basemapId, preferences.map3d)
            }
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
        overlays.arrows.deleteAll()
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

        if (preferences.routeLineStyle == RouteLineStyle.ARROWS) {
            val density = context.resources.displayMetrics.density.toDouble()
            val arrowBmp = MapMarkerArt.createDirectionArrow(context, preferences.routeLineColor)
            val allPts = geom.segments.flatMap { it.points().toList() }
            if (allPts.size >= 2) {
                val totalDist = allPts.zipWithNext().sumOf { (a, b) ->
                    GeoMath.haversineMeters(a.latitude, a.longitude, b.latitude, b.longitude)
                }
                val spacing = (totalDist / 18.0).coerceIn(60.0, 2000.0)
                var acc = spacing * 0.5
                for (i in 0 until allPts.size - 1) {
                    val a = allPts[i]
                    val b = allPts[i + 1]
                    val d = GeoMath.haversineMeters(a.latitude, a.longitude, b.latitude, b.longitude)
                    acc += d
                    if (acc >= spacing && d >= 1.0) {
                        val bearing = GeoMath.bearingDegrees(a.latitude, a.longitude, b.latitude, b.longitude)
                        overlays.arrows.create(
                            PointAnnotationOptions()
                                .withPoint(Point.fromLngLat((a.longitude + b.longitude) * 0.5, (a.latitude + b.latitude) * 0.5))
                                .withIconImage(arrowBmp)
                                .withIconRotate(bearing)
                                .withIconSize(1.0 / density),
                        )
                        acc = 0.0
                    }
                }
            }
        }
    }

    // Auto-fit ONLY ONCE when a new route is explicitly opened (never hijacks camera on tab switch!)
    LaunchedEffect(mapView, geometry, autoFitRouteId, preferences.autoFitRoute) {
        if (autoFitRouteId != null && geometry != null) {
            if (preferences.autoFitRoute) controller.fit(geometry)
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
        overlays.places.deleteAll()
        overlays.actions.clear()
        val density = context.resources.displayMetrics.density.toDouble()
        val dark = basemapId == "mapbox_dark" || basemapId == "mapbox_satellite"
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
                        .withIconImage(waypointBmp)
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
        val (box, zoom) = controller.viewport()
        viewportCallback(box, zoom)
    }

    Box(modifier) {
        AndroidView(factory = { mapView }, modifier = Modifier.matchParentSize())
        loadingError?.let { message ->
            Surface(
                modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 20.dp, vertical = 100.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                shape = MaterialTheme.shapes.medium,
            ) {
                Text(message, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

private fun apply3dIfNeeded(style: Style, basemapId: String?, enabled: Boolean) {
    val demSourceId = "lasttrack-dem"
    val buildingsLayerId = "lasttrack-buildings"
    if (!enabled) {
        runCatching { style.removeTerrain() }
        runCatching { if (style.styleLayerExists(buildingsLayerId)) style.removeStyleLayer(buildingsLayerId) }
        return
    }
    if (basemapId != "mapbox_satellite") {
        runCatching {
            if (!style.styleSourceExists(demSourceId)) {
                style.addSource(rasterDemSource(demSourceId) {
                    url("mapbox://mapbox.mapbox-terrain-dem-v1")
                    tileSize(514)
                })
            }
            style.setTerrain(terrain(demSourceId) { exaggeration(1.0) })
        }
    }
    if (basemapId == "mapbox_dark" || basemapId == "mapbox_outdoors") {
        runCatching {
            if (!style.styleLayerExists(buildingsLayerId) && style.styleSourceExists("composite")) {
                style.addLayer(fillExtrusionLayer(buildingsLayerId, "composite") {
                    sourceLayer("building")
                    minZoom(15.0)
                    fillExtrusionColor("#82958d")
                    fillExtrusionHeight(get("height"))
                    fillExtrusionBase(get("min_height"))
                    fillExtrusionOpacity(0.75)
                })
            }
        }
    }
}
