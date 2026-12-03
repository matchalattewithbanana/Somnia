package app.somnia.sleep.tracking

import java.time.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class SleepStatisticsTest {
    private val utc = ZoneId.of("UTC")
    private val day = LocalDate.parse("2026-12-03")
    private val hour = 3600000L
    private fun ms(value: String, zone: ZoneId = utc) = LocalDateTime.parse(value).atZone(zone).toInstant().toEpochMilli()
    private val now = ms("2026-12-03T20:00")
    private fun entry(a: Long, b: Long) = JournalEntry("$a:$b", SleepInterval(a,b), null)
    private fun report(rows: List<JournalEntry>) = calculateSleepStatistics(rows, day, utc, 7, 480, now)

    @Test fun calendarTotalsSplitAtMidnightAndDeduplicate() {
        val row = entry(ms("2026-12-02T23:00"), ms("2026-12-03T07:00"))
        val result = report(listOf(row,row))
        assertEquals(listOf(hour, 7 * hour), result.days.takeLast(2).map { it.millis })
        assertEquals(8 * hour, result.totalMillis)
        assertEquals(4 * hour, result.averageRecordedDayMillis!!)
        assertEquals(2, result.recordedDays)
    }
    @Test fun missingDaysAndFutureRecordsAreNotZeroSleepMeasurements() {
        val result = report(listOf(entry(now, now + hour)))
        assertNull(result.averageRecordedDayMillis)
        assertEquals(0, result.recordedDays)
        assertEquals(0L, result.totalMillis)
    }
    @Test fun daylightSavingUsesActualElapsedTime() {
        val zone = ZoneId.of("America/New_York")
        for ((date, hours) in listOf("2026-03-08" to 7L, "2026-11-01" to 9L)) {
            val d = LocalDate.parse(date)
            val start = d.atStartOfDay(zone).toInstant().toEpochMilli()
            val end = d.atTime(8,0).atZone(zone).toInstant().toEpochMilli()
            assertEquals(hours * hour, calculateSleepStatistics(listOf(entry(start,end)),d,zone,1,480,end).totalMillis)
        }
    }
    @Test fun typicalTimeWrapsAroundMidnightAndRequiresFiveRecords() {
        val nights = (0..5).map { i ->
            val d = day.minusDays(i.toLong())
            val wake = d.atTime(8,0).atZone(utc).toInstant().toEpochMilli()
            entry(wake - 8 * hour + if (i % 2 == 0) -600000 else 600000, wake)
        }
        assertEquals(LocalTime.MIDNIGHT, report(nights).pattern.typicalBedtime)
        assertEquals(LocalTime.of(8,0), report(nights).pattern.typicalWakeTime)
        assertNull(report(nights.take(4)).pattern.typicalWakeTime)
        assertEquals(0, report(nights.map { it.copy(incomplete = true) }).pattern.nights)
    }
    @Test fun randomizedIntervalUnionMatchesMinuteCoverage() {
        val shift = day.minusDays(2).atStartOfDay(utc).toInstant().toEpochMilli()
        repeat(300) { seed ->
            val random = Random(seed)
            val rows = List(30) {
                val start = random.nextInt(0, 2880)
                val end = (start + random.nextInt(1, 240)).coerceAtMost(2880)
                entry(shift + start * 60000L, shift + end * 60000L)
            }
            val coverage = BooleanArray(2880)
            for (row in rows) for (m in ((row.interval.start-shift)/60000).toInt() until ((row.interval.end-shift)/60000).toInt()) coverage[m] = true
            val result = report(rows)
            assertEquals(coverage.count { it } * 60000L, result.totalMillis)
            assertEquals(result, report(rows.shuffled(random)))
        }
    }
}
