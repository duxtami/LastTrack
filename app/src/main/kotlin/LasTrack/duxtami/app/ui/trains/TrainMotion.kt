package LasTrack.duxtami.app.ui.trains

import java.time.Instant
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot

internal data class TrainPosition(val point: TrainCoordinates, val bearing: Double?, val estimated: Boolean)

internal class TrainMotion(journey: TrainJourney, private val route: List<TrainCoordinates>) {
    private val report = journey.report
    private val longitudeScale = cos(Math.toRadians(report?.coordinates?.latitude ?: 0.0))
    private val distances = DoubleArray(route.size)
    private val segment: Segment?

    private data class Segment(val startKm: Double, val kmPerSecond: Double, val seconds: Long)

    init {
        for (index in 1 until route.size) {
            val start = route[index - 1]
            val end = route[index]
            distances[index] = distances[index - 1] + 111.32 * hypot(
                (end.longitude - start.longitude) * longitudeScale, end.latitude - start.latitude,
            )
        }
        segment = currentSegment(journey)
    }

    private fun currentSegment(journey: TrainJourney): Segment? {
        val current = report ?: return null
        if (current.status != "running" || current.serviceNotice != null || current.stationLocationOnly || route.size < 2) return null
        val update = current.updatedAt ?: return null
        val stationIndex = journey.stops.indexOfFirst { it.code.equals(current.currentStation, true) }
        val station = journey.stops.getOrNull(stationIndex)
        if (current.departed == false || (current.departed == null && station?.departure?.reported != true)) return null
        val next = journey.stops.drop(stationIndex + 1).firstOrNull {
            !it.cancelled && !it.arrival.reported && (stationIndex >= 0 || it.arrival.expected?.isAfter(update) == true)
        } ?: return null
        val seconds = (next.arrival.expected ?: return null).epochSecond - update.epochSecond
        if (seconds !in 1..21600L) return null
        val startKm = project(current.coordinates ?: return null) ?: return null
        val endKm = project(next.coordinates ?: return null) ?: return null
        val speed = (endKm - startKm) / seconds
        if (speed * 3600.0 !in 1.0..250.0) return null
        return Segment(startKm, speed, seconds)
    }

    private fun project(point: TrainCoordinates): Double? {
        var bestKm: Double? = null
        var closest = 0.75
        for (index in 1 until route.size) {
            val start = route[index - 1]
            val end = route[index]
            val east = (end.longitude - start.longitude) * longitudeScale
            val north = end.latitude - start.latitude
            val lengthSquared = east * east + north * north
            if (lengthSquared == 0.0) continue
            val offsetEast = (point.longitude - start.longitude) * longitudeScale
            val offsetNorth = point.latitude - start.latitude
            val fraction = ((offsetEast * east + offsetNorth * north) / lengthSquared).coerceIn(0.0, 1.0)
            val gap = hypot(offsetEast - fraction * east, offsetNorth - fraction * north) * 111.32
            if (gap < closest) {
                closest = gap
                bestKm = distances[index - 1] + fraction * (distances[index] - distances[index - 1])
            }
        }
        return bestKm
    }

    fun positionAt(now: Instant): TrainPosition? {
        val current = report ?: return null
        if (current.status in listOf("cancelled", "scheduled", "not_started")) return null
        val last = TrainPosition(current.coordinates ?: return null, null, current.estimated)
        val motion = segment ?: return last
        val elapsed = (now.toEpochMilli() - (current.updatedAt ?: return last).toEpochMilli()) / 1000.0
        if (elapsed !in 0.0..1800.0) return last
        val distance = motion.startKm + motion.kmPerSecond * minOf(elapsed, motion.seconds.toDouble(), 600.0)
        val match = distances.binarySearch(distance)
        val index = (if (match < 0) -match - 1 else match + 1).coerceIn(1, route.lastIndex)
        val length = distances[index] - distances[index - 1]
        if (length <= 0.0) return last
        val fraction = ((distance - distances[index - 1]) / length).coerceIn(0.0, 1.0)
        val start = route[index - 1]
        val end = route[index]
        val north = end.latitude - start.latitude
        val east = end.longitude - start.longitude
        return TrainPosition(
            TrainCoordinates(start.latitude + north * fraction, start.longitude + east * fraction),
            Math.toDegrees(atan2(east * longitudeScale, north)),
            estimated = true,
        )
    }
}
