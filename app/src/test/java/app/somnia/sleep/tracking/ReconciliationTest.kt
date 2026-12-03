package app.somnia.sleep.tracking

import org.junit.Assert.*
import org.junit.Test

class ReconciliationTest {
    private fun session(start: Long, end: Long, incomplete: Boolean = false) = SleepSession(start, end, incomplete)
    @Test fun completeEvidenceWinsRegardlessOfArrivalOrder() {
        val incomplete = session(1, 100, true)
        val complete = session(10, 90)
        val expected = ReconciledHistory(listOf(complete), 1)
        assertEquals(expected, reconcileSessions(listOf(incomplete, complete)))
        assertEquals(expected, reconcileSessions(listOf(complete, incomplete)))
    }
    @Test fun exactDuplicateUpgradesQualityWithoutConflict() {
        val complete = session(1, 10)
        assertEquals(ReconciledHistory(listOf(complete), 0),
            reconcileSessions(listOf(complete, complete.copy(incomplete = true), complete)))
    }
    @Test fun adjacentIntervalsDoNotOverlap() {
        val a = session(1, 10)
        val b = session(10, 20)
        assertEquals(ReconciledHistory(listOf(b, a), 0), reconcileSessions(listOf(a, b)))
    }
    @Test fun selectedIntervalsNeverDoubleCount() {
        val rows = listOf(session(1, 20), session(2, 30), session(15, 35), session(35, 40))
        val result = reconcileSessions(rows)
        assertEquals(result, reconcileSessions(rows.reversed()))
        assertTrue(result.sessions.zipWithNext().all { (later, earlier) -> earlier.end <= later.start })
    }
}
