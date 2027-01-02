package LasTrack.duxtami.app.ui.trains

import LasTrack.duxtami.app.core.model.ReplayVehicle
import LasTrack.duxtami.app.ui.maps.createReplayVehicleBitmap
import android.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.mapbox.geojson.Point
import com.mapbox.maps.MapView
import com.mapbox.maps.extension.style.layers.properties.generated.IconAnchor
import com.mapbox.maps.extension.style.layers.properties.generated.IconRotationAlignment
import com.mapbox.maps.plugin.annotation.annotations
import com.mapbox.maps.plugin.annotation.generated.CircleAnnotationOptions
import com.mapbox.maps.plugin.annotation.generated.PointAnnotation
import com.mapbox.maps.plugin.annotation.generated.PointAnnotationOptions
import com.mapbox.maps.plugin.annotation.generated.PolylineAnnotationOptions
import com.mapbox.maps.plugin.annotation.generated.createCircleAnnotationManager
import com.mapbox.maps.plugin.annotation.generated.createPointAnnotationManager
import com.mapbox.maps.plugin.annotation.generated.createPolylineAnnotationManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import org.osmdroid.util.BoundingBox
import java.time.Instant

private fun TrainCoordinates.point() = Point.fromLngLat(longitude, latitude)

@Composable
internal fun TrainLayers(
    view: MapView,
    network: TrainNetwork?,
    viewport: BoundingBox?,
    route: List<TrainCoordinates>,
    motion: TrainMotion?,
    selected: NetworkTrain?,
) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val track = remember(view) { view.annotations.createPolylineAnnotationManager() }
    val dots = remember(view) { view.annotations.createCircleAnnotationManager() }
    val trains = remember(view) {
        view.annotations.createPointAnnotationManager().apply {
            iconRotationAlignment = IconRotationAlignment.MAP
            iconAllowOverlap = true
            iconIgnorePlacement = true
        }
    }
    DisposableEffect(view) {
        onDispose {
            view.annotations.removeAnnotationManager(track)
            view.annotations.removeAnnotationManager(dots)
            view.annotations.removeAnnotationManager(trains)
        }
    }
    LaunchedEffect(track, route) {
        track.deleteAll()
        if (route.size >= 2) {
            val points = route.map { it.point() }
            track.create(PolylineAnnotationOptions().withPoints(points).withLineWidth(6.0).withLineColor("#092F4A"))
            track.create(PolylineAnnotationOptions().withPoints(points).withLineWidth(3.0).withLineColor("#64E9FF"))
        }
    }
    val visible = remember(network, viewport, selected) {
        network?.trains.orEmpty().filter { train ->
            train != selected && (viewport == null || with(train.coordinates) {
                latitude in (viewport.latSouth - 0.03)..(viewport.latNorth + 0.03) &&
                    longitude in (viewport.lonWest - 0.03)..(viewport.lonEast + 0.03)
            })
        }
    }
    LaunchedEffect(dots, visible, viewport != null, lifecycle) {
        dots.deleteAll()
        if (visible.isEmpty()) return@LaunchedEffect
        val now = Instant.now()
        val markers = dots.create(visible.map { train ->
            val position = train.mapPositionAt(now, animate = viewport != null)
            CircleAnnotationOptions().withPoint(position.point())
                .withCircleColor(if (train.live) Color.rgb(13, 172, 208) else Color.rgb(99, 108, 121))
                .withCircleRadius(if (viewport == null) 3.0 else 6.0)
                .withCircleStrokeColor(Color.WHITE).withCircleStrokeWidth(1.0)
        })
        if (viewport != null) lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                val time = Instant.now()
                val changed = markers.filterIndexed { index, marker ->
                    val point = visible[index].mapPositionAt(time, animate = true).point()
                    if (marker.point == point) false else {
                        marker.point = point
                        true
                    }
                }
                if (changed.isNotEmpty()) dots.update(changed)
                delay(1_000)
            }
        }
    }
    val density = view.resources.displayMetrics.density
    val icon = remember(density) { createReplayVehicleBitmap(ReplayVehicle.TRAIN, density) }
    LaunchedEffect(trains, motion, selected, viewport != null, lifecycle) {
        trains.deleteAll()
        if (motion == null && selected == null) return@LaunchedEffect
        var marker: PointAnnotation? = null
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                val now = Instant.now()
                val position = motion?.positionAt(now) ?: selected?.let {
                    TrainPosition(it.mapPositionAt(now, animate = viewport != null), it.bearing, viewport != null)
                } ?: break
                val point = position.point.point()
                val current = marker
                if (current == null) {
                    marker = runCatching {
                        trains.create(
                            PointAnnotationOptions().withPoint(point).withIconImage(icon)
                                .withIconAnchor(IconAnchor.TOP).withIconSize(0.65 / density)
                                .withIconRotate(position.bearing ?: 0.0),
                        )
                    }.getOrNull()
                } else {
                    val newBearing = position.bearing ?: current.iconRotate ?: 0.0
                    if (current.point != point || kotlin.math.abs((current.iconRotate ?: 0.0) - newBearing) >= 1.5) {
                        current.point = point
                        current.iconRotate = newBearing
                        runCatching { trains.update(current) }
                    }
                }
                delay(150)
            }
        }
    }
}
