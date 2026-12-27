package LasTrack.duxtami.app.ui.settings

import LasTrack.duxtami.app.core.map.BasemapStyle
import LasTrack.duxtami.app.core.map.MapProviderRegistry
import LasTrack.duxtami.app.core.model.AppPreferences
import LasTrack.duxtami.app.core.model.MapProviderId
import LasTrack.duxtami.app.core.model.PreferencesRepository
import LasTrack.duxtami.app.core.model.RouteRepository
import LasTrack.duxtami.app.ui.settings.backup.BackupManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val preferences: AppPreferences = AppPreferences(),
    val basemaps: List<BasemapStyle> = emptyList(),
    val selectedBasemap: BasemapStyle? = null,
    val allProviderBasemaps: Map<MapProviderId, List<BasemapStyle>> = emptyMap(),
    val selectedProviderBasemaps: Map<MapProviderId, BasemapStyle?> = emptyMap(),
    val routeCount: Int = 0,
    val importedBytes: Long = 0,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    val preferencesRepository: PreferencesRepository,
    registry: MapProviderRegistry,
    repository: RouteRepository,
    val backupManager: BackupManager,
) : ViewModel() {
    val uiState: StateFlow<SettingsUiState> = combine(preferencesRepository.preferences, repository.observeRoutes()) { prefs, routes ->
        val allStyles = MapProviderId.entries.associateWith { registry.basemapsFor(it) }
        val selectedStyles = MapProviderId.entries.associateWith {
            registry.resolveBasemap(it, prefs.basemapFor(it))
        }
        val activeBasemapId = prefs.basemapFor(prefs.mapProvider)
        SettingsUiState(
            preferences = prefs,
            basemaps = registry.basemapsFor(prefs.mapProvider),
            selectedBasemap = registry.resolveBasemap(prefs.mapProvider, activeBasemapId),
            allProviderBasemaps = allStyles,
            selectedProviderBasemaps = selectedStyles,
            routeCount = routes.size,
            importedBytes = routes.sumOf { it.fileSizeBytes },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    fun update(transform: (AppPreferences) -> AppPreferences) {
        viewModelScope.launch { preferencesRepository.update(transform) }
    }
}
