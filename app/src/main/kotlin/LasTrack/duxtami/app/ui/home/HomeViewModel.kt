package LasTrack.duxtami.app.ui.home

import LasTrack.duxtami.app.core.model.AppPreferences
import LasTrack.duxtami.app.core.model.PreferencesRepository
import LasTrack.duxtami.app.core.model.RouteGeometry
import LasTrack.duxtami.app.core.model.RouteRepository
import LasTrack.duxtami.app.core.model.RouteSortOrder
import LasTrack.duxtami.app.core.model.RouteSummary
import LasTrack.duxtami.app.core.model.ShareRequest
import LasTrack.duxtami.app.core.model.SourceFormat
import LasTrack.duxtami.app.ui.common.RouteActions
import LasTrack.duxtami.app.ui.common.UiMessage
import LasTrack.duxtami.app.ui.common.isRecordedTrack
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class HomeRouteFilter(val label: String) {
    ALL("All"),
    RECORDED("Recorded"),
    IMPORTED("Imported"),
    GPX("GPX"),
    KML("KML"),
    KMZ("KMZ"),
    ON_MAP("On Map"),
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repository: RouteRepository,
    private val preferences: PreferencesRepository,
    private val actions: RouteActions,
) : ViewModel() {

    private companion object {
        const val MAX_CACHED_GEOMETRIES = 32
    }

    private val _selectedFilter = MutableStateFlow(HomeRouteFilter.ALL)
    val selectedFilter: StateFlow<HomeRouteFilter> = _selectedFilter.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _messages = Channel<UiMessage>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    val appPreferences: StateFlow<AppPreferences> = preferences.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppPreferences())

    val visibleRouteIds: StateFlow<Set<String>> = preferences.preferences
        .map { it.visibleRouteIds }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    val sortOrder: StateFlow<RouteSortOrder> = preferences.preferences
        .map { it.routeSortOrder }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RouteSortOrder.NEWEST)

    val allRoutes: StateFlow<List<RouteSummary>?> = repository.observeRoutes()
        .map<List<RouteSummary>, List<RouteSummary>?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val filteredRoutes: StateFlow<List<RouteSummary>?> = combine(
        allRoutes,
        _selectedFilter,
        _searchQuery,
        visibleRouteIds,
        sortOrder,
    ) { list, filter, query, pinnedIds, sort ->
        if (list == null) return@combine null
        val q = query.trim()
        val filtered = list.filter { route ->
            val matchesFilter = when (filter) {
                HomeRouteFilter.ALL -> true
                HomeRouteFilter.RECORDED -> isRecordedTrack(route)
                HomeRouteFilter.IMPORTED -> !isRecordedTrack(route)
                HomeRouteFilter.GPX -> route.format == SourceFormat.GPX
                HomeRouteFilter.KML -> route.format == SourceFormat.KML
                HomeRouteFilter.KMZ -> route.format == SourceFormat.KMZ
                HomeRouteFilter.ON_MAP -> route.id in pinnedIds
            }
            val matchesQuery = q.isEmpty() ||
                route.name.contains(q, ignoreCase = true) ||
                route.fileName.contains(q, ignoreCase = true) ||
                (route.description?.contains(q, ignoreCase = true) == true)
            matchesFilter && matchesQuery
        }
        when (sort) {
            RouteSortOrder.NEWEST -> filtered.sortedByDescending { it.importedAt }
            RouteSortOrder.OLDEST -> filtered.sortedBy { it.importedAt }
            RouteSortOrder.LONGEST -> filtered.sortedByDescending { it.stats.distanceMeters }
            RouteSortOrder.SHORTEST -> filtered.sortedBy { it.stats.distanceMeters }
            RouteSortOrder.NAME_ASC -> filtered.sortedBy { it.name.lowercase() }
            RouteSortOrder.HIGHEST_GAIN -> filtered.sortedByDescending { it.stats.elevationGainMeters ?: -1.0 }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _geometries = MutableStateFlow<Map<String, RouteGeometry>>(emptyMap())
    val geometries: StateFlow<Map<String, RouteGeometry>> = _geometries.asStateFlow()

    fun loadGeometryIfNeeded(routeId: String) {
        if (_geometries.value.containsKey(routeId)) return
        viewModelScope.launch {
            val geom = runCatching { repository.getRoutePoints(routeId) }.getOrNull() ?: return@launch
            putGeometryBounded(routeId, geom)
        }
    }

    private fun putGeometryBounded(routeId: String, geometry: RouteGeometry) {
        val current = LinkedHashMap(_geometries.value)
        current.remove(routeId)
        current[routeId] = geometry
        while (current.size > MAX_CACHED_GEOMETRIES) {
            val oldest = current.entries.firstOrNull()?.key ?: break
            current.remove(oldest)
        }
        _geometries.value = current
    }

    fun selectFilter(filter: HomeRouteFilter) {
        _selectedFilter.value = filter
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectSortOrder(order: RouteSortOrder) {
        viewModelScope.launch {
            preferences.update { it.copy(routeSortOrder = order) }
        }
    }

    fun toggleRouteOnMap(routeId: String) {
        viewModelScope.launch {
            preferences.update { prefs ->
                val next = if (routeId in prefs.visibleRouteIds) {
                    prefs.visibleRouteIds - routeId
                } else {
                    prefs.visibleRouteIds + routeId
                }
                prefs.copy(visibleRouteIds = next)
            }
        }
    }

    fun renameRoute(routeId: String, newName: String) {
        viewModelScope.launch {
            _messages.send(actions.rename(routeId, newName))
        }
    }

    fun exportRoute(routeId: String, destinationUri: String) {
        viewModelScope.launch {
            _messages.send(actions.export(routeId, destinationUri))
        }
    }

    suspend fun prepareShare(routeId: String): ShareRequest? =
        actions.prepareShare(routeId).also { if (it == null) _messages.send(UiMessage.SHARE_FAILED) }

    fun reverseRoute(routeId: String) {
        viewModelScope.launch {
            val msg = actions.reverse(routeId)
            if (msg == UiMessage.REVERSED) {
                val updated = runCatching { repository.getRoutePoints(routeId) }.getOrNull()
                if (updated != null) {
                    putGeometryBounded(routeId, updated)
                }
            }
            _messages.send(msg)
        }
    }

    fun deleteRoute(routeId: String, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            val msg = actions.delete(routeId)
            if (msg == UiMessage.DELETED) {
                preferences.update {
                    it.copy(
                        visibleRouteIds = it.visibleRouteIds - routeId,
                        activeRouteId = if (it.activeRouteId == routeId) null else it.activeRouteId,
                    )
                }
                _geometries.value = _geometries.value - routeId
                onDeleted()
            }
            _messages.send(msg)
        }
    }
}
