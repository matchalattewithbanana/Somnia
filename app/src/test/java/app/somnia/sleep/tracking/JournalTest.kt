package app.somnia.sleep.tracking

import org.junit.Assert.*
import org.junit.Test

class JournalTest {
    private val original = SleepSession(100, 200, false)
    @Test fun manualCorrectionWinsWithoutDoubleCounting() {
        val edited = ManualSession("manual-id", SleepInterval(110, 180), ManualSource.CORRECTED)
        val result = projectJournal(listOf(original, original.copy(end = 220)), emptyList(), listOf(edited), listOf(SleepInterval(100, 200)))
        assertEquals(listOf(JournalEntry("manual-id", edited.interval, ManualSource.CORRECTED)), result.entries)
    }
    @Test fun replayedAndRevisedDeletedEstimatesStayHidden() {
        val result = projectJournal(listOf(original, original.copy(start = 90), original.copy(end = 220)), emptyList(), emptyList(), listOf(SleepInterval(100, 200)))
        assertTrue(result.entries.isEmpty())
    }
    @Test fun adjacentSleepRemainsVisible() {
        val next = SleepSession(200, 300, false)
        val result = projectJournal(listOf(original, next), emptyList(), emptyList(), listOf(SleepInterval(100, 200)))
        assertEquals(SleepInterval(200, 300), result.entries.single().interval)
    }
    @Test fun manuallyRestoredSleepRemainsVisible() {
        val restored = ManualSession("restored", SleepInterval(100, 200), ManualSource.MANUAL)
        val result = projectJournal(listOf(original), emptyList(), listOf(restored), listOf(restored.interval))
        assertEquals("restored", result.entries.single().id)
    }
    @Test fun dismissedCandidateStaysHiddenAfterReplay() {
        val base = 1_700_000_000_000L
        val samples = (0..5).map { ConfidenceSample(base + it * 600_000L, if (it < 4) 90 else 20) }
        val candidate = inferSleepCandidates(samples).single()
        assertTrue(projectJournal(emptyList(), samples.reversed() + samples, emptyList(), listOf(candidate.interval())).candidates.isEmpty())
        val accepted = ManualSession("accepted", candidate.interval(), ManualSource.ACCEPTED)
        val result = projectJournal(emptyList(), samples, listOf(accepted), emptyList())
        assertTrue(result.candidates.isEmpty())
        assertEquals(ManualSource.ACCEPTED, result.entries.single().source)
    }
}
