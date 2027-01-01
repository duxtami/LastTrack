package LasTrack.duxtami.app.ui.maps

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import LasTrack.duxtami.app.core.model.ReplayCameraMode
import LasTrack.duxtami.app.core.model.ReplayVehicle
import LasTrack.duxtami.app.core.model.RouteGeometry
import LasTrack.duxtami.app.core.model.RouteReplayTimeline
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext

@Stable
class JourneyReplayState {
    var timeline by mutableStateOf<RouteReplayTimeline?>(null)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var elapsedMillis by mutableLongStateOf(0L)
        private set
    var speed by mutableFloatStateOf(1f)
        private set
    var cameraMode by mutableStateOf(ReplayCameraMode.FOLLOW)
    var vehicle by mutableStateOf(ReplayVehicle.ARROW)

    val isActive: Boolean get() = timeline != null
    val durationMillis: Long get() = timeline?.durationMillis ?: 0L
    val progress: Float get() = if (durationMillis > 0L) elapsedMillis.toFloat() / durationMillis else 0f
    val sample get() = timeline?.sampleAt(elapsedMillis)

    fun open(value: RouteReplayTimeline) {
        if (value.sampleAt(0L) == null) return
        timeline = value
        elapsedMillis = 0L
        val targetSpeed = if (value.hasRecordedTiming) value.durationMillis / 60_000f else 1f
        speed = listOf(1f, 2f, 5f, 10f, 30f, 60f, 120f, 300f).firstOrNull { it >= targetSpeed } ?: 300f
        isPlaying = true
    }

    fun togglePlayback() {
        if (!isActive) return
        if (elapsedMillis >= durationMillis) elapsedMillis = 0L
        isPlaying = !isPlaying
    }

    fun seek(fraction: Float) {
        if (!fraction.isFinite()) return
        elapsedMillis = (durationMillis * fraction.coerceIn(0f, 1f).toDouble()).toLong()
    }

    fun setPlaybackSpeed(value: Float) {
        if (value.isFinite()) speed = value.coerceIn(0.25f, 300f)
    }

    fun advance(frameMillis: Long) {
        if (!isPlaying || frameMillis <= 0L) return
        elapsedMillis = (elapsedMillis + (frameMillis * speed).toLong()).coerceAtMost(durationMillis)
        if (elapsedMillis >= durationMillis) isPlaying = false
    }

    fun close() {
        isPlaying = false
        timeline = null
        elapsedMillis = 0L
    }
}

@Composable
fun rememberJourneyReplayState(): JourneyReplayState {
    val session = remember { JourneyReplayState() }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(session, lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            snapshotFlow { session.isPlaying }.collectLatest { playing ->
                if (playing) {
                    var previousFrame = SystemClock.elapsedRealtime()
                    while (session.isPlaying) {
                        delay(33L)
                        val currentFrame = SystemClock.elapsedRealtime()
                        session.advance((currentFrame - previousFrame).coerceAtMost(250L))
                        previousFrame = currentFrame
                    }
                }
            }
        }
    }
    return session
}

@Composable
fun rememberRouteReplayTimeline(geometry: RouteGeometry?): RouteReplayTimeline? {
    val result by produceState<Pair<RouteGeometry, RouteReplayTimeline>?>(null, geometry) {
        value = withContext(Dispatchers.Default) { geometry?.let { it to RouteReplayTimeline(it) } }
    }
    return result?.takeIf { it.first === geometry }?.second
}
