package LasTrack.duxtami.app.core.model

import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt

enum class ReplayCameraMode { TOP, FOLLOW, ORBIT }

enum class ReplayVehicle { ARROW, TRAIN, CAR, BIKE, WALK }

data class RouteReplaySample(
    val latitude: Double,
    val longitude: Double,
    val bearing: Double,
    val elevationMeters: Double?,
    val distanceMeters: Double,
    val elapsedMillis: Long,
    val progress: Double,
    val segmentIndex: Int,
)

class RouteReplayTimeline(geometry: RouteGeometry, displayDurationMillis: Long = 30_000L) {
    private val latitudes = DoubleArray(geometry.pointCount)
    private val longitudes = DoubleArray(geometry.pointCount)
    private val elevations = DoubleArray(geometry.pointCount)
    private val timestamps = LongArray(geometry.pointCount)
    private val segmentIndices = IntArray(geometry.pointCount)
    private val runIndices = IntArray(geometry.pointCount)
    private val distances = DoubleArray(geometry.pointCount)
    private val elapsedTimes = LongArray(geometry.pointCount)
    private val bearings = DoubleArray(geometry.pointCount) { Double.NaN }
    private var pointCount = 0

    val durationMillis: Long
    val totalDistanceMeters: Double
    val hasRecordedTiming: Boolean

    init {
        var runIndex = 0
        var distanceMeters = 0.0
        geometry.segments.forEachIndexed { segmentIndex, segment ->
            var previousIndex = -1
            for (coordinateIndex in 0 until segment.size) {
                val latitude = segment.latitude(coordinateIndex)
                val longitude = segment.longitude(coordinateIndex)
                if (!latitude.isFinite() || !longitude.isFinite() ||
                    latitude !in -90.0..90.0 || longitude !in -180.0..180.0
                ) {
                    previousIndex = -1
                    runIndex += 1
                    continue
                }
                val sampleIndex = pointCount++
                latitudes[sampleIndex] = latitude
                longitudes[sampleIndex] = longitude
                elevations[sampleIndex] = segment.elevationOrNaN(coordinateIndex).takeIf { it.isFinite() } ?: Double.NaN
                timestamps[sampleIndex] = segment.timestampOrUnknown(coordinateIndex)
                segmentIndices[sampleIndex] = segmentIndex
                runIndices[sampleIndex] = runIndex
                if (previousIndex >= 0) {
                    val edgeDistance = distanceBetween(
                        latitudes[previousIndex], longitudes[previousIndex], latitude, longitude,
                    )
                    distanceMeters += edgeDistance
                    if (edgeDistance > 0.000001) {
                        bearings[previousIndex] = bearingBetween(
                            latitudes[previousIndex], longitudes[previousIndex], latitude, longitude,
                        )
                    }
                }
                distances[sampleIndex] = distanceMeters
                previousIndex = sampleIndex
            }
            runIndex += 1
        }
        totalDistanceMeters = distanceMeters
        val recordedDuration = recordedDuration()
        hasRecordedTiming = recordedDuration != null
        durationMillis = recordedDuration ?: if (distanceMeters > 0.0) displayDurationMillis.coerceAtLeast(1L) else 0L
        for (sampleIndex in 0 until pointCount) {
            elapsedTimes[sampleIndex] = when {
                hasRecordedTiming -> timestamps[sampleIndex] - timestamps[0]
                distanceMeters > 0.0 -> (distances[sampleIndex] / distanceMeters * durationMillis).roundToLong()
                else -> 0L
            }
        }
        smoothBearings()
    }

    fun sampleAt(elapsedMillis: Long): RouteReplaySample? {
        if (pointCount == 0) return null
        val elapsed = elapsedMillis.coerceIn(0L, durationMillis)
        if (durationMillis == 0L) return sample(0, 0, 0.0, elapsed)
        if (elapsed == durationMillis) return sample(pointCount - 1, pointCount - 1, 0.0, elapsed)
        var lower = 0
        var upper = pointCount
        while (lower < upper) {
            val middle = lower + (upper - lower) / 2
            if (elapsedTimes[middle] <= elapsed) lower = middle + 1 else upper = middle
        }
        val startIndex = (lower - 1).coerceAtLeast(0)
        val endIndex = (startIndex + 1).coerceAtMost(pointCount - 1)
        val intervalMillis = elapsedTimes[endIndex] - elapsedTimes[startIndex]
        val fraction = if (runIndices[startIndex] == runIndices[endIndex] && intervalMillis > 0L) {
            (elapsed - elapsedTimes[startIndex]).toDouble() / intervalMillis
        } else 0.0
        return sample(startIndex, endIndex, fraction.coerceIn(0.0, 1.0), elapsed)
    }

    private fun sample(startIndex: Int, endIndex: Int, fraction: Double, elapsed: Long): RouteReplaySample {
        val startElevation = elevations[startIndex]
        val endElevation = elevations[endIndex]
        val elevation = when {
            fraction == 0.0 -> startElevation.takeIf { it.isFinite() }
            fraction == 1.0 -> endElevation.takeIf { it.isFinite() }
            startElevation.isFinite() && endElevation.isFinite() -> startElevation + (endElevation - startElevation) * fraction
            else -> null
        }
        return RouteReplaySample(
            latitude = latitudes[startIndex] + (latitudes[endIndex] - latitudes[startIndex]) * fraction,
            longitude = if (fraction == 0.0) longitudes[startIndex] else normalizeLongitude(
                longitudes[startIndex] + longitudeDelta(longitudes[startIndex], longitudes[endIndex]) * fraction,
            ),
            bearing = interpolateBearing(bearings[startIndex], bearings[endIndex], fraction),
            elevationMeters = elevation,
            distanceMeters = distances[startIndex] + (distances[endIndex] - distances[startIndex]) * fraction,
            elapsedMillis = elapsed,
            progress = if (durationMillis > 0L) elapsed.toDouble() / durationMillis else 1.0,
            segmentIndex = segmentIndices[startIndex],
        )
    }

    private fun recordedDuration(): Long? {
        if (pointCount < 2 || timestamps[0] == GeoSegment.TIME_UNKNOWN) return null
        for (sampleIndex in 1 until pointCount) {
            if (timestamps[sampleIndex] == GeoSegment.TIME_UNKNOWN || timestamps[sampleIndex] <= timestamps[sampleIndex - 1]) {
                return null
            }
        }
        return runCatching { Math.subtractExact(timestamps[pointCount - 1], timestamps[0]) }
            .getOrNull()?.takeIf { it > 0L }
    }

    private fun smoothBearings() {
        var previousBearing = Double.NaN
        for (sampleIndex in 0 until pointCount) {
            if (sampleIndex == 0 || runIndices[sampleIndex] != runIndices[sampleIndex - 1]) previousBearing = Double.NaN
            val outgoingBearing = bearings[sampleIndex]
            bearings[sampleIndex] = when {
                outgoingBearing.isFinite() && previousBearing.isFinite() -> interpolateBearing(previousBearing, outgoingBearing, 0.5)
                outgoingBearing.isFinite() -> outgoingBearing
                else -> previousBearing
            }
            if (outgoingBearing.isFinite()) previousBearing = outgoingBearing
        }
        var nextBearing = Double.NaN
        for (sampleIndex in pointCount - 1 downTo 0) {
            if (sampleIndex == pointCount - 1 || runIndices[sampleIndex] != runIndices[sampleIndex + 1]) nextBearing = Double.NaN
            if (bearings[sampleIndex].isFinite()) nextBearing = bearings[sampleIndex]
            else bearings[sampleIndex] = nextBearing.takeIf { it.isFinite() } ?: 0.0
        }
    }

    private fun distanceBetween(startLatitude: Double, startLongitude: Double, endLatitude: Double, endLongitude: Double): Double {
        val latitudeDelta = Math.toRadians(endLatitude - startLatitude)
        val longitudeDelta = Math.toRadians(longitudeDelta(startLongitude, endLongitude))
        val haversine = sin(latitudeDelta / 2) * sin(latitudeDelta / 2) +
            cos(Math.toRadians(startLatitude)) * cos(Math.toRadians(endLatitude)) *
            sin(longitudeDelta / 2) * sin(longitudeDelta / 2)
        return 12_742_017.6 * asin(sqrt(haversine.coerceIn(0.0, 1.0)))
    }

    private fun bearingBetween(startLatitude: Double, startLongitude: Double, endLatitude: Double, endLongitude: Double): Double {
        val longitudeDelta = Math.toRadians(longitudeDelta(startLongitude, endLongitude))
        val startRadians = Math.toRadians(startLatitude)
        val endRadians = Math.toRadians(endLatitude)
        val east = sin(longitudeDelta) * cos(endRadians)
        val north = cos(startRadians) * sin(endRadians) - sin(startRadians) * cos(endRadians) * cos(longitudeDelta)
        return (Math.toDegrees(atan2(east, north)) + 360.0) % 360.0
    }

    private fun interpolateBearing(start: Double, end: Double, fraction: Double): Double =
        (start + ((end - start + 540.0) % 360.0 - 180.0) * fraction + 360.0) % 360.0

    private fun longitudeDelta(start: Double, end: Double): Double = (end - start + 540.0) % 360.0 - 180.0

    private fun normalizeLongitude(longitude: Double): Double = (longitude + 540.0) % 360.0 - 180.0
}
