// SPDX-License-Identifier: GPL-3.0-or-later
@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package LasTrack.duxtami.app.ui.maps

import LasTrack.duxtami.app.core.model.MapProviderId
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant

internal enum class MapTool { TRIPS, DOWNLOADS, ROADS }

@Composable
internal fun MapTools(
    tool: MapTool, state: MapsUiState, destination: StopPin?, mapboxReady: Boolean,
    close: () -> Unit, focus: (StopPin) -> Unit, openArea: (Area) -> Unit,
    explore: (StopPin?) -> Unit, trains: () -> Unit,
) {
    val center = state.cameraState.let { StopPin("Map center",it.latitude,it.longitude) }
    ModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding()
            .padding(start=20.dp,end=20.dp,bottom=32.dp),verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when (tool) {
                MapTool.TRIPS -> Trips(state,center,destination,focus,explore,trains)
                MapTool.DOWNLOADS -> Downloads(center,state.selected == MapProviderId.MAPBOX && mapboxReady,openArea)
                MapTool.ROADS -> Roads(center,focus)
            }
        }
    }
}

@Composable private fun Choices(content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

@Composable private fun Link(label: String, url: String) {
    val handler = LocalUriHandler.current
    TextButton(onClick = { runCatching { handler.openUri(url) } }) { Text(label) }
}

@Composable private fun Trips(
    state: MapsUiState, center: StopPin, destination: StopPin?, focus: (StopPin) -> Unit,
    explore: (StopPin?) -> Unit, trains: () -> Unit,
) {
    val ctx = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var feed by remember { mutableStateOf<LocalTimetable?>(null) }
    val gps = state.currentLocation?.takeIf { System.currentTimeMillis() - (it.timestamp ?: 0) in 0..15000L }
        ?.let { StopPin("My location",it.latitude,it.longitude) }
    var origin by remember { mutableStateOf(gps ?: center) }
    var target by remember { mutableStateOf(destination) }
    var pickingStart by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<StopPin>>(emptyList()) }
    var trips by remember { mutableStateOf<List<Trip>>(emptyList()) }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var comfort by remember { mutableStateOf(false) }
    fun choose(pin: StopPin) {
        if (pickingStart) origin = pin else target = pin
        pickingStart = false
        query = ""
        results = emptyList()
        trips = emptyList()
        message = ""
    }
    LaunchedEffect(Unit) {
        feed = withContext(Dispatchers.IO) { runCatching { LocalTimetable(ctx.assets.open("transit/kolkata.zip")) }.getOrNull() }
    }
    Text("Plan a trip", style = MaterialTheme.typography.headlineSmall)
    ElevatedCard(Modifier.fillMaxWidth()) {
        TextButton(onClick = { pickingStart = true }, enabled = !busy) { Text("From  ·  " + origin.name) }
        HorizontalDivider()
        TextButton(onClick = { pickingStart = false }, enabled = !busy) { Text("To  ·  " + (target?.name ?: "Choose a destination")) }
    }
    OutlinedTextField(query,{ query = it; results = emptyList() }, singleLine = true, enabled = !busy,
        label = { Text(if (pickingStart) "Set starting point" else "Set destination") },modifier = Modifier.fillMaxWidth())
    Choices {
        if (gps != null) AssistChip({ choose(gps) }, { Text("My location") }, enabled = !busy)
        AssistChip({ choose(center) }, { Text("Map center") }, enabled = !busy)
        state.savedPlaces.filter { it.name.contains(query,true) }.take(12).forEach {
            AssistChip({ choose(StopPin(it.name,it.latitude,it.longitude)) }, { Text(it.name) }, enabled = !busy)
        }
    }
    if (query.length >= 2) {
        val local = remember(query,feed) { feed?.search(query).orEmpty() }
        if (local.isNotEmpty()) {
            Text("Kolkata stops · offline", style = MaterialTheme.typography.labelMedium)
            Choices { local.forEach { pin -> AssistChip({ choose(pin) }, { Text(pin.name) }, enabled = !busy) } }
        }
        OutlinedButton(enabled = !busy, onClick = {
            busy = true
            scope.launch {
                results = PlaceSearchManager.search(query,center.lat,center.lon).map {
                    StopPin(it.title + " · " + it.subtitle,it.latitude,it.longitude)
                }
                message = if (results.isEmpty()) "No matches. Try a different name or check connectivity." else ""
                busy = false
            }
        }) { Text("Search online") }
        results.forEach { pin -> TextButton({ choose(pin) }, enabled = !busy) { Text(pin.name) } }
    }
    val end = target
    if (end != null) {
        fun plan(local: Boolean) {
            val start = if (origin.name == "My location") state.currentLocation?.takeIf {
                System.currentTimeMillis() - (it.timestamp ?: 0L) in 0..15000L
            }?.let { StopPin("My location",it.latitude,it.longitude) } else origin
            if (start == null) {
                message = "Waiting for a fresh fix. Pick another start or try again."
                return
            }
            busy = true
            trips = emptyList()
            message = ""
            scope.launch {
                val response = withContext(Dispatchers.IO) {
                    runCatching {
                        if (local) requireNotNull(feed).plan(start,end,Instant.now())
                        else Transit.request(start,end,ctx.packageManager.getPackageInfo(ctx.packageName,0).versionName ?: "0.5.0")
                    }
                }
                trips = response.getOrDefault(emptyList())
                message = when {
                    response.isFailure && local -> "Offline timetable unavailable or outside its validity dates."
                    response.isFailure -> "Transitous unavailable. Check internet or try later."
                    trips.isEmpty() -> "No journeys found for these stops and this time. Coverage varies."
                    else -> ""
                }
                busy = false
            }
        }
        Text("Transitous receives both points only when you plan online.", style = MaterialTheme.typography.bodySmall)
        Choices {
            Button({ plan(false) }, enabled = !busy) { Text("Transit online") }
            if (feed != null && origin.lat in 21.0..24.5 && origin.lon in 86.0..90.0) {
                FilledTonalButton({ plan(true) }, enabled = !busy) { Text("Kolkata offline") }
            }
        }
        TextButton({ explore(end) }) { Text("Walking, cycling & driving directions") }
    }
    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    if (message.isNotBlank()) Text(message)
    if (trips.isNotEmpty()) {
        Choices {
            FilterChip(!comfort,{ comfort = false },{ Text("Earliest arrival") })
            FilterChip(comfort,{ comfort = true },{ Text("Fewer changes & less walking") })
        }
        trips.sortedBy { it.rank(comfort) }.take(4).forEach { trip ->
            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp),verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val last = trip.legs.last()
                    Text("Arrive " + last.clock(last.end,last.endZone), style = MaterialTheme.typography.titleLarge)
                    Text("" + trip.changes + " changes · " + trip.walking + " m walking")
                    trip.legs.forEach { leg ->
                        HorizontalDivider()
                        Text(leg.line + if (leg.direction.isEmpty()) "" else " → " + leg.direction,
                            style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        Text(leg.source + (if (leg.walk > 0) " · " + leg.walk + " m" else "") +
                            (if (leg.platform.isBlank()) "" else " · Platform " + leg.platform) +
                            (if (leg.fare.isBlank()) "" else " · " + leg.fare), style = MaterialTheme.typography.bodySmall)
                        TextButton({ focus(leg.from) }) { Text(leg.clock(leg.start,leg.zone) + "  " + leg.from.name) }
                        TextButton({ focus(leg.to) }) { Text(leg.clock(leg.end,leg.endZone) + "  " + leg.to.name) }
                    }
                }
            }
        }
    }
    OutlinedButton(trains) { Text("Indian Railways · train search & onboard GPS") }
    Text("Kolkata community snapshot · Oct 2026. Some stops are missing. Walking gaps are direct distances. Bus times are estimates. Verify service before travelling.",style = MaterialTheme.typography.bodySmall)
    Link("Calcutta Transport contributors · ODbL","https://github.com/arkodeepg/calcutta-transport")
    Link("Transitous sources & licences","https://transitous.org/sources/")
    Link("© OpenStreetMap contributors","https://www.openstreetmap.org/copyright")
}

@Composable private fun Downloads(center: StopPin, enabled: Boolean, open: (Area) -> Unit) {
    Text("Offline maps",style = MaterialTheme.typography.headlineSmall)
    Text("Pan the map first to choose a center. Saved tiles work in the matching Mapbox style. GPS recording works offline. Routing and live services need internet.")
    if (!enabled) {
        Text("Select a configured Mapbox layer to download. Bulk downloads are disabled for other native providers.")
        return
    }
    val context = LocalContext.current
    val progress by OfflineAreas.status.collectAsState()
    val active by OfflineAreas.active.collectAsState()
    val saved by OfflineAreas.saved.collectAsState()
    val styles = mapOf("mapbox_standard" to "Standard","mapbox_outdoors" to "Outdoors","mapbox_dark" to "Dark",
        IndependentSatelliteSources.MAPBOX_SATELLITE to "Satellite",IndependentSatelliteSources.MAPBOX_SATELLITE_STREETS to "Satellite streets")
    var style by remember { mutableStateOf("mapbox_standard") }
    var radius by remember { mutableIntStateOf(2) }
    var zoom by remember { mutableIntStateOf(15) }
    var wifi by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { OfflineAreas.attach(); OfflineAreas.refresh() }
    val area = Area(center.lat,center.lon,radius,zoom,style)
    Text(center.query() + " · square width " + 2 * radius + " km")
    Choices { styles.forEach { (id,label) -> FilterChip(id == style,{ style = id },{ Text(label) },enabled = !active) } }
    Choices { listOf(1,2,5,10).forEach { FilterChip(it == radius,{ radius = it },{ Text("" + 2*it + " km") }, enabled = !active) } }
    Choices { listOf(12,15,17).forEach { FilterChip(it == zoom,{ zoom = it },{ Text("Zoom 8–" + it) }, enabled = !active) } }
    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Checkbox(wifi,{ wifi = it },enabled = !active)
        Text("Wi-Fi only · unmetered")
    }
    Text("© Mapbox · © OpenStreetMap. SDK limits and account usage apply. Satellite downloads can be large.",style = MaterialTheme.typography.bodySmall)
    if (progress.isNotEmpty()) Text(progress)
    if (active) OutlinedButton({ OfflineAreas.cancel() }) { Text("Cancel download") }
    else Button({ OfflineAreas.start(context,area,wifi) }) { Text("Download or retry") }
    saved.forEach { (region,bytes) ->
        HorizontalDivider()
        Text(styles[region.style].orEmpty() + " · " + bytes / 1048576 + " MB · z8–" + region.zoom)
        Text(StopPin("",region.lat,region.lon).query() + " · " + region.radiusKm*2 + " km")
        Choices {
            if (OfflineAreas.isComplete(region)) TextButton({ open(region) }) { Text("Open") }
            else Text("Incomplete · update to retry")
            TextButton({ OfflineAreas.start(context,region,wifi) },enabled = !active) { Text("Update") }
            TextButton({ OfflineAreas.delete(region) },enabled = !active) { Text("Delete") }
        }
    }
}

@Composable private fun Roads(center: StopPin, focus: (StopPin) -> Unit) {
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(false) }
    var points by remember { mutableStateOf<List<MapPoi>?>(null) }
    Text("Around the map center",style = MaterialTheme.typography.headlineSmall)
    Text("Stops, signals, parking, mapped restrictions and public assistance offices within 900 m. Road pins mark a feature center. Check signs and official notices for current rules.")
    Button({
        loading = true
        scope.launch {
            points = PlaceSearchManager.roadInfo(center.lat,center.lon)
            loading = false
        }
    }, enabled = !loading) { Text(if (loading) "Checking…" else "Check nearby · OpenStreetMap") }
    if (points?.isEmpty() == true) Text("No mapped results or service unavailable.")
    Link("Kolkata Traffic Police · official restrictions","https://www.kolkatatrafficpolice.gov.in/traffic_restriction.html")
    Link("© OpenStreetMap contributors","https://www.openstreetmap.org/copyright")
    points?.forEach { point ->
        TextButton({ focus(StopPin(point.name,point.latitude,point.longitude)) }) {
            Text(point.name + " · " + point.categoryLabel)
        }
    }
}
