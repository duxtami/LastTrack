package LasTrack.duxtami.app.ui.maps

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import LasTrack.duxtami.app.core.parser.RouteTravelMode

enum class LiveCamera(val label: String, val zoom: Double, val pitch: Double) {
    FREE("Free",16.0,0.0), NORTH("North up",16.0,0.0),
    FOLLOW("3D follow",17.0,52.0), NEAR("Near",18.4,72.0), FAR("Far",15.5,42.0)
}

@Composable internal fun JourneyStrip(
    state: MapsUiState, native: Boolean, onTrip: () -> Unit, onNearby: () -> Unit,
    onExplore: () -> Unit, onTrains: () -> Unit, camera: LiveCamera, select: (LiveCamera) -> Unit,
) {
    val time = state.currentLocation?.timestamp
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(time) {
        if (time != null) while (true) { now = System.currentTimeMillis(); delay(1000) }
    }
    val age = time?.let { (now - it).coerceAtLeast(0L) / 1000 }
    val stats = state.recordingStats
    val fix = when {
        age == null -> "Waiting for GPS"
        age > 10L -> "Last fix · " + age + "s ago"
        else -> (stats.accuracyMeters?.let { "±" + kotlin.math.ceil(it).toInt() + " m" } ?: "Last fix") +
            " · " + age + "s · " + stats.currentSpeedKmh.toInt() + " km/h" +
            (stats.liveBearingDegrees?.let { " · " + it.toInt() + "°" } ?: "")
    }
    val modes = if (native) LiveCamera.entries.toList() else listOf(LiveCamera.FREE,LiveCamera.NORTH)
    Surface(shape = CircleShape, tonalElevation = 5.dp,shadowElevation = 2.dp) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (!state.isNavigating && camera == LiveCamera.FREE) {
                FilledTonalButton(onTrip) { Text("Plan trip") }
            }
            state.streetDestination?.let { Text(it, maxLines = 1, modifier = Modifier.widthIn(max = 142.dp),
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge) }
            TextButton({ select(if (camera == LiveCamera.FREE) LiveCamera.NORTH else LiveCamera.FREE) }) {
                Text(fix,style = MaterialTheme.typography.labelMedium)
            }
            modes.forEach { mode ->
                FilterChip(mode == camera,{ select(mode) },{ Text(mode.label) })
            }
            TextButton(onNearby) { Text("Stops & roads") }
            TextButton(onTrains) { Text("Trains") }
            TextButton(onExplore) { Text("Explore layers") }
        }
    }
}

@Composable internal fun StreetDirections(target: StopPin, model: MapsViewModel, start: () -> Unit) {
    var prompt by remember(target) { mutableStateOf(false) }
    var busy by remember(target) { mutableStateOf(false) }
    var failed by remember(target) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Column(Modifier.padding(horizontal = 20.dp)) {
        FilledTonalButton({ prompt = !prompt }, enabled = !busy) {
            Text(if (busy) "Finding a route…" else "Navigate from my location")
        }
        if (prompt) {
            Text("Send these two points to routing.openstreetmap.de. Uses OpenStreetMap roads and estimated turns. Follow local signs.",
                style = MaterialTheme.typography.bodySmall)
            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(RouteTravelMode.WALK,RouteTravelMode.CYCLE,RouteTravelMode.DRIVE).forEach { mode ->
                    Button({
                        busy = true
                        failed = false
                        scope.launch {
                            try {
                                if (model.directionsTo(target,mode)) start() else failed = true
                            } finally { busy = false }
                        }
                    },enabled = !busy) { Text(mode.label) }
                }
            }
        }
        if (failed) Text("No route. Check precise GPS, network and destination distance, then retry.",color = MaterialTheme.colorScheme.error)
    }
}
