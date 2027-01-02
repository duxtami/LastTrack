package LasTrack.duxtami.app.ui.trains

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class TrainRepositoryTest {
    private val repository = TrainRepository()
    private val train = TrainSearchResult("12841", "Train 12841")
    private val originDate = LocalDate.of(2026, 12, 25)
    private val checkedAt = Instant.parse("2026-12-26T12:00:00Z")
    private val from = TrainStation("NDLS", "New Delhi")
    private val to = TrainStation("HWH", "Howrah Jn")
    private val boardingDate = LocalDate.of(2027, 1, 1)

    @Test fun platformFiltersDistinguishNearbyTerminalsAndSeparateAlternatives() {
        assertEquals(listOf("NDLS PF 1", "NDLS PF 3", "NDLS PF 5"), from.platforms("1; 3/5,0"))
        assertFalse("NDLS PF 1" in TrainStation("DLI", "Delhi").platforms("1"))
        assertTrue(from.platforms("N/A").isEmpty())
    }

    @Test fun stationSearchNormalizesCodesAndKeepsTheFirstValidSuggestionPerCode() {
        val stations = repository.parseStations(JSONArray("""[
            {"code":" ndls ","name":" New Delhi "}, {"code":"NDLS","name":"Duplicate"},
            {"code":"A B"}, {"code":""}, {"name":"No code"}, {"station_code":"DLI","station_name":"Delhi Jn"}
        ]"""))
        assertEquals(listOf(from, TrainStation("DLI", "Delhi Jn")), stations)
    }

    @Test fun routeKeepsActualNearbyStationsAndDerivesTheOriginDateFromTheBoardingDay() {
        val payload = JSONObject("""{
            "date":"2027-01-01","trains":[{
                "number":"01234","name":"Special","runs_today":true,
                "dep_time":"23:45","arr_time":"16:15","duration":"16:30","distance_km":1432.5,
                "from_stop":{"stn_code":"DLI","stn_name":"Delhi Jn","day_num":2,"platform":"1;3"},
                "to_stop":{"stn_code":"SDAH","stn_name":"Sealdah","day_num":3,"platform":5}
            }]
        }""")
        val result = repository.parseBetweenStations(payload, from, to, boardingDate).single()
        assertEquals(TrainSearchResult("01234", "Special"), result.train)
        assertEquals(TrainStation("DLI", "Delhi Jn"), result.from)
        assertEquals(TrainStation("SDAH", "Sealdah"), result.to)
        assertEquals("1;3", result.fromPlatform)
        assertEquals("5", result.toPlatform)
        assertEquals("23:45", result.departureTime)
        assertEquals("16:15", result.arrivalTime)
        assertEquals("16:30", result.duration)
        assertEquals(1432.5, result.distanceKm!!, 0.001)
        assertEquals(true, result.runsOnDate)
        assertEquals(boardingDate, result.boardingDate)
        assertEquals(LocalDate.of(2026, 12, 31), result.originDate)
        assertEquals(2, result.arrivalDay)
    }

    @Test fun routeDeduplicatesByTrainAndStopPairAndKeepsNonRunningTrainsDistinctFromUnknown() {
        val payload = JSONObject("""{"trains":[
            {"number":"12345","runs_today":false,"from_stop":{"stn_code":"NDLS","day_num":1},"to_stop":{"stn_code":"HWH","day_num":1}},
            {"number":"12345","from_stop":{"stn_code":"NDLS"},"to_stop":{"stn_code":"HWH"}},
            {"number":"12345","from_stop":{"stn_code":"DLI"},"to_stop":{"stn_code":"HWH"}},
            {"number":"12345","from_stop":{"stn_code":"DLI"},"to_stop":{"stn_code":"DLI"}},
            {"number":"1234"}
        ]}""")
        val routes = repository.parseBetweenStations(payload, from, to, boardingDate)
        assertEquals(listOf("NDLS", "DLI"), routes.map { it.from.code })
        assertEquals(false, routes.first().runsOnDate)
        assertEquals(boardingDate, routes.first().originDate)
        assertEquals(1, routes.first().arrivalDay)
        assertNull(routes.last().runsOnDate)
        assertNull(routes.last().originDate)
    }

    @Test fun malformedNearbyStationsNeverBecomeTheRequestedPair() {
        val payload = JSONObject("""{"trains":[
            {"number":"12345","from_stop":{"stn_code":"?"},"to_stop":{"stn_code":"HWH"}},
            {"number":"12346","from_stop":{"stn_code":"NDLS"}},
            {"number":"12347","runs_today":"unknown","from_stop":{"stn_code":"DLI"},"to_stop":{"stn_code":"HWH"}},
            {"number":"12348","runs_today":1,"from_stop":{"stn_code":"NDLS"},"to_stop":{"stn_code":"HWH"}}
        ]}""")
        val results = repository.parseBetweenStations(payload, from, to, boardingDate)
        assertEquals(listOf("12347", "12348"), results.map { it.train.number })
        assertEquals(listOf(null, true), results.map { it.runsOnDate })
    }

    @Test fun invalidRouteFieldsDoNotInventADepartureDateTimesOrPlatforms() {
        val payload = JSONObject("""{"trains":[{
            "number":"12345","dep_time":"24:00","arr_time":"18:60","distance_km":-1,
            "from_stop":{"stn_code":"NDLS","day_num":0,"platform":0},
            "to_stop":{"stn_code":"HWH","day_num":2,"platform":"NA"}
        }]}""")
        val result = repository.parseBetweenStations(payload, from, to, boardingDate).single()
        assertNull(result.originDate)
        assertNull(result.arrivalDay)
        assertNull(result.departureTime)
        assertNull(result.arrivalTime)
        assertNull(result.distanceKm)
        assertNull(result.fromPlatform)
        assertNull(result.toPlatform)
    }

    @Test fun emptyRoutesAreDifferentFromMissingTrainsOrAnInvalidOrMismatchedBoardingDate() {
        val empty = JSONObject("""{"date":"2027-01-01","trains":[]}""")
        assertTrue(repository.parseBetweenStations(empty, from, to, boardingDate).isEmpty())
        assertThrows(TrainRequestException::class.java) {
            repository.parseBetweenStations(JSONObject(), from, to, boardingDate)
        }
        listOf("2026-12-31", "2027-02-29").forEach { date ->
            assertThrows(TrainRequestException::class.java) {
                repository.parseBetweenStations(empty.put("date", date), from, to, boardingDate)
            }
        }
    }

    @Test fun documentedSearchShapeUsesTrainNumberAsTheObjectKey() {
        val results = repository.parseSearch(JSONArray("""[{"12957":"Swarna Jayanti Rajdhani Express"},{"01234":"Special train"}]"""))
        assertEquals("12957", results[0].number)
        assertEquals("Swarna Jayanti Rajdhani Express", results[0].name)
        assertEquals("01234", results[1].number)
    }

    @Test fun documentedScheduleShapeKeepsStationNamesTimesPlatformsAndCoordinates() {
        val timetable = repository.parseTimetable(JSONObject(scheduleFixture), train, originDate)
        assertEquals("Coromandel Express", timetable.train.name)
        assertEquals(2, timetable.stops.size)
        val origin = timetable.stops.first()
        assertEquals("HWH", origin.code)
        assertEquals("Howrah Jn", origin.name)
        assertNull(origin.arrival.scheduled)
        assertEquals(Instant.parse("2026-12-25T09:40:00Z"), origin.departure.scheduled)
        assertEquals("21", origin.platform)
        assertEquals(22.58382, origin.coordinates!!.latitude, 0.00001)
        assertEquals(88.34221, origin.coordinates!!.longitude, 0.00001)
        assertEquals("1;3", timetable.stops.last().platform)
        assertFalse(origin.departure.reported)
    }

    @Test fun documentedStatusShapeReadsActualEventsUpdateAndOriginDate() {
        val report = repository.parseReport(JSONObject(reportFixture), train, originDate, checkedAt)
        assertEquals("end", report.status)
        assertEquals("MAS", report.currentStation)
        assertEquals(10, report.delayMinutes)
        assertEquals(Instant.parse("2026-12-26T11:40:00Z"), report.updatedAt)
        assertEquals(13.0850613, report.coordinates!!.latitude, 0.0000001)
        assertTrue(report.estimated)
        assertEquals(2, report.stops.size)
        assertTrue(report.stops[0].departure.reported)
        assertEquals(Instant.ofEpochSecond(1798191600), report.stops[0].departure.expected)
        assertEquals(Instant.ofEpochSecond(1798192800), report.stops[1].arrival.scheduled)
    }

    @Test fun futureOrEtaEventsCannotBecomeReportedBecauseTheyUseActualFieldNames() {
        val root = JSONObject(reportFixture)
        val stop = root.getJSONArray("days_schedule").getJSONObject(0)
        stop.put("actual_departure_tm", checkedAt.plusSeconds(600).epochSecond)
        val future = repository.parseReport(root, train, originDate, checkedAt)
        assertFalse(future.stops.first().departure.reported)
        stop.put("actual_departure_tm", 1798191600)
        stop.put("eta", true)
        val estimate = repository.parseReport(root, train, originDate, checkedAt)
        assertFalse(estimate.stops.first().departure.reported)
    }

    @Test fun missingOrFutureReportTimestampDoesNotConfirmEvents() {
        val root = JSONObject(reportFixture)
        root.remove("lastUpdateIsoDate")
        val missing = repository.parseReport(root, train, originDate, checkedAt)
        assertNull(missing.updatedAt)
        assertFalse(missing.stops.first().departure.reported)
        root.put("lastUpdateIsoDate", checkedAt.plusSeconds(121).toString())
        assertNull(repository.parseReport(root, train, originDate, checkedAt).updatedAt)
    }

    @Test fun wrongRunDateAndWrongTrainAreRejectedInsteadOfMixingJourneys() {
        val wrongDate = JSONObject(reportFixture).put("start_date", "24-12-2026")
        val dateFailure = runCatching { repository.parseReport(wrongDate, train, originDate, checkedAt) }.exceptionOrNull()
        assertTrue(dateFailure is TrainRequestException)
        assertTrue(dateFailure!!.message!!.contains("different departure date"))
        val wrongTrain = JSONObject(scheduleFixture).put("train_number", "12842")
        assertTrue(runCatching { repository.parseTimetable(wrongTrain, train, originDate) }.exceptionOrNull() is TrainRequestException)
    }

    @Test fun malformedProviderDateAndIncompleteScheduleHaveExplicitErrors() {
        val malformedDate = JSONObject(reportFixture).put("start_date", "31-02-2026")
        assertTrue(runCatching { repository.parseReport(malformedDate, train, originDate, checkedAt) }.exceptionOrNull() is TrainRequestException)
        val incomplete = JSONObject(scheduleFixture).put("stations", JSONArray())
        assertNotNull(runCatching { repository.parseTimetable(incomplete, train, originDate) }.exceptionOrNull())
    }

    @Test fun missingRootCoordinatesUseOnlyTheUnambiguousCurrentStationAsAnEstimate() {
        val root = JSONObject(reportFixture).put("eta", false).put("curStn", "SRC")
        root.remove("lat")
        root.remove("lng")
        val report = repository.parseReport(root, train, originDate, checkedAt)
        assertEquals(report.stops.last().coordinates, report.coordinates)
        assertTrue(report.estimated)
        root.put("curStn", "UNKNOWN")
        assertNull(repository.parseReport(root, train, originDate, checkedAt).coordinates)
        root.put("curStn", "SRC")
        root.getJSONArray("days_schedule").put(root.getJSONArray("days_schedule").getJSONObject(1))
        assertNull(repository.parseReport(root, train, originDate, checkedAt).coordinates)
    }

    @Test fun explicitTrainNumberAliasCannotLoadAnotherTrainsTimetable() {
        val root = JSONObject(scheduleFixture)
        root.remove("train_number")
        root.put("number", "12842")
        assertThrows(TrainRequestException::class.java) {
            repository.parseTimetable(root, train, originDate)
        }
    }

    @Test fun skippedAndNonStoppingCallsDoNotBecomeConfirmedScheduledHalts() {
        val root = JSONObject(reportFixture)
        root.getJSONArray("days_schedule").getJSONObject(0).put("cancelled", true)
        root.getJSONArray("days_schedule").getJSONObject(1).put("stops", false)
        val report = repository.parseReport(root, train, originDate, checkedAt)
        assertEquals(1, report.stops.size)
        assertTrue(report.stops.first().cancelled)
        assertFalse(report.stops.first().departure.reported)
        assertNull(report.stops.first().platform)
    }

    private val scheduleFixture = """
        {
          "train_number":"12841","train_name":"Coromandel Express",
          "from_stn":"HWH","to_stn":"MAS","running_days":"1111111",
          "stations":[
            {"code":"HWH","name":"Howrah Jn","arr_time":"","dep_time":"15:10","halt_min":0,"distance_km":0,"day":1,"platform":"21","lat":22.58382,"lng":88.34221,"type":0,"is_stop":true},
            {"code":"SRC","name":"Santragachi Jn","arr_time":"15:30","dep_time":"15:32","halt_min":2,"distance_km":7,"day":1,"platform":"1;3","lat":22.58306,"lng":88.28392,"type":0,"non_stop_count":5,"is_stop":true}
          ]
        }
    """.trimIndent()

    private val reportFixture = """
        {
          "curStn":"MAS","delay":10,"departed":true,"departedCurStn":false,
          "destination_station":"MAS","source_station":"HWH","distance":1661,
          "eta":true,"lastUpdateIsoDate":"2026-12-26T17:10:00+05:30",
          "lastUpdated":"26 Dec 2026 17:10","lat":13.0850613,"lng":80.2751563,
          "running status":"end","running_status":"end","start_date":"25-12-2026",
          "train_name":"COROMANDAL EXP","train_type":"SUF",
          "days_schedule":[
            {"actual_arrival_tm":1798191600,"actual_departure_tm":1798191600,"delay_in_arrival":0,"delay_in_departure":0,"departed":true,"distance":0.0915,"lat":22.584190656088463,"lng":88.3414374137156,"platform":"21","sch_arrival_tm":1798191600,"sch_departure_tm":1798191600,"station_code":"HWH","stops":true},
            {"actual_arrival_tm":1798193117,"actual_departure_tm":1798193370,"delay_in_arrival":5,"delay_in_departure":7,"departed":true,"distance":7.2722,"lat":22.58379454546496,"lng":88.2858721270095,"platform":"3","sch_arrival_tm":1798192800,"sch_departure_tm":1798192920,"station_code":"SRC","stops":true}
          ]
        }
    """.trimIndent()
}
