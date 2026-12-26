package LasTrack.duxtami.app.core.model

import kotlin.math.*

data class RouteArrow(val latitude: Double, val longitude: Double, val bearing: Double)

/** Work in Web Mercator display units. Never move the line or join separate track segments. */
class RouteArrows(latitude: Double, longitude: Double, private val world: Double, private val radius: Double) {
    private val centerX = longitude / 360 * world
    private val centerY = mercator(latitude)
    private data class Sample(val x: Double, val y: Double, val dx: Double, val dy: Double, var lane: Boolean = false)
    private val samples = mutableListOf<Sample>()
    private fun mercator(lat: Double) = -asinh(tan(Math.toRadians(lat.coerceIn(-85.05, 85.05)))) * world / (2 * PI)
    private fun wrap(dx: Double) = dx - round(dx / world) * world

    fun add(points: Sequence<GeoPoint>) {
        var last: GeoPoint? = null
        var prevX = 0.0
        var prevY = 0.0
        var next = 42.0
        for (point in points) {
            if (samples.size >= 160) return
            val a = last
            last = point
            if (a == null) continue
            val x = wrap(a.longitude / 360 * world - centerX)
            val y = mercator(a.latitude) - centerY
            val vx = wrap((point.longitude - a.longitude) / 360 * world)
            val vy = mercator(point.latitude) - centerY - y
            val length = hypot(vx, vy)
            if (length < 0.001) continue
            val dx = vx / length
            val dy = vy / length
            // Restart the cadence on a reversal so short return legs also get a forward arrow.
            if (prevX * dx + prevY * dy < -0.65) next = 42.0
            prevX = dx
            prevY = dy
            // Project viewport center onto this edge. Skip distant samples in constant time.
            val along = -x * dx - y * dy
            var distance = next + max(0.0, ceil((along - radius - next) / STEP)) * STEP
            while (distance <= min(length, along + radius) && samples.size < 160) {
                val sx = x + dx * distance
                val sy = y + dy * distance
                if (abs(sx) <= radius && abs(sy) <= radius) {
                    val nearby = samples.filter { abs(it.x - sx) < 48 && abs(it.y - sy) < 48 }
                    if (nearby.none { it.dx * dx + it.dy * dy > -0.7 }) {
                        nearby.forEach { it.lane = true }
                        samples.add(Sample(sx, sy, dx, dy, nearby.isNotEmpty()))
                    }
                }
                distance += STEP
            }
            next = (next - length).mod(STEP)
        }
    }

    fun result(): List<RouteArrow> = samples.map {
        // Move only colliding opposite arrowheads to their travel-right side.
        val offset = if (it.lane) 11.0 else 0.0
        val x = centerX + it.x - it.dy * offset
        val y = centerY + it.y + it.dx * offset
        RouteArrow(Math.toDegrees(atan(sinh(-2 * PI * y / world))), wrap(x) * 360 / world,
            Math.toDegrees(atan2(it.dx, -it.dy)).mod(360.0))
    }

    private companion object { const val STEP = 116.0 }
}
