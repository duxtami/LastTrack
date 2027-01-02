package LasTrack.duxtami.app.ui.trains

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin

internal data class TrainNetwork(val updatedAt: Instant?, val trains: List<NetworkTrain>)

internal fun NetworkTrain.mapPositionAt(now: Instant, animate: Boolean): TrainCoordinates =
    if (animate) positionAt(now) else coordinates

internal fun TrainNetwork.nearest(latitude: Double, longitude: Double, zoom: Double, now: Instant = Instant.now()): NetworkTrain? {
    val scale = cos(Math.toRadians(latitude))
    var radius = 22.0 * 360.0 * scale / (512.0 * 2.0.pow(zoom))
    var nearest: NetworkTrain? = null
    for (train in trains) {
        val position = train.mapPositionAt(now, animate = zoom >= 9.0)
        val distance = hypot(position.latitude - latitude, (position.longitude - longitude) * scale)
        if (distance < radius) {
            nearest = train
            radius = distance
        }
    }
    return nearest
}

internal data class NetworkTrain(
    val number: String,
    val originDate: LocalDate?,
    val coordinates: TrainCoordinates,
    val bearing: Double?,
    val delayMinutes: Int?,
    val departed: Boolean,
    val live: Boolean,
    val station: String?,
    val nextStation: String?,
    val segmentKm: Double?,
    val speedKmh: Double?,
    val observedAt: Instant?,
) {
    fun positionAt(now: Instant): TrainCoordinates {
        if (!live || !departed || observedAt == null || speedKmh == null || bearing == null || segmentKm == null) return coordinates
        val seconds = (now.toEpochMilli() - observedAt.toEpochMilli()) / 1000.0
        if (seconds !in 0.0..1800.0 || speedKmh <= 0.0) return coordinates
        val distance = minOf(speedKmh * seconds.coerceAtMost(90.0) / 3600, segmentKm, 1.0)
        val angle = Math.toRadians(bearing)
        val degrees = distance / 111.32
        return TrainCoordinates(
            coordinates.latitude + degrees * cos(angle),
            coordinates.longitude + degrees * sin(angle) / cos(Math.toRadians(coordinates.latitude)),
        )
    }
}

internal fun parseTrainNetwork(payload: Any): TrainNetwork {
    val root = payload as? JSONObject ?: throw TrainRequestException("Unreadable train map.")
    val rows = root.optJSONArray("data") ?: throw TrainRequestException("No train map was returned.")
    val meta = root.optJSONObject("meta")
    val timestamp = meta?.optString("timestamp")?.let { runCatching { Instant.parse(it) }.getOrNull() }
    val date = timestamp?.atZone(IndiaRailwayZone)?.toLocalDate()
    val observations = meta?.optJSONArray("observedAtMs")
    val trains = buildList {
        for (index in 0 until rows.length()) {
            val row = rows.optJSONArray(index) ?: continue
            val number = trainNumber(row.optString(0)) ?: continue
            val position = row.position(3, 4) ?: continue
            val days = row.optString(2).toLongOrNull()?.takeIf { it in 0L..14L }
            add(NetworkTrain(
                number = number,
                originDate = days?.let { date?.minusDays(it) },
                coordinates = position,
                bearing = row.optDouble(5).takeIf { it in 0.0..360.0 },
                delayMinutes = row.optString(6).toIntOrNull(),
                departed = trainFlag(row.opt(7)) == true,
                live = trainFlag(row.opt(8)) == true,
                station = row.station(9),
                nextStation = row.station(11),
                segmentKm = (row.optDouble(12) - row.optDouble(10)).takeIf { it.isFinite() && it > 0 },
                speedKmh = row.optDouble(13).takeIf { it in 0.0..250.0 },
                observedAt = trainEpoch(observations?.optString(index)),
            ))
        }
    }
    if (trains.isEmpty() && rows.length() > 0) throw TrainRequestException("No valid positions were returned.")
    return TrainNetwork(timestamp, trains)
}

internal fun parseTrainRoute(payload: Any, number: String): List<TrainCoordinates> {
    val features = payload.objectData().optJSONArray("features") ?: return emptyList()
    for (index in 0 until features.length()) {
        val feature = features.optJSONObject(index) ?: continue
        val geometry = feature.optJSONObject("geometry") ?: continue
        if (geometry.optString("type") != "LineString") continue
        val properties = feature.optJSONObject("properties") ?: continue
        if (properties.optString("train_number") != number) continue
        val points = geometry.optJSONArray("coordinates") ?: continue
        return List(points.length()) { pointIndex ->
            points.optJSONArray(pointIndex)?.position(1, 0) ?: return emptyList()
        }.takeIf { it.size >= 2 }.orEmpty()
    }
    return emptyList()
}

private fun JSONArray.station(index: Int): String? = if (isNull(index)) null else trainStationCode(optString(index))

private fun JSONArray.position(latIndex: Int, lonIndex: Int): TrainCoordinates? {
    val latitude = optDouble(latIndex)
    val longitude = optDouble(lonIndex)
    return if (latitude in 5.0..39.0 && longitude in 65.0..100.0) TrainCoordinates(latitude, longitude) else null
}
