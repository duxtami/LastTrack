package LasTrack.duxtami.app.ui.maps

import LasTrack.duxtami.app.core.model.GeoPoint
import LasTrack.duxtami.app.core.model.RouteArrows
import LasTrack.duxtami.app.core.model.RouteGeometry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.pow

internal suspend fun visibleArrows(
    camera: MapCameraState, tileDp: Double, radiusDp: Double,
    route: RouteGeometry?, pinned: List<RouteGeometry>,
    recording: List<GeoPoint>, starts: List<Int>,
) = withContext(Dispatchers.Default) {
    val arrows = RouteArrows(camera.latitude, camera.longitude, tileDp * 2.0.pow(camera.zoom), radiusDp)
    (starts + recording.size).zipWithNext().forEach { (start, end) ->
        if (start >= 0 && end <= recording.size && end > start)
            arrows.add(recording.subList(start, end).asSequence())
    }
    (listOfNotNull(route) + pinned).forEach { geometry ->
        geometry.segments.forEach { arrows.add(it.points()) }
    }
    arrows.result()
}
