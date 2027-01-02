package LasTrack.duxtami.app.ui.trains

import LasTrack.duxtami.app.core.model.MapProviderId
import LasTrack.duxtami.app.core.model.PreferencesRepository
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

internal data class TrainsUiState(
    val searchMode: TrainSearchMode = TrainSearchMode.STATIONS,
    val query: String = "",
    val originDate: String = LocalDate.now(IndiaRailwayZone).toString(),
    val boardingDate: String = LocalDate.now(IndiaRailwayZone).toString(),
    val dateError: Boolean = false,
    val fromQuery: String = "",
    val toQuery: String = "",
    val fromStation: TrainStation? = null,
    val toStation: TrainStation? = null,
    val stationSuggestions: List<TrainStation> = emptyList(),
    val editingStation: TrainStationField? = null,
    val loadingStations: Boolean = false,
    val stationError: String? = null,
    val betweenResults: List<TrainBetweenResult> = emptyList(),
    val searchedBetween: Boolean = false,
    val results: List<TrainSearchResult> = emptyList(),
    val searched: Boolean = false,
    val loading: Boolean = false,
    val loadingDetails: Boolean = false,
    val refreshing: Boolean = false,
    val journey: TrainJourney? = null,
    val error: String? = null,
)

@HiltViewModel
internal class TrainsViewModel @Inject constructor(
    private val preferences: PreferencesRepository,
    val gps: LasTrack.duxtami.app.ui.maps.TrackRecordingManager,
) : ViewModel() {
    var state by mutableStateOf(TrainsUiState())
        private set

    val mapPreferences = preferences.preferences
    private val repository = TrainRepository()
    private var network: TrainNetwork? = null
    private var networkFetchedAt = Instant.EPOCH
    private var route: Pair<String, List<TrainCoordinates>>? = null
    private var request: Job? = null
    private var stationRequest: Job? = null
    private var selected: TrainSearchResult? = null

    suspend fun trainNetwork(force: Boolean): TrainNetwork {
        val cached = network
        if (!force && cached != null && Instant.now().isBefore(networkFetchedAt.plusSeconds(300))) return cached
        return repository.network().also {
            network = it
            networkFetchedAt = Instant.now()
        }
    }

    suspend fun trainRoute(number: String): List<TrainCoordinates> {
        route?.takeIf { it.first == number }?.let { return it.second }
        return repository.route(number).also { if (it.isNotEmpty()) route = number to it }
    }

    fun configureMapbox(token: String, style: String) {
        viewModelScope.launch {
            preferences.update {
                it.copy(mapboxAccessToken = token, mapboxStyleUri = style).withSelectedProvider(MapProviderId.MAPBOX)
            }
        }
    }

    fun setSearchMode(mode: TrainSearchMode) {
        if (state.searchMode == mode) return
        cancelRequests()
        selected = null
        state = state.copy(searchMode = mode, dateError = false, error = null, journey = null)
    }

    fun updateStationQuery(field: TrainStationField, query: String) {
        stationRequest?.cancel()
        request?.cancel()
        selected = null
        val value = query.take(100)
        state = state.copy(
            fromQuery = if (field == TrainStationField.FROM) value else state.fromQuery,
            toQuery = if (field == TrainStationField.TO) value else state.toQuery,
            fromStation = if (field == TrainStationField.FROM) null else state.fromStation,
            toStation = if (field == TrainStationField.TO) null else state.toStation,
            editingStation = field, stationSuggestions = emptyList(), stationError = null,
            loadingStations = value.trim().length >= 2, betweenResults = emptyList(),
            searchedBetween = false, loading = false, loadingDetails = false, refreshing = false, journey = null, error = null,
        )
        if (value.trim().length < 2) return
        stationRequest = viewModelScope.launch {
            delay(300)
            try {
                val stations = repository.searchStations(value)
                state = state.copy(stationSuggestions = stations, loadingStations = false,
                    stationError = if (stations.isEmpty()) "No stations found. Try the station code or a longer name." else null)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                state = state.copy(loadingStations = false, stationError = failure.message ?: "Station search failed. Please retry.")
            }
        }
    }

    fun selectStation(field: TrainStationField, station: TrainStation) {
        stationRequest?.cancel()
        state = state.copy(
            fromQuery = if (field == TrainStationField.FROM) station.name + " (" + station.code + ")" else state.fromQuery,
            toQuery = if (field == TrainStationField.TO) station.name + " (" + station.code + ")" else state.toQuery,
            fromStation = if (field == TrainStationField.FROM) station else state.fromStation,
            toStation = if (field == TrainStationField.TO) station else state.toStation,
            editingStation = null, stationSuggestions = emptyList(), loadingStations = false, stationError = null, error = null,
        )
    }

    fun dismissStationSuggestions() {
        stationRequest?.cancel()
        state = state.copy(editingStation = null, stationSuggestions = emptyList(), loadingStations = false, stationError = null)
    }

    fun swapStations() {
        cancelRequests()
        selected = null
        state = state.copy(
            fromQuery = state.toQuery, toQuery = state.fromQuery,
            fromStation = state.toStation, toStation = state.fromStation,
            betweenResults = emptyList(), searchedBetween = false, journey = null, error = null,
        )
    }

    fun updateBoardingDate(date: String) {
        request?.cancel()
        selected = null
        state = state.copy(boardingDate = date.take(10), dateError = false, betweenResults = emptyList(),
            searchedBetween = false, journey = null, error = null, loading = false, loadingDetails = false, refreshing = false)
    }

    fun searchBetweenStations() {
        val date = trainOriginDate(state.boardingDate)
        state = state.copy(dateError = date == null)
        if (date == null) return
        val from = state.fromStation
        val to = state.toStation
        if (from == null || to == null) {
            state = state.copy(error = "Choose both stations from the suggestions before searching.")
            return
        }
        if (from.code == to.code) {
            state = state.copy(error = "Choose different departure and arrival stations.")
            return
        }
        cancelRequests()
        selected = null
        state = state.copy(loading = true, error = null, journey = null, betweenResults = emptyList(), searchedBetween = false)
        request = viewModelScope.launch {
            try {
                val results = repository.betweenStations(from, to, date)
                state = state.copy(loading = false, betweenResults = results, searchedBetween = true)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                state = state.copy(loading = false, error = failure.message ?: "Trains between these stations could not be loaded. Please retry.")
            }
        }
    }

    fun selectBetween(result: TrainBetweenResult) {
        if (result.runsOnDate == false) {
            state = state.copy(error = "This train does not run on the selected boarding date. Choose another date or train.")
            return
        }
        val originDate = result.originDate
        if (originDate == null) {
            state = state.copy(searchMode = TrainSearchMode.NUMBER, query = result.train.number, journey = null,
                originDate = "", dateError = true, results = emptyList(), searched = false,
                error = "The provider did not supply the boarding day on this train's route. Enter its origin departure date to open live status.")
            return
        }
        state = state.copy(originDate = originDate.toString(), dateError = false)
        select(result.train)
    }

    fun updateQuery(query: String) {
        request?.cancel()
        selected = null
        state = state.copy(query = query.take(100), results = emptyList(), searched = false, journey = null, error = null, loading = false, loadingDetails = false, refreshing = false)
    }

    fun updateOriginDate(date: String) {
        request?.cancel()
        selected = null
        state = state.copy(originDate = date.take(10), dateError = false, journey = null, error = null, loading = false, loadingDetails = false, refreshing = false, searched = false)
    }

    fun search() {
        if (validDate() == null) return
        val query = state.query.trim()
        if (query.length < 2) {
            state = state.copy(error = "Enter a five-digit train number or at least two letters of its name.")
            return
        }
        val number = trainNumber(query)
        if (number != null) {
            select(TrainSearchResult(number, "Train " + number))
            return
        }
        request?.cancel()
        selected = null
        state = state.copy(loading = true, loadingDetails = false, refreshing = false, error = null, journey = null, results = emptyList(), searched = false)
        request = viewModelScope.launch {
            try {
                val results = repository.search(query)
                state = state.copy(loading = false, results = results, searched = true)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                state = state.copy(loading = false, error = failure.message ?: "Train search failed. Please retry.")
            }
        }
    }

    fun select(train: TrainSearchResult) {
        val originDate = validDate() ?: return
        request?.cancel()
        selected = train
        state = state.copy(loading = true, loadingDetails = true, refreshing = false, error = null, journey = null)
        request = viewModelScope.launch {
            try {
                val journey = repository.journey(train, originDate)
                state = state.copy(loading = false, loadingDetails = false, journey = journey)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                state = state.copy(loading = false, loadingDetails = false, error = failure.message ?: "Train information failed to load. Please retry.")
            }
        }
    }

    fun closeJourney() {
        cancelRequests()
        selected = null
        state = state.copy(journey = null, error = null)
    }

    fun retry() {
        val train = selected
        if (train != null && state.journey != null) refreshJourney()
        else if (train != null) select(train)
        else if (state.searchMode == TrainSearchMode.STATIONS) searchBetweenStations() else search()
    }

    fun refreshJourney() {
        val current = state.journey ?: return
        if (state.loading || state.refreshing) return
        request?.cancel()
        state = state.copy(refreshing = true, error = null)
        request = viewModelScope.launch {
            try {
                val journey = repository.refresh(current)
                state = state.copy(refreshing = false, journey = journey)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                state = state.copy(refreshing = false, error = failure.message ?: "Could not refresh the train. Showing the previous report.")
            }
        }
    }

    fun cancelRequests() {
        request?.cancel()
        stationRequest?.cancel()
        state = state.copy(loading = false, loadingDetails = false, refreshing = false, loadingStations = false,
            stationSuggestions = emptyList(), editingStation = null, stationError = null)
    }

    private fun validDate(): LocalDate? {
        val originDate = trainOriginDate(state.originDate)
        state = state.copy(dateError = originDate == null)
        return originDate
    }
}
