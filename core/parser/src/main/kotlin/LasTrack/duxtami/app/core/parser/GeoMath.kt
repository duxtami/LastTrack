package LasTrack.duxtami.app.core.parser

import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

object GeoMath {
    const val EARTH_RADIUS_METERS = 6_371_008.8

    /** Great-circle distance in metres (haversine). */
    fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val p1 = Math.toRadians(lat1)
        val p2 = Math.toRadians(lat2)
        val dp = p2 - p1
        val dl = Math.toRadians(lon2 - lon1)
        val a = sin(dp / 2) * sin(dp / 2) + cos(p1) * cos(p2) * sin(dl / 2) * sin(dl / 2)
        return 2 * EARTH_RADIUS_METERS * asin(min(1.0, sqrt(a)))
    }

    /** Forward initial bearing in degrees [0, 360) from point 1 to point 2. */
    fun bearingDegrees(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val p1 = Math.toRadians(lat1)
        val p2 = Math.toRadians(lat2)
        val dl = Math.toRadians(lon2 - lon1)
        val y = sin(dl) * cos(p2)
        val x = cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dl)
        val deg = Math.toDegrees(atan2(y, x))
        return (deg + 360.0) % 360.0
    }

    /** Signed shortest turn angle in degrees [-180, +180] (positive = right turn, negative = left turn). */
    fun turnAngleDegrees(fromBearing: Double, toBearing: Double): Double {
        var delta = (toBearing - fromBearing) % 360.0
        if (delta > 180.0) delta -= 360.0
        if (delta < -180.0) delta += 360.0
        return delta
    }

    /** Cardinal direction label for a compass bearing. */
    fun cardinalDirection(bearing: Double): String {
        val normalized = ((bearing % 360.0) + 360.0) % 360.0
        return when {
            normalized < 22.5 || normalized >= 337.5 -> "North"
            normalized < 67.5 -> "Northeast"
            normalized < 112.5 -> "East"
            normalized < 157.5 -> "Southeast"
            normalized < 202.5 -> "South"
            normalized < 247.5 -> "Southwest"
            normalized < 292.5 -> "West"
            else -> "Northwest"
        }
    }

    /**
     * Projects point (pLat, pLon) onto segment (aLat, aLon) -> (bLat, bLon) using a local equirectangular approximation.
     * Returns Pair(closestLat, closestLon) and the haversine distance from P to the closest point.
     */
    fun projectOntoSegment(
        pLat: Double,
        pLon: Double,
        aLat: Double,
        aLon: Double,
        bLat: Double,
        bLon: Double,
    ): Triple<Double, Double, Double> {
        val cosLat = cos(Math.toRadians((aLat + bLat) * 0.5)).coerceAtLeast(1e-6)
        val ax = aLon * cosLat
        val ay = aLat
        val bx = bLon * cosLat
        val by = bLat
        val px = pLon * cosLat
        val py = pLat
        val dx = bx - ax
        val dy = by - ay
        val lenSq = dx * dx + dy * dy
        val t = if (lenSq <= 1e-18) 0.0 else (((px - ax) * dx + (py - ay) * dy) / lenSq).coerceIn(0.0, 1.0)
        val cLat = aLat + t * (bLat - aLat)
        val cLon = aLon + t * (bLon - aLon)
        val dist = haversineMeters(pLat, pLon, cLat, cLon)
        return Triple(cLat, cLon, dist)
    }
}
