package LasTrack.duxtami.app.ui.maps

import LasTrack.duxtami.app.core.model.ReplayCameraMode
import LasTrack.duxtami.app.core.model.ReplayVehicle
import LasTrack.duxtami.app.core.model.RouteReplaySample
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.os.SystemClock
import com.mapbox.android.gestures.MoveGestureDetector
import com.mapbox.android.gestures.RotateGestureDetector
import com.mapbox.android.gestures.ShoveGestureDetector
import com.mapbox.android.gestures.StandardScaleGestureDetector
import com.mapbox.geojson.Point
import com.mapbox.maps.CameraOptions
import com.mapbox.maps.MapView
import com.mapbox.maps.extension.style.layers.properties.generated.IconAnchor
import com.mapbox.maps.extension.style.layers.properties.generated.IconPitchAlignment
import com.mapbox.maps.extension.style.layers.properties.generated.IconRotationAlignment
import com.mapbox.maps.plugin.animation.MapAnimationOptions
import com.mapbox.maps.plugin.animation.camera
import com.mapbox.maps.plugin.animation.easeTo
import com.mapbox.maps.plugin.annotation.annotations
import com.mapbox.maps.plugin.annotation.generated.PointAnnotation
import com.mapbox.maps.plugin.annotation.generated.PointAnnotationManager
import com.mapbox.maps.plugin.annotation.generated.PointAnnotationOptions
import com.mapbox.maps.plugin.annotation.generated.createPointAnnotationManager
import com.mapbox.maps.plugin.gestures.OnMoveListener
import com.mapbox.maps.plugin.gestures.OnRotateListener
import com.mapbox.maps.plugin.gestures.OnScaleListener
import com.mapbox.maps.plugin.gestures.OnShoveListener
import com.mapbox.maps.plugin.gestures.gestures
import kotlin.math.abs
import kotlin.math.exp

internal class MapboxReplayRenderer(private val view: MapView, context: Context) {
    private val density = context.resources.displayMetrics.density.toDouble()
    private val markerArt = mutableMapOf<ReplayVehicle, Bitmap>()
    private var manager: PointAnnotationManager? = null
    private var annotation: PointAnnotation? = null
    private var displayedVehicle: ReplayVehicle? = null
    private var originalCamera: CameraOptions? = null
    private var desiredCamera: CameraOptions? = null
    private var cameraMode: ReplayCameraMode? = null
    private var cameraSuspended = false
    private var markerBearing = 0.0
    private var previousSample: RouteReplaySample? = null
    private var previousUpdateMillis = 0L
    private var cameraTransitionUntilMillis = 0L
    private var started = false
    var isActive = false
        private set

    private val moveListener = object : OnMoveListener {
        override fun onMoveBegin(detector: MoveGestureDetector) = onCameraInteraction()
        override fun onMove(detector: MoveGestureDetector) = false
        override fun onMoveEnd(detector: MoveGestureDetector) = Unit
    }
    private val rotateListener = object : OnRotateListener {
        override fun onRotateBegin(detector: RotateGestureDetector) = onCameraInteraction()
        override fun onRotate(detector: RotateGestureDetector) = Unit
        override fun onRotateEnd(detector: RotateGestureDetector) = Unit
    }
    private val scaleListener = object : OnScaleListener {
        override fun onScaleBegin(detector: StandardScaleGestureDetector) = onCameraInteraction()
        override fun onScale(detector: StandardScaleGestureDetector) = Unit
        override fun onScaleEnd(detector: StandardScaleGestureDetector) = Unit
    }
    private val shoveListener = object : OnShoveListener {
        override fun onShoveBegin(detector: ShoveGestureDetector) = onCameraInteraction()
        override fun onShove(detector: ShoveGestureDetector) = Unit
        override fun onShoveEnd(detector: ShoveGestureDetector) = Unit
    }

    fun start() {
        if (started) return
        started = true
        view.gestures.addOnMoveListener(moveListener)
        view.gestures.addOnRotateListener(rotateListener)
        view.gestures.addOnScaleListener(scaleListener)
        view.gestures.addOnShoveListener(shoveListener)
    }

    fun onStyleLoaded() {
        manager?.let { view.annotations.removeAnnotationManager(it) }
        manager = view.annotations.createPointAnnotationManager().apply {
            iconAllowOverlap = true
            iconIgnorePlacement = true
            iconRotationAlignment = IconRotationAlignment.MAP
            iconPitchAlignment = IconPitchAlignment.MAP
        }
        annotation = null
        displayedVehicle = null
    }

    var onManualCamera: (() -> Unit)? = null

    fun onCameraInteraction() {
        if (!isActive) onManualCamera?.invoke()
        if (isActive) {
            cameraSuspended = true
            view.camera.cancelAllAnimators()
        }
    }

    fun update(sample: RouteReplaySample?, mode: ReplayCameraMode, vehicle: ReplayVehicle, map3d: Boolean) {
        if (sample == null) {
            finish(animated = true)
            return
        }
        if (!sample.latitude.isFinite() || !sample.longitude.isFinite() ||
            sample.latitude !in -90.0..90.0 || sample.longitude !in -180.0..180.0
        ) return
        val now = SystemClock.elapsedRealtime()
        val enteringReplay = !isActive
        if (enteringReplay) {
            val state = view.mapboxMap.cameraState
            originalCamera = CameraOptions.Builder().center(state.center).zoom(state.zoom)
                .bearing(state.bearing).pitch(state.pitch).padding(state.padding).build()
            view.camera.cancelAllAnimators()
            isActive = true
            cameraSuspended = false
        }
        val modeChanged = cameraMode != mode
        if (modeChanged) cameraSuspended = false
        cameraMode = mode
        val preceding = previousSample
        val discontinuity = preceding == null || preceding.segmentIndex != sample.segmentIndex ||
            sample.elapsedMillis < preceding.elapsedMillis ||
            abs(sample.progress - preceding.progress) > 0.08
        val fraction = if (discontinuity || modeChanged) 1.0 else {
            val elapsed = (now - previousUpdateMillis).coerceIn(1L, 150L).toDouble()
            1.0 - exp(-elapsed / 110.0)
        }
        val targetBearing = sample.bearing.takeIf(Double::isFinite) ?: markerBearing
        markerBearing = if (discontinuity) targetBearing else replayBearingTowards(markerBearing, targetBearing, fraction)
        updateMarker(sample, vehicle)
        previousSample = sample
        previousUpdateMillis = now
        if (cameraSuspended) return
        val current = view.mapboxMap.cameraState
        val cameraBearing = when (mode) {
            ReplayCameraMode.TOP -> 0.0
            ReplayCameraMode.FOLLOW -> markerBearing
            ReplayCameraMode.ORBIT -> (originalCamera?.bearing ?: 0.0) + sample.progress * 360.0
        }
        val baseZoom = (originalCamera?.zoom ?: current.zoom).coerceIn(14.0, 18.0)
        val zoom = when (mode) {
            ReplayCameraMode.TOP -> baseZoom.coerceAtMost(16.0)
            ReplayCameraMode.FOLLOW -> baseZoom
            ReplayCameraMode.ORBIT -> baseZoom.coerceAtMost(16.5)
        }
        val pitch = if (!map3d || mode == ReplayCameraMode.TOP) 0.0 else 55.0
        val targetCamera = CameraOptions.Builder().center(Point.fromLngLat(sample.longitude, sample.latitude))
            .bearing(cameraBearing).pitch(pitch).zoom(zoom).build()
        desiredCamera = targetCamera
        if (enteringReplay || modeChanged) {
            cameraTransitionUntilMillis = now + 350L
            view.mapboxMap.easeTo(
                targetCamera,
                MapAnimationOptions.mapAnimationOptions { duration(350L) },
            )
            return
        }
        if (now < cameraTransitionUntilMillis && !discontinuity) return
        if (discontinuity) view.camera.cancelAllAnimators()
        val center = Point.fromLngLat(
            replayLongitudeTowards(current.center.longitude(), sample.longitude, fraction),
            current.center.latitude() + (sample.latitude - current.center.latitude()) * fraction,
        )
        view.mapboxMap.setCamera(
            CameraOptions.Builder().center(center)
                .bearing(replayBearingTowards(current.bearing, cameraBearing, fraction))
                .pitch(current.pitch + (pitch - current.pitch) * fraction)
                .zoom(current.zoom + (zoom - current.zoom) * fraction).build(),
        )
    }

    fun settleCamera() {
        if (!isActive || cameraSuspended) return
        desiredCamera?.let { camera ->
            view.mapboxMap.easeTo(camera, MapAnimationOptions.mapAnimationOptions { duration(180L) })
        }
    }

    private fun updateMarker(sample: RouteReplaySample, vehicle: ReplayVehicle) {
        val overlay = manager ?: return
        val point = Point.fromLngLat(sample.longitude, sample.latitude)
        if (displayedVehicle != vehicle || annotation == null) {
            annotation?.let(overlay::delete)
            val bitmap = markerArt.getOrPut(vehicle) { createReplayVehicleBitmap(vehicle, density.toFloat()) }
            annotation = overlay.create(
                PointAnnotationOptions().withPoint(point).withIconImage(bitmap)
                    .withIconAnchor(if (vehicle == ReplayVehicle.TRAIN) IconAnchor.TOP else IconAnchor.CENTER)
                    .withIconSize(1.0 / density).withIconRotate(markerBearing),
            )
            displayedVehicle = vehicle
        } else {
            annotation?.let { marker ->
                marker.point = point
                marker.iconRotate = markerBearing
                overlay.update(marker)
            }
        }
    }

    private fun finish(animated: Boolean) {
        if (!isActive) return
        isActive = false
        annotation?.let { marker -> manager?.delete(marker) }
        annotation = null
        displayedVehicle = null
        previousSample = null
        cameraMode = null
        cameraSuspended = false
        cameraTransitionUntilMillis = 0L
        originalCamera?.let { camera ->
            view.camera.cancelAllAnimators()
            if (animated) {
                view.mapboxMap.easeTo(camera, MapAnimationOptions.mapAnimationOptions { duration(450L) })
            } else {
                view.mapboxMap.setCamera(camera)
            }
        }
        originalCamera = null
        desiredCamera = null
    }

    fun dispose() {
        finish(animated = false)
        if (started) {
            view.gestures.removeOnMoveListener(moveListener)
            view.gestures.removeOnRotateListener(rotateListener)
            view.gestures.removeOnScaleListener(scaleListener)
            view.gestures.removeOnShoveListener(shoveListener)
            started = false
        }
        manager?.let { view.annotations.removeAnnotationManager(it) }
        manager = null
        markerArt.clear()
    }
}

internal fun replayBearingTowards(current: Double, target: Double, fraction: Double): Double {
    val normalizedCurrent = ((current % 360.0) + 360.0) % 360.0
    val normalizedTarget = ((target % 360.0) + 360.0) % 360.0
    val difference = (normalizedTarget - normalizedCurrent + 540.0) % 360.0 - 180.0
    return (normalizedCurrent + difference * fraction.coerceIn(0.0, 1.0) + 360.0) % 360.0
}

internal fun replayLongitudeTowards(current: Double, target: Double, fraction: Double): Double {
    val difference = (target - current + 540.0) % 360.0 - 180.0
    return (current + difference * fraction.coerceIn(0.0, 1.0) + 540.0) % 360.0 - 180.0
}

internal fun createReplayVehicleBitmap(vehicle: ReplayVehicle, density: Float): Bitmap {
    val height = if (vehicle == ReplayVehicle.TRAIN) 112 else 64
    val bitmap = Bitmap.createBitmap((64 * density).toInt().coerceAtLeast(64), (height * density).toInt().coerceAtLeast(height), Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap).apply { scale(density, density) }
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(21, 121, 213) }
    val white = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    val dark = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(17, 40, 65) }
    val glass = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(170, 232, 251) }
    val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 3f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    when (vehicle) {
        ReplayVehicle.ARROW -> {
            val arrow = Path().apply {
                moveTo(32f, 6f)
                lineTo(53f, 54f)
                lineTo(32f, 44f)
                lineTo(11f, 54f)
                close()
            }
            canvas.drawPath(arrow, fill)
            canvas.drawPath(arrow, stroke)
        }
        ReplayVehicle.TRAIN -> {
            canvas.drawRoundRect(19f, 3f, 45f, 38f, 9f, 9f, white)
            canvas.drawRoundRect(22f, 6f, 42f, 35f, 7f, 7f, fill)
            canvas.drawRoundRect(25f, 10f, 39f, 19f, 3f, 3f, glass)
            canvas.drawRect(25f, 25f, 39f, 29f, dark)
            for (coachIndex in 0..1) {
                val top = 43f + coachIndex * 34f
                canvas.drawRect(29f, top - 7f, 35f, top + 2f, dark)
                canvas.drawRoundRect(19f, top, 45f, top + 29f, 5f, 5f, white)
                canvas.drawRoundRect(22f, top + 3f, 42f, top + 26f, 3f, 3f, fill)
                canvas.drawRect(25f, top + 6f, 39f, top + 12f, glass)
                canvas.drawRect(25f, top + 17f, 39f, top + 23f, glass)
            }
        }
        ReplayVehicle.CAR -> {
            canvas.drawRoundRect(16f, 15f, 23f, 27f, 2f, 2f, dark)
            canvas.drawRoundRect(41f, 15f, 48f, 27f, 2f, 2f, dark)
            canvas.drawRoundRect(16f, 40f, 23f, 52f, 2f, 2f, dark)
            canvas.drawRoundRect(41f, 40f, 48f, 52f, 2f, 2f, dark)
            canvas.drawRoundRect(20f, 5f, 44f, 59f, 9f, 9f, white)
            canvas.drawRoundRect(23f, 8f, 41f, 56f, 7f, 7f, fill)
            canvas.drawRoundRect(25f, 17f, 39f, 29f, 3f, 3f, glass)
            canvas.drawRect(26f, 40f, 38f, 47f, glass)
        }
        ReplayVehicle.BIKE -> {
            canvas.drawRoundRect(27f, 5f, 37f, 24f, 4f, 4f, white)
            canvas.drawRoundRect(27f, 40f, 37f, 59f, 4f, 4f, white)
            canvas.drawRoundRect(30f, 7f, 34f, 22f, 2f, 2f, dark)
            canvas.drawRoundRect(30f, 42f, 34f, 57f, 2f, 2f, dark)
            stroke.color = Color.rgb(21, 121, 213)
            stroke.strokeWidth = 6f
            canvas.drawLine(32f, 19f, 32f, 46f, stroke)
            canvas.drawLine(20f, 19f, 44f, 19f, stroke)
            canvas.drawLine(22f, 37f, 42f, 37f, stroke)
            canvas.drawRoundRect(26f, 27f, 38f, 37f, 4f, 4f, dark)
        }
        ReplayVehicle.WALK -> {
            canvas.drawCircle(32f, 12f, 8f, white)
            canvas.drawCircle(32f, 12f, 5f, fill)
            stroke.strokeWidth = 9f
            canvas.drawLine(32f, 26f, 29f, 39f, stroke)
            canvas.drawLine(30f, 28f, 18f, 36f, stroke)
            canvas.drawLine(31f, 29f, 44f, 33f, stroke)
            canvas.drawLine(29f, 39f, 19f, 55f, stroke)
            canvas.drawLine(29f, 39f, 42f, 52f, stroke)
            stroke.color = fill.color
            stroke.strokeWidth = 5f
            canvas.drawLine(32f, 26f, 29f, 39f, stroke)
            canvas.drawLine(30f, 28f, 18f, 36f, stroke)
            canvas.drawLine(31f, 29f, 44f, 33f, stroke)
            canvas.drawLine(29f, 39f, 19f, 55f, stroke)
            canvas.drawLine(29f, 39f, 42f, 52f, stroke)
        }
    }
    return bitmap
}
