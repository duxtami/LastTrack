package LasTrack.duxtami.app.core.model

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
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

    fun reset() { previous = null }

    fun accept(fix: RecordingFix, nowNanos: Long): Boolean {
        if (!fix.latitude.isFinite() || !fix.longitude.isFinite() ||
            fix.latitude !in -90.0..90.0 || fix.longitude !in -180.0..180.0 ||
            !fix.accuracyMeters.isFinite() || fix.accuracyMeters <= 0f || fix.accuracyMeters > 35f ||
            nowNanos - fix.elapsedRealtimeNanos !in 0L..10_000_000_000L
        ) return false
        val last = previous
        if (last != null) {
            val seconds = (fix.elapsedRealtimeNanos - last.elapsedRealtimeNanos) / 1_000_000_000.0
            if (seconds <= 0.0) return false
            val distance = distanceMeters(last, fix)
            if (distance / seconds > 90.0) return false
            val moving = (fix.speedMetersPerSecond ?: 0f) >= 0.7f
            val threshold = if (moving) max(1.5, min(5.0, fix.accuracyMeters * 0.25))
                else max(3.0, min(12.0, max(fix.accuracyMeters, last.accuracyMeters) * 0.6))
            if (distance < threshold) return false
        }
        previous = fix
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
