package app.somnia.sleep.tracking

data class ReconciledHistory(val sessions: List<SleepSession>, val conflictingEstimates: Int)

// Prefer complete evidence, then longer coverage, then earlier boundaries.
// Never merge ambiguous intervals into invented sleep.
fun reconcileSessions(candidates: List<SleepSession>): ReconciledHistory {
    val ranked = candidates.groupBy { it.start to it.end }.values
        .map { duplicates -> duplicates.minBy { if (it.incomplete) 1 else 0 } }
        .sortedWith(compareBy<SleepSession> { it.incomplete }
            .thenByDescending { it.durationMillis }.thenBy { it.start }.thenBy { it.end })
    val selected = java.util.TreeMap<Long, SleepSession>()
    var conflicts = 0
    for (candidate in ranked) {
        val previous = selected.floorEntry(candidate.start)?.value
        val next = selected.ceilingEntry(candidate.start)?.value
        if ((previous != null && previous.end > candidate.start) ||
            (next != null && next.start < candidate.end)) conflicts++
        else selected[candidate.start] = candidate
    }
    return ReconciledHistory(selected.descendingMap().values.toList(), conflicts)
}
