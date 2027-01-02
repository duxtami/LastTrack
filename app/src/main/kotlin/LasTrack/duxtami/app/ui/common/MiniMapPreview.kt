package LasTrack.duxtami.app.ui.common

import LasTrack.duxtami.app.core.model.RouteColorMode
import LasTrack.duxtami.app.core.model.RouteGeometry
import LasTrack.duxtami.app.core.parser.RouteColorizer
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Place
import LasTrack.duxtami.app.ui.glass.LastWaveIcon as Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.tan

private const val MAX_TILE_CACHE_BYTES = 20L * 1024L * 1024L

private object ThumbnailCache {
    val fileCache = object : LruCache<String, Bitmap>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }
    val tileCache = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }
}

/**
 * Loads a local image file off the main thread with safe downsampling and per-file cache keying
 * (so updating one route image never invalidates unrelated place thumbnails).
 */
suspend fun decodeSampledBitmap(path: String, reqSizePx: Int = 360): Bitmap? = withContext(Dispatchers.IO) {
    runCatching {
        val file = File(path)
        if (!file.exists()) return@withContext null
        val cacheKey = "$path@${file.lastModified()}:${file.length()}:$reqSizePx"
        ThumbnailCache.fileCache.get(cacheKey)?.let { return@withContext it }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null
        var sample = 1
        while (bounds.outWidth / sample > reqSizePx * 2 && bounds.outHeight / sample > reqSizePx * 2) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        BitmapFactory.decodeFile(file.absolutePath, opts)?.also {
            ThumbnailCache.fileCache.put(cacheKey, it)
        }
    }.getOrNull()
}

private suspend fun fetchMiniMapTile(context: Context, lat: Double, lon: Double, zoom: Int = 15): Bitmap? =
    withContext(Dispatchers.IO) {
        val n = 2.0.pow(zoom.toDouble())
        val x = (((lon + 180.0) / 360.0) * n).toInt().coerceIn(0, n.toInt() - 1)
        val clampedLat = lat.coerceIn(-85.0511, 85.0511)
        val latRad = clampedLat * PI / 180.0
        val y = (((1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0) * n).toInt().coerceIn(0, n.toInt() - 1)
        val key = "esri_${zoom}_${y}_${x}"
        ThumbnailCache.tileCache.get(key)?.let { return@withContext it }

        val dir = File(context.cacheDir, "mini_tiles").also { it.mkdirs() }
        val file = File(dir, "$key.jpg")
        if (file.exists() && file.length() > 200L) {
            BitmapFactory.decodeFile(file.absolutePath)?.let { bmp ->
                ThumbnailCache.tileCache.put(key, bmp)
                return@withContext bmp
            }
        }
        val tmp = File(dir, "$key.tmp")
        var conn: HttpURLConnection? = null
        runCatching {
            val url = URL("https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/$zoom/$y/$x")
            conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                setRequestProperty("User-Agent", "LastTrack-Android/0.2")
            }
            if (conn?.responseCode == 200) {
                conn?.inputStream?.use { input ->
                    tmp.outputStream().use { output -> input.copyTo(output) }
                }
                if (tmp.length() > 200L) {
                    if (!tmp.renameTo(file)) {
                        tmp.copyTo(file, overwrite = true)
                        tmp.delete()
                    }
                    trimTileCache(dir)
                    BitmapFactory.decodeFile(file.absolutePath)?.also { bmp ->
                        ThumbnailCache.tileCache.put(key, bmp)
                    }
                } else {
                    runCatching { tmp.delete() }
                    null
                }
            } else {
                null
            }
        }.onFailure {
            runCatching { tmp.delete() }
        }.also {
            runCatching { conn?.disconnect() }
        }.getOrNull()
    }

private fun trimTileCache(dir: File) {
    val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".jpg") } ?: return
    var total = files.sumOf { it.length() }
    if (total <= MAX_TILE_CACHE_BYTES) return
    val sorted = files.sortedBy { it.lastModified() }
    for (f in sorted) {
        if (total <= MAX_TILE_CACHE_BYTES * 3 / 4) break
        val len = f.length()
        if (f.delete()) total -= len
    }
}

private val darkTileColorFilter: ColorFilter by lazy {
    // Subtle dark-mode inversion matrix so light street tiles blend naturally on dark/AMOLED cards.
    val m = floatArrayOf(
        -0.82f, 0f, 0f, 0f, 225f,
        0f, -0.82f, 0f, 0f, 225f,
        0f, 0f, -0.82f, 0f, 230f,
        0f, 0f, 0f, 1f, 0f,
    )
    ColorFilter.colorMatrix(ColorMatrix(m))
}

@Composable
fun AsyncLocalThumbnail(
    imagePath: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    reqSizePx: Int = 360,
) {
    val revision by RouteImageStore.revision.collectAsState()
    val bmp by produceState<Bitmap?>(null, imagePath, reqSizePx, revision) {
        value = decodeSampledBitmap(imagePath, reqSizePx)
    }
    Box(modifier = modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
        val current = bmp
        if (current != null) {
            Image(
                bitmap = current.asImageBitmap(),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * Lightweight, zero-touch-interception mini map preview centered on a saved place's coordinates.
 * Renders a cached real map tile behind a crisp pin, adapting to dark/AMOLED themes automatically.
 */
@Composable
fun MiniPlaceMapPreview(
    latitude: Double,
    longitude: Double,
    pinColor: Color,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.4f
    val tile by produceState<Bitmap?>(initialValue = null, latitude, longitude) {
        value = fetchMiniMapTile(context, latitude, longitude, zoom = 15)
    }
    val gridBg = MaterialTheme.colorScheme.surfaceContainerHighest
    val gridLine = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    val roadLine = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.8f)

    Box(modifier = modifier.clip(RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
        val bmp = tile
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "Mini map preview",
                contentScale = ContentScale.Crop,
                colorFilter = if (isDark) darkTileColorFilter else null,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Canvas(modifier = Modifier.fillMaxSize().background(gridBg)) {
                val step = size.minDimension / 4f
                for (i in 1..3) {
                    drawLine(gridLine, Offset(step * i, 0f), Offset(step * i, size.height), strokeWidth = 1f)
                    drawLine(gridLine, Offset(0f, step * i), Offset(size.width, step * i), strokeWidth = 1f)
                }
                drawLine(roadLine, Offset(0f, size.height * 0.65f), Offset(size.width, size.height * 0.3f), strokeWidth = 4f)
                drawLine(roadLine, Offset(size.width * 0.3f, 0f), Offset(size.width * 0.68f, size.height), strokeWidth = 3f)
            }
        }
        Surface(
            shape = CircleShape,
            color = if (isDark) MaterialTheme.colorScheme.surfaceContainerHigh else Color.White,
            shadowElevation = 3.dp,
            modifier = Modifier.size(26.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Filled.Place,
                    contentDescription = null,
                    tint = pinColor,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

private data class PreparedMiniRoute(
    val minLat: Double,
    val maxLat: Double,
    val minLon: Double,
    val maxLon: Double,
    val startLat: Double,
    val startLon: Double,
    val endLat: Double,
    val endLon: Double,
    val runs: List<PreparedRun>,
)

private data class PreparedRun(
    val argb: Int,
    val lats: DoubleArray,
    val lons: DoubleArray,
)

private fun prepareMiniRoute(
    geometry: RouteGeometry,
    colorMode: RouteColorMode,
    solidColorArgb: Int,
): PreparedMiniRoute? {
    var minLat = Double.POSITIVE_INFINITY
    var maxLat = Double.NEGATIVE_INFINITY
    var minLon = Double.POSITIVE_INFINITY
    var maxLon = Double.NEGATIVE_INFINITY
    var totalPts = 0
    var firstLat = 0.0
    var firstLon = 0.0
    var lastLat = 0.0
    var lastLon = 0.0

    geometry.segments.forEach { seg ->
        for (i in 0 until seg.size) {
            val lat = seg.latitude(i)
            val lon = seg.longitude(i)
            if (totalPts == 0) {
                firstLat = lat
                firstLon = lon
            }
            lastLat = lat
            lastLon = lon
            if (lat < minLat) minLat = lat
            if (lat > maxLat) maxLat = lat
            if (lon < minLon) minLon = lon
            if (lon > maxLon) maxLon = lon
            totalPts++
        }
    }
    if (totalPts < 2) return null

    val colorRuns = RouteColorizer.colorize(geometry, colorMode, solidColorArgb)
    val preparedRuns = colorRuns.mapNotNull { run ->
        val pts = run.points
        if (pts.size < 2) return@mapNotNull null
        val step = (pts.size / 120).coerceAtLeast(1)
        val count = ((pts.size - 1) / step) + 2
        val lats = DoubleArray(count)
        val lons = DoubleArray(count)
        var out = 0
        var idx = 0
        while (idx < pts.size - 1) {
            lats[out] = pts[idx].latitude
            lons[out] = pts[idx].longitude
            out++
            idx += step
        }
        lats[out] = pts.last().latitude
        lons[out] = pts.last().longitude
        out++
        PreparedRun(
            argb = run.argb,
            lats = lats.copyOf(out),
            lons = lons.copyOf(out),
        )
    }
    if (preparedRuns.isEmpty()) return null
    return PreparedMiniRoute(
        minLat = minLat,
        maxLat = maxLat,
        minLon = minLon,
        maxLon = maxLon,
        startLat = firstLat,
        startLon = firstLon,
        endLat = lastLat,
        endLon = lastLon,
        runs = preparedRuns,
    )
}

/**
 * Draws a crisp vector mini-preview of a route's actual GPS geometry (with start/end markers).
 * Safe inside LazyColumn items — pre-decimates and colorizes off the draw pass.
 */
@Composable
fun MiniRoutePreview(
    geometry: RouteGeometry?,
    colorMode: RouteColorMode = RouteColorMode.SOLID,
    solidColorArgb: Int = 0xFF1E88E5.toInt(),
    modifier: Modifier = Modifier,
) {
    val bgColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f)
    val accent = Color(solidColorArgb)

    val context = LocalContext.current.applicationContext
    val city by produceState<String?>(null, geometry) {
        value = withContext(Dispatchers.IO) {
            geometry?.segments?.firstOrNull { !it.isEmpty }?.get(0)?.let { NearbyCities.near(context, it) }
        }
    }
    val prepared by produceState<PreparedMiniRoute?>(null, geometry, colorMode, solidColorArgb) {
        value = geometry?.let { g ->
            withContext(Dispatchers.Default) {
                prepareMiniRoute(g, colorMode, solidColorArgb)
            }
        }
    }
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(bgColor)) {
        RouteCanvas(prepared, gridColor, accent, Modifier.fillMaxWidth().weight(1f))
        city?.let {
            Text(
                it,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 1.dp),
            )
        }
    }
}

@Composable
private fun RouteCanvas(
    prepared: PreparedMiniRoute?,
    gridColor: Color,
    accent: Color,
    modifier: Modifier,
) {
    val path = remember { Path() }
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val pad = size.minDimension * 0.16f

        val stepX = w / 3f
        val stepY = h / 3f
        for (i in 1..2) {
            drawLine(gridColor, Offset(stepX * i, 0f), Offset(stepX * i, h), strokeWidth = 1f)
            drawLine(gridColor, Offset(0f, stepY * i), Offset(w, stepY * i), strokeWidth = 1f)
        }

        if (prepared == null) {
            path.reset()
            path.moveTo(pad, h - pad)
            path.cubicTo(w * 0.35f, h * 0.2f, w * 0.65f, h * 0.8f, w - pad, pad)
            drawPath(path, color = accent.copy(alpha = 0.4f), style = Stroke(width = 3.5f, cap = StrokeCap.Round))
            return@Canvas
        }

        val latSpan = (prepared.maxLat - prepared.minLat).coerceAtLeast(0.0005)
        val lonSpan = (prepared.maxLon - prepared.minLon).coerceAtLeast(0.0005)
        val availW = (w - pad * 2f).coerceAtLeast(4f)
        val availH = (h - pad * 2f).coerceAtLeast(4f)
        val scale = minOf(availW / lonSpan.toFloat(), availH / latSpan.toFloat())
        val offsetX = pad + (availW - lonSpan.toFloat() * scale) / 2f
        val offsetY = pad + (availH - latSpan.toFloat() * scale) / 2f

        fun toOffset(lat: Double, lon: Double): Offset = Offset(
            x = offsetX + ((lon - prepared.minLon) * scale).toFloat(),
            y = offsetY + ((prepared.maxLat - lat) * scale).toFloat(),
        )

        prepared.runs.forEach { run ->
            if (run.lats.size >= 2) {
                path.reset()
                for (idx in run.lats.indices) {
                    val o = toOffset(run.lats[idx], run.lons[idx])
                    if (idx == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y)
                }
                drawPath(
                    path = path,
                    color = Color(run.argb),
                    style = Stroke(width = 4.2f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
        }

        val startO = toOffset(prepared.startLat, prepared.startLon)
        val endO = toOffset(prepared.endLat, prepared.endLon)
        drawCircle(Color.White, radius = 5.5f, center = startO)
        drawCircle(Color(0xFF00A859), radius = 3.8f, center = startO)
        drawCircle(Color.White, radius = 5.5f, center = endO)
        drawCircle(Color(0xFFD93025), radius = 3.8f, center = endO)
    }
}
