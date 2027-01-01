package LasTrack.duxtami.app.ui.trains

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class TrainModelsTest {
    @Test fun trainNumbersKeepLeadingZeroesAndRejectNonAsciiOrMalformedNumbers() {
        assertEquals("01234", trainNumber(" 01234 "))
        assertNull(trainNumber("1234"))
        assertNull(trainNumber("123456"))
        assertNull(trainNumber("12A45"))
        assertNull(trainNumber("１２３４５"))
    }

    @Test fun platformPlaceholdersAreUnknownButMultipleOrLetteredPlatformsSurvive() {
        listOf(null, "", "  ", " 0 ", "-", "Null", "na").forEach { assertNull(trainPlatform(it)) }
        assertEquals("1;3", trainPlatform(" 1;3 "))
        assertEquals("2A", trainPlatform("2A"))
    }

    @Test fun originDateIsStrictAndDoesNotNormalizeInvalidCalendarDates() {
        assertEquals(LocalDate.of(2028, 2, 29), trainOriginDate("2028-02-29"))
        assertNull(trainOriginDate("2027-02-29"))
        assertNull(trainOriginDate("2027-04-31"))
        assertNull(trainOriginDate("2027-1-01"))
        assertNull(trainOriginDate("2027-01-01T00:00:00Z"))
        assertNull(trainOriginDate("today"))
    }

    @Test fun providerDepartureDateSupportsDocumentedFormatsWithoutChangingTheRun() {
        val originDate = LocalDate.of(2026, 12, 31)
        assertEquals(originDate, trainProviderOriginDate("31-12-2026"))
        assertEquals(originDate, trainProviderOriginDate("2026-12-31"))
        assertNull(trainProviderOriginDate("31-02-2026"))
        assertNull(trainProviderOriginDate("01/01/2027"))
    }

    @Test fun overnightStopsStayAttachedToTheOriginDateAcrossNewYear() {
        val originDate = LocalDate.of(2026, 12, 31)
        val departure = trainScheduledTime(originDate, 1, "23:50")
        val arrival = trainScheduledTime(originDate, 2, "00:20")
        assertEquals(Instant.parse("2026-12-31T18:20:00Z"), departure)
        assertEquals(Instant.parse("2026-12-31T18:50:00Z"), arrival)
        assertEquals("00:20 · 1 Jan", trainTimeText(arrival, originDate))
        assertEquals("23:50", trainTimeText(departure, originDate))
    }

    @Test fun scheduleRejectsInvalidTimesAndDoesNotInventMissingEvents() {
        val originDate = LocalDate.of(2027, 1, 1)
        assertNull(trainScheduledTime(originDate, 0, "12:00"))
        assertNull(trainScheduledTime(originDate, 1, "24:00"))
        assertNull(trainScheduledTime(originDate, 1, "12:60"))
        assertNull(trainScheduledTime(originDate, 1, ""))
        assertNull(trainScheduledTime(originDate, 1, null))
        assertEquals("—", trainTimeText(null, originDate))
    }

    @Test fun reportedTimeNeedsAnActualPastEventAndValidSourceUpdate() {
        val now = Instant.parse("2027-01-01T10:00:00Z")
        val event = now.minusSeconds(300)
        val updated = now.minusSeconds(60)
        assertTrue(trainTimeIsReported(event, true, false, updated, now))
        assertFalse(trainTimeIsReported(event, false, false, updated, now))
        assertFalse(trainTimeIsReported(event, true, true, updated, now))
        assertFalse(trainTimeIsReported(event, true, false, null, now))
        assertFalse(trainTimeIsReported(now.plusSeconds(60), true, false, updated, now))
        assertFalse(trainTimeIsReported(event, true, false, event.minusSeconds(121), now))
    }

    @Test fun epochSecondsAndMillisecondsAgreeAndInvalidValuesRemainUnknown() {
        val expected = Instant.parse("2027-01-01T00:00:00Z")
        assertEquals(expected, trainEpoch("1798761600"))
        assertEquals(expected, trainEpoch("1798761600000"))
        assertNull(trainEpoch("NaN"))
        assertNull(trainEpoch("Infinity"))
        assertNull(trainEpoch("-1"))
        assertNull(trainEpoch(null))
    }

    @Test fun blockedHttp200IsNotTreatedAsJsonOrAsAWorkingProvider() {
        assertTrue(trainResponseError(200, "  Have a nice day! Please contact us.")!!.contains("authorize"))
        assertTrue(trainResponseError(429, "{}")!!.contains("Wait a minute"))
        assertTrue(trainResponseError(503, "unavailable")!!.contains("503"))
        assertNotNull(trainResponseError(200, "<html>Temporary error</html>"))
        assertNotNull(trainResponseError(200, ""))
        assertNull(trainResponseError(200, "{\"stations\":[]}"))
        assertNull(trainResponseError(200, "[]"))
    }
}
