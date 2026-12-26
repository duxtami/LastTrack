package LasTrack.duxtami.app.core.model

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

data class RecordingFix(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val elapsedRealtimeNanos: Long,
    val speedMetersPerSecond: Float? = null,
)

class RecordingFixFilter {
    private var previous: RecordingFix? = null

    var lastObservation = 0L
        private set
    var startsSegment = false
        private set

    fun reset() {
        previous = null
        lastObservation = 0L
        startsSegment = false
    }

    fun accept(fix: RecordingFix, nowNanos: Long): Boolean {
        startsSegment = false
        if (fix.latitude !in -90.0..90.0 || fix.longitude !in -180.0..180.0 ||
            !fix.accuracyMeters.isFinite() || fix.accuracyMeters <= 0f || fix.accuracyMeters > 25f ||
            fix.elapsedRealtimeNanos <= lastObservation ||
            nowNanos - fix.elapsedRealtimeNanos !in 0L..5_000_000_000L
        ) return false
        val last = previous
        // Measure signal loss from observations, not retained points: a long stop is not a dropout.
        val gap = last != null && fix.elapsedRealtimeNanos - lastObservation > 30_000_000_000L
        if (last != null && !gap) {
            val seconds = (fix.elapsedRealtimeNanos - last.elapsedRealtimeNanos) / 1e9
            if (seconds < 0.45) return false
            val distance = distanceMeters(last, fix)
            val uncertainty = max(fix.accuracyMeters, last.accuracyMeters).toDouble()
            val speed = fix.speedMetersPerSecond?.takeIf { it in 0f..90f }?.toDouble()
            val previousSpeed = last.speedMetersPerSecond?.takeIf { it in 0f..90f }?.toDouble()
            // Reject isolated multipath spikes even below the absolute vehicle speed cap.
            val plausibleSpeed = if (speed != null) max(speed, previousSpeed ?: speed) + 5.0
                else max(35.0, (previousSpeed ?: 0.0) + 10.0)
            if (distance > 90.0 * seconds ||
                distance > plausibleSpeed * seconds + 1.5 * uncertainty) return false
            if (seconds < 5 && fix.accuracyMeters > max(12f, last.accuracyMeters * 2.5f)) return false

            lastObservation = fix.elapsedRealtimeNanos
            val threshold = when {
                speed == null -> (uncertainty * 0.75).coerceIn(2.5, 15.0)
                speed < 0.45 -> (uncertainty * 1.4).coerceIn(4.0, 30.0)
                speed < 2.5 -> (uncertainty * 0.32).coerceIn(1.4, 5.0)
                else -> (uncertainty * 0.22).coerceIn(1.5, 4.0)
            }
            if (distance < threshold) return false
        }
        startsSegment = gap
        previous = fix
        lastObservation = fix.elapsedRealtimeNanos
        return true
    }

    private fun distanceMeters(first: RecordingFix, second: RecordingFix): Double {
        val latDelta = Math.toRadians(second.latitude - first.latitude)
        val lonDelta = Math.toRadians(second.longitude - first.longitude)
        val haversine = sin(latDelta / 2) * sin(latDelta / 2) +
            cos(Math.toRadians(first.latitude)) * cos(Math.toRadians(second.latitude)) *
            sin(lonDelta / 2) * sin(lonDelta / 2)
        return 12_742_000.0 * asin(sqrt(haversine.coerceIn(0.0, 1.0)))
    }
}
