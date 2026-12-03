package app.somnia.sleep.tracking

import org.junit.Assert.*
import org.junit.Test

class SleepInferenceTest {
    private val base = 1_700_000_000_000L
    private fun sample(min: Int, confidence: Int = 90) = ConfidenceSample(base + min * 60_000L, confidence)
    private val closed = listOf(sample(0), sample(10), sample(20), sample(30), sample(40, 20), sample(50, 20))

    @Test fun closedShortEpisode() {
        val candidate = inferSleepCandidates(closed).single()
        assertEquals(base, candidate.start)
        assertEquals(base + 40 * 60_000L, candidate.end)
        assertTrue(candidate.shortEpisode)
        assertEquals(4, candidate.highSamples)
    }
    @Test fun noInferenceFromOpenOrSparseEvidence() {
        assertTrue(inferSleepCandidates(closed.take(4)).isEmpty())
        assertTrue(inferSleepCandidates(listOf(sample(0), sample(60), sample(70,20), sample(80,20))).isEmpty())
    }
    @Test fun onsetRequiresConsecutiveHighSamples() {
        assertTrue(inferSleepCandidates(listOf(sample(0), sample(10), sample(20,50),
            sample(30), sample(40), sample(50,20), sample(60,20))).isEmpty())
    }
    @Test fun conflictingSameInstantCannotInflateConfidence() {
        assertTrue(inferSleepCandidates(closed + sample(20,10)).isEmpty())
        assertEquals(inferSleepCandidates(closed), inferSleepCandidates((closed + closed).reversed()))
    }
    @Test fun briefAwakeningDoesNotCloseEpisode() {
        val evidence = closed.take(4) + listOf(sample(40,20), sample(50), sample(60,20), sample(70,20))
        assertEquals(base + 60 * 60_000L, inferSleepCandidates(evidence).single().end)
    }
    @Test fun missingIntervalIsNotSleep() {
        val evidence = closed.take(4) + listOf(sample(90,20), sample(100,20))
        assertTrue(inferSleepCandidates(evidence).isEmpty())
    }
    @Test fun wakeConfirmationMayArriveAfterLastHighGap() {
        val evidence = closed.take(4) + listOf(sample(50,20), sample(60,20))
        assertEquals(base + 50 * 60_000L, inferSleepCandidates(evidence).single().end)
    }
    @Test fun providerEvidenceSuppressesAnyOverlappingCandidate() {
        val candidates = inferSleepCandidates(closed)
        assertTrue(uncoveredCandidates(candidates, listOf(SleepSession(base+1, base+2, true))).isEmpty())
        assertEquals(candidates, uncoveredCandidates(candidates, listOf(SleepSession(base-1000,base,false))))
    }
    @Test fun shuffledReplayIsDeterministic() {
        val expected = inferSleepCandidates(closed)
        repeat(100) { seed ->
            assertEquals(expected, inferSleepCandidates((closed + closed).shuffled(kotlin.random.Random(seed))))
        }
    }
}
