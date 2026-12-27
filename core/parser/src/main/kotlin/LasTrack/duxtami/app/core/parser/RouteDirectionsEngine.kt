package LasTrack.duxtami.app.core.parser

import LasTrack.duxtami.app.core.model.GeoPoint
import LasTrack.duxtami.app.core.model.RouteGeometry
import kotlin.math.abs

enum class TurnManeuver {
    DEPART,
    STRAIGHT,
    SLIGHT_LEFT,
    TURN_LEFT,
    SHARP_LEFT,
    U_TURN,
    SHARP_RIGHT,
    TURN_RIGHT,
    SLIGHT_RIGHT,
    WAYPOINT,
    ARRIVE,
}

enum class RouteTravelMode(
    val label: String,
    val speedMetersPerSecond: Double,
) {
    DRIVE("Drive", 9.72), // ~35 km/h urban/mixed average
    BIKE("Bike", 4.44),   // ~16 km/h cycling average
    WALK("Walk", 1.39),   // ~5 km/h walking average
}

data class RouteDirectionStep(
    val index: Int,
    val pointIndex: Int,
    val maneuver: TurnManeuver,
    val instruction: String,
    val point: GeoPoint,
    val distanceFromStartMeters: Double,
    val distanceToNextMeters: Double,
    val bearingDegrees: Double,
    val turnAngleDegrees: Double,
    val elevationMeters: Double? = null,
)

data class RouteDirectionsPlan(
    val steps: List<RouteDirectionStep>,
    val points: List<GeoPoint>,
    val cumulativeDistancesMeters: DoubleArray,
    val cumulativeElevationGainMeters: DoubleArray,
    val totalDistanceMeters: Double,
    val totalElevationGainMeters: Double,
    val recordedDurationSeconds: Long? = null,
) {
    fun estimateTotalDurationSeconds(mode: RouteTravelMode): Long {
        if (totalDistanceMeters <= 0.0) return 0L
        return (totalDistanceMeters / mode.speedMetersPerSecond).toLong().coerceAtLeast(1L)
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is RouteDirectionsPlan) return false
        return steps == other.steps &&
            points == other.points &&
            totalDistanceMeters == other.totalDistanceMeters &&
            totalElevationGainMeters == other.totalElevationGainMeters
    }

    override fun hashCode(): Int {
        var result = steps.hashCode()
        result = 31 * result + totalDistanceMeters.hashCode()
        result = 31 * result + totalElevationGainMeters.hashCode()
        return result
    }
}

data class RouteNavigationProgress(
    val closestPointIndex: Int,
    val snappedLatitude: Double,
    val snappedLongitude: Double,
    val distanceAlongMeters: Double,
    val distanceRemainingMeters: Double,
    val elevationGainRemainingMeters: Double,
    val offRouteDistanceMeters: Double,
    val isOffRoute: Boolean,
    val hasArrived: Boolean,
    val bearingBackToRouteDegrees: Double,
    val currentStep: RouteDirectionStep,
    val nextStep: RouteDirectionStep,
    val thenStep: RouteDirectionStep?,
    val distanceToNextStepMeters: Double,
    val progressFraction: Float,
) {
    fun estimateRemainingSeconds(mode: RouteTravelMode): Long {
        if (hasArrived || distanceRemainingMeters <= 0.0) return 0L
        return (distanceRemainingMeters / mode.speedMetersPerSecond).toLong().coerceAtLeast(1L)
    }
}

/**
 * Generates polyline-exact turn-by-turn directions strictly from the user's own route geometry.
 * Uses multi-scale lookahead to suppress GPS jitter spikes, local windowed snapping with
 * heading bias for loop/out-and-back reliability, and hysteresis to prevent off-route flicker.
 */
object RouteDirectionsEngine {

    private const val MIN_LOOKAHEAD_METERS = 20.0
    private const val CONFIRM_LOOKAHEAD_METERS = 36.0
    private const val MIN_TURN_SPACING_METERS = 32.0
    private const val WAYPOINT_MATCH_METERS = 45.0
    private const val ARRIVAL_THRESHOLD_METERS = 25.0
    private const val ELEVATION_DEADBAND_METERS = 1.5
    private const val LOCAL_SEARCH_BACK = 12
    private const val LOCAL_SEARCH_FORWARD = 80

    const val OFF_ROUTE_THRESHOLD_METERS = 45.0
    const val ON_ROUTE_HYSTERESIS_METERS = 30.0

    fun buildPlan(geometry: RouteGeometry): RouteDirectionsPlan {
        val points = geometry.segments.flatMap { it.points().toList() }
        if (points.size < 2) {
            val single = points.firstOrNull()
            val step = single?.let {
                RouteDirectionStep(
                    index = 0,
                    pointIndex = 0,
                    maneuver = TurnManeuver.ARRIVE,
                    instruction = "Route destination",
                    point = it,
                    distanceFromStartMeters = 0.0,
                    distanceToNextMeters = 0.0,
                    bearingDegrees = 0.0,
                    turnAngleDegrees = 0.0,
                    elevationMeters = it.elevation,
                )
            }
            return RouteDirectionsPlan(
                steps = listOfNotNull(step),
                points = points,
                cumulativeDistancesMeters = DoubleArray(points.size),
                cumulativeElevationGainMeters = DoubleArray(points.size),
                totalDistanceMeters = 0.0,
                totalElevationGainMeters = 0.0,
            )
        }

        val cumDist = DoubleArray(points.size)
        val cumElevGain = DoubleArray(points.size)
        var lastEle = points[0].elevation
        for (i in 1 until points.size) {
            cumDist[i] = cumDist[i - 1] + GeoMath.haversineMeters(
                points[i - 1].latitude, points[i - 1].longitude,
                points[i].latitude, points[i].longitude,
            )
            val ele = points[i].elevation
            var gain = 0.0
            if (ele != null && lastEle != null) {
                val delta = ele - lastEle
                if (delta >= ELEVATION_DEADBAND_METERS) {
                    gain = delta
                    lastEle = ele
                } else if (delta <= -ELEVATION_DEADBAND_METERS) {
                    lastEle = ele
                }
            } else if (ele != null) {
                lastEle = ele
            }
            cumElevGain[i] = cumElevGain[i - 1] + gain
        }
        val totalDistance = cumDist.last()
        val totalElevGain = cumElevGain.last()

        val firstTs = points.firstNotNullOfOrNull { it.timestampMillis?.takeIf { t -> t > 0L } }
        val lastTs = points.lastOrNull { (it.timestampMillis ?: 0L) > 0L }?.timestampMillis
        val recordedDurationSec = if (firstTs != null && lastTs != null && lastTs > firstTs) {
            ((lastTs - firstTs) / 1000L).takeIf { it in 5L..(48 * 3600L) }
        } else null

        val rawSteps = mutableListOf<RouteDirectionStep>()

        // 1. Depart step
        val startLookIdx = advanceByDistance(cumDist, 0, MIN_LOOKAHEAD_METERS)
        val initialBearing = GeoMath.bearingDegrees(
            points[0].latitude, points[0].longitude,
            points[startLookIdx].latitude, points[startLookIdx].longitude,
        )
        rawSteps.add(
            RouteDirectionStep(
                index = 0,
                pointIndex = 0,
                maneuver = TurnManeuver.DEPART,
                instruction = "Head ${GeoMath.cardinalDirection(initialBearing)}",
                point = points[0],
                distanceFromStartMeters = 0.0,
                distanceToNextMeters = 0.0,
                bearingDegrees = initialBearing,
                turnAngleDegrees = 0.0,
                elevationMeters = points[0].elevation,
            )
        )

        // 2. Scan polyline for genuine direction changes using multi-scale lookback/lookahead
        //    so a single noisy GPS spike doesn't trigger bogus sharp turns.
        var lastStepDist = 0.0
        for (i in 1 until points.size - 1) {
            val d = cumDist[i]
            if (d - lastStepDist < MIN_TURN_SPACING_METERS) continue
            if (totalDistance - d < 18.0) continue

            val prevIdx = retreatByDistance(cumDist, i, MIN_LOOKAHEAD_METERS)
            val nextIdx = advanceByDistance(cumDist, i, MIN_LOOKAHEAD_METERS)
            if (prevIdx == i || nextIdx == i) continue

            val inBearing = GeoMath.bearingDegrees(
                points[prevIdx].latitude, points[prevIdx].longitude,
                points[i].latitude, points[i].longitude,
            )
            val outBearing = GeoMath.bearingDegrees(
                points[i].latitude, points[i].longitude,
                points[nextIdx].latitude, points[nextIdx].longitude,
            )
            val turn = GeoMath.turnAngleDegrees(inBearing, outBearing)
            val maneuver = classifyTurn(turn) ?: continue

            // Confirm the bend isn't a brief 1-point GPS blip when enough route remains ahead
            val confirmPrevIdx = retreatByDistance(cumDist, i, CONFIRM_LOOKAHEAD_METERS)
            val confirmNextIdx = advanceByDistance(cumDist, i, CONFIRM_LOOKAHEAD_METERS)
            val confirmedAngle = GeoMath.turnAngleDegrees(
                GeoMath.bearingDegrees(
                    points[confirmPrevIdx].latitude, points[confirmPrevIdx].longitude,
                    points[i].latitude, points[i].longitude,
                ),
                GeoMath.bearingDegrees(
                    points[i].latitude, points[i].longitude,
                    points[confirmNextIdx].latitude, points[confirmNextIdx].longitude,
                ),
            )
            // Keep sharp/U-turns even on tight switchbacks; suppress weak zigzags that revert immediately
            if (abs(turn) < 55.0 && abs(confirmedAngle) < 16.0) continue

            // Refine turn apex inside a short window around i so the arrow sits on the exact corner
            var apexIdx = i
            var maxTurn = abs(turn)
            var j = i + 1
            while (j < points.size - 1 && cumDist[j] - d <= 14.0) {
                val pJ = retreatByDistance(cumDist, j, MIN_LOOKAHEAD_METERS)
                val nJ = advanceByDistance(cumDist, j, MIN_LOOKAHEAD_METERS)
                val tJ = abs(
                    GeoMath.turnAngleDegrees(
                        GeoMath.bearingDegrees(points[pJ].latitude, points[pJ].longitude, points[j].latitude, points[j].longitude),
                        GeoMath.bearingDegrees(points[j].latitude, points[j].longitude, points[nJ].latitude, points[nJ].longitude),
                    )
                )
                if (tJ > maxTurn) {
                    maxTurn = tJ
                    apexIdx = j
                }
                j++
            }
            val apexDist = cumDist[apexIdx]
            val apexOutIdx = advanceByDistance(cumDist, apexIdx, MIN_LOOKAHEAD_METERS)
            val apexInIdx = retreatByDistance(cumDist, apexIdx, MIN_LOOKAHEAD_METERS)
            val apexInBearing = GeoMath.bearingDegrees(
                points[apexInIdx].latitude, points[apexInIdx].longitude,
                points[apexIdx].latitude, points[apexIdx].longitude,
            )
            val apexOutBearing = GeoMath.bearingDegrees(
                points[apexIdx].latitude, points[apexIdx].longitude,
                points[apexOutIdx].latitude, points[apexOutIdx].longitude,
            )
            val apexTurn = GeoMath.turnAngleDegrees(apexInBearing, apexOutBearing)
            val finalManeuver = classifyTurn(apexTurn) ?: maneuver

            rawSteps.add(
                RouteDirectionStep(
                    index = rawSteps.size,
                    pointIndex = apexIdx,
                    maneuver = finalManeuver,
                    instruction = instructionFor(finalManeuver, apexOutBearing),
                    point = points[apexIdx],
                    distanceFromStartMeters = apexDist,
                    distanceToNextMeters = 0.0,
                    bearingDegrees = apexOutBearing,
                    turnAngleDegrees = apexTurn,
                    elevationMeters = points[apexIdx].elevation,
                )
            )
            lastStepDist = apexDist
        }

        // 3. Inject user waypoints matched closely along the route line
        geometry.waypoints.forEach { wp ->
            var bestIdx = -1
            var bestDist = WAYPOINT_MATCH_METERS
            for (i in points.indices) {
                val dist = GeoMath.haversineMeters(wp.latitude, wp.longitude, points[i].latitude, points[i].longitude)
                if (dist < bestDist) {
                    bestDist = dist
                    bestIdx = i
                }
            }
            if (bestIdx in 1 until points.size - 1) {
                val d = cumDist[bestIdx]
                val tooClose = rawSteps.any { abs(it.distanceFromStartMeters - d) < 20.0 }
                if (!tooClose) {
                    val label = wp.name?.takeIf { it.isNotBlank() } ?: "Waypoint"
                    rawSteps.add(
                        RouteDirectionStep(
                            index = rawSteps.size,
                            pointIndex = bestIdx,
                            maneuver = TurnManeuver.WAYPOINT,
                            instruction = "Pass $label",
                            point = points[bestIdx],
                            distanceFromStartMeters = d,
                            distanceToNextMeters = 0.0,
                            bearingDegrees = 0.0,
                            turnAngleDegrees = 0.0,
                            elevationMeters = points[bestIdx].elevation,
                        )
                    )
                }
            }
        }

        // 4. Arrive step
        val lastPt = points.last()
        val endPrevIdx = retreatByDistance(cumDist, points.lastIndex, MIN_LOOKAHEAD_METERS)
        val endBearing = GeoMath.bearingDegrees(
            points[endPrevIdx].latitude, points[endPrevIdx].longitude,
            lastPt.latitude, lastPt.longitude,
        )
        rawSteps.add(
            RouteDirectionStep(
                index = rawSteps.size,
                pointIndex = points.lastIndex,
                maneuver = TurnManeuver.ARRIVE,
                instruction = "Arrive at destination",
                point = lastPt,
                distanceFromStartMeters = totalDistance,
                distanceToNextMeters = 0.0,
                bearingDegrees = endBearing,
                turnAngleDegrees = 0.0,
                elevationMeters = lastPt.elevation,
            )
        )

        // Sort strictly by route order and fill exact distances between consecutive steps
        val sorted = rawSteps.sortedBy { it.distanceFromStartMeters }
        val finalized = sorted.mapIndexed { idx, step ->
            val nextDist = sorted.getOrNull(idx + 1)?.distanceFromStartMeters ?: totalDistance
            step.copy(
                index = idx,
                distanceToNextMeters = (nextDist - step.distanceFromStartMeters).coerceAtLeast(0.0),
            )
        }

        return RouteDirectionsPlan(
            steps = finalized,
            points = points,
            cumulativeDistancesMeters = cumDist,
            cumulativeElevationGainMeters = cumElevGain,
            totalDistanceMeters = totalDistance,
            totalElevationGainMeters = totalElevGain,
            recordedDurationSeconds = recordedDurationSec,
        )
    }

    /**
     * Snaps a live GPS position directly onto the exact route polyline and computes
     * distance remaining, off-route alert, arrival status, and the next two maneuvers.
     */
    fun snapToRoute(
        userLat: Double,
        userLon: Double,
        plan: RouteDirectionsPlan,
    ): RouteNavigationProgress? = snapToRoute(
        userLat = userLat,
        userLon = userLon,
        plan = plan,
        previousPointIndex = null,
        userBearingDegrees = null,
        wasOffRoute = false,
    )

    fun snapToRoute(
        userLat: Double,
        userLon: Double,
        plan: RouteDirectionsPlan,
        previousPointIndex: Int? = null,
        userBearingDegrees: Double? = null,
        wasOffRoute: Boolean = false,
    ): RouteNavigationProgress? {
        val pts = plan.points
        if (pts.size < 2 || plan.steps.isEmpty()) return null

        val lastSegIdx = pts.size - 2
        val localMatch = if (previousPointIndex != null && previousPointIndex in 0..lastSegIdx) {
            findBestSegment(
                userLat, userLon, pts, plan.cumulativeDistancesMeters,
                startIdx = (previousPointIndex - LOCAL_SEARCH_BACK).coerceAtLeast(0),
                endIdx = (previousPointIndex + LOCAL_SEARCH_FORWARD).coerceAtMost(lastSegIdx),
                userBearingDegrees = userBearingDegrees,
            )
        } else null

        val threshold = if (wasOffRoute) ON_ROUTE_HYSTERESIS_METERS else OFF_ROUTE_THRESHOLD_METERS
        val best = if (localMatch != null && localMatch.distanceMeters <= threshold) {
            localMatch
        } else {
            findBestSegment(
                userLat, userLon, pts, plan.cumulativeDistancesMeters,
                startIdx = 0,
                endIdx = lastSegIdx,
                userBearingDegrees = userBearingDegrees,
            )
        }

        val clampedAlong = best.alongMeters.coerceIn(0.0, plan.totalDistanceMeters)
        val remaining = (plan.totalDistanceMeters - clampedAlong).coerceAtLeast(0.0)
        val progress = if (plan.totalDistanceMeters > 0.0) {
            (clampedAlong / plan.totalDistanceMeters).toFloat().coerceIn(0f, 1f)
        } else 1f

        val isOffRoute = best.distanceMeters > threshold
        val hasArrived = !isOffRoute &&
            remaining <= ARRIVAL_THRESHOLD_METERS &&
            (plan.totalDistanceMeters <= 60.0 || clampedAlong >= plan.totalDistanceMeters * 0.85)

        val currentStep = plan.steps.lastOrNull { it.distanceFromStartMeters <= clampedAlong + 10.0 } ?: plan.steps.first()
        val nextStepIndex = if (hasArrived) {
            plan.steps.lastIndex
        } else {
            plan.steps.indexOfFirst { it.distanceFromStartMeters > clampedAlong + 10.0 }
                .takeIf { it >= 0 } ?: plan.steps.lastIndex
        }
        val nextStep = plan.steps[nextStepIndex]
        val thenStep = plan.steps.getOrNull(nextStepIndex + 1)?.takeIf { !hasArrived && it.maneuver != TurnManeuver.DEPART }
        val distToNext = if (hasArrived) 0.0 else (nextStep.distanceFromStartMeters - clampedAlong).coerceAtLeast(0.0)
        val bearingBack = GeoMath.bearingDegrees(userLat, userLon, best.lat, best.lon)

        val elevGainSoFar = plan.cumulativeElevationGainMeters.getOrElse(best.segIdx) { 0.0 }
        val elevGainRemaining = (plan.totalElevationGainMeters - elevGainSoFar).coerceAtLeast(0.0)

        return RouteNavigationProgress(
            closestPointIndex = best.segIdx,
            snappedLatitude = best.lat,
            snappedLongitude = best.lon,
            distanceAlongMeters = clampedAlong,
            distanceRemainingMeters = remaining,
            elevationGainRemainingMeters = elevGainRemaining,
            offRouteDistanceMeters = best.distanceMeters,
            isOffRoute = isOffRoute,
            hasArrived = hasArrived,
            bearingBackToRouteDegrees = bearingBack,
            currentStep = currentStep,
            nextStep = nextStep,
            thenStep = thenStep,
            distanceToNextStepMeters = distToNext,
            progressFraction = progress,
        )
    }

    private data class SegmentMatch(
        val segIdx: Int,
        val lat: Double,
        val lon: Double,
        val distanceMeters: Double,
        val alongMeters: Double,
    )

    private fun findBestSegment(
        userLat: Double,
        userLon: Double,
        pts: List<GeoPoint>,
        cumDist: DoubleArray,
        startIdx: Int,
        endIdx: Int,
        userBearingDegrees: Double?,
    ): SegmentMatch {
        var bestIdx = startIdx
        var bestLat = pts[startIdx].latitude
        var bestLon = pts[startIdx].longitude
        var bestDist = Double.MAX_VALUE
        var bestScore = Double.MAX_VALUE
        var bestAlong = cumDist[startIdx]

        for (i in startIdx..endIdx) {
            val a = pts[i]
            val b = pts[i + 1]
            val (cLat, cLon, d) = GeoMath.projectOntoSegment(userLat, userLon, a.latitude, a.longitude, b.latitude, b.longitude)
            // Apply a gentle heading penalty only for close ambiguous legs (e.g. out-and-back / loops)
            val headingPenalty = if (userBearingDegrees != null && d < 35.0) {
                val segBearing = GeoMath.bearingDegrees(a.latitude, a.longitude, b.latitude, b.longitude)
                val diff = abs(GeoMath.turnAngleDegrees(userBearingDegrees, segBearing))
                if (diff > 110.0) 14.0 else 0.0
            } else 0.0
            val score = d + headingPenalty
            if (score < bestScore) {
                bestScore = score
                bestDist = d
                bestIdx = i
                bestLat = cLat
                bestLon = cLon
                bestAlong = cumDist[i] + GeoMath.haversineMeters(a.latitude, a.longitude, cLat, cLon)
            }
        }
        return SegmentMatch(bestIdx, bestLat, bestLon, bestDist, bestAlong)
    }

    private fun classifyTurn(signedAngle: Double): TurnManeuver? {
        val a = abs(signedAngle)
        return when {
            a < 24.0 -> null
            a >= 150.0 -> TurnManeuver.U_TURN
            signedAngle > 0 -> when {
                a < 48.0 -> TurnManeuver.SLIGHT_RIGHT
                a < 118.0 -> TurnManeuver.TURN_RIGHT
                else -> TurnManeuver.SHARP_RIGHT
            }
            else -> when {
                a < 48.0 -> TurnManeuver.SLIGHT_LEFT
                a < 118.0 -> TurnManeuver.TURN_LEFT
                else -> TurnManeuver.SHARP_LEFT
            }
        }
    }

    private fun instructionFor(maneuver: TurnManeuver, outBearing: Double): String = when (maneuver) {
        TurnManeuver.DEPART -> "Head ${GeoMath.cardinalDirection(outBearing)}"
        TurnManeuver.STRAIGHT -> "Continue straight"
        TurnManeuver.SLIGHT_LEFT -> "Keep slight left"
        TurnManeuver.TURN_LEFT -> "Turn left"
        TurnManeuver.SHARP_LEFT -> "Make a sharp left"
        TurnManeuver.U_TURN -> "Make a U-turn"
        TurnManeuver.SHARP_RIGHT -> "Make a sharp right"
        TurnManeuver.TURN_RIGHT -> "Turn right"
        TurnManeuver.SLIGHT_RIGHT -> "Keep slight right"
        TurnManeuver.WAYPOINT -> "Pass waypoint"
        TurnManeuver.ARRIVE -> "Arrive at destination"
    }

    private fun advanceByDistance(cumDist: DoubleArray, startIdx: Int, targetMeters: Double): Int {
        val startD = cumDist[startIdx]
        var idx = startIdx
        while (idx < cumDist.lastIndex && (cumDist[idx] - startD) < targetMeters) {
            idx++
        }
        return idx
    }

    private fun retreatByDistance(cumDist: DoubleArray, startIdx: Int, targetMeters: Double): Int {
        val startD = cumDist[startIdx]
        var idx = startIdx
        while (idx > 0 && (startD - cumDist[idx]) < targetMeters) {
            idx--
        }
        return idx
    }
}
