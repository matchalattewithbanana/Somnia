package app.somnia.sleep.tracking

data class SleepInterval(val start: Long, val end: Long) {
    fun overlaps(other: SleepInterval) = start < other.end && other.start < end
}
data class ManualSession(val id: String, val interval: SleepInterval, val source: ManualSource)
enum class ManualSource { MANUAL, CORRECTED, ACCEPTED }
data class JournalEntry(val id: String, val interval: SleepInterval, val source: ManualSource?, val incomplete: Boolean = false) {
    val durationMillis get() = interval.end - interval.start
}
data class JournalSnapshot(val entries: List<JournalEntry>, val candidates: List<SleepCandidate>, val conflicts: Int)
private fun SleepSession.interval() = SleepInterval(start, end)
fun SleepCandidate.interval() = SleepInterval(start, end)

fun projectJournal(provider: List<SleepSession>, samples: List<ConfidenceSample>,
    manual: List<ManualSession>, suppressed: List<SleepInterval>,
    phone: List<SleepCandidate> = emptyList()): JournalSnapshot {
    val blockers = suppressed + manual.map { it.interval }
    val visible = provider.filterNot { row -> blockers.any { it.overlaps(row.interval()) } }
    val reconciled = reconcileSessions(visible)
    val entries = reconciled.sessions.map {
        JournalEntry("provider:${it.start}:${it.end}", it.interval(), null, it.incomplete)
    } + manual.map { JournalEntry(it.id, it.interval, it.source) }
    val classified = uncoveredCandidates(inferSleepCandidates(samples), provider)
        .filterNot { candidate -> blockers.any { it.overlaps(candidate.interval()) } }
    val phoneBlockers = blockers + provider.map { it.interval() } + classified.map { it.interval() }
    val fallback = mutableListOf<SleepCandidate>()
    for (candidate in phone.sortedWith(compareBy<SleepCandidate> { it.start }.thenBy { it.end })) {
        if (phoneBlockers.none { it.overlaps(candidate.interval()) } &&
            fallback.none { it.interval().overlaps(candidate.interval()) }) fallback.add(candidate)
    }
    val candidates = classified + fallback
    return JournalSnapshot(entries.sortedByDescending { it.interval.end }, candidates, reconciled.conflictingEstimates)
}

sealed interface JournalCommand {
    data class Add(val interval: SleepInterval) : JournalCommand
    data class Edit(val entry: JournalEntry, val interval: SleepInterval) : JournalCommand
    data class Delete(val entry: JournalEntry) : JournalCommand
    data class Accept(val candidate: SleepCandidate) : JournalCommand
    data class Dismiss(val candidate: SleepCandidate) : JournalCommand
}
