package app.somnia.sleep.tracking

enum class PhoneEventKind { SCREEN_OFF, SCREEN_ON, RESET }
data class PhoneEvent(val timestamp: Long, val kind: PhoneEventKind)

/**
 * Closed screen-off intervals only. Never extrapolate to the present or
 * across a known shutdown/startup. These are review suggestions, not sleep.
 */
fun phoneInactivityCandidates(events: List<PhoneEvent>): List<SleepCandidate> {
    val result = mutableListOf<SleepCandidate>()
    var off: Long? = null
    for ((time, group) in events.filter { it.timestamp > 0 }.groupBy { it.timestamp }.toSortedMap()) {
        val kinds = group.map { it.kind }.toSet()
        if (kinds.size != 1 || PhoneEventKind.RESET in kinds) {
            off = null
            continue
        }
        when (kinds.single()) {
            PhoneEventKind.SCREEN_OFF -> off = off ?: time
            PhoneEventKind.SCREEN_ON -> {
                val start = off
                if (start != null && time - start in 60 * 60_000L..16 * 60 * 60_000L) {
                    result.add(SleepCandidate(start, time, 0, CandidateSource.PHONE_INACTIVITY))
                }
                off = null
            }
            PhoneEventKind.RESET -> off = null
        }
    }
    return result
}
