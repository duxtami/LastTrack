package LasTrack.duxtami.app.ui.places

import LasTrack.duxtami.app.core.model.AppPreferences
import LasTrack.duxtami.app.core.model.CoordinateParser
import LasTrack.duxtami.app.core.model.GeoPoint
import LasTrack.duxtami.app.core.model.ListPreviewMode
import LasTrack.duxtami.app.core.model.PlaceCategory
import LasTrack.duxtami.app.core.model.PreferencesRepository
import LasTrack.duxtami.app.core.model.SavedPlace
import LasTrack.duxtami.app.core.model.SavedPlacesRepository
import LasTrack.duxtami.app.ui.maps.TrackRecordingManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID
import javax.inject.Inject

const val FILTER_ON_MAP = "__ON_MAP__"

data class SavedPlacesUiState(
    val places: List<SavedPlace> = emptyList(),
    val filteredPlaces: List<SavedPlace> = emptyList(),
    val selectedFilter: String? = null,
    val searchQuery: String = "",
    val availableCategories: List<PlaceCategory> = PlaceCategory.entries,
    val hiddenCategories: Set<String> = emptySet(),
    val availableCustomLabels: List<String> = emptyList(),
    val customChips: Set<String> = emptySet(),
    val currentLocation: GeoPoint? = null,
    val previewMode: ListPreviewMode = ListPreviewMode.CUSTOM_IMAGE,
)

@HiltViewModel
class SavedPlacesViewModel @Inject constructor(
    private val repository: SavedPlacesRepository,
    private val preferences: PreferencesRepository,
    private val recordingManager: TrackRecordingManager,
) : ViewModel() {

    private val selectedFilter = MutableStateFlow<String?>(null)
    private val searchQuery = MutableStateFlow("")

    val uiState: StateFlow<SavedPlacesUiState> = combine(
        repository.observeAll(),
        selectedFilter,
        searchQuery,
        preferences.preferences,
        recordingManager.currentLocation,
    ) { allPlaces, filter, query, prefs: AppPreferences, curLoc ->
        val hiddenCats = prefs.hiddenPlaceCategories
        val visibleCats = PlaceCategory.entries.filter { it.name !in hiddenCats }
        val allCustomLabels = (prefs.customPlaceChips + allPlaces.mapNotNull { it.customLabel })
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
            .sorted()

        val filtered = allPlaces.filter { place ->
            val matchesFilter = when {
                filter == null -> true
                filter == FILTER_ON_MAP -> place.showOnMap
                place.customLabel != null && place.customLabel.equals(filter, ignoreCase = true) -> true
                place.category.name.equals(filter, ignoreCase = true) -> true
                place.category.displayName.equals(filter, ignoreCase = true) -> true
                else -> false
            }
            val matchesQuery = query.isBlank() ||
                place.name.contains(query, ignoreCase = true) ||
                (place.description?.contains(query, ignoreCase = true) == true) ||
                (place.customLabel?.contains(query, ignoreCase = true) == true)
            matchesFilter && matchesQuery
        }

        SavedPlacesUiState(
            places = allPlaces,
            filteredPlaces = filtered,
            selectedFilter = filter,
            searchQuery = query,
            availableCategories = visibleCats,
            hiddenCategories = hiddenCats,
            availableCustomLabels = allCustomLabels,
            customChips = prefs.customPlaceChips,
            currentLocation = curLoc,
            previewMode = prefs.placePreviewMode,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SavedPlacesUiState())

    fun setFilter(filter: String?) {
        selectedFilter.value = filter
    }

    fun setSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun setPreviewMode(mode: ListPreviewMode) {
        viewModelScope.launch {
            preferences.update { it.copy(placePreviewMode = mode) }
        }
    }

    fun addCustomLabel(label: String) {
        val trimmed = label.trim()
        if (trimmed.isNotBlank()) {
            viewModelScope.launch {
                preferences.update { it.copy(customPlaceChips = it.customPlaceChips + trimmed) }
            }
        }
    }

    fun removeCustomLabel(label: String) {
        viewModelScope.launch {
            preferences.update { prefs ->
                prefs.copy(customPlaceChips = prefs.customPlaceChips.filterNot { it.equals(label, ignoreCase = true) }.toSet())
            }
            if (selectedFilter.value.equals(label, ignoreCase = true)) {
                selectedFilter.value = null
            }
        }
    }

    fun toggleCategoryHidden(category: PlaceCategory) {
        viewModelScope.launch {
            preferences.update { prefs ->
                val next = if (category.name in prefs.hiddenPlaceCategories) {
                    prefs.hiddenPlaceCategories - category.name
                } else {
                    prefs.hiddenPlaceCategories + category.name
                }
                prefs.copy(hiddenPlaceCategories = next)
            }
            if (selectedFilter.value == category.name) {
                selectedFilter.value = null
            }
        }
    }

    suspend fun addPlaceAsync(
        name: String,
        rawCoordinates: String,
        category: PlaceCategory,
        customLabel: String? = null,
        description: String?,
        imageUri: String?,
        iconKey: String? = null,
        iconColor: Int? = null,
    ): Boolean {
        val parsed = CoordinateParser.resolveAndParse(rawCoordinates) ?: return false
        val savedImagePath = if (imageUri != null) repository.saveImage(imageUri) else null
        val place = SavedPlace(
            id = UUID.randomUUID().toString(),
            name = name.trim().ifEmpty { parsed.suggestedName ?: "Saved Location" },
            latitude = parsed.latitude,
            longitude = parsed.longitude,
            category = category,
            customLabel = if (category == PlaceCategory.CUSTOM) customLabel?.trim()?.ifEmpty { null } else null,
            description = description?.trim()?.ifEmpty { null },
            imagePath = savedImagePath,
            isReminderActive = false,
            reminderNote = null,
            createdAt = System.currentTimeMillis(),
            iconKey = iconKey,
            iconColor = iconColor,
        )
        if (category == PlaceCategory.PARKING) return recordingManager.markParking(place)
        repository.savePlace(place)
        return true
    }

    suspend fun updatePlaceAsync(
        id: String,
        name: String,
        rawCoordinates: String,
        category: PlaceCategory,
        customLabel: String? = null,
        description: String?,
        imageUri: String?,
        removeImage: Boolean = false,
        iconKey: String? = null,
        iconColor: Int? = null,
    ): Boolean {
        val existing = repository.get(id) ?: return false
        val parsed = CoordinateParser.resolveAndParse(rawCoordinates)
        val lat = parsed?.latitude ?: existing.latitude
        val lon = parsed?.longitude ?: existing.longitude

        val finalImagePath = when {
            removeImage -> {
                if (existing.imagePath != null) {
                    runCatching { File(existing.imagePath).delete() }
                }
                null
            }
            imageUri != null && imageUri != existing.imagePath -> {
                if (existing.imagePath != null) {
                    runCatching { File(existing.imagePath).delete() }
                }
                repository.saveImage(imageUri)
            }
            else -> existing.imagePath
        }

        val updated = existing.copy(
            isReminderActive = category == PlaceCategory.PARKING && existing.isReminderActive,
            reminderNote = if (category == PlaceCategory.PARKING) description?.ifBlank { null } else null,
            name = name.trim().ifEmpty { existing.name },
            latitude = lat,
            longitude = lon,
            category = category,
            customLabel = if (category == PlaceCategory.CUSTOM) customLabel?.trim()?.ifEmpty { null } else null,
            description = description?.trim()?.ifEmpty { null },
            imagePath = finalImagePath,
            iconKey = iconKey,
            iconColor = iconColor,
        )
        if (category == PlaceCategory.PARKING && existing.category != PlaceCategory.PARKING) {
            repository.savePlace(updated)
            return recordingManager.markParking(updated)
        }
        repository.savePlace(updated)
        return true
    }

    fun deletePlace(id: String) {
        viewModelScope.launch {
            repository.deletePlace(id)
        }
    }

    fun setShowOnMap(id: String, showOnMap: Boolean) {
        viewModelScope.launch {
            val existing = repository.get(id) ?: return@launch
            repository.savePlace(existing.copy(showOnMap = showOnMap))
        }
    }
}
