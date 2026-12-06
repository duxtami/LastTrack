package LasTrack.duxtami.app.core.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordingFixFilterTest {
    @Test fun rejectsStaleInaccurateAndInvalidFixes() {
        val filter = RecordingFixFilter()
        val fix = RecordingFix(28.6, 77.2, 5f, 20_000_000_000L)
        assertFalse(filter.accept(fix, 31_000_000_000L))
        assertFalse(filter.accept(fix.copy(accuracyMeters = 100f), 20_000_000_000L))
        assertFalse(filter.accept(fix.copy(latitude = Double.NaN), 20_000_000_000L))
        assertTrue(filter.accept(fix, 20_000_000_000L))
    }

    @Test fun rejectsDuplicateFixesStationaryDriftAndTeleportation() {
        val filter = RecordingFixFilter()
        val fix = RecordingFix(28.6, 77.2, 10f, 20_000_000_000L)
        assertTrue(filter.accept(fix, fix.elapsedRealtimeNanos))
        assertFalse(filter.accept(fix, fix.elapsedRealtimeNanos))
        val drift = fix.copy(latitude = 28.60001, elapsedRealtimeNanos = 21_000_000_000L)
        assertFalse(filter.accept(drift, drift.elapsedRealtimeNanos))
        val jump = fix.copy(latitude = 29.6, elapsedRealtimeNanos = 22_000_000_000L)
        assertFalse(filter.accept(jump, jump.elapsedRealtimeNanos))
    }

    @Test fun acceptsWalkingAndStartsANewSegmentAfterReset() {
        val filter = RecordingFixFilter()
        val first = RecordingFix(28.6, 77.2, 5f, 20_000_000_000L, 1.5f)
        val second = first.copy(latitude = 28.600025, elapsedRealtimeNanos = 22_000_000_000L)
        assertTrue(filter.accept(first, first.elapsedRealtimeNanos))
        assertTrue(filter.accept(second, second.elapsedRealtimeNanos))
        filter.reset()
        val resumed = second.copy(latitude = 29.6, elapsedRealtimeNanos = 23_000_000_000L)
        assertTrue(filter.accept(resumed, resumed.elapsedRealtimeNanos))
    }
}
