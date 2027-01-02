package LasTrack.duxtami.app.ui.trains

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URLEncoder
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal class TrainRepository {
    suspend fun network(): TrainNetwork = withContext(Dispatchers.Default) {
        parseTrainNetwork(request("live/map"))
    }

    suspend fun route(number: String): List<TrainCoordinates> = withContext(Dispatchers.Default) {
        requireNotNull(trainNumber(number))
        parseTrainRoute(request("train/$number/route"), number)
    }

    suspend fun searchStations(query: String): List<TrainStation> =
        parseStations(request("search/station?q=" + URLEncoder.encode(query.trim(), "UTF-8")))

    internal fun parseStations(payload: Any): List<TrainStation> {
        val rows = when (payload) {
            is JSONArray -> payload
            is JSONObject -> payload.optJSONArray("data") ?: payload.optJSONArray("stations")
            else -> null
        } ?: throw TrainRequestException("Loko returned an unreadable station search. Please retry.")
        return buildList {
            for (index in 0 until rows.length()) {
                val row = rows.optJSONObject(index) ?: continue
                val code = trainStationCode(row.text("code", "station_code").orEmpty()) ?: continue
                add(TrainStation(code, row.text("name", "station_name") ?: code))
                if (size >= 30) break
            }
        }.distinctBy { it.code }
    }

    suspend fun betweenStations(from: TrainStation, to: TrainStation, boardingDate: LocalDate): List<TrainBetweenResult> {
        val payload = request("search/route", JSONObject().put("from", from.code).put("to", to.code).put("date", boardingDate.toString()))
        return parseBetweenStations(payload, from, to, boardingDate)
    }

    internal fun parseBetweenStations(
        payload: Any,
        from: TrainStation,
        to: TrainStation,
        boardingDate: LocalDate,
    ): List<TrainBetweenResult> {
        val root = payload.objectData()
        root.text("date")?.let { returnedDate ->
            if (trainOriginDate(returnedDate) != boardingDate) {
                throw TrainRequestException("The provider returned trains for a different travel date. Please search again.")
            }
        }
        val rows = root.optJSONArray("trains")
            ?: throw TrainRequestException("Loko returned an unreadable station route search. Please retry.")
        return buildList {
            for (index in 0 until rows.length()) {
                val row = rows.optJSONObject(index) ?: continue
                val number = trainNumber(row.text("number", "train_number", "train_no").orEmpty()) ?: continue
                val fromStop = row.optJSONObject("from_stop")
                val toStop = row.optJSONObject("to_stop")
                val fromCode = trainStationCode(fromStop?.text("stn_code", "station_code", "code").orEmpty()) ?: continue
                val toCode = trainStationCode(toStop?.text("stn_code", "station_code", "code").orEmpty()) ?: continue
                if (fromCode == toCode) continue
                val fromDay = fromStop?.optInt("day_num", 0)?.takeIf { it in 1..15 }
                val toDay = toStop?.optInt("day_num", 0)?.takeIf { it in 1..15 }
                add(TrainBetweenResult(
                    train = TrainSearchResult(number, row.text("name", "train_name") ?: "Train " + number),
                    from = TrainStation(fromCode, fromStop?.text("stn_name", "station_name", "name") ?: if (fromCode == from.code) from.name else fromCode),
                    to = TrainStation(toCode, toStop?.text("stn_name", "station_name", "name") ?: if (toCode == to.code) to.name else toCode),
                    departureTime = row.text("dep_time")?.takeIf(::validClock),
                    arrivalTime = row.text("arr_time")?.takeIf(::validClock),
                    duration = row.text("duration"),
                    distanceKm = row.text("distance_km")?.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 },
                    fromPlatform = trainPlatform(fromStop?.text("platform")),
                    toPlatform = trainPlatform(toStop?.text("platform")),
                    runsOnDate = trainFlag(row.opt("runs_today")),
                    originDate = fromDay?.let { boardingDate.minusDays(it.toLong() - 1) },
                    boardingDate = boardingDate,
                    arrivalDay = if (fromDay != null && toDay != null && toDay >= fromDay) toDay - fromDay + 1 else null,
                ))
            }
        }.distinctBy { it.train.number + ":" + it.from.code + ":" + it.to.code }
    }

    suspend fun search(query: String): List<TrainSearchResult> {
        val payload = request("search/train?q=" + URLEncoder.encode(query.trim(), "UTF-8"))
        return parseSearch(payload)
    }

    internal fun parseSearch(payload: Any): List<TrainSearchResult> {
        val rows = when (payload) {
            is JSONArray -> payload
            is JSONObject -> payload.optJSONArray("data") ?: payload.optJSONArray("trains")
                ?: throw TrainRequestException("Loko returned an unreadable train search. Please retry.")
            else -> throw TrainRequestException("Loko returned an unreadable train search. Please retry.")
        }
        return buildList {
            for (index in 0 until rows.length()) {
                val row = rows.optJSONObject(index) ?: continue
                val number = trainNumber(row.text("train_number", "number", "train_no").orEmpty())
                if (number != null) {
                    add(TrainSearchResult(number, row.text("train_name", "name") ?: "Train " + number))
                } else {
                    val keys = row.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        val validNumber = trainNumber(key) ?: continue
                        add(TrainSearchResult(validNumber, row.text(key) ?: "Train " + validNumber))
                    }
                }
                if (size >= 40) break
            }
        }.distinctBy { it.number }
    }

    suspend fun journey(train: TrainSearchResult, originDate: LocalDate): TrainJourney = supervisorScope {
        val timetableRequest = async { capture { timetable(train, originDate) } }
        val reportRequest = async { capture { report(train, originDate) } }
        val timetableResult = timetableRequest.await()
        val reportResult = reportRequest.await()
        val timetable = timetableResult.getOrNull()
        val report = reportResult.getOrNull()
        if (timetable == null && report == null) {
            throw TrainRequestException(reportResult.exceptionOrNull()?.message ?: "No train information was returned.")
        }
        buildJourney(train, originDate, timetable, report, reportResult.exceptionOrNull()?.message)
    }

    suspend fun refresh(previous: TrainJourney): TrainJourney {
        val report = report(previous.train, previous.originDate)
        val timetable = previous.timetable ?: capture { timetable(previous.train, previous.originDate) }.getOrNull()
        return buildJourney(previous.train, previous.originDate, timetable, report)
    }

    private fun buildJourney(
        train: TrainSearchResult,
        originDate: LocalDate,
        timetable: TrainTimetable?,
        report: TrainReport?,
        reportError: String? = null,
    ): TrainJourney {
        val changedRoute = timetable != null && report != null && report.stops.any { current -> timetable.stops.none { it.code == current.code } }
        val warnings = buildList {
            if (report == null) add("Running report unavailable. Showing scheduled stops only. " + reportError.orEmpty())
            if (timetable == null) add("Full timetable unavailable. Showing stops included in the running report.")
            if (changedRoute) add("The running report uses a different route. Showing its reported stop list; verify the operating route on NTES.")
            report?.serviceNotice?.let(::add)
        }
        return TrainJourney(
            train = train.copy(name = report?.trainName ?: timetable?.train?.name ?: train.name),
            originDate = originDate,
            stops = if (changedRoute) report!!.stops else mergeStops(timetable?.stops.orEmpty(), report?.stops.orEmpty()),
            report = report,
            checkedAt = Instant.now(),
            warning = warnings.takeIf { it.isNotEmpty() }?.joinToString(" "),
            timetable = timetable,
        )
    }

    private suspend fun timetable(train: TrainSearchResult, originDate: LocalDate): TrainTimetable {
        return parseTimetable(request("train/schedule", JSONObject().put("train", train.number)), train, originDate)
    }

    internal fun parseTimetable(payload: Any, train: TrainSearchResult, originDate: LocalDate): TrainTimetable {
        val root = payload.objectData()
        root.validateNumber(train.number)
        val rows = root.optJSONArray("stations") ?: root.optJSONArray("schedule")
            ?: root.optJSONArray("days_schedule")
            ?: throw TrainRequestException("No timetable was returned for " + train.number + ".")
        val stops = buildList {
            for (index in 0 until rows.length()) {
                val row = rows.optJSONObject(index) ?: continue
                if (!row.optBoolean("is_stop", true) || !row.optBoolean("stops", true)) continue
                val code = row.text("code", "station_code", "stationCode") ?: continue
                val day = row.optInt("day", 1).coerceAtLeast(1)
                add(TrainStop(
                    code = code.uppercase(Locale.ROOT),
                    name = row.text("name", "station_name") ?: code,
                    day = day,
                    arrival = TrainStopTime(scheduled = trainScheduledTime(originDate, day, row.text("arr_time", "sch_arrival_time"))),
                    departure = TrainStopTime(scheduled = trainScheduledTime(originDate, day, row.text("dep_time", "sch_departure_time"))),
                    platform = trainPlatform(row.text("platform")),
                    coordinates = row.coordinates(),
                ))
            }
        }
        if (stops.size < 2) throw TrainRequestException("No complete timetable was returned for " + train.number + ".")
        return TrainTimetable(train.copy(name = root.text("train_name", "name") ?: train.name), stops)
    }

    private suspend fun report(train: TrainSearchResult, originDate: LocalDate): TrainReport {
        return parseReport(request("train/live/status", JSONObject().put("train_number", train.number).put("date", originDate.toString())), train, originDate)
    }

    internal fun parseReport(payload: Any, train: TrainSearchResult, originDate: LocalDate, now: Instant = Instant.now()): TrainReport {
        val root = payload.objectData()
        root.validateNumber(train.number)
        val dateValue = root.text("start_date", "startDate")
        val returnedDate = dateValue?.let(::trainProviderOriginDate)
        if (dateValue != null && returnedDate == null) throw TrainRequestException("The provider returned an unreadable departure date. Please retry.")
        if (returnedDate != null && returnedDate != originDate) {
            throw TrainRequestException("The report belongs to a different departure date. Choose the day this train left its origin.")
        }
        val updated = root.text("lastUpdateIsoDate", "last_update_isodate", "updated_at")
            ?.let { runCatching { Instant.parse(it) }.getOrNull() }
        val validUpdated = updated?.takeUnless { it.isAfter(now.plusSeconds(120)) }
        val rows = root.optJSONArray("days_schedule") ?: root.optJSONArray("stations") ?: JSONArray()
        val stops = buildList {
            for (index in 0 until rows.length()) {
                val row = rows.optJSONObject(index) ?: continue
                if (!row.optBoolean("stops", true) || !row.optBoolean("is_stop", true)) continue
                val code = row.text("station_code", "code") ?: continue
                val scheduledArrival = trainEpoch(row.text("sch_arrival_tm"))
                val scheduledDeparture = trainEpoch(row.text("sch_departure_tm"))
                val stopDate = (scheduledArrival ?: scheduledDeparture)?.atZone(IndiaRailwayZone)?.toLocalDate()
                val day = stopDate?.let { ChronoUnit.DAYS.between(originDate, it).toInt() + 1 }?.coerceAtLeast(1) ?: row.optInt("day", 1)
                val arrival = trainEpoch(row.text("actual_arrival_tm"))
                val departure = trainEpoch(row.text("actual_departure_tm"))
                val cancelled = row.optBoolean("cancelled") || row.optBoolean("is_cancelled") || row.optBoolean("skipped")
                val estimated = row.optBoolean("eta") || row.text("source").equals("eta", true) || cancelled
                val departed = row.optBoolean("departed")
                val arrived = row.optBoolean("arrived") || departed
                add(TrainStop(
                    code = code.uppercase(Locale.ROOT),
                    name = row.text("station_name", "name") ?: code,
                    day = day,
                    arrival = TrainStopTime(
                        scheduled = scheduledArrival ?: trainScheduledTime(originDate, day, row.text("sch_arrival_time")),
                        expected = arrival,
                        reported = trainTimeIsReported(arrival, arrived, estimated, validUpdated, now),
                    ),
                    departure = TrainStopTime(
                        scheduled = scheduledDeparture ?: trainScheduledTime(originDate, day, row.text("sch_departure_time")),
                        expected = departure,
                        reported = trainTimeIsReported(departure, departed, estimated, validUpdated, now),
                    ),
                    platform = if (cancelled) null else trainPlatform(row.text("platform")),
                    coordinates = row.coordinates(),
                    cancelled = cancelled,
                ))
            }
        }
        val status = root.text("running_status", "running status") ?: if (root.optBoolean("cancelled")) "cancelled" else "unknown"
        if (stops.isEmpty() && status == "unknown" && validUpdated == null) {
            throw TrainRequestException("No running report is available for this departure.")
        }
        val notice = when {
            root.optBoolean("diverted") || root.optBoolean("is_diverted") -> "This run may be diverted. Verify the current route on NTES."
            root.optBoolean("partially_cancelled") || root.optBoolean("partiallyCancelled") -> "Part of this journey is cancelled. Verify the operating stops on NTES."
            root.has("rescheduled_info") && !root.isNull("rescheduled_info") -> "A rescheduling notice is attached to this run. Verify the departure on NTES."
            else -> null
        }
        val currentStation = root.text("curStn", "current_station")
        val reportedCoordinates = root.coordinates()
        val stationCoordinates = stops.singleOrNull { it.code.equals(currentStation, true) }?.coordinates
        return TrainReport(
            trainName = root.text("train_name"),
            status = status.lowercase(Locale.ROOT),
            currentStation = currentStation,
            delayMinutes = root.text("delay")?.toDoubleOrNull()?.takeIf { it.isFinite() }?.toInt(),
            updatedAt = validUpdated,
            coordinates = reportedCoordinates ?: stationCoordinates,
            estimated = root.optBoolean("eta") || root.text("source").equals("eta", true) || validUpdated == null || reportedCoordinates == null,
            stops = stops,
            serviceNotice = notice,
            departed = trainFlag(root.opt("departedCurStn")),
            stationLocationOnly = reportedCoordinates == null && stationCoordinates != null,
        )
    }

    private fun mergeStops(timetable: List<TrainStop>, report: List<TrainStop>): List<TrainStop> {
        if (timetable.isEmpty()) return report
        var reportIndex = 0
        return timetable.map { scheduled ->
            val matchingIndex = (reportIndex until report.size).firstOrNull { report[it].code == scheduled.code }
            val current = matchingIndex?.let { report[it] }
            if (matchingIndex != null) reportIndex = matchingIndex + 1
            if (current == null) scheduled else scheduled.copy(
                arrival = current.arrival.copy(scheduled = current.arrival.scheduled ?: scheduled.arrival.scheduled),
                departure = current.departure.copy(scheduled = current.departure.scheduled ?: scheduled.departure.scheduled),
                platform = if (current.cancelled) null else current.platform ?: scheduled.platform,
                coordinates = current.coordinates ?: scheduled.coordinates,
                cancelled = current.cancelled,
            )
        }
    }

    private suspend fun request(path: String, payload: JSONObject? = null): Any = withContext(Dispatchers.IO) {
        val body = suspendCancellableCoroutine<String> { continuation ->
            val connection = (URI("https://lokox.devh.in/api/v1/" + path).toURL().openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 12_000
                instanceFollowRedirects = false
                setRequestProperty("Origin", "https://LasTrack.duxtami.app")
                setRequestProperty("User-Agent", "LastTrack/1.0 (Android; LasTrack.duxtami.app)")
                setRequestProperty("Accept", "application/json")
                if (payload != null) {
                    requestMethod = "POST"
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
            }
            continuation.invokeOnCancellation { connection.disconnect() }
            if (!continuation.isActive) return@suspendCancellableCoroutine
            try {
                if (payload != null) connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                val statusCode = connection.responseCode
                val stream = if (statusCode in 200..299) connection.inputStream else connection.errorStream
                val response = stream?.bufferedReader(Charsets.UTF_8)?.use { reader ->
                    buildString {
                        val buffer = CharArray(8192)
                        while (continuation.isActive) {
                            val count = reader.read(buffer)
                            if (count < 0) break
                            if (length + count > 2_000_000) throw TrainRequestException("The train response was too large. Please retry later.")
                            append(buffer, 0, count)
                        }
                    }
                }.orEmpty()
                trainResponseError(statusCode, response)?.let { throw TrainRequestException(it) }
                if (continuation.isActive) continuation.resume(response)
            } catch (failure: Exception) {
                val error = when (failure) {
                    is TrainRequestException -> failure
                    is SocketTimeoutException -> TrainRequestException("The train request timed out. Check your connection and retry.")
                    is IOException -> TrainRequestException("Could not connect to Loko. Check your internet connection and retry.")
                    else -> TrainRequestException("Train information could not be loaded. Please retry.")
                }
                if (continuation.isActive) continuation.resumeWithException(error)
            } finally {
                connection.disconnect()
            }
        }
        try {
            val decoded = JSONTokener(body).nextValue()
            if (decoded is JSONObject && (!decoded.optBoolean("success", true) || decoded.has("error"))) {
                throw TrainRequestException("Loko could not find information for this request. Check the train and origin date.")
            }
            decoded
        } catch (failure: TrainRequestException) {
            throw failure
        } catch (failure: Exception) {
            throw TrainRequestException("Loko returned malformed train information. Please retry later.")
        }
    }

    private suspend fun <Value> capture(action: suspend () -> Value): Result<Value> = try {
        Result.success(action())
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: Exception) {
        Result.failure(failure)
    }
}

internal fun Any.objectData(): JSONObject {
    val root = this as? JSONObject ?: throw TrainRequestException("Loko returned unreadable train details.")
    return root.optJSONObject("data") ?: root
}

private fun validClock(value: String): Boolean = value.matches(Regex("(?:[01][0-9]|2[0-3]):[0-5][0-9]"))

private fun JSONObject.text(vararg keys: String): String? = keys.firstNotNullOfOrNull { key ->
    opt(key)?.takeUnless { it == JSONObject.NULL }?.toString()?.trim()?.takeIf { it.isNotEmpty() && it != "null" }
}

private fun JSONObject.coordinates(): TrainCoordinates? {
    val latitude = text("lat", "latitude")?.toDoubleOrNull() ?: return null
    val longitude = text("lng", "lon", "longitude")?.toDoubleOrNull() ?: return null
    return if (latitude.isFinite() && longitude.isFinite() && latitude in -90.0..90.0 && longitude in -180.0..180.0 &&
        !(latitude == 0.0 && longitude == 0.0)) TrainCoordinates(latitude, longitude) else null
}

private fun JSONObject.validateNumber(expected: String) {
    val number = text("train_number", "train_no", "number")
    if (number != null && number != expected) throw TrainRequestException("The provider returned a different train. Please retry.")
}
