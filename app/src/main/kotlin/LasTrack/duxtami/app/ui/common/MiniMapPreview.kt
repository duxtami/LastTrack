package LasTrack.duxtami.app.ui.common

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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

private object ThumbnailCache {
    val fileCache = object : LruCache<String, Bitmap>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }
    val tileCache = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }
}

/**
 * Loads a local image file off the main thread with safe downsampling so scrolling stays smooth.
 */
suspend fun decodeSampledBitmap(path: String, reqSizePx: Int = 360): Bitmap? = withContext(Dispatchers.IO) {
    val cacheKey = "$path@$reqSizePx:${RouteImageStore.revision.value}"
    ThumbnailCache.fileCache.get(cacheKey)?.let { return@withContext it }
    runCatching {
        val file = File(path)
        if (!file.exists()) return@withContext null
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
        runCatching {
            val url = URL("https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/$zoom/$y/$x")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                setRequestProperty("User-Agent", "LastTrack-Android/0.2")
            }
            if (conn.responseCode == 200) {
                conn.inputStream.use { input ->
                    file.outputStream().use { output -> input.copyTo(output) }
                }
                BitmapFactory.decodeFile(file.absolutePath)?.also { bmp ->
                    ThumbnailCache.tileCache.put(key, bmp)
                }
            } else {
                null
            }
        }.getOrNull()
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
 * Renders a cached real map tile behind a crisp pin, with a clean vector map grid fallback offline.
 */
@Composable
fun MiniPlaceMapPreview(
    latitude: Double,
    longitude: Double,
    pinColor: Color,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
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
            color = Color.White,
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

/**
 * Draws a crisp vector mini-preview of a route's actual GPS geometry (with start/end markers).
 * Safe inside LazyColumn items — does not intercept scroll gestures.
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
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(bgColor)) {
        RouteCanvas(geometry, colorMode, solidColorArgb, gridColor, accent, Modifier.fillMaxWidth().weight(1f))
        city?.let {
            Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 1.dp))
        }
    }
}

@Composable
private fun RouteCanvas(geometry: RouteGeometry?, colorMode: RouteColorMode, solidColorArgb: Int,
                        gridColor: Color, accent: Color, modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val pad = size.minDimension * 0.16f

        // Subtle cartographic grid lines
        val stepX = w / 3f
        val stepY = h / 3f
        for (i in 1..2) {
            drawLine(gridColor, Offset(stepX * i, 0f), Offset(stepX * i, h), strokeWidth = 1f)
            drawLine(gridColor, Offset(0f, stepY * i), Offset(w, stepY * i), strokeWidth = 1f)
        }

        val allPoints = geometry?.segments.orEmpty().flatMap { it.points().toList() }
        if (allPoints.size < 2) {
            // Draw minimal stylized fallback curve
            val p = Path().apply {
                moveTo(pad, h - pad)
                cubicTo(w * 0.35f, h * 0.2f, w * 0.65f, h * 0.8f, w - pad, pad)
            }
            drawPath(p, color = accent.copy(alpha = 0.4f), style = Stroke(width = 3.5f, cap = StrokeCap.Round))
            return@Canvas
        }

        var minLat = Double.POSITIVE_INFINITY
        var maxLat = Double.NEGATIVE_INFINITY
        var minLon = Double.POSITIVE_INFINITY
        var maxLon = Double.NEGATIVE_INFINITY
        allPoints.forEach {
            if (it.latitude < minLat) minLat = it.latitude
            if (it.latitude > maxLat) maxLat = it.latitude
            if (it.longitude < minLon) minLon = it.longitude
            if (it.longitude > maxLon) maxLon = it.longitude
        }
        val latSpan = (maxLat - minLat).coerceAtLeast(0.0005)
        val lonSpan = (maxLon - minLon).coerceAtLeast(0.0005)
        val availW = (w - pad * 2f).coerceAtLeast(4f)
        val availH = (h - pad * 2f).coerceAtLeast(4f)
        val scale = minOf(availW / lonSpan.toFloat(), availH / latSpan.toFloat())
        val offsetX = pad + (availW - lonSpan.toFloat() * scale) / 2f
        val offsetY = pad + (availH - latSpan.toFloat() * scale) / 2f

        fun toOffset(lat: Double, lon: Double): Offset = Offset(
            x = offsetX + ((lon - minLon) * scale).toFloat(),
            y = offsetY + ((maxLat - lat) * scale).toFloat(),
        )

        val geom = geometry ?: return@Canvas
        val runs = RouteColorizer.colorize(geom, colorMode, solidColorArgb)
        runs.forEach { run ->
            if (run.points.size >= 2) {
                val path = Path()
                run.points.forEachIndexed { idx, pt ->
                    val o = toOffset(pt.latitude, pt.longitude)
                    if (idx == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y)
                }
                drawPath(
                    path = path,
                    color = Color(run.argb),
                    style = Stroke(width = 4.2f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
        }

        // Crisp Start (green) & End (red) dots
        val startO = toOffset(allPoints.first().latitude, allPoints.first().longitude)
        val endO = toOffset(allPoints.last().latitude, allPoints.last().longitude)
        drawCircle(Color.White, radius = 5.5f, center = startO)
        drawCircle(Color(0xFF00A859), radius = 3.8f, center = startO)
        drawCircle(Color.White, radius = 5.5f, center = endO)
        drawCircle(Color(0xFFD93025), radius = 3.8f, center = endO)
    }
}
