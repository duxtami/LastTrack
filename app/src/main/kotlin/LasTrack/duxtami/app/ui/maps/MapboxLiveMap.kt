package LasTrack.duxtami.app.ui.maps

import LasTrack.duxtami.app.R
import LasTrack.duxtami.app.core.model.AppPreferences
import LasTrack.duxtami.app.core.model.GeoPoint
import LasTrack.duxtami.app.core.model.RouteGeometry
import LasTrack.duxtami.app.core.model.SavedPlace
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
import com.mapbox.maps.extension.style.layers.generated.fillExtrusionLayer
import com.mapbox.maps.extension.style.sources.generated.rasterDemSource
import com.mapbox.maps.extension.style.terrain.generated.terrain
import com.mapbox.maps.extension.style.layers.addLayer
import com.mapbox.maps.extension.style.sources.addSource
import com.mapbox.maps.extension.style.terrain.generated.removeTerrain
import com.mapbox.maps.extension.style.terrain.generated.setTerrain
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
    val recording = view.annotations.createPolylineAnnotationManager()
    val places = view.annotations.createPointAnnotationManager()
    val markers = view.annotations.createPointAnnotationManager()
    val locations = view.annotations.createCircleAnnotationManager()
    val actions = mutableMapOf<String, () -> Unit>()

    init {
        places.iconAllowOverlap = false
        markers.iconAllowOverlap = true
        markers.iconIgnorePlacement = true
        places.addClickListener { annotation -> actions[annotation.id]?.invoke(); true }
    }
}

@Composable
fun MapboxLiveMap(
    modifier: Modifier,
    basemapId: String?,
    geometry: RouteGeometry?,
    pinnedRoutes: List<RouteGeometry>,
    recordedPoints: List<GeoPoint>,
    recordedSegmentStarts: List<Int>,
    currentLocation: GeoPoint?,
    parkedBike: ParkedBikeReminder?,
    nearbyPois: List<MapPoi>,
    savedPlaces: List<SavedPlace>,
    selectedPlace: SelectedMapPlace?,
    preferences: AppPreferences,
    onCreated: (MapboxController) -> Unit,
    onViewportChanged: (BoundingBox, Double) -> Unit,
    onPoiClicked: (MapPoi) -> Unit,
    onSavedPlaceClicked: (SavedPlace) -> Unit,
    onMapClicked: (Double, Double) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val viewportCallback by rememberUpdatedState(onViewportChanged)
    val clickCallback by rememberUpdatedState(onMapClicked)
    val poiCallback by rememberUpdatedState(onPoiClicked)
    val savedCallback by rememberUpdatedState(onSavedPlaceClicked)
    val token = preferences.mapboxAccessToken.ifBlank { context.getString(R.string.mapbox_access_token) }

    val startBmp = remember(context) { MapMarkerArt.createStartMarker(context) }
    val endBmp = remember(context) { MapMarkerArt.createEndMarker(context) }
    val parkingBmp = remember(context) { MapMarkerArt.createParkingMarker(context) }
    val pinBmp = remember(context) { MapMarkerArt.createSelectedPin(context) }
    val waypointBmp = remember(context) { MapMarkerArt.createWaypointMarker(context) }
    val recHeadBmp = remember(context) { MapMarkerArt.createRecordingHead(context) }

    val mapView = remember(token) {
        MapboxOptions.accessToken = token
        MapView(context).apply {
            mapboxMap.setCamera(CameraOptions.Builder().center(Point.fromLngLat(78.9629, 20.5937)).zoom(5.0).build())
            // Explicitly enable smooth native gestures so pinch, pan, rotate & tilt work reliably in both 2D and 3D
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

    DisposableEffect(mapView, lifecycleOwner) {
        onCreated(controller)
        mapView.mapboxMap.addOnMapClickListener { point -> clickCallback(point.latitude(), point.longitude()); true }
        mapView.mapboxMap.addOnMapLongClickListener { point -> clickCallback(point.latitude(), point.longitude()); true }
        val idleSubscription = mapView.mapboxMap.subscribeMapIdle {
            val (box, zoom) = controller.viewport()
            viewportCallback(box, zoom)
        }
        val errorSubscription = mapView.mapboxMap.subscribeMapLoadingError { event ->
            loadingError = "Mapbox: ${event.message}"
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) mapView.onStart()
        onDispose {
            idleSubscription.cancel()
            errorSubscription.cancel()
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onStop()
            mapView.onDestroy()
        }
    }

    // Load Mapbox style cleanly WITHOUT bundling heavy 3D layers inside the initial style load
    // so Satellite, Dark, Outdoors, Standard, and Studio styles all render reliably.
    LaunchedEffect(mapView, basemapId, preferences.mapboxStyleUri) {
        loadingError = null
        val styleUri = when (basemapId) {
            "mapbox_dark" -> Style.DARK
            "mapbox_outdoors" -> Style.OUTDOORS
            "mapbox_satellite" -> Style.SATELLITE_STREETS
            "mapbox_studio" -> preferences.mapboxStyleUri.ifBlank { Style.STANDARD }
            else -> Style.STANDARD
        }
        mapView.mapboxMap.loadStyle(styleUri) { style ->
            if (layers == null) layers = MapboxLayers(mapView)
            apply3dIfNeeded(style, basemapId, preferences.map3d)
            styleRevision += 1
            loadingError = null
        }
    }

    // Toggle 3D pitch & terrain smoothly without reloading the entire map style!
    LaunchedEffect(mapView, preferences.map3d, styleRevision, basemapId) {
        mapView.mapboxMap.easeTo(
            CameraOptions.Builder().pitch(if (preferences.map3d) 48.0 else 0.0).build(),
            MapAnimationOptions.mapAnimationOptions { duration(450L) },
        )
        mapView.mapboxMap.getStyle { style ->
            apply3dIfNeeded(style, basemapId, preferences.map3d)
        }
    }

    LaunchedEffect(mapView, preferences.showCompass, preferences.showScale) {
        mapView.compass.enabled = preferences.showCompass
        mapView.scalebar.enabled = preferences.showScale
    }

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

    LaunchedEffect(layers, styleRevision, geometry, preferences.routeLineWidth, preferences.routeLineStyle) {
        val manager = layers?.routes ?: return@LaunchedEffect
        manager.deleteAll()
        geometry?.segments.orEmpty().forEach { segment ->
            val points = segment.points().map { Point.fromLngLat(it.longitude, it.latitude) }.toList()
            if (points.size >= 2) manager.create(PolylineAnnotationOptions().withPoints(points).withLineColor("#1E88E5").withLineWidth(preferences.routeLineWidth.dp.toDouble()))
        }
    }
    LaunchedEffect(mapView, geometry, preferences.autoFitRoute) {
        if (preferences.autoFitRoute) controller.fit(geometry)
    }
    LaunchedEffect(layers, styleRevision, recordedPoints, recordedSegmentStarts) {
        val manager = layers?.recording ?: return@LaunchedEffect
        manager.deleteAll()
        (recordedSegmentStarts + recordedPoints.size).zipWithNext().forEach { (start, end) ->
            if (start >= 0 && end <= recordedPoints.size && end - start >= 2) {
                manager.create(PolylineAnnotationOptions().withPoints(recordedPoints.subList(start, end)
                    .map { Point.fromLngLat(it.longitude, it.latitude) }).withLineColor("#FF1744").withLineWidth(5.0))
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
            val annotation = overlays.places.create(PointAnnotationOptions()
                .withPoint(Point.fromLngLat(poi.longitude, poi.latitude))
                .withIconImage(createPoiBadgeBitmap(context, poi.name, poi.group, dark)).withIconSize(1.0 / density))
            overlays.actions[annotation.id] = { poiCallback(poi) }
        }
        savedPlaces.forEach { place ->
            val annotation = overlays.places.create(PointAnnotationOptions()
                .withPoint(Point.fromLngLat(place.longitude, place.latitude))
                .withIconImage(createSavedPlaceBadgeBitmap(context, place, PlaceIcons.resolve(place.iconKey, place.category), dark))
                .withIconSize(1.0 / density))
            overlays.actions[annotation.id] = { savedCallback(place) }
        }
    }
    LaunchedEffect(
        layers, styleRevision, currentLocation, selectedPlace, parkedBike,
        geometry, pinnedRoutes, recordedPoints, preferences.showStartEndMarkers, preferences.showWaypoints,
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

        // Start & End markers for active route + pinned routes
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

        // Start marker & current head for LIVE RECORDING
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
            Surface(modifier = Modifier.align(Alignment.BottomCenter).padding(24.dp), color = MaterialTheme.colorScheme.errorContainer, shape = MaterialTheme.shapes.medium) {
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
    // Lightweight terrain exaggeration only — never crash or block satellite/custom styles
    runCatching {
        if (!style.styleSourceExists(demSourceId)) {
            style.addSource(rasterDemSource(demSourceId) {
                url("mapbox://mapbox.mapbox-terrain-dem-v1")
                tileSize(514)
            })
        }
        style.setTerrain(terrain(demSourceId) { exaggeration(1.0) })
    }
    // Only add 3D building extrusions on styles that carry a composite building source layer
    // (Style.STANDARD has built-in 3D buildings; skipping on satellite avoids severe GPU lag)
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
