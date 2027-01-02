package LasTrack.duxtami.app.ui.maps

import LasTrack.duxtami.app.core.model.ReplayVehicle
import LasTrack.duxtami.app.ui.trains.NetworkTrain
import LasTrack.duxtami.app.ui.trains.TrainLayers
import LasTrack.duxtami.app.ui.trains.TrainNetwork
import LasTrack.duxtami.app.ui.trains.TrainRepository
import LasTrack.duxtami.app.ui.trains.createNetworkTrainBitmap
import LasTrack.duxtami.app.ui.trains.mapPositionAt
import LasTrack.duxtami.app.ui.trains.nearest
import LasTrack.duxtami.app.ui.trains.trainUpdatedText
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Point
import android.graphics.RectF
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Train
import LasTrack.duxtami.app.ui.glass.LastWaveIcon as Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Overlay
import java.time.Instant
import kotlin.math.abs
import kotlin.math.cos

internal class MainMapTrainState {
    var network by mutableStateOf<TrainNetwork?>(null)
    var selected by mutableStateOf<NetworkTrain?>(null)
    var error by mutableStateOf<String?>(null)
    var loading by mutableStateOf(false)
    var retry by mutableIntStateOf(0)

    fun selectNearest(latitude: Double, longitude: Double, zoom: Double): Boolean {
        selected = network?.nearest(latitude, longitude, zoom)
        return selected != null
    }
}

@Composable
internal fun rememberMainMapTrains(enabled: Boolean): MainMapTrainState {
    val state = remember { MainMapTrainState() }
    val repository = remember { TrainRepository() }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(enabled, lifecycle, state.retry) {
        if (!enabled) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                state.loading = true
                try {
                    val snapshot = repository.network()
                    state.network = snapshot
                    state.selected = state.selected?.let { previous ->
                        snapshot.trains.find { it.number == previous.number && it.originDate == previous.originDate }
                    }
                    state.error = null
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    state.error = failure.message ?: "Train updates unavailable. Please retry."
                } finally {
                    state.loading = false
                }
                delay(60_000L)
            }
        }
    }
    return state
}

@Composable
internal fun MainMapboxTrains(
    view: com.mapbox.maps.MapView,
    state: MainMapTrainState,
    viewport: BoundingBox?,
) {
    TrainLayers(view, state.network, viewport, emptyList(), null, state.selected)
}

@Composable
internal fun MainOsmMapTrains(view: MapView, state: MainMapTrainState) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val overlay = remember(view) { MainTrainOverlay(view) }
    overlay.network = state.network
    overlay.selected = state.selected
    DisposableEffect(view, overlay) {
        view.overlays.add(overlay)
        view.invalidate()
        onDispose {
            view.overlays.remove(overlay)
            overlay.dispose()
            view.invalidate()
        }
    }
    LaunchedEffect(view, lifecycle, state.network, state.selected) {
        view.invalidate()
        if (state.network == null) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                view.invalidate()
                delay(1_000L)
            }
        }
    }
}

private class MainTrainOverlay(view: MapView) : Overlay() {
    var network: TrainNetwork? = null
    var selected: NetworkTrain? = null
    private val density = view.resources.displayMetrics.density
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val icon = createReplayVehicleBitmap(ReplayVehicle.TRAIN, density)
    private val liveIcon = createNetworkTrainBitmap(true, density)
    private val estimatedIcon = createNetworkTrainBitmap(false, density)
    private val pixel = Point()
    private val location = GeoPoint(0.0, 0.0)
    private val trainRect = RectF()
    private var disposed = false

    fun dispose() {
        if (disposed) return
        disposed = true
        network = null
        selected = null
        icon.recycle()
        liveIcon.recycle()
        estimatedIcon.recycle()
    }

    override fun onDetach(mapView: MapView) {
        dispose()
        super.onDetach(mapView)
    }

    override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
        if (shadow || disposed) return
        val trains = network?.trains ?: return
        val now = Instant.now()
        val zoom = mapView.zoomLevelDouble
        val bounds = mapView.boundingBox
        val animate = zoom >= 9.0
        val latitudePadding = if (animate) 1.0 / 111.32 else 0.0
        val longitudeScale = cos(Math.toRadians(maxOf(abs(bounds.latSouth), abs(bounds.latNorth)).coerceAtMost(85.0)))
        val longitudePadding = latitudePadding / longitudeScale.coerceAtLeast(0.1)
        val sourceSouth = bounds.latSouth - 0.03 - latitudePadding
        val sourceNorth = bounds.latNorth + 0.03 + latitudePadding
        val sourceWest = bounds.lonWest - 0.03 - longitudePadding
        val sourceEast = bounds.lonEast + 0.03 + longitudePadding
        for (train in trains) {
            if (train.coordinates.latitude !in sourceSouth..sourceNorth ||
                train.coordinates.longitude !in sourceWest..sourceEast) continue
            val position = train.mapPositionAt(now, animate)
            if (position.latitude !in (bounds.latSouth - 0.03)..(bounds.latNorth + 0.03) ||
                position.longitude !in (bounds.lonWest - 0.03)..(bounds.lonEast + 0.03)) continue
            location.setCoords(position.latitude, position.longitude)
            mapView.projection.toPixels(location, pixel)
            val centerX = pixel.x.toFloat()
            val centerY = pixel.y.toFloat()
            if (train == selected) {
                trainRect.set(centerX - 16f * density, centerY, centerX + 16f * density, centerY + 56f * density)
                canvas.save()
                canvas.rotate((train.bearing ?: 0.0).toFloat(), centerX, centerY)
                canvas.drawBitmap(icon, null, trainRect, iconPaint)
                canvas.restore()
            } else if (zoom >= 9.0) {
                val halfSize = 14f * density
                trainRect.set(centerX - halfSize, centerY - halfSize, centerX + halfSize, centerY + halfSize)
                canvas.drawBitmap(if (train.live) liveIcon else estimatedIcon, null, trainRect, iconPaint)
            } else {
                val radius = 3.5f * density
                dotPaint.color = if (train.live) Color.rgb(13, 172, 208) else Color.rgb(99, 108, 121)
                canvas.drawCircle(centerX, centerY, radius + density, outlinePaint)
                canvas.drawCircle(centerX, centerY, radius, dotPaint)
            }
        }
    }
}

@Composable
internal fun MainMapTrainStatus(state: MainMapTrainState, onShowTrains: (() -> Unit)? = null) {
    val uriHandler = LocalUriHandler.current
    val selected = state.selected
    val observation = selected?.observedAt ?: state.network?.updatedAt
    val stale = observation == null || Instant.now().isAfter(observation.plusSeconds(1800))
    val positionLabel = when {
        stale || state.error != null || selected?.live == false -> "Last known position"
        selected != null && selected.positionAt(Instant.now()) == selected.coordinates -> "Reported position"
        else -> "Estimated between reports"
    }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Train, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column(Modifier.weight(1f)) {
                    val title = selected?.let { train ->
                        listOfNotNull(train.number, train.station, train.nextStation).joinToString(" · ")
                    } ?: when {
                        state.network?.trains?.isEmpty() == true -> "No running trains reported"
                        state.network != null -> "Live trains · ${state.network?.trains?.size}"
                        state.loading -> "Loading live trains…"
                        else -> "Live trains unavailable"
                    }
                    Text(title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val detail = selected?.let { train ->
                        listOfNotNull(
                            train.speedKmh?.let { "${it.toInt()} km/h" },
                            train.delayMinutes?.let { if (it > 0) "$it min late" else "On time" },
                        ).joinToString(" · ")
                    }.orEmpty()
                    Text(
                        when {
                            detail.isNotEmpty() -> "$detail · $positionLabel"
                            selected != null -> positionLabel
                            state.network == null && state.loading -> "Fetching the latest reported train positions"
                            state.network == null -> "Check the connection and retry below"
                            state.network?.trains?.isEmpty() == true -> "The provider has no positions to display right now"
                            state.network != null && (stale || state.error != null) -> "Last available positions · Tap a train"
                            else -> "Estimated between reports · Tap a train"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                    )
                }
                if (onShowTrains != null && !state.network?.trains.isNullOrEmpty()) {
                    TextButton(onClick = onShowTrains) { Text("Show") }
                }
                TextButton(onClick = { runCatching { uriHandler.openUri("https://loko.devh.in") } }) { Text("Loko") }
                if (selected != null) IconButton(onClick = { state.selected = null }) {
                    Icon(Icons.Filled.Close, contentDescription = "Deselect train")
                }
            }
            state.network?.let { snapshot ->
                Text(
                    "Last update: ${trainUpdatedText(selected?.observedAt ?: snapshot.updatedAt)}${if (stale) " · Stale or unknown" else ""}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                "Train data by Loko",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            state.error?.let { message ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        message,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    TextButton(enabled = !state.loading, onClick = { state.retry++ }) { Text("Retry") }
                }
            }
        }
    }
}
