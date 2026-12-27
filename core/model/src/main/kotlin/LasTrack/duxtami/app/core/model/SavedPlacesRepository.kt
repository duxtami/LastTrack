package LasTrack.duxtami.app.core.model

import kotlinx.coroutines.flow.Flow

interface SavedPlacesRepository {
    fun observeAll(): Flow<List<SavedPlace>>
    fun observe(id: String): Flow<SavedPlace?>
    suspend fun get(id: String): SavedPlace?
    suspend fun savePlace(place: SavedPlace)
    suspend fun markParking(place: SavedPlace, fromMap: Boolean): SavedPlace
    suspend fun clearParking()
    suspend fun deletePlace(id: String)
    suspend fun clearCustomLabel(label: String)
    suspend fun saveImage(sourceUri: String): String?
}
