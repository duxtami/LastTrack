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

    private fun safeRouteKey(routeId: String): String =
        routeId.filter { it.isLetterOrDigit() || it == '-' || it == '_' }.ifEmpty { "route" }

    fun imageFile(context: Context, routeId: String): File = File(dir(context), "${safeRouteKey(routeId)}.jpg")

    fun getImagePath(context: Context, routeId: String): String? {
        val file = imageFile(context, routeId)
        return if (file.exists() && file.length() > 0L) file.absolutePath else null
    }

    suspend fun saveImage(context: Context, routeId: String, sourceUri: String): String? = withContext(Dispatchers.IO) {
        val dest = imageFile(context, routeId)
        val tmp = File(dest.parentFile, "${dest.name}.tmp")
        try {
            val uri = Uri.parse(sourceUri)
            val input = context.contentResolver.openInputStream(uri) ?: return@withContext null
            val maxBytes = 25L * 1024L * 1024L
            var copied = 0L
            input.use { src ->
                FileOutputStream(tmp).use { dst ->
                    val buffer = ByteArray(8192)
                    while (true) {
                        val read = src.read(buffer)
                        if (read <= 0) break
                        copied += read
                        if (copied > maxBytes) {
                            throw IllegalStateException("Route image exceeds 25 MB limit")
                        }
                        dst.write(buffer, 0, read)
                    }
                }
            }
            if (copied <= 0L) {
                runCatching { tmp.delete() }
                return@withContext null
            }
            if (!tmp.renameTo(dest)) {
                tmp.copyTo(dest, overwrite = true)
                tmp.delete()
            }
            _revision.value += 1
            dest.absolutePath
        } catch (_: Exception) {
            runCatching { tmp.delete() }
            null
        }
    }

    fun deleteImage(context: Context, routeId: String) {
        runCatching { imageFile(context, routeId).delete() }
        _revision.value += 1
    }

    fun notifyChanged() {
        _revision.value += 1
    }
}
