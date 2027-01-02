package LasTrack.duxtami.app.ui.trains

import LasTrack.duxtami.app.R
import LasTrack.duxtami.app.ui.maps.IndependentSatelliteSources
import LasTrack.duxtami.app.ui.maps.MapCameraState
import LasTrack.duxtami.app.ui.maps.MapboxController
import LasTrack.duxtami.app.ui.maps.MapboxLiveMap
import LasTrack.duxtami.app.ui.maps.MapboxRequests
import LasTrack.duxtami.app.ui.maps.MapboxSetupDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import org.osmdroid.util.BoundingBox
import java.time.Instant
import java.time.LocalDate

@Composable
internal fun TrainLiveMap(
    model: TrainsViewModel,
    state: TrainsUiState,
    onSelect: (TrainSearchResult, LocalDate) -> Unit,
) {
    val settings by model.mapPreferences.collectAsStateWithLifecycle(initialValue = null)
    val preferences = settings ?: return
    var setup by remember { mutableStateOf(false) }
    if (setup) MapboxSetupDialog(preferences, model::configureMapbox) { setup = false }
    val context = LocalContext.current
    val token = preferences.mapboxAccessToken.ifBlank { context.getString(R.string.mapbox_access_token) }.trim()
    if (!MapboxRequests.validToken(token)) {
        Column(Modifier.fillMaxSize().padding(24.dp), Arrangement.spacedBy(12.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            Text("Mapbox Satellite", style = MaterialTheme.typography.titleLarge)
            Text("A public Mapbox token is required for this map.")
            Button(onClick = { setup = true }) { Text("Connect Mapbox") }
        }
        return
    }

    val journey = state.journey
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var controller by remember { mutableStateOf<MapboxController?>(null) }
    var viewport by remember { mutableStateOf<BoundingBox?>(null) }
    var network by remember { mutableStateOf<TrainNetwork?>(null) }
    var route by remember { mutableStateOf<List<TrainCoordinates>?>(null) }
    var selected by remember { mutableStateOf<NetworkTrain?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(lifecycle, journey?.train?.number, retry) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                busy = true
                try {
                    if (journey == null) {
                        val snapshot = model.trainNetwork(retry != 0 && error != null)
                        network = snapshot
                        selected = selected?.let { previous ->
                            snapshot.trains.find { it.number == previous.number && it.originDate == previous.originDate }
                        }
                    } else {
                        route = model.trainRoute(journey.train.number)
                    }
                    error = if (route?.isEmpty() == true) "Track unavailable. Showing the reported position." else null
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    error = failure.message ?: "Couldn’t load map data."
                } finally {
                    busy = false
                }
                if (journey != null) break
                delay(300_000)
            }
        }
    }
    LaunchedEffect(lifecycle, journey?.train?.number, journey?.report?.status) {
        if (journey?.report?.status != "running") return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                val previous = model.state.journey ?: break
                val elapsed = Instant.now().epochSecond - previous.checkedAt.epochSecond
                if (elapsed >= 60) model.refreshJourney()
                delay(if (elapsed >= 60) 60_000L else (60L - elapsed.coerceAtLeast(0)) * 1000L)
            }
        }
    }
    val motion = remember(journey, route) { journey?.let { TrainMotion(it, route.orEmpty()) } }
    val initial = remember { journey?.report?.coordinates?.let { MapCameraState(it.latitude, it.longitude, 13.0) } ?: MapCameraState(zoom = 4.6) }
    val picked = selected
    val displayed = motion?.positionAt(Instant.now())
    val center = displayed?.point ?: picked?.positionAt(Instant.now())
    LaunchedEffect(controller, route, picked?.number, picked?.originDate) {
        if (center != null && (picked != null || route != null)) controller?.move(center.latitude, center.longitude, 13.0)
    }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            MapboxLiveMap(
                modifier = Modifier.fillMaxSize(), basemapId = IndependentSatelliteSources.MAPBOX_SATELLITE,
                initialCamera = initial, preferences = preferences, geometry = null, autoFitRouteId = null,
                pinnedRoutes = emptyList(), recordedPoints = emptyList(), recordedSegmentStarts = emptyList(),
                currentLocation = null, parkedBike = null, nearbyPois = emptyList(), savedPlaces = emptyList(), selectedPlace = null,
                onCreated = { controller = it }, onSetup = { setup = true }, onCameraChanged = { _, _, _, _, _ -> },
                onAutoFitConsumed = {}, onViewportChanged = { bounds, zoom ->
                    if (journey == null) viewport = bounds.takeIf { zoom >= 9.0 }
                }, onPoiClicked = {}, onSavedPlaceClicked = {},
                onMapClicked = { latitude, longitude ->
                    if (journey == null) selected = network?.nearest(latitude, longitude, controller?.zoom ?: initial.zoom)
                },
            ) { view ->
                TrainLayers(view, network, viewport, route.orEmpty(), motion, picked)
            }
            if (center != null) FilledTonalIconButton(
                onClick = {
                    val point = motion?.positionAt(Instant.now())?.point ?: picked?.positionAt(Instant.now()) ?: center
                    controller?.move(point.latitude, point.longitude, 14.0)
                },
                modifier = Modifier.align(Alignment.TopEnd).padding(12.dp),
            ) { Icon(Icons.Filled.MyLocation, "Center on train") }
            if (busy || state.refreshing) LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            when {
                journey != null -> {
                    Text(journey.train.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val report = journey.report
                    val location = when {
                        displayed == null -> trainStatusText(report)
                        displayed.estimated -> "Estimated position"
                        else -> "Last reported position"
                    }
                    Text(listOfNotNull(report?.currentStation, location, trainUpdatedText(report?.updatedAt)).joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                    state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
                picked != null -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            val stations = listOfNotNull(picked.station, picked.nextStation).joinToString(" → ")
                            Text("${picked.number}  $stations", style = MaterialTheme.typography.titleMedium)
                            Text(listOfNotNull(
                                picked.speedKmh?.let { "${it.toInt()} km/h" },
                                picked.delayMinutes?.let { if (it > 0) "$it min late" else "On time" },
                            ).joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
                        }
                        picked.originDate?.let { date ->
                            TextButton(onClick = { onSelect(TrainSearchResult(picked.number, "Train ${picked.number}"), date) }) { Text("Stops") }
                        }
                        IconButton(onClick = { selected = null }) { Icon(Icons.Filled.Close, "Deselect train") }
                    }
                    Text("${if (picked.live) "Position may be estimated" else "Last known position"} · ${trainUpdatedText(picked.observedAt)}", style = MaterialTheme.typography.bodySmall)
                }
                network != null -> {
                    Text("${network?.trains?.size} trains · ${trainUpdatedText(network?.updatedAt)}", style = MaterialTheme.typography.titleSmall)
                    Text("Locations between reports are estimates.", style = MaterialTheme.typography.bodySmall)
                }
                busy -> Text("Loading train positions…")
            }
            error?.let { message ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(message, Modifier.weight(1f), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    TextButton(enabled = !busy, onClick = { retry++ }) { Text("Retry") }
                }
            }
        }
    }
}
