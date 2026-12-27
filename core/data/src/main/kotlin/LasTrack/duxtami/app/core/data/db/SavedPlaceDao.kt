package LasTrack.duxtami.app.core.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SavedPlaceDao {
    @Query("SELECT * FROM saved_places ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<SavedPlaceEntity>>

    @Query("SELECT * FROM saved_places WHERE id = :id")
    fun observe(id: String): Flow<SavedPlaceEntity?>

    @Query("SELECT * FROM saved_places WHERE id = :id")
    suspend fun get(id: String): SavedPlaceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(place: SavedPlaceEntity)

    @Query("SELECT * FROM saved_places WHERE category = 'PARKING' ORDER BY createdAt DESC")
    suspend fun parking(): List<SavedPlaceEntity>

    @Query("UPDATE saved_places SET isReminderActive = 0 WHERE category = 'PARKING' AND isReminderActive = 1")
    suspend fun clearParking()

    @Update
    suspend fun update(place: SavedPlaceEntity)

    @Query("DELETE FROM saved_places WHERE id = :id")
    suspend fun delete(id: String): Int

    @Query("UPDATE saved_places SET customLabel = NULL WHERE customLabel = :label COLLATE NOCASE")
    suspend fun clearCustomLabel(label: String): Int
}
