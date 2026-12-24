package LasTrack.duxtami.app.ui.common

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Lightweight file-backed store for optional custom route cover images.
 * Stored under `filesDir/route_images/<routeId>.jpg` with a reactive revision counter.
 */
object RouteImageStore {
    private val _revision = MutableStateFlow(0)
    val revision: StateFlow<Int> = _revision.asStateFlow()

    private fun dir(context: Context): File = File(context.filesDir, "route_images").also { it.mkdirs() }

    fun imageFile(context: Context, routeId: String): File = File(dir(context), "$routeId.jpg")

    fun getImagePath(context: Context, routeId: String): String? {
        val file = imageFile(context, routeId)
        return if (file.exists() && file.length() > 0L) file.absolutePath else null
    }

    suspend fun saveImage(context: Context, routeId: String, sourceUri: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val uri = Uri.parse(sourceUri)
            val dest = imageFile(context, routeId)
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { output -> input.copyTo(output) }
            }
            _revision.value += 1
            dest.absolutePath
        }.getOrNull()
    }

    fun deleteImage(context: Context, routeId: String) {
        runCatching { imageFile(context, routeId).delete() }
        _revision.value += 1
    }
}
