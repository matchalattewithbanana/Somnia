package app.somnia.sleep.tracking

/** Classification evidence is not a physiological measurement. */
data class ConfidenceSample(val timestamp: Long, val confidence: Int)
enum class CandidateSource { CLASSIFICATION, PHONE_INACTIVITY }
data class SleepCandidate(val start: Long, val end: Long, val highSamples: Int,
    val source: CandidateSource = CandidateSource.CLASSIFICATION) {
    val durationMillis: Long get() = end - start
    val shortEpisode: Boolean get() = durationMillis < 3 * HOUR_MS
}

private const val MINUTE_MS = 60_000L
private const val HOUR_MS = 60 * MINUTE_MS
private const val HIGH = 80
private const val LOW = 30
private const val MIN_SLEEP = 30 * MINUTE_MS
private const val MAX_GAP = 20 * MINUTE_MS
private const val MIN_WAKE = 5 * MINUTE_MS
private const val MAX_EPISODE = 18 * HOUR_MS

/**
 * Replays irregularly spaced evidence in event-time order. Only closed,
 * sufficiently supported episodes are returned; missing data is not sleep.
 * Conflicting samples at the same instant use the lowest confidence.
 */
fun inferSleepCandidates(input: List<ConfidenceSample>): List<SleepCandidate> {
    val samples = input.asSequence()
        .filter { it.timestamp > 0 && it.confidence in 0..100 }
        .groupBy { it.timestamp }.values.map { it.minBy(ConfidenceSample::confidence) }
        .sortedBy(ConfidenceSample::timestamp)
    val result = mutableListOf<SleepCandidate>()
    var run: Episode? = null
    var previous: Long? = null
    for (sample in samples) {
        val t = sample.timestamp
        if (previous?.let { t - it > MAX_GAP } == true) run = null
        previous = t
        val active = run
        if (active == null) {
            if (sample.confidence >= HIGH) run = Episode(t, t)
            continue
        }
        if (t - active.start > MAX_EPISODE || (t - active.lastHigh > MAX_GAP &&
            !(sample.confidence <= LOW && active.firstLow != null && t - active.firstLow!! <= MAX_GAP))) {
            run = if (sample.confidence >= HIGH) Episode(t, t) else null
            continue
        }
        when {
            sample.confidence >= HIGH -> {
                // Initial onset requires consecutive high-confidence evidence.
                active.lastHigh = t
                active.highCount++
                active.firstLow = null
                if (active.highCount >= 3 && t - active.start >= MIN_SLEEP) active.established = true
            }
            !active.established -> run = null
            sample.confidence <= LOW -> {
                if (active.firstLow == null) active.firstLow = t
                else if (t - active.firstLow!! >= MIN_WAKE) {
                    val end = active.firstLow!!
                    result.add(SleepCandidate(active.start, end, active.highCount))
                    run = null
                }
            }
            else -> active.firstLow = null
        }
    }
    return result
}

private class Episode(val start: Long, var lastHigh: Long) {
    var highCount = 1
    var established = false
    var firstLow: Long? = null
}

/** Any provider overlap keeps a candidate out of the review queue. */
fun uncoveredCandidates(candidates: List<SleepCandidate>, provider: List<SleepSession>): List<SleepCandidate> {
    val sorted = provider.sortedBy { it.start }
    var index = 0
    return candidates.sortedBy { it.start }.filter { candidate ->
        while (index < sorted.size && sorted[index].end <= candidate.start) index++
        index >= sorted.size || sorted[index].start >= candidate.end
    }
}
