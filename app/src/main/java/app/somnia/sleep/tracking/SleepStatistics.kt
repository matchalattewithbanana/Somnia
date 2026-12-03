package app.somnia.sleep.tracking

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.*

data class DailySleep(val date: LocalDate, val millis: Long, val goalMillis: Long) {
    val hasRecords get() = millis > 0
    val goalMet get() = millis >= goalMillis
}

data class SleepPattern(val nights: Int, val typicalBedtime: LocalTime?, val typicalWakeTime: LocalTime?)

data class SleepStatistics(
    val days: List<DailySleep>,
    val totalMillis: Long,
    val averageRecordedDayMillis: Long?,
    val recordedDays: Int,
    val goalDays: Int,
    val pattern: SleepPattern
)

/**
 * The current local zone defines reporting days. Time is measured using epoch
 * milliseconds; DST changes do not create or remove sleep. Missing days are
 * not evidence of zero sleep. Only recorded journal entries are considered.
 */
fun calculateSleepStatistics(entries: List<JournalEntry>, today: LocalDate, zone: ZoneId,
    dayCount: Int, goalMinutes: Int, now: Long): SleepStatistics {
    require(dayCount in 1..366 && goalMinutes in 1..1440)
    val first = today.minusDays(dayCount.toLong() - 1)
    val goal = goalMinutes * 60_000L
    val valid = entries.filter { it.interval.start > 0 && it.interval.end > it.interval.start && it.interval.end <= now }
    val intervals = mergeIntervals(valid.map { it.interval })
    val days = (0 until dayCount).map { offset ->
        val date = first.plusDays(offset.toLong())
        val start = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = minOf(now, date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli())
        val duration = intervals.sumOf { maxOf(0, minOf(it.end, end) - maxOf(it.start, start)) }
        DailySleep(date, duration, goal)
    }
    val recorded = days.count { it.hasRecords }
    val total = days.sumOf { it.millis }
    // Use the longest qualifying record per wake date. An arbitrary daytime
    // nap must not pull the typical bedtime earlier.
    val main = valid.asSequence().filter { it.durationMillis >= 3 * 3_600_000L && !it.incomplete }
        .groupBy { Instant.ofEpochMilli(it.interval.end).atZone(zone).toLocalDate() }
        .filterKeys { !it.isBefore(first) && !it.isAfter(today) }.values
        .map { records -> records.sortedWith(compareByDescending<JournalEntry> { it.durationMillis }
            .thenBy { it.interval.start }.thenBy { it.id }).first() }
    val pattern = SleepPattern(main.size,
        if (main.size >= 5) typicalTime(main.map { it.interval.start }, zone) else null,
        if (main.size >= 5) typicalTime(main.map { it.interval.end }, zone) else null)
    return SleepStatistics(days, total, if (recorded == 0) null else total / recorded,
        recorded, days.count { it.goalMet }, pattern)
}

private fun mergeIntervals(input: List<SleepInterval>): List<SleepInterval> {
    val result = mutableListOf<SleepInterval>()
    for (interval in input.sortedBy { it.start }) {
        val last = result.lastOrNull()
        if (last != null && interval.start <= last.end) {
            result[result.lastIndex] = SleepInterval(last.start, maxOf(last.end, interval.end))
        } else result.add(interval)
    }
    return result
}

/** Circular mean avoids averaging 23:50 and 00:10 into noon.
 * Suppress a typical time for widely dispersed schedules.
 */
private fun typicalTime(times: List<Long>, zone: ZoneId): LocalTime? {
    val angles = times.map { Instant.ofEpochMilli(it).atZone(zone).toLocalTime().toSecondOfDay() * 2 * PI / 86_400 }
    val x = angles.map { cos(it) }.average()
    val y = angles.map { sin(it) }.average()
    if (hypot(x, y) < 0.6) return null
    val minute = ((atan2(y, x) * 1440 / (2 * PI)).roundToInt() + 1440) % 1440
    return LocalTime.of(minute / 60, minute % 60)
}
