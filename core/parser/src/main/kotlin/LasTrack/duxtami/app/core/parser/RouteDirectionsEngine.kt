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
    val totalDistanceMeters: Double,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is RouteDirectionsPlan) return false
        return steps == other.steps && points == other.points && totalDistanceMeters == other.totalDistanceMeters
    }

    override fun hashCode(): Int = 31 * steps.hashCode() + totalDistanceMeters.hashCode()
}

data class RouteNavigationProgress(
    val closestPointIndex: Int,
    val snappedLatitude: Double,
    val snappedLongitude: Double,
    val distanceAlongMeters: Double,
    val distanceRemainingMeters: Double,
    val offRouteDistanceMeters: Double,
    val isOffRoute: Boolean,
    val bearingBackToRouteDegrees: Double,
    val currentStep: RouteDirectionStep,
    val nextStep: RouteDirectionStep,
    val distanceToNextStepMeters: Double,
    val progressFraction: Float,
)

/**
 * Generates 100% polyline-exact turn-by-turn directions strictly from the user's own route geometry.
 * Does NOT call Google Maps or any external routing engine — every turn, distance, and waypoint
 * follows the exact recorded/imported path vertex by vertex.
 */
object RouteDirectionsEngine {

    private const val MIN_LOOKAHEAD_METERS = 18.0
    private const val MIN_TURN_SPACING_METERS = 28.0
    private const val WAYPOINT_MATCH_METERS = 45.0
    const val OFF_ROUTE_THRESHOLD_METERS = 45.0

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
                totalDistanceMeters = 0.0,
            )
        }

        val cumDist = DoubleArray(points.size)
        for (i in 1 until points.size) {
            cumDist[i] = cumDist[i - 1] + GeoMath.haversineMeters(
                points[i - 1].latitude, points[i - 1].longitude,
                points[i].latitude, points[i].longitude,
            )
        }
        val totalDistance = cumDist.last()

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
                instruction = "Start on route, head ${GeoMath.cardinalDirection(initialBearing)}",
                point = points[0],
                distanceFromStartMeters = 0.0,
                distanceToNextMeters = 0.0,
                bearingDegrees = initialBearing,
                turnAngleDegrees = 0.0,
                elevationMeters = points[0].elevation,
            )
        )

        // 2. Scan exact polyline for genuine direction changes using lookback/lookahead vectors
        var lastStepDist = 0.0
        for (i in 1 until points.size - 1) {
            val d = cumDist[i]
            if (d - lastStepDist < MIN_TURN_SPACING_METERS) continue
            if (totalDistance - d < 15.0) continue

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
            val maneuver = classifyTurn(turn)

            if (maneuver != null) {
                rawSteps.add(
                    RouteDirectionStep(
                        index = rawSteps.size,
                        pointIndex = i,
                        maneuver = maneuver,
                        instruction = instructionFor(maneuver, outBearing),
                        point = points[i],
                        distanceFromStartMeters = d,
                        distanceToNextMeters = 0.0,
                        bearingDegrees = outBearing,
                        turnAngleDegrees = turn,
                        elevationMeters = points[i].elevation,
                    )
                )
                lastStepDist = d
            }
        }

        // 3. Inject user waypoints matched closely along the exact route line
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
            totalDistanceMeters = totalDistance,
        )
    }

    /**
     * Snaps a live GPS position directly onto the exact route polyline and computes
     * distance remaining, off-route alert, and the exact next maneuver on the route.
     */
    fun snapToRoute(
        userLat: Double,
        userLon: Double,
        plan: RouteDirectionsPlan,
    ): RouteNavigationProgress? {
        val pts = plan.points
        if (pts.size < 2 || plan.steps.isEmpty()) return null

        var bestSegIdx = 0
        var bestLat = pts[0].latitude
        var bestLon = pts[0].longitude
        var bestDist = Double.MAX_VALUE
        var bestAlong = 0.0

        for (i in 0 until pts.size - 1) {
            val a = pts[i]
            val b = pts[i + 1]
            val (cLat, cLon, d) = GeoMath.projectOntoSegment(userLat, userLon, a.latitude, a.longitude, b.latitude, b.longitude)
            if (d < bestDist) {
                bestDist = d
                bestSegIdx = i
                bestLat = cLat
                bestLon = cLon
                bestAlong = plan.cumulativeDistancesMeters[i] +
                    GeoMath.haversineMeters(a.latitude, a.longitude, cLat, cLon)
            }
        }

        val clampedAlong = bestAlong.coerceIn(0.0, plan.totalDistanceMeters)
        val remaining = (plan.totalDistanceMeters - clampedAlong).coerceAtLeast(0.0)
        val progress = if (plan.totalDistanceMeters > 0.0) (clampedAlong / plan.totalDistanceMeters).toFloat().coerceIn(0f, 1f) else 1f

        val currentStep = plan.steps.lastOrNull { it.distanceFromStartMeters <= clampedAlong + 8.0 } ?: plan.steps.first()
        val nextStep = plan.steps.firstOrNull { it.distanceFromStartMeters > clampedAlong + 8.0 } ?: plan.steps.last()
        val distToNext = (nextStep.distanceFromStartMeters - clampedAlong).coerceAtLeast(0.0)
        val bearingBack = GeoMath.bearingDegrees(userLat, userLon, bestLat, bestLon)

        return RouteNavigationProgress(
            closestPointIndex = bestSegIdx,
            snappedLatitude = bestLat,
            snappedLongitude = bestLon,
            distanceAlongMeters = clampedAlong,
            distanceRemainingMeters = remaining,
            offRouteDistanceMeters = bestDist,
            isOffRoute = bestDist > OFF_ROUTE_THRESHOLD_METERS,
            bearingBackToRouteDegrees = bearingBack,
            currentStep = currentStep,
            nextStep = nextStep,
            distanceToNextStepMeters = distToNext,
            progressFraction = progress,
        )
    }

    private fun classifyTurn(signedAngle: Double): TurnManeuver? {
        val a = abs(signedAngle)
        return when {
            a < 24.0 -> null
            a >= 152.0 -> TurnManeuver.U_TURN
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
        TurnManeuver.DEPART -> "Start on route, head ${GeoMath.cardinalDirection(outBearing)}"
        TurnManeuver.STRAIGHT -> "Continue straight"
        TurnManeuver.SLIGHT_LEFT -> "Keep slight left"
        TurnManeuver.TURN_LEFT -> "Turn left"
        TurnManeuver.SHARP_LEFT -> "Make a sharp left"
        TurnManeuver.U_TURN -> "Make a U-turn along route"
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
