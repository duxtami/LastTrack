package LasTrack.duxtami.app.ui.home

import LasTrack.duxtami.app.core.model.PreferencesRepository
import LasTrack.duxtami.app.core.model.RouteRepository
import LasTrack.duxtami.app.core.model.RouteSummary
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

enum class HomeRouteFilter { ALL, SAVED, IMPORTED }

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repository: RouteRepository,
    private val preferences: PreferencesRepository,
) : ViewModel() {

    private val _selectedFilter = MutableStateFlow(HomeRouteFilter.ALL)
    val selectedFilter: StateFlow<HomeRouteFilter> = _selectedFilter.asStateFlow()

    val visibleRouteIds: StateFlow<Set<String>> = preferences.preferences
        .map { it.visibleRouteIds }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    val allRoutes: StateFlow<List<RouteSummary>?> = repository.observeRoutes()
        .map<List<RouteSummary>, List<RouteSummary>?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val filteredRoutes: StateFlow<List<RouteSummary>?> = combine(
        allRoutes,
        _selectedFilter,
    ) { list, filter ->
        if (list == null) return@combine null
        when (filter) {
            HomeRouteFilter.ALL -> list
            HomeRouteFilter.SAVED -> list.filter(::isRecordedTrack)
            HomeRouteFilter.IMPORTED -> list.filterNot(::isRecordedTrack)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val savedCount: StateFlow<Int> = repository.observeRoutes()
        .map { list -> list.count(::isRecordedTrack) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val importedCount: StateFlow<Int> = repository.observeRoutes()
        .map { list -> list.count { !isRecordedTrack(it) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    fun selectFilter(filter: HomeRouteFilter) {
        _selectedFilter.value = filter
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

    fun deleteRoute(routeId: String) {
        viewModelScope.launch {
            preferences.update { it.copy(visibleRouteIds = it.visibleRouteIds - routeId) }
            repository.deleteRoute(routeId)
        }
    }
}
