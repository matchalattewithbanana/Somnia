package app.somnia.sleep.tracking

import java.time.Instant

/** Portable journal only; raw observations and device permissions are not portable. */
data class PortableRecord(val interval: SleepInterval, val source: ManualSource?, val incomplete: Boolean)
data class ImportPlan(val additions: List<PortableRecord>, val duplicates: Int)

const val MAX_BACKUP_RECORDS = 20_000
const val MAX_BACKUP_BYTES = 8 * 1024 * 1024

fun planImport(records: List<PortableRecord>, existing: List<JournalEntry>, now: Long): ImportPlan {
    require(records.size <= MAX_BACKUP_RECORDS) { "Too many records." }
    require(records.all {
        SleepSession.from(it.interval.start, it.interval.end, it.incomplete, now) != null &&
            (it.source == null || !it.incomplete)
    }) { "Backup contains an invalid sleep record." }
    val unique = records.distinct().sortedBy { it.interval.start }
    require(unique.zipWithNext().none { (a,b) -> a.interval.overlaps(b.interval) }) {
        "Backup contains conflicting records."
    }
    val additions = mutableListOf<PortableRecord>()
    var duplicates = records.size - unique.size
    val ordered = existing.sortedBy { it.interval.start }
    var i = 0
    for (record in unique) {
        while (i < ordered.size && ordered[i].interval.end <= record.interval.start) i++
        val match = ordered.getOrNull(i)
        if (match != null && match.interval == record.interval) {
            // Keep local corrections and source metadata.
            duplicates++
        } else {
            require(match == null || !match.interval.overlaps(record.interval)) {
                "Backup overlaps existing journal records. Nothing was imported."
            }
            additions.add(record)
        }
    }
    return ImportPlan(additions, duplicates)
}

fun journalCsv(entries: List<JournalEntry>): String = buildString {
    append("start_utc,end_utc,duration_seconds,source,incomplete\r\n")
    for (entry in entries.sortedBy { it.interval.start }) {
        append(Instant.ofEpochMilli(entry.interval.start)).append(',')
        append(Instant.ofEpochMilli(entry.interval.end)).append(',')
        append(entry.durationMillis / 1000).append(',')
        append(entry.source?.name ?: "PROVIDER").append(',')
        append(entry.incomplete).append("\r\n")
    }
}
