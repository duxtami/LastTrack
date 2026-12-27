package LasTrack.duxtami.app.core.data.repository

import androidx.room.withTransaction
import LasTrack.duxtami.app.core.data.db.LastTrackDatabase
import LasTrack.duxtami.app.core.model.parkingUpdate
import LasTrack.duxtami.app.core.data.db.SavedPlaceDao
import LasTrack.duxtami.app.core.data.db.SavedPlaceEntity
import LasTrack.duxtami.app.core.data.di.IoDispatcher
import LasTrack.duxtami.app.core.model.PlaceCategory
import LasTrack.duxtami.app.core.model.SavedPlace
import LasTrack.duxtami.app.core.model.SavedPlacesRepository
import android.content.Context
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SavedPlacesRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: LastTrackDatabase,
    private val dao: SavedPlaceDao,
    @IoDispatcher private val io: CoroutineDispatcher,
) : SavedPlacesRepository {

    override fun observeAll(): Flow<List<SavedPlace>> = dao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    override fun observe(id: String): Flow<SavedPlace?> = dao.observe(id).map { it?.toDomain() }

    override suspend fun get(id: String): SavedPlace? = withContext(io) {
        dao.get(id)?.toDomain()
    }

    override suspend fun savePlace(place: SavedPlace) = withContext(io) {
        dao.insert(place.toEntity())
    }

    override suspend fun markParking(place: SavedPlace, fromMap: Boolean): SavedPlace = database.withTransaction {
        val existing = dao.parking().map { it.toDomain() }
        // A category conversion is an edit. Keep the record being edited, even near another lot.
        val next = if (!fromMap && dao.get(place.id) != null) place.copy(isReminderActive = true)
            else parkingUpdate(place, existing, fromMap)
        dao.clearParking()
        dao.insert(next.toEntity())
        next
    }

    override suspend fun clearParking() = dao.clearParking()

    override suspend fun deletePlace(id: String) = withContext(io) {
        val existing = dao.get(id)
        val deleted = dao.delete(id)
        if (deleted > 0 && existing?.imagePath != null) {
            runCatching { File(existing.imagePath).delete() }
        }
        Unit
    }

    override suspend fun clearCustomLabel(label: String) = withContext(io) {
        val trimmed = label.trim()
        if (trimmed.isNotEmpty()) {
            dao.clearCustomLabel(trimmed)
        }
        Unit
    }

    override suspend fun saveImage(sourceUri: String): String? = withContext(io) {
        var destFile: File? = null
        try {
            val uri = Uri.parse(sourceUri)
            val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull()?.lowercase()
            val ext = when {
                mime == "image/png" -> "png"
                mime == "image/webp" -> "webp"
                mime == "image/heic" || mime == "image/heif" -> "heic"
                mime == "image/gif" -> "gif"
                else -> "jpg"
            }
            val input = context.contentResolver.openInputStream(uri) ?: return@withContext null
            val dir = File(context.filesDir, "place_images").also { it.mkdirs() }
            val outFile = File(dir, "img_${UUID.randomUUID()}.$ext")
            destFile = outFile
            val maxBytes = 25L * 1024L * 1024L
            var copied = 0L
            input.use { src ->
                FileOutputStream(outFile).use { dst ->
                    val buffer = ByteArray(8192)
                    while (true) {
                        val read = src.read(buffer)
                        if (read <= 0) break
                        copied += read
                        if (copied > maxBytes) {
                            throw IllegalStateException("Image exceeds 25 MB limit")
                        }
                        dst.write(buffer, 0, read)
                    }
                }
            }
            if (copied <= 0L) {
                runCatching { outFile.delete() }
                null
            } else {
                outFile.absolutePath
            }
        } catch (_: Exception) {
            destFile?.let { runCatching { it.delete() } }
            null
        }
    }

    private fun SavedPlaceEntity.toDomain(): SavedPlace {
        val (parsedCat, parsedCustom) = when {
            !customLabel.isNullOrBlank() -> PlaceCategory.fromString(category) to customLabel.trim()
            category.startsWith("CUSTOM:") -> PlaceCategory.CUSTOM to category.removePrefix("CUSTOM:").trim().ifEmpty { null }
            PlaceCategory.entries.any { it.name.equals(category, ignoreCase = true) } ->
                PlaceCategory.fromString(category) to null
            category.isNotBlank() -> PlaceCategory.CUSTOM to category.trim()
            else -> PlaceCategory.CUSTOM to null
        }
        return SavedPlace(
            id = id,
            name = name,
            latitude = latitude,
            longitude = longitude,
            category = parsedCat,
            customLabel = parsedCustom,
            description = description,
            imagePath = imagePath,
            isReminderActive = isReminderActive,
            reminderNote = reminderNote,
            createdAt = createdAt,
            iconKey = iconKey,
            showOnMap = showOnMap,
            iconColor = iconColor,
        )
    }

    private fun SavedPlace.toEntity(): SavedPlaceEntity = SavedPlaceEntity(
        id = id,
        name = name,
        latitude = latitude,
        longitude = longitude,
        category = category.name,
        description = description,
        imagePath = imagePath,
        isReminderActive = isReminderActive,
        reminderNote = reminderNote,
        createdAt = createdAt,
        iconKey = iconKey,
        showOnMap = showOnMap,
        iconColor = iconColor,
        customLabel = customLabel?.trim()?.ifEmpty { null },
    )
}
