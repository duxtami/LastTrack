package LasTrack.duxtami.app.ui.details

import LasTrack.duxtami.app.core.model.RouteGeometry
import LasTrack.duxtami.app.core.parser.GeoMath
import LasTrack.duxtami.app.theme.GroupedItemShapes
import LasTrack.duxtami.app.ui.common.Formatters
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class ElevationProfileData(
    val distances: DoubleArray,
    val elevations: DoubleArray,
    val totalDistance: Double,
    val minElevation: Double,
    val maxElevation: Double,
)

private fun buildElevationProfile(geometry: RouteGeometry): ElevationProfileData? {
    val rawDist = ArrayList<Double>()
    val rawEle = ArrayList<Double>()
    var cumulative = 0.0
    var minEle = Double.POSITIVE_INFINITY
    var maxEle = Double.NEGATIVE_INFINITY

    geometry.segments.forEach { seg ->
        var prevLat = Double.NaN
        var prevLon = Double.NaN
        for (i in 0 until seg.size) {
            val lat = seg.latitude(i)
            val lon = seg.longitude(i)
            if (!prevLat.isNaN()) {
                cumulative += GeoMath.haversineMeters(prevLat, prevLon, lat, lon)
            }
            prevLat = lat
            prevLon = lon
            if (seg.hasElevation) {
                val ele = seg.elevationOrNaN(i)
                if (ele.isFinite()) {
                    rawDist.add(cumulative)
                    rawEle.add(ele)
                    if (ele < minEle) minEle = ele
                    if (ele > maxEle) maxEle = ele
                }
            }
        }
    }

    if (rawEle.size < 2 || !minEle.isFinite() || !maxEle.isFinite()) return null
    val maxSamples = 180
    val step = (rawEle.size / maxSamples).coerceAtLeast(1)
    val count = ((rawEle.size - 1) / step) + 2
    val dists = DoubleArray(count)
    val eles = DoubleArray(count)
    var out = 0
    var idx = 0
    while (idx < rawEle.size - 1) {
        dists[out] = rawDist[idx]
        eles[out] = rawEle[idx]
        out++
        idx += step
    }
    dists[out] = rawDist.last()
    eles[out] = rawEle.last()
    out++

    return ElevationProfileData(
        distances = dists.copyOf(out),
        elevations = eles.copyOf(out),
        totalDistance = cumulative.coerceAtLeast(1.0),
        minElevation = minEle,
        maxElevation = maxEle,
    )
}

/**
 * Interactive elevation profile card with touch scrubbing and smooth gradient fill.
 * Automatically hidden when the route carries fewer than 2 valid elevation samples.
 */
@Composable
fun ElevationProfileCard(
    geometry: RouteGeometry?,
    gainMeters: Double?,
    lossMeters: Double?,
    modifier: Modifier = Modifier,
) {
    val profile by produceState<ElevationProfileData?>(null, geometry) {
        value = geometry?.let { g ->
            withContext(Dispatchers.Default) { buildElevationProfile(g) }
        }
    }
    val data = profile ?: return
    var scrubFraction by remember(data) { mutableStateOf<Float?>(null) }

    val primary = MaterialTheme.colorScheme.primary
    val surfaceVariant = MaterialTheme.colorScheme.outlineVariant
    val linePath = remember { Path() }
    val fillPath = remember { Path() }

    val scrubbedIndex = scrubFraction?.let { frac ->
        val targetDist = frac.coerceIn(0f, 1f) * data.totalDistance
        var bestIdx = 0
        var bestDiff = Double.MAX_VALUE
        for (i in data.distances.indices) {
            val d = kotlin.math.abs(data.distances[i] - targetDist)
            if (d < bestDiff) {
                bestDiff = d
                bestIdx = i
            }
        }
        bestIdx
    }

    Surface(
        shape = GroupedItemShapes.Single,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Elevation Profile",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                val badgeText = if (scrubbedIndex != null) {
                    "${Formatters.elevation(data.elevations[scrubbedIndex])} @ ${Formatters.distance(data.distances[scrubbedIndex])}"
                } else {
                    buildString {
                        gainMeters?.let { append(Formatters.signedElevation(it, true)) }
                        if (gainMeters != null && lossMeters != null) append("  ·  ")
                        lossMeters?.let { append(Formatters.signedElevation(it, false)) }
                    }.ifBlank {
                        "${Formatters.elevation(data.minElevation)} – ${Formatters.elevation(data.maxElevation)}"
                    }
                }
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelMedium,
                    color = primary,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(128.dp)
                    .pointerInput(data) {
                        detectTapGestures { offset ->
                            scrubFraction = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        }
                    }
                    .pointerInput(data) {
                        detectHorizontalDragGestures(
                            onDragEnd = { scrubFraction = null },
                            onDragCancel = { scrubFraction = null },
                        ) { change, _ ->
                            change.consume()
                            scrubFraction = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        }
                    },
            ) {
                val w = size.width
                val h = size.height
                val topPad = 8.dp.toPx()
                val bottomPad = 6.dp.toPx()
                val plotH = (h - topPad - bottomPad).coerceAtLeast(8f)
                val eleSpan = (data.maxElevation - data.minElevation).coerceAtLeast(1.0)

                // Horizontal reference grid lines
                for (i in 0..2) {
                    val y = topPad + plotH * (i / 2f)
                    drawLine(
                        color = surfaceVariant.copy(alpha = 0.45f),
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = 1.dp.toPx(),
                    )
                }

                linePath.reset()
                fillPath.reset()

                for (i in data.distances.indices) {
                    val x = ((data.distances[i] / data.totalDistance) * w).toFloat()
                    val y = topPad + ((1.0 - (data.elevations[i] - data.minElevation) / eleSpan) * plotH).toFloat()
                    if (i == 0) {
                        linePath.moveTo(x, y)
                        fillPath.moveTo(x, h - bottomPad)
                        fillPath.lineTo(x, y)
                    } else {
                        linePath.lineTo(x, y)
                        fillPath.lineTo(x, y)
                    }
                }
                val lastX = ((data.distances.last() / data.totalDistance) * w).toFloat()
                fillPath.lineTo(lastX, h - bottomPad)
                fillPath.close()

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(primary.copy(alpha = 0.28f), primary.copy(alpha = 0.02f)),
                        startY = topPad,
                        endY = h - bottomPad,
                    ),
                )
                drawPath(
                    path = linePath,
                    color = primary,
                    style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )

                scrubbedIndex?.let { idx ->
                    val x = ((data.distances[idx] / data.totalDistance) * w).toFloat()
                    val y = topPad + ((1.0 - (data.elevations[idx] - data.minElevation) / eleSpan) * plotH).toFloat()
                    drawLine(
                        color = primary.copy(alpha = 0.55f),
                        start = Offset(x, topPad),
                        end = Offset(x, h - bottomPad),
                        strokeWidth = 1.2.dp.toPx(),
                    )
                    drawCircle(color = androidx.compose.ui.graphics.Color.White, radius = 6.dp.toPx(), center = Offset(x, y))
                    drawCircle(color = primary, radius = 4.dp.toPx(), center = Offset(x, y))
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Min ${Formatters.elevation(data.minElevation)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = if (scrubbedIndex != null) "Drag to inspect" else "Tap or drag chart",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "Max ${Formatters.elevation(data.maxElevation)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
