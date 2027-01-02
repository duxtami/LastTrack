package LasTrack.duxtami.app.ui.maps

import LasTrack.duxtami.app.ui.glass.backdrop.backdrops.LayerBackdrop
import LasTrack.duxtami.app.ui.glass.backdrop.backdrops.rememberLayerBackdrop
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.toIntSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume

@Composable
internal fun MapboxGlassBackdrop(
    controller: MapboxController,
    refreshKey: Any?,
    modifier: Modifier = Modifier,
): LayerBackdrop? {
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentRefreshKey by rememberUpdatedState(refreshKey)
    val snapshotPending = remember(controller) { AtomicReference<Any?>(null) }
    var frame by remember(controller) { mutableStateOf<ImageBitmap?>(null) }
    val currentFrame = frame
    val backdrop = rememberLayerBackdrop()

    LaunchedEffect(controller, lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var previousCapture: List<Any?>? = null
            var lastCaptureAt = 0L
            while (isActive && !controller.disposed) {
                val capture = listOf(
                    controller.center,
                    controller.zoom,
                    controller.bearing,
                    controller.pitch,
                    currentRefreshKey,
                )
                val elapsed = SystemClock.elapsedRealtime()
                if (capture != previousCapture || elapsed - lastCaptureAt >= 1_500L) {
                    val bitmap = withTimeoutOrNull(3_000L) {
                        controller.awaitGlassSnapshot(snapshotPending)
                    }
                    if (bitmap != null) {
                        val scaled = withContext(Dispatchers.Default) {
                            try {
                                Bitmap.createScaledBitmap(
                                    bitmap,
                                    (bitmap.width / 4).coerceAtLeast(1),
                                    (bitmap.height / 4).coerceAtLeast(1),
                                    true,
                                ).also { if (it !== bitmap) bitmap.recycle() }.asImageBitmap()
                            } catch (_: Exception) {
                                null
                            }
                        }
                        if (scaled != null) {
                            frame = scaled
                            previousCapture = capture
                            lastCaptureAt = elapsed
                        }
                    }
                }
                delay(250L)
            }
        }
    }

    Box(
        modifier = modifier
            .onGloballyPositioned { backdrop.layerCoordinates = it }
            .drawWithContent {
                if (currentFrame != null && size.width > 0f && size.height > 0f) {
                    backdrop.graphicsLayer.record(size.toIntSize()) {
                        drawImage(currentFrame, dstSize = size.toIntSize())
                    }
                    backdrop.contentRecorded()
                }
                drawContent()
            },
    )
    return backdrop.takeIf { currentFrame != null }
}

private suspend fun MapboxController.awaitGlassSnapshot(pending: AtomicReference<Any?>): Bitmap? {
    val request = Any()
    if (!pending.compareAndSet(null, request)) return null
    return suspendCancellableCoroutine { continuation ->
        continuation.invokeOnCancellation { pending.compareAndSet(request, null) }
        if (!continuation.isActive) return@suspendCancellableCoroutine
        try {
            snapshot { bitmap ->
                if (pending.compareAndSet(request, null)) {
                    continuation.resume(bitmap) { _, cancelledBitmap, _ -> cancelledBitmap?.recycle() }
                } else {
                    bitmap?.recycle()
                }
            }
        } catch (_: Exception) {
            if (pending.compareAndSet(request, null) && continuation.isActive) continuation.resume(null)
        }
    }
}
