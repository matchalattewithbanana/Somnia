package app.somnia.sleep.tracking

import org.junit.Assert.*
import org.junit.Test

class SleepSessionTest {
    @Test fun durationUsesActualMilliseconds() {
        val session = SleepSession.from(1000, 28801000, false, 30000000)!!
        assertEquals(8L * 60 * 60 * 1000, session.durationMillis)
    }
    @Test fun rejectsInvalidBoundaries() {
        assertNull(SleepSession.from(0, 100, false, 100))
        assertNull(SleepSession.from(100, 100, false, 100))
        assertNull(SleepSession.from(200, 100, false, 300))
        assertNull(SleepSession.from(100, 301, false, 300))
    }
    @Test fun retainsMissingDataFlag() {
        assertTrue(SleepSession.from(100, 200, true, 300)!!.incomplete)
    }
    @Test fun rejectsImplausibleDuration() {
        assertNull(SleepSession.from(1, 49L * 3600000, false, 50L * 3600000))
    }
}
