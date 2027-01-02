package LasTrack.duxtami.app.ui.trains

import LasTrack.duxtami.app.ui.maps.TrackRecordingManager
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.media.RingtoneManager
import kotlinx.coroutines.delay

@Composable internal fun Onboard(
    journey: TrainJourney, gps: TrackRecordingManager, show: (Double,Double,String) -> Unit,
) = key(journey.train.number,journey.originDate) {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(false) }
    var destination by remember { mutableStateOf<String?>(null) }
    var arrived by remember { mutableStateOf<String?>(null) }
    var firstHit by remember(destination) { mutableStateOf<Long?>(null) }
    Card(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Column(Modifier.padding(16.dp),verticalArrangement = Arrangement.spacedBy(6.dp)) {
            TextButton({
                enabled = !enabled
                destination = null
                arrived = null
                if (enabled) gps.startLocationUpdates()
            }) { Text(if (enabled) "End onboard GPS" else "I’m on this train · use phone GPS") }
            if (!enabled) return@Column
            Text("Keep this screen open for the proximity alert. Uses local GPS and stop coordinates. This cannot verify which train you’re on.",style = MaterialTheme.typography.bodySmall)
            val fix by gps.currentLocation.collectAsStateWithLifecycle()
            val stats by gps.stats.collectAsStateWithLifecycle()
            val point = fix
            var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
            LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(1000) } }
            val fresh = freshOnboardFix(point,stats.accuracyMeters,now)
            if (point != null && fresh) {
                val progress = stationProgress(journey.stops,point)
                Text("Phone GPS · ±" + stats.accuracyMeters?.toInt() + " m · " +
                    java.text.DateFormat.getTimeInstance().format(java.util.Date(point.timestamp!!)))
                if (progress != null) {
                    Text(progress.previous.name + " → " + progress.next.name +
                        (progress.next.platform?.let { " · Platform " + it } ?: ""))
                    Text("Estimated between stations · " + (100 * progress.fraction).toInt() + "%")
                    LinearProgressIndicator(progress = { progress.fraction.toFloat() }, modifier = Modifier.fillMaxWidth())
                } else Text("Unable to match nearby station pairs.")
            } else Text("Waiting for a recent precise fix. Check location permission in Map.")
            Text(destination?.let { "Alert near " + it } ?: "Select a stop for an alert within 650 m")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                journey.stops.filter { !it.cancelled && it.coordinates != null }.forEach { stop ->
                    FilterChip(destination == stop.code,{
                        arrived = null
                        destination = stop.code.takeUnless { it == destination }
                    },{ Text(stop.name) })
                }
            }
            val target = journey.stops.firstOrNull { it.code == destination }
            if (target != null) {
                target.coordinates?.let { c ->
                    TextButton({ show(c.latitude,c.longitude,target.name) }) { Text("View stop on map · ends alert") }
                }
                LaunchedEffect(point,destination,fresh,target) {
                    if (!nearStation(point,stats.accuracyMeters,System.currentTimeMillis(),target)) {
                        firstHit = null
                    } else if (firstHit == null) {
                        firstHit = point?.timestamp
                    } else if ((point?.timestamp ?: 0) > (firstHit ?: Long.MAX_VALUE)) {
                        arrived = target.name
                        destination = null
                    }
                }
            }
        }
    }
    arrived?.let { name ->
        LaunchedEffect(name) {
            val tone = runCatching { RingtoneManager.getRingtone(context,RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)) }.getOrNull()
            try { tone?.play(); delay(5000) } finally { tone?.stop() }
        }
        AlertDialog(onDismissRequest = { arrived = null },title = { Text("Near " + name) },
            text = { Text("Check the station signs and announcement before getting off.") },
            confirmButton = { TextButton({ arrived = null }) { Text("Dismiss") } })
    }
}
