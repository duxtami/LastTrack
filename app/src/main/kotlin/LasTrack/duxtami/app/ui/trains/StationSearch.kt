package LasTrack.duxtami.app.ui.trains

import LasTrack.duxtami.app.theme.GroupedItemShapes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import LasTrack.duxtami.app.ui.glass.LastWaveIcon as Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun StationSearchCard(state: TrainsUiState, model: TrainsViewModel, onDatePicker: () -> Unit) {
    val focus = LocalFocusManager.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                StationField(TrainStationField.FROM, state, model)
                StationField(TrainStationField.TO, state, model)
            }
            IconButton(onClick = { focus.clearFocus(); model.swapStations() }) {
                Icon(Icons.Filled.SwapVert, contentDescription = "Swap stations")
            }
        }
        OutlinedButton(onClick = onDatePicker, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.CalendarMonth, null, Modifier.padding(end = 8.dp).size(18.dp))
            val date = trainOriginDate(state.boardingDate)?.format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.ENGLISH))
            Text("Boarding · ${date ?: "Choose date"} · IST")
        }
        val sameStation = state.fromStation != null && state.fromStation.code == state.toStation?.code
        if (sameStation) Text("Choose two different stations.", color = MaterialTheme.colorScheme.error)
        Button(
            onClick = { focus.clearFocus(); model.searchBetweenStations() },
            enabled = !state.loading && !sameStation && state.fromStation != null && state.toStation != null,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Filled.Search, null, Modifier.padding(end = 8.dp).size(18.dp))
            Text("Find trains")
        }
    }
}

@Composable
private fun StationField(field: TrainStationField, state: TrainsUiState, model: TrainsViewModel) {
    val from = field == TrainStationField.FROM
    val label = if (from) "From" else "To"
    val value = if (from) state.fromQuery else state.toQuery
    val selected = if (from) state.fromStation else state.toStation
    val editing = state.editingStation == field
    val focus = LocalFocusManager.current
    val choose: (TrainStation) -> Unit = { station ->
        model.selectStation(field, station)
        focus.clearFocus()
    }
    OutlinedTextField(
        value = value,
        onValueChange = { model.updateStationQuery(field, it) },
        modifier = Modifier.fillMaxWidth().onFocusChanged {
            if (it.isFocused && !editing) {
                if (selected == null && value.isNotBlank()) model.updateStationQuery(field, value)
                else model.dismissStationSuggestions()
            }
        },
        singleLine = true,
        label = { Text(label) },
        placeholder = { Text("Station name or code", maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(if (from) Icons.Filled.RadioButtonChecked else Icons.Filled.LocationOn, null) },
        trailingIcon = {
            if (editing && state.loadingStations) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            else if (value.isNotEmpty()) IconButton(onClick = { model.updateStationQuery(field, "") }) {
                Icon(Icons.Filled.Close, "Clear $label station")
            }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = {
            val exact = state.stationSuggestions.firstOrNull { it.code.equals(value.trim(), true) }
                ?: state.stationSuggestions.singleOrNull()
            if (editing && exact != null) choose(exact) else if (selected == null) model.updateStationQuery(field, value)
        }),
    )
    if (!editing) return
    state.stationError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
    if (state.stationSuggestions.isNotEmpty()) {
        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer) {
            Column(Modifier.heightIn(max = 200.dp).verticalScroll(rememberScrollState())) {
                state.stationSuggestions.forEach { station ->
                    Row(
                        Modifier.fillMaxWidth().clickable { choose(station) }.heightIn(min = 48.dp).padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(station.code, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Text(station.name, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

internal fun LazyListScope.betweenTrainResults(
    results: List<TrainBetweenResult>,
    fromPlatform: String?,
    toPlatform: String?,
    onFromPlatform: (String?) -> Unit,
    onToPlatform: (String?) -> Unit,
    onSelect: (TrainBetweenResult) -> Unit,
) {
    val matches = results.filter {
        (fromPlatform == null || fromPlatform in it.from.platforms(it.fromPlatform)) &&
            (toPlatform == null || toPlatform in it.to.platforms(it.toPlatform))
    }
    item {
        Text("${matches.size} trains · Scheduled platforms", style = MaterialTheme.typography.titleSmall)
        PlatformChoices("From", results.flatMap { it.from.platforms(it.fromPlatform) }, fromPlatform, onFromPlatform)
        PlatformChoices("To", results.flatMap { it.to.platforms(it.toPlatform) }, toPlatform, onToPlatform)
        if (matches.isEmpty()) Text("No trains match these platforms.", modifier = Modifier.padding(vertical = 12.dp))
    }
    itemsIndexed(matches, key = { _, result -> "${result.train.number}:${result.from.code}:${result.to.code}" }) { index, result ->
        Surface(
            onClick = { onSelect(result) }, enabled = result.runsOnDate != false,
            shape = GroupedItemShapes.forIndex(index, matches.size), color = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${result.train.number} · ${result.train.name}", style = MaterialTheme.typography.titleSmall)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StationTime(result.from.code, result.departureTime, result.fromPlatform, Modifier.weight(1f))
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, null, modifier = Modifier.size(18.dp))
                        result.duration?.let { Text(it, style = MaterialTheme.typography.labelMedium) }
                    }
                    val day = result.arrivalDay?.takeIf { it > 1 }?.let { " +${it - 1}d" }.orEmpty()
                    StationTime(result.to.code, (result.arrivalTime ?: "--:--") + day, result.toPlatform, Modifier.weight(1f))
                }
                if (result.runsOnDate != true) Text(
                    if (result.runsOnDate == false) "Doesn’t run on this date" else "Running day unconfirmed",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun PlatformChoices(label: String, values: List<String>, selected: String?, onChange: (String?) -> Unit) {
    if (values.isEmpty()) return
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        FilterChip(selected == null, { onChange(null) }, { Text("All") })
        values.distinct().sortedWith(compareBy({ it.substringBefore(' ') }, { it.substringAfterLast(' ').toIntOrNull() ?: Int.MAX_VALUE })).forEach { platform ->
            FilterChip(selected == platform, { onChange(platform.takeUnless { it == selected }) }, { Text(platform) })
        }
    }
}

@Composable
private fun StationTime(code: String, time: String?, platform: String?, modifier: Modifier) {
    Column(modifier) {
        Text(time ?: "--:--", style = MaterialTheme.typography.titleMedium)
        Text(code, style = MaterialTheme.typography.labelLarge)
        Text(platform?.let { "PF $it" } ?: "PF pending", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
    }
}
