package app.somnia.sleep.tracking

import org.junit.Assert.*
import org.junit.Test

class PhoneInactivityTest {
    private val base = 1_700_000_000_000L
    private fun event(minutes: Int, kind: PhoneEventKind) = PhoneEvent(base + minutes * 60_000L, kind)
    private val off = event(0, PhoneEventKind.SCREEN_OFF)
    private val on = event(480, PhoneEventKind.SCREEN_ON)
    @Test fun closedIntervalOnly() {
        assertTrue(phoneInactivityCandidates(listOf(off)).isEmpty())
        assertTrue(phoneInactivityCandidates(listOf(on)).isEmpty())
        val candidate = phoneInactivityCandidates(listOf(off, on)).single()
        assertEquals(8 * 3600000L, candidate.durationMillis)
        assertEquals(CandidateSource.PHONE_INACTIVITY, candidate.source)
    }
    @Test fun shutdownAndConflictingTransitionsBreakInterval() {
        assertTrue(phoneInactivityCandidates(listOf(off, event(120, PhoneEventKind.RESET), on)).isEmpty())
        assertTrue(phoneInactivityCandidates(listOf(off, event(0, PhoneEventKind.SCREEN_ON), on)).isEmpty())
    }
    @Test fun shortAndImplausiblyLongInactivityIgnored() {
        assertTrue(phoneInactivityCandidates(listOf(off, event(59, PhoneEventKind.SCREEN_ON))).isEmpty())
        assertTrue(phoneInactivityCandidates(listOf(off, event(961, PhoneEventKind.SCREEN_ON))).isEmpty())
    }
    @Test fun duplicateAndUnorderedEventsAreStable() {
        val expected = phoneInactivityCandidates(listOf(off,on))
        repeat(100) {
            assertEquals(expected, phoneInactivityCandidates(listOf(off,on,off,on).shuffled(kotlin.random.Random(it))))
        }
    }
    @Test fun phoneSuggestionsDoNotCountAndProviderTakesPriority() {
        val candidate = phoneInactivityCandidates(listOf(off,on)).single()
        val pending = projectJournal(emptyList(), emptyList(), emptyList(), emptyList(), listOf(candidate))
        assertTrue(pending.entries.isEmpty())
        assertEquals(listOf(candidate), pending.candidates)
        val segment = SleepSession(candidate.start, candidate.end, false)
        assertTrue(projectJournal(listOf(segment), emptyList(), emptyList(), emptyList(), listOf(candidate)).candidates.isEmpty())
        assertTrue(projectJournal(emptyList(), emptyList(), emptyList(), listOf(candidate.interval()), listOf(candidate)).candidates.isEmpty())
    }
}
