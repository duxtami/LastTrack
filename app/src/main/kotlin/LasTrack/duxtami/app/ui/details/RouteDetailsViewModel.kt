package LasTrack.duxtami.app.ui.details

import LasTrack.duxtami.app.core.model.AppPreferences
import LasTrack.duxtami.app.core.model.PreferencesRepository
import LasTrack.duxtami.app.core.model.RouteGeometry
import LasTrack.duxtami.app.core.model.RouteRepository
import LasTrack.duxtami.app.core.model.RouteSummary
import LasTrack.duxtami.app.core.model.ShareRequest
import LasTrack.duxtami.app.core.parser.RouteDirectionsEngine
import LasTrack.duxtami.app.core.parser.RouteDirectionsPlan
import LasTrack.duxtami.app.ui.common.RouteActions
import LasTrack.duxtami.app.ui.common.UiMessage
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface DetailsUiState {
    data object Loading : DetailsUiState
    data object NotFound : DetailsUiState
    data class Loaded(val route: RouteSummary) : DetailsUiState
}

@HiltViewModel
class RouteDetailsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: RouteRepository,
    private val actions: RouteActions,
    private val preferences: PreferencesRepository,
) : ViewModel() {
    val routeId: String = checkNotNull(savedStateHandle["routeId"])

    val uiState: StateFlow<DetailsUiState> = repository.observeRoute(routeId)
        .map { if (it == null) DetailsUiState.NotFound else DetailsUiState.Loaded(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DetailsUiState.Loading)

    val appPreferences: StateFlow<AppPreferences> = preferences.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppPreferences())

    val isShownOnMap: StateFlow<Boolean> = preferences.preferences
        .map { routeId in it.visibleRouteIds }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private val _geometry = MutableStateFlow<RouteGeometry?>(null)
    val geometry: StateFlow<RouteGeometry?> = _geometry.asStateFlow()

    private val _directionsPlan = MutableStateFlow<RouteDirectionsPlan?>(null)
    val directionsPlan: StateFlow<RouteDirectionsPlan?> = _directionsPlan.asStateFlow()

    private val _messages = Channel<UiMessage>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()
    private var geometryJob: Job? = null

    init {
        refreshGeometry()
    }

    private fun refreshGeometry() {
        geometryJob?.cancel()
        geometryJob = viewModelScope.launch {
            val geometry = try {
                repository.getRoutePoints(routeId)
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                null
            }
            val directions = geometry?.let {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    RouteDirectionsEngine.buildPlan(it)
                }
            }
            _geometry.value = geometry
            _directionsPlan.value = directions
        }
    }

    fun toggleShowOnMap() = viewModelScope.launch {
        preferences.update { prefs ->
            val next = if (routeId in prefs.visibleRouteIds) {
                prefs.visibleRouteIds - routeId
            } else {
                prefs.visibleRouteIds + routeId
            }
            prefs.copy(visibleRouteIds = next)
        }
    }

    fun rename(name: String) = viewModelScope.launch { _messages.send(actions.rename(routeId, name)) }

    fun flipRoute() = viewModelScope.launch {
        val result = actions.reverse(routeId)
        _messages.send(result)
        if (result == UiMessage.REVERSED) {
            refreshGeometry()
        }
    }

    fun export(uri: String) = viewModelScope.launch { _messages.send(actions.export(routeId, uri)) }

    fun delete(onDone: () -> Unit) = viewModelScope.launch {
        val result = actions.delete(routeId)
        if (result == UiMessage.DELETED) {
            preferences.update {
                it.copy(
                    visibleRouteIds = it.visibleRouteIds - routeId,
                    activeRouteId = if (it.activeRouteId == routeId) null else it.activeRouteId,
                )
            }
            onDone()
        } else {
            _messages.send(result)
        }
    }

    suspend fun prepareShare(): ShareRequest? =
        actions.prepareShare(routeId).also { if (it == null) _messages.send(UiMessage.SHARE_FAILED) }

    suspend fun getRouteGeometry(): RouteGeometry? = _geometry.value ?: repository.getRoutePoints(routeId)
}
