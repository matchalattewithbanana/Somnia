package app.somnia.sleep.tracking

data class SleepSession(val start: Long, val end: Long, val incomplete: Boolean) {
    val durationMillis: Long get() = end - start
    companion object {
        fun from(start: Long, end: Long, incomplete: Boolean, now: Long): SleepSession? {
            if (start <= 0 || end <= start || end > now) return null
            if (end - start > 48L * 60 * 60 * 1000) return null
            return SleepSession(start, end, incomplete)
        }
    }
}
