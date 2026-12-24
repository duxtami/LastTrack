package LasTrack.duxtami.app.ui.home

import LasTrack.duxtami.app.core.model.AppPreferences
import LasTrack.duxtami.app.core.model.PreferencesRepository
import LasTrack.duxtami.app.core.model.RouteGeometry
import LasTrack.duxtami.app.core.model.RouteRepository
import LasTrack.duxtami.app.core.model.RouteSortOrder
import LasTrack.duxtami.app.core.model.RouteSummary
import LasTrack.duxtami.app.core.model.SourceFormat
import LasTrack.duxtami.app.ui.common.isRecordedTrack
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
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
) : ViewModel() {

    private val _selectedFilter = MutableStateFlow(HomeRouteFilter.ALL)
    val selectedFilter: StateFlow<HomeRouteFilter> = _selectedFilter.asStateFlow()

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
        visibleRouteIds,
        sortOrder,
    ) { list, filter, pinnedIds, sort ->
        if (list == null) return@combine null
        val filtered = when (filter) {
            HomeRouteFilter.ALL -> list
            HomeRouteFilter.RECORDED -> list.filter(::isRecordedTrack)
            HomeRouteFilter.IMPORTED -> list.filterNot(::isRecordedTrack)
            HomeRouteFilter.GPX -> list.filter { it.format == SourceFormat.GPX }
            HomeRouteFilter.KML -> list.filter { it.format == SourceFormat.KML }
            HomeRouteFilter.KMZ -> list.filter { it.format == SourceFormat.KMZ }
            HomeRouteFilter.ON_MAP -> list.filter { it.id in pinnedIds }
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
            _geometries.value = _geometries.value + (routeId to geom)
        }
    }

    fun selectFilter(filter: HomeRouteFilter) {
        _selectedFilter.value = filter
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

    fun reverseRoute(routeId: String) {
        viewModelScope.launch {
            runCatching { repository.reverseRoute(routeId) }
            val updated = runCatching { repository.getRoutePoints(routeId) }.getOrNull()
            if (updated != null) {
                _geometries.value = _geometries.value + (routeId to updated)
            }
        }
    }

    fun deleteRoute(routeId: String) {
        viewModelScope.launch {
            preferences.update {
                it.copy(
                    visibleRouteIds = it.visibleRouteIds - routeId,
                    activeRouteId = if (it.activeRouteId == routeId) null else it.activeRouteId,
                )
            }
            repository.deleteRoute(routeId)
            _geometries.value = _geometries.value - routeId
        }
    }
}
