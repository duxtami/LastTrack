@file:OptIn(ExperimentalMaterial3Api::class)

package LasTrack.duxtami.app.ui.trains

import LasTrack.duxtami.app.theme.GroupedItemShapes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Train
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun TrainsScreen(
    onBack: () -> Unit,
    onShowOnMap: (latitude: Double, longitude: Double, title: String) -> Unit,
) {
    val model: TrainsViewModel = viewModel()
    val state = model.state
    val keyboard = LocalSoftwareKeyboardController.current
    val uriHandler = LocalUriHandler.current
    var showDatePicker by remember { mutableStateOf(false) }
    val search = { keyboard?.hide(); model.search() }
    DisposableEffect(model) { onDispose { model.cancelRequests() } }

    Scaffold(
        modifier = Modifier.imePadding().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Trains", style = MaterialTheme.typography.titleLarge)
                        Text("Indian Railways", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    if (state.journey != null) IconButton(onClick = model::retry, enabled = !state.loading) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh train report")
                    }
                },
            )
        },
        bottomBar = {
            Surface(modifier = Modifier.navigationBarsPadding(), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TextButton(onClick = { runCatching { uriHandler.openUri("https://loko.devh.in") } }) {
                        Text("Train data by Loko")
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Open Loko website", modifier = Modifier.padding(start = 6.dp).size(14.dp))
                    }
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                modifier = Modifier.widthIn(max = 720.dp).fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                item {
                    SearchTrainCard(
                        state = state,
                        onQueryChange = model::updateQuery,
                        onDateChange = model::updateOriginDate,
                        onDatePicker = { showDatePicker = true },
                        onSearch = search,
                    )
                    Spacer(Modifier.height(16.dp))
                }
                when {
                    state.loading -> item {
                        TrainMessageCard(
                            title = if (state.loadingDetails) "Checking this journey" else "Finding trains",
                            message = if (state.loadingDetails) "Loading the timetable and available running report…" else "Searching by train number or name…",
                            loading = true,
                        )
                    }
                    state.error != null -> item {
                        TrainMessageCard(title = "Couldn’t load train information", message = state.error, action = "Retry", onAction = model::retry)
                    }
                    state.journey != null -> {
                        val journey = state.journey
                        item {
                            TrainJourneyCard(journey, onShowOnMap)
                            Spacer(Modifier.height(14.dp))
                            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Scheduled stops", style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
                                Text(journey.stops.size.toString() + " stops · IST", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        if (journey.stops.isEmpty()) item {
                            TrainMessageCard("No stops were supplied", "The provider returned a running state without a stop list. Retry for the full timetable.", action = "Retry", onAction = model::retry)
                        }
                        itemsIndexed(journey.stops, key = { index, stop -> stop.code + index }) { index, stop ->
                            TrainStopCard(stop, index, journey, onShowOnMap)
                        }
                        item {
                            Text(
                                "✓ Reported events are identified by the provider. Other times are estimates or the timetable. Positions can be estimated between reports; platform assignments may change.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp),
                            )
                            TextButton(onClick = { runCatching { uriHandler.openUri("https://enquiry.indianrail.gov.in/mntes/") } }) {
                                Text("Verify travel details on NTES")
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.padding(start = 6.dp).size(14.dp))
                            }
                        }
                    }
                    state.results.isNotEmpty() -> {
                        item {
                            Text("Choose a train · " + state.results.size + " results", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp).semantics { heading() })
                        }
                        itemsIndexed(state.results, key = { _, train -> train.number }) { index, train ->
                            Surface(
                                shape = GroupedItemShapes.forIndex(index, state.results.size),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                onClick = { keyboard?.hide(); model.select(train) },
                            ) {
                                Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                    Icon(Icons.Filled.Train, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(train.number, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                        Text(train.name, style = MaterialTheme.typography.titleSmall)
                                    }
                                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "View train", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                    state.searched -> item {
                        TrainMessageCard("No trains found", "Try the five-digit train number, another name or a shorter search.")
                    }
                    else -> item {
                        TrainMessageCard("Find your next train", "Search a train number or name to see its stops, available running report and position on your map.")
                        Text("For an overnight journey, use the date the train left its first station—even when you board the next day.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(12.dp))
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val initialDate = trainOriginDate(state.originDate) ?: LocalDate.now(IndiaRailwayZone)
        val picker = rememberDatePickerState(initialSelectedDateMillis = initialDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    picker.selectedDateMillis?.let { millis ->
                        model.updateOriginDate(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toString())
                    }
                    showDatePicker = false
                }, enabled = picker.selectedDateMillis != null) { Text("Use date") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancel") } },
        ) { DatePicker(state = picker, title = { Text("Origin departure date", modifier = Modifier.padding(start = 24.dp, top = 16.dp)) }) }
    }
}

@Composable
private fun SearchTrainCard(
    state: TrainsUiState,
    onQueryChange: (String) -> Unit,
    onDateChange: (String) -> Unit,
    onDatePicker: () -> Unit,
    onSearch: () -> Unit,
) {
    Surface(shape = GroupedItemShapes.Single, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(
                value = state.query,
                onValueChange = onQueryChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Train number or name") },
                placeholder = { Text("12951 or Mumbai Rajdhani") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (state.query.isNotEmpty()) IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Filled.Close, contentDescription = "Clear train search")
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
            )
            OutlinedTextField(
                value = state.originDate,
                onValueChange = onDateChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Origin departure date · IST") },
                supportingText = { Text(if (state.dateError) "Enter a valid date as YYYY-MM-DD." else "The day this train leaves its first station.") },
                trailingIcon = { IconButton(onClick = onDatePicker) { Icon(Icons.Filled.CalendarMonth, contentDescription = "Choose departure date") } },
                isError = state.dateError,
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
            )
            Button(onClick = onSearch, enabled = !state.loading && state.query.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.padding(end = 8.dp).size(18.dp))
                Text("Find train")
            }
        }
    }
}

@Composable
private fun TrainMessageCard(title: String, message: String, loading: Boolean = false, action: String? = null, onAction: () -> Unit = {}) {
    Surface(shape = GroupedItemShapes.Single, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (loading) CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
            else Icon(Icons.Filled.Train, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp))
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (action != null) TextButton(onClick = onAction) { Text(action) }
        }
    }
}

@Composable
private fun TrainJourneyCard(journey: TrainJourney, onShowOnMap: (Double, Double, String) -> Unit) {
    val report = journey.report
    val stale = report?.updatedAt?.isBefore(journey.checkedAt.minusSeconds(1800)) == true
    Surface(shape = GroupedItemShapes.Single, color = MaterialTheme.colorScheme.primaryContainer) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Filled.Train, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(32.dp))
                Column(Modifier.weight(1f)) {
                    Text(journey.train.number, style = MaterialTheme.typography.labelLarge)
                    Text(journey.train.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                }
            }
            val firstStop = journey.stops.firstOrNull()
            val lastStop = journey.stops.lastOrNull()
            if (firstStop != null && lastStop != null) Text(firstStop.name + " → " + lastStop.name, style = MaterialTheme.typography.bodyMedium)
            Text("Leaves origin " + journey.originDate.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)), style = MaterialTheme.typography.labelLarge)
            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(trainStatusText(report), style = MaterialTheme.typography.titleSmall)
                    report?.currentStation?.let { Text("Latest station: " + it, style = MaterialTheme.typography.bodySmall) }
                    report?.delayMinutes?.let { delay ->
                        Text(when { delay > 0 -> delay.toString() + " min late at last update"; delay < 0 -> (-delay).toString() + " min early at last update"; else -> "On time at last update" }, style = MaterialTheme.typography.bodySmall)
                    }
                    Text("Report updated: " + trainUpdatedText(report?.updatedAt), style = MaterialTheme.typography.bodySmall)
                    report?.updatedAt?.let { updated ->
                        val ageMinutes = java.time.Duration.between(updated, journey.checkedAt).toMinutes().coerceAtLeast(0)
                        val age = when { ageMinutes < 1 -> "under a minute"; ageMinutes < 60 -> ageMinutes.toString() + " min"; ageMinutes < 1440 -> (ageMinutes / 60).toString() + " hours"; else -> (ageMinutes / 1440).toString() + " days" }
                        Text("Update age when checked: " + age, style = MaterialTheme.typography.labelSmall)
                    }
                    Text("Checked: " + trainUpdatedText(journey.checkedAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (stale) Text("This report was over 30 minutes old when checked.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
            journey.warning?.let { warning ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Info, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(warning, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                }
            }
            val coordinates = report?.coordinates
            if (report != null && coordinates != null && report.status !in listOf("cancelled", "not_started", "scheduled")) {
                OutlinedButton(onClick = {
                    onShowOnMap(coordinates.latitude, coordinates.longitude, journey.train.number + " · " + journey.train.name + " · " + journey.originDate + " · provider position")
                }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.LocationOn, contentDescription = null, modifier = Modifier.padding(end = 6.dp).size(18.dp))
                    Text(if (report.estimated) "Show estimated position" else "Show provider position")
                }
                Text("Position from the provider’s latest update; it may be estimated between stations.", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun TrainStopCard(stop: TrainStop, index: Int, journey: TrainJourney, onShowOnMap: (Double, Double, String) -> Unit) {
    val current = journey.report?.currentStation.equals(stop.code, ignoreCase = true)
    val reported = stop.arrival.reported || stop.departure.reported
    Surface(shape = GroupedItemShapes.forIndex(index, journey.stops.size), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(
            Modifier.fillMaxWidth().clickable(enabled = stop.coordinates != null) {
                stop.coordinates?.let { onShowOnMap(it.latitude, it.longitude, stop.name + " · " + stop.code + " station") }
            }.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(
                    if (current) Icons.Filled.RadioButtonChecked else if (reported) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                    contentDescription = if (current) "Latest provider station" else if (reported) "Reported stop event" else null,
                    tint = if (current || reported) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    modifier = Modifier.size(20.dp),
                )
                Column(Modifier.weight(1f)) {
                    Text(stop.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(stop.code + " · Day " + stop.day + if (stop.platform != null) " · Platform " + stop.platform else "", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (stop.coordinates != null) Icon(Icons.Filled.LocationOn, contentDescription = "Show station on map", modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (stop.cancelled) Text("Stop cancelled or skipped · verify on NTES", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                StopTimeColumn("Arrival", stop.arrival, journey.originDate, Modifier.weight(1f))
                StopTimeColumn("Departure", stop.departure, journey.originDate, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun StopTimeColumn(label: String, time: TrainStopTime, originDate: LocalDate, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(trainTimeText(time.scheduled, originDate), style = MaterialTheme.typography.bodyMedium)
        if (time.expected != null) Text(
            (if (time.reported) "✓ Reported " else "Est. ") + trainTimeText(time.expected, originDate),
            style = MaterialTheme.typography.labelSmall,
            color = if (time.reported) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        ) else Text("Timetable", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
