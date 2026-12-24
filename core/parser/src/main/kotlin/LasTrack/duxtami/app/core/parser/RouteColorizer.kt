package LasTrack.duxtami.app.core.parser

import LasTrack.duxtami.app.core.model.GeoPoint
import LasTrack.duxtami.app.core.model.GeoSegment
import LasTrack.duxtami.app.core.model.RouteColorMode
import LasTrack.duxtami.app.core.model.RouteGeometry
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/** A contiguous run of points that shares a single ARGB stroke color. */
data class ColoredRun(
    val points: List<GeoPoint>,
    val argb: Int,
)

/** Legend metadata shown on maps and in settings previews for each [RouteColorMode]. */
data class RouteColorLegend(
    val minLabel: String,
    val maxLabel: String,
    val gradientArgb: List<Int>,
)

/**
 * Splits a [RouteGeometry] into color-coded polyline runs based on [RouteColorMode].
 * Uses quantized color buckets so even 20,000-point tracks draw smoothly on mobile GPUs.
 */
object RouteColorizer {

    private const val BUCKET_STEPS = 20

    private val SPEED_RAMP = intArrayOf(
        0xFF0288D1.toInt(), // cool blue (slow)
        0xFF00ACC1.toInt(), // cyan
        0xFF43A047.toInt(), // green
        0xFFFDD835.toInt(), // yellow
        0xFFFB8C00.toInt(), // orange
        0xFFE53935.toInt(), // warm red (fast)
    )

    private val ELEVATION_RAMP = intArrayOf(
        0xFF1565C0.toInt(), // low
        0xFF2E7D32.toInt(),
        0xFFC0CA33.toInt(),
        0xFFFB8C00.toInt(),
        0xFFD81B60.toInt(),
        0xFF6A1B9A.toInt(), // high
    )

    private val ACCURACY_RAMP = intArrayOf(
        0xFF00C853.toInt(), // precise
        0xFF7CB342.toInt(),
        0xFFFFB300.toInt(),
        0xFFFB8C00.toInt(),
        0xFFD50000.toInt(), // rough
    )

    private val GRADE_RAMP = intArrayOf(
        0xFF1565C0.toInt(), // steep downhill
        0xFF00ACC1.toInt(), // gentle downhill
        0xFF43A047.toInt(), // flat
        0xFFFDD835.toInt(), // gentle uphill
        0xFFE53935.toInt(), // steep uphill
    )

    private val PROGRESS_RAMP = intArrayOf(
        0xFF00C853.toInt(), // Start A
        0xFF00ACC1.toInt(),
        0xFF1E88E5.toInt(),
        0xFF8E24AA.toInt(),
        0xFFE53935.toInt(), // Finish B
    )

    fun legendFor(mode: RouteColorMode, solidArgb: Int): RouteColorLegend = when (mode) {
        RouteColorMode.SOLID -> RouteColorLegend("Route", "Route", listOf(solidArgb, solidArgb))
        RouteColorMode.SPEED -> RouteColorLegend("Slow", "Fast", SPEED_RAMP.toList())
        RouteColorMode.ELEVATION -> RouteColorLegend("Low", "High", ELEVATION_RAMP.toList())
        RouteColorMode.ACCURACY -> RouteColorLegend("High (≤5m)", "Low (≥25m)", ACCURACY_RAMP.toList())
        RouteColorMode.GRADE -> RouteColorLegend("Downhill", "Climb", GRADE_RAMP.toList())
        RouteColorMode.BEARING -> RouteColorLegend("N", "N (360°)", listOf(0xFFE53935.toInt(), 0xFFFDD835.toInt(), 0xFF43A047.toInt(), 0xFF1E88E5.toInt(), 0xFF8E24AA.toInt(), 0xFFE53935.toInt()))
        RouteColorMode.PROGRESS -> RouteColorLegend("Start A", "End B", PROGRESS_RAMP.toList())
    }

    fun colorize(
        geometry: RouteGeometry,
        mode: RouteColorMode,
        solidArgb: Int,
        recordedAccuracies: FloatArray? = null,
    ): List<ColoredRun> {
        val segments = geometry.segments.filter { it.size >= 2 }
        if (segments.isEmpty()) return emptyList()

        if (mode == RouteColorMode.SOLID) {
            return segments.map { seg ->
                ColoredRun(seg.points().toList(), solidArgb)
            }
        }

        // Precompute route-wide min/max ranges
        val totalEdges = segments.sumOf { it.size - 1 }.coerceAtLeast(1)
        val speedValues = if (mode == RouteColorMode.SPEED) computeAllSpeeds(segments) else null
        val minSpeed = speedValues?.let { percentile(it, 0.05) } ?: 0.0
        val maxSpeed = speedValues?.let { percentile(it, 0.95).coerceAtLeast(minSpeed + 0.5) } ?: 1.0

        val (minEle, maxEle) = if (mode == RouteColorMode.ELEVATION) elevationBounds(segments) else (0.0 to 1.0)

        val result = mutableListOf<ColoredRun>()
        var globalEdgeIdx = 0

        for (seg in segments) {
            val pts = seg.points().toList()
            val stride = max(1, (pts.size - 1) / 300) // cap per-segment edge evaluations for smooth GPU performance
            var currentColor = 0
            var hasColor = false
            val bucketPts = mutableListOf<GeoPoint>()

            var i = 0
            while (i < pts.size - 1) {
                val nextIdx = (i + stride).coerceAtMost(pts.size - 1)
                val a = pts[i]
                val b = pts[nextIdx]
                val dist = GeoMath.haversineMeters(a.latitude, a.longitude, b.latitude, b.longitude)

                val color = when (mode) {
                    RouteColorMode.SOLID -> solidArgb
                    RouteColorMode.SPEED -> {
                        val sp = computeEdgeSpeed(a, b, dist)
                        val t = if (sp != null) {
                            ((sp - minSpeed) / (maxSpeed - minSpeed)).coerceIn(0.0, 1.0)
                        } else {
                            // Fallback for untimed routes: gentle progress tint across speed ramp
                            globalEdgeIdx.toDouble() / totalEdges.toDouble()
                        }
                        sampleRamp(SPEED_RAMP, quantize(t))
                    }
                    RouteColorMode.ELEVATION -> {
                        val ele = a.elevation ?: b.elevation
                        val t = if (ele != null && maxEle > minEle + 0.5) {
                            ((ele - minEle) / (maxEle - minEle)).coerceIn(0.0, 1.0)
                        } else {
                            0.5
                        }
                        sampleRamp(ELEVATION_RAMP, quantize(t))
                    }
                    RouteColorMode.ACCURACY -> {
                        val t = if (recordedAccuracies != null && i < recordedAccuracies.size) {
                            ((recordedAccuracies[i].toDouble() - 4.0) / 22.0).coerceIn(0.0, 1.0)
                        } else {
                            // Smoothness heuristic for imported tracks without raw accuracy tags:
                            // sharp zig-zag micro-angles & sudden jumps indicate noisier GPS fixes.
                            estimateNoiseRatio(pts, i, nextIdx, dist)
                        }
                        sampleRamp(ACCURACY_RAMP, quantize(t))
                    }
                    RouteColorMode.GRADE -> {
                        val e1 = a.elevation
                        val e2 = b.elevation
                        val gradePct = if (e1 != null && e2 != null && dist >= 2.0) {
                            ((e2 - e1) / dist) * 100.0
                        } else {
                            0.0
                        }
                        val t = ((gradePct + 12.0) / 24.0).coerceIn(0.0, 1.0)
                        sampleRamp(GRADE_RAMP, quantize(t))
                    }
                    RouteColorMode.BEARING -> {
                        val bearing = GeoMath.bearingDegrees(a.latitude, a.longitude, b.latitude, b.longitude)
                        hsvToArgb(bearing.toFloat(), 0.85f, 0.90f)
                    }
                    RouteColorMode.PROGRESS -> {
                        val t = (globalEdgeIdx.toDouble() / totalEdges.toDouble()).coerceIn(0.0, 1.0)
                        sampleRamp(PROGRESS_RAMP, quantize(t))
                    }
                }

                if (!hasColor) {
                    currentColor = color
                    hasColor = true
                    bucketPts.add(a)
                    bucketPts.add(b)
                } else if (color == currentColor) {
                    bucketPts.add(b)
                } else {
                    result.add(ColoredRun(bucketPts.toList(), currentColor))
                    bucketPts.clear()
                    bucketPts.add(a)
                    bucketPts.add(b)
                    currentColor = color
                }

                globalEdgeIdx += (nextIdx - i)
                i = nextIdx
            }

            if (bucketPts.size >= 2) {
                result.add(ColoredRun(bucketPts.toList(), currentColor))
            }
        }
        return result
    }

    private fun quantize(t: Double): Double = (t.coerceIn(0.0, 1.0) * BUCKET_STEPS).roundToInt() / BUCKET_STEPS.toDouble()

    private fun sampleRamp(ramp: IntArray, t: Double): Int {
        if (ramp.isEmpty()) return 0xFF1E88E5.toInt()
        if (ramp.size == 1) return ramp[0]
        val scaled = t.coerceIn(0.0, 1.0) * (ramp.size - 1)
        val lo = scaled.toInt().coerceIn(0, ramp.size - 2)
        val frac = (scaled - lo).toFloat()
        return lerpColor(ramp[lo], ramp[lo + 1], frac)
    }

    private fun lerpColor(c1: Int, c2: Int, t: Float): Int {
        val a1 = (c1 ushr 24) and 0xFF
        val r1 = (c1 ushr 16) and 0xFF
        val g1 = (c1 ushr 8) and 0xFF
        val b1 = c1 and 0xFF
        val a2 = (c2 ushr 24) and 0xFF
        val r2 = (c2 ushr 16) and 0xFF
        val g2 = (c2 ushr 8) and 0xFF
        val b2 = c2 and 0xFF
        val a = (a1 + (a2 - a1) * t).roundToInt().coerceIn(0, 255)
        val r = (r1 + (r2 - r1) * t).roundToInt().coerceIn(0, 255)
        val g = (g1 + (g2 - g1) * t).roundToInt().coerceIn(0, 255)
        val b = (b1 + (b2 - b1) * t).roundToInt().coerceIn(0, 255)
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun hsvToArgb(hue: Float, sat: Float, value: Float): Int {
        val h = ((hue % 360f) + 360f) % 360f
        val c = value * sat
        val x = c * (1f - abs((h / 60f) % 2f - 1f))
        val m = value - c
        val (r1, g1, b1) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        val r = ((r1 + m) * 255f).roundToInt().coerceIn(0, 255)
        val g = ((g1 + m) * 255f).roundToInt().coerceIn(0, 255)
        val b = ((b1 + m) * 255f).roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun computeEdgeSpeed(a: GeoPoint, b: GeoPoint, distMeters: Double): Double? {
        val t1 = a.timestamp ?: return null
        val t2 = b.timestamp ?: return null
        val dt = (t2 - t1) / 1000.0
        if (dt <= 0.25) return null
        return (distMeters / dt).coerceIn(0.0, 60.0)
    }

    private fun computeAllSpeeds(segments: List<GeoSegment>): List<Double> {
        val out = mutableListOf<Double>()
        for (seg in segments) {
            val stride = max(1, seg.size / 250)
            var i = 0
            while (i < seg.size - 1) {
                val j = (i + stride).coerceAtMost(seg.size - 1)
                val a = seg[i]
                val b = seg[j]
                val d = GeoMath.haversineMeters(a.latitude, a.longitude, b.latitude, b.longitude)
                computeEdgeSpeed(a, b, d)?.let { out.add(it) }
                i = j
            }
        }
        return out
    }

    private fun elevationBounds(segments: List<GeoSegment>): Pair<Double, Double> {
        var minE = Double.POSITIVE_INFINITY
        var maxE = Double.NEGATIVE_INFINITY
        for (seg in segments) {
            if (!seg.hasElevation) continue
            for (i in 0 until seg.size) {
                val e = seg.elevationOrNaN(i)
                if (!e.isNaN()) {
                    if (e < minE) minE = e
                    if (e > maxE) maxE = e
                }
            }
        }
        return if (minE <= maxE) (minE to maxE) else (0.0 to 1.0)
    }

    private fun estimateNoiseRatio(pts: List<GeoPoint>, i: Int, nextIdx: Int, dist: Double): Double {
        if (i == 0 || nextIdx >= pts.size - 1) return 0.15
        val prev = pts[(i - 1).coerceAtLeast(0)]
        val curr = pts[i]
        val next = pts[nextIdx]
        val b1 = GeoMath.bearingDegrees(prev.latitude, prev.longitude, curr.latitude, curr.longitude)
        val b2 = GeoMath.bearingDegrees(curr.latitude, curr.longitude, next.latitude, next.longitude)
        val turn = abs(GeoMath.turnAngleDegrees(b1, b2))
        // Tight tiny zigzags usually indicate GPS jitter
        val jitterPenalty = if (dist < 15.0 && turn > 55.0) 0.7 else if (dist < 8.0) 0.35 else 0.0
        val spacingPenalty = ((dist - 35.0) / 100.0).coerceIn(0.0, 0.5)
        return (0.1 + jitterPenalty + spacingPenalty).coerceIn(0.0, 1.0)
    }

    private fun percentile(values: List<Double>, p: Double): Double {
        if (values.isEmpty()) return 0.0
        val sorted = values.sorted()
        val idx = ((sorted.size - 1) * p.coerceIn(0.0, 1.0)).roundToInt()
        return sorted[idx]
    }
}
