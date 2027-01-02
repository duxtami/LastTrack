package LasTrack.duxtami.app.ui.trains

import LasTrack.duxtami.app.core.model.GeoPoint
import LasTrack.duxtami.app.core.parser.GeoMath
import kotlin.math.cos

internal data class OnboardProgress(val previous: TrainStop, val next: TrainStop, val fraction: Double)

internal fun freshOnboardFix(point: GeoPoint?, accuracy: Float?, now: Long): Boolean =
    point?.timestamp?.let { now - it in 0L..10000L } == true && accuracy != null && accuracy > 0 && accuracy <= 35f

/** Local estimate only. Never interpolate across missing coordinates or a long curved section. */
internal fun stationProgress(stops: List<TrainStop>, point: GeoPoint): OnboardProgress? {
    val scale = cos(Math.toRadians(point.latitude))
    var best = 800.0
    var result: OnboardProgress? = null
    stops.filterNot { it.cancelled }.zipWithNext().forEach { (first,second) ->
        val a = first.coordinates ?: return@forEach
        val b = second.coordinates ?: return@forEach
        val dx = (b.longitude - a.longitude) * scale
        val dy = b.latitude - a.latitude
        if (dx*dx + dy*dy !in 1e-8..0.08) return@forEach
        val fraction = (((point.longitude - a.longitude) * scale * dx + (point.latitude - a.latitude) * dy) /
            (dx*dx + dy*dy)).coerceIn(0.0,1.0)
        val error = GeoMath.haversineMeters(point.latitude,point.longitude,
            a.latitude + dy * fraction, a.longitude + (b.longitude - a.longitude) * fraction)
        if (error <= best) {
            best = error
            result = OnboardProgress(first,second,fraction)
        }
    }
    return result
}

internal fun nearStation(point: GeoPoint?, accuracy: Float?, now: Long, stop: TrainStop): Boolean {
    val coordinate = stop.coordinates ?: return false
    return point != null && !stop.cancelled && freshOnboardFix(point,accuracy,now) &&
        GeoMath.haversineMeters(point.latitude,point.longitude,coordinate.latitude,coordinate.longitude) <= 650.0
}
