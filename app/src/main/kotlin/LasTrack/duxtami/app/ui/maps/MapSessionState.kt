package LasTrack.duxtami.app.ui.maps

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

data class MapCameraState(
    val latitude: Double = 20.5937,
    val longitude: Double = 78.9629,
    val zoom: Double = 5.0,
    val bearing: Double = 0.0,
    val pitch: Double = 0.0,
    val hasMoved: Boolean = false,
)

data class PendingMapTarget(
    val id: Long,
    val latitude: Double,
    val longitude: Double,
    val title: String? = null,
)

/**
 * Process-scoped holder keeping live map state across tab switches AND map provider switches:
 * - Last camera position (lat, lon, zoom, bearing, pitch)
 * - Currently opened route ID (persists until explicitly closed)
 * - Active route-exact turn-by-turn navigation route ID
 * - Pending target pin requested from Shared Location / Saved Places
 * - Recording window minimized floating bubble state
 * - Adaptive map surface brightness flag for Liquid Glass navigation bar text/icon contrast
 */
@Singleton
class MapSessionState @Inject constructor() {
    private val nextTargetId = AtomicLong(1L)

    private val _camera = MutableStateFlow(MapCameraState())
    val camera: StateFlow<MapCameraState> = _camera.asStateFlow()

    private val _activeRouteId = MutableStateFlow<String?>(null)
    val activeRouteId: StateFlow<String?> = _activeRouteId.asStateFlow()

    private val _autoFitPendingRouteId = MutableStateFlow<String?>(null)
    val autoFitPendingRouteId: StateFlow<String?> = _autoFitPendingRouteId.asStateFlow()

    private val _navigatingRouteId = MutableStateFlow<String?>(null)
    val navigatingRouteId: StateFlow<String?> = _navigatingRouteId.asStateFlow()

    private val _pendingMapTarget = MutableStateFlow<PendingMapTarget?>(null)
    val pendingMapTarget: StateFlow<PendingMapTarget?> = _pendingMapTarget.asStateFlow()

    private val _isRecordingMinimized = MutableStateFlow(false)
    val isRecordingMinimized: StateFlow<Boolean> = _isRecordingMinimized.asStateFlow()

    /** Null when not on the Map tab; true if bottom map area behind liquid glass bar is dark. */
    private val _isMapBottomDark = MutableStateFlow<Boolean?>(null)
    val isMapBottomDark: StateFlow<Boolean?> = _isMapBottomDark.asStateFlow()

    /** Null when not on the Map tab; true if top map area behind liquid glass pills is dark. */
    private val _isMapTopDark = MutableStateFlow<Boolean?>(null)
    val isMapTopDark: StateFlow<Boolean?> = _isMapTopDark.asStateFlow()

    fun seedCameraIfUnset(lat: Double, lon: Double, zoom: Double, bearing: Double, pitch: Double) {
        if (!_camera.value.hasMoved) {
            _camera.value = MapCameraState(lat, lon, zoom, bearing, pitch, hasMoved = false)
        }
    }

    fun updateCamera(lat: Double, lon: Double, zoom: Double, bearing: Double = 0.0, pitch: Double = 0.0) {
        if (lat.isNaN() || lon.isNaN() || zoom.isNaN()) return
        if (lat !in -85.05..85.05 || lon !in -180.0..180.0) return
        _camera.value = MapCameraState(lat, lon, zoom.coerceIn(2.0, 21.0), bearing, pitch, hasMoved = true)
    }

    fun requestTargetLocation(lat: Double, lon: Double, title: String?) {
        if (lat.isNaN() || lon.isNaN() || lat !in -85.05..85.05 || lon !in -180.0..180.0) return
        _pendingMapTarget.value = PendingMapTarget(
            id = nextTargetId.getAndIncrement(),
            latitude = lat,
            longitude = lon,
            title = title?.trim()?.takeIf { it.isNotEmpty() },
        )
        _camera.value = _camera.value.copy(
            latitude = lat,
            longitude = lon,
            zoom = maxOf(_camera.value.zoom, 16.5),
            hasMoved = true,
        )
    }

    fun consumeTargetLocation(id: Long) {
        if (_pendingMapTarget.value?.id == id) {
            _pendingMapTarget.value = null
        }
    }

    fun openRoute(routeId: String?, requestAutoFit: Boolean = true) {
        _activeRouteId.value = routeId
        if (routeId != null && requestAutoFit) {
            _autoFitPendingRouteId.value = routeId
        }
        if (routeId == null) {
            _navigatingRouteId.value = null
            _autoFitPendingRouteId.value = null
        }
    }

    fun consumeAutoFit(routeId: String) {
        if (_autoFitPendingRouteId.value == routeId) {
            _autoFitPendingRouteId.value = null
        }
    }

    fun startNavigation(routeId: String) {
        _activeRouteId.value = routeId
        _navigatingRouteId.value = routeId
    }

    fun stopNavigation() {
        _navigatingRouteId.value = null
    }

    fun setRecordingMinimized(minimized: Boolean) {
        _isRecordingMinimized.value = minimized
    }

    fun updateMapSurfaceBrightness(topDark: Boolean?, bottomDark: Boolean?) {
        _isMapTopDark.value = topDark
        _isMapBottomDark.value = bottomDark
    }
}
