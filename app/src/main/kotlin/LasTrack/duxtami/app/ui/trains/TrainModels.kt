package LasTrack.duxtami.app.ui.trains

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.util.Locale

internal val IndiaRailwayZone: ZoneId = ZoneId.of("Asia/Kolkata")

internal data class TrainSearchResult(val number: String, val name: String)

internal enum class TrainSearchMode { STATIONS, NUMBER }

internal enum class TrainStationField { FROM, TO }

internal data class TrainStation(val code: String, val name: String)

internal data class TrainBetweenResult(
    val train: TrainSearchResult,
    val from: TrainStation,
    val to: TrainStation,
    val departureTime: String?,
    val arrivalTime: String?,
    val duration: String?,
    val distanceKm: Double?,
    val fromPlatform: String?,
    val toPlatform: String?,
    val runsOnDate: Boolean?,
    val originDate: LocalDate?,
    val boardingDate: LocalDate,
    val arrivalDay: Int?,
)

internal data class TrainCoordinates(val latitude: Double, val longitude: Double)

internal data class TrainStopTime(
    val scheduled: Instant? = null,
    val expected: Instant? = null,
    val reported: Boolean = false,
)

internal data class TrainStop(
    val code: String,
    val name: String,
    val day: Int = 1,
    val arrival: TrainStopTime = TrainStopTime(),
    val departure: TrainStopTime = TrainStopTime(),
    val platform: String? = null,
    val coordinates: TrainCoordinates? = null,
    val cancelled: Boolean = false,
)

internal data class TrainTimetable(val train: TrainSearchResult, val stops: List<TrainStop>)

internal data class TrainReport(
    val trainName: String?,
    val status: String,
    val currentStation: String?,
    val delayMinutes: Int?,
    val updatedAt: Instant?,
    val coordinates: TrainCoordinates?,
    val estimated: Boolean,
    val stops: List<TrainStop>,
    val serviceNotice: String?,
    val departed: Boolean? = null,
    val stationLocationOnly: Boolean = false,
)

internal data class TrainJourney(
    val train: TrainSearchResult,
    val originDate: LocalDate,
    val stops: List<TrainStop>,
    val report: TrainReport?,
    val checkedAt: Instant,
    val warning: String?,
    val timetable: TrainTimetable? = null,
)

internal class TrainRequestException(message: String) : Exception(message)

internal fun trainNumber(value: String): String? = value.trim().takeIf { it.matches(Regex("[0-9]{5}")) }

internal fun trainStationCode(value: String): String? = value.trim().uppercase(Locale.ROOT)
    .takeIf { it.matches(Regex("[A-Z0-9]{1,10}")) }

internal fun trainPlatform(value: String?): String? = value?.trim()?.takeUnless {
    it.isBlank() || it == "0" || it == "-" || it.equals("null", true) || it.equals("NA", true) || it.equals("N/A", true)
}

internal fun TrainStation.platforms(value: String?): List<String> = trainPlatform(value)
    ?.split(';', ',', '/')?.mapNotNull(::trainPlatform)?.map { "$code PF $it" }.orEmpty()

internal fun trainFlag(value: Any?): Boolean? = when (value?.toString()?.lowercase(Locale.ROOT)) {
    "true", "1" -> true
    "false", "0" -> false
    else -> null
}

internal fun trainOriginDate(value: String): LocalDate? {
    if (!value.matches(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}"))) return null
    return runCatching { LocalDate.parse(value, DateTimeFormatter.ISO_LOCAL_DATE) }.getOrNull()
}

internal fun trainProviderOriginDate(value: String): LocalDate? = trainOriginDate(value) ?: runCatching {
    if (!value.matches(Regex("[0-9]{2}-[0-9]{2}-[0-9]{4}"))) return@runCatching null
    LocalDate.parse(value, DateTimeFormatter.ofPattern("dd-MM-uuuu").withResolverStyle(ResolverStyle.STRICT))
}.getOrNull()

internal fun trainScheduledTime(originDate: LocalDate, day: Int, value: String?): Instant? {
    if (day !in 1..15 || value == null || !value.matches(Regex("[0-9]{2}:[0-9]{2}"))) return null
    return runCatching {
        originDate.plusDays(day.toLong() - 1).atTime(LocalTime.parse(value)).atZone(IndiaRailwayZone).toInstant()
    }.getOrNull()
}

internal fun trainEpoch(value: String?): Instant? {
    val number = value?.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 } ?: return null
    val milliseconds = if (number < 100_000_000_000) number * 1000 else number
    return runCatching { Instant.ofEpochMilli(milliseconds.toLong()) }.getOrNull()
}

internal fun trainTimeIsReported(
    time: Instant?,
    eventConfirmed: Boolean,
    estimate: Boolean,
    updatedAt: Instant?,
    now: Instant,
): Boolean = time != null && eventConfirmed && !estimate && updatedAt != null &&
    !time.isAfter(now) && !time.isAfter(updatedAt.plusSeconds(120))

internal fun trainResponseError(statusCode: Int, body: String): String? = when {
    statusCode == 429 -> "Loko is receiving too many requests. Wait a minute, then retry."
    statusCode == 401 || statusCode == 403 || body.trimStart().startsWith("Have a nice day!") ->
        "Loko could not authorize this app request. Try again later or open Loko."
    statusCode !in 200..299 -> "Train information is unavailable (HTTP " + statusCode + "). Please retry."
    body.isBlank() -> "Loko returned an empty response. Please retry."
    !body.trimStart().let { it.startsWith('{') || it.startsWith('[') } ->
        "Loko returned an unreadable response. Please retry later."
    else -> null
}

internal fun trainTimeText(time: Instant?, originDate: LocalDate): String {
    if (time == null) return "—"
    val local = time.atZone(IndiaRailwayZone)
    val clock = local.format(DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH))
    return if (local.toLocalDate() == originDate) clock else
        clock + " · " + local.format(DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH))
}

internal fun trainUpdatedText(time: Instant?): String = time?.atZone(IndiaRailwayZone)
    ?.format(DateTimeFormatter.ofPattern("d MMM, HH:mm 'IST'", Locale.ENGLISH)) ?: "Not supplied"

internal fun trainStatusText(report: TrainReport?): String = when (report?.status?.lowercase(Locale.ROOT)) {
    "running" -> "On its journey"
    "end", "arrived", "completed" -> "Journey completed"
    "not_started", "scheduled" -> "Not started"
    "cancelled" -> "Cancelled"
    else -> if (report == null) "Timetable only" else "Running state unavailable"
}
