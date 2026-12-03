package app.somnia.sleep.tracking

import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream

object JournalBackupCodec {
    fun encode(entries: List<JournalEntry>): String {
        require(entries.size <= MAX_BACKUP_RECORDS) { "Journal exceeds backup record limit." }
        val rows = JSONArray()
        entries.sortedBy { it.interval.start }.forEach {
            rows.put(JSONObject().put("start_ms", it.interval.start).put("end_ms", it.interval.end)
                .put("source", it.source?.name ?: "PROVIDER").put("incomplete", it.incomplete))
        }
        return JSONObject().put("format", "somnia-journal").put("version", 1).put("records", rows).toString()
    }

    fun decode(input: InputStream): List<PortableRecord> {
        val buffer = ByteArray(8192)
        val bytes = java.io.ByteArrayOutputStream()
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            if (count == 0) continue
            require(bytes.size() + count <= MAX_BACKUP_BYTES) { "Backup exceeds 8 MiB." }
            bytes.write(buffer, 0, count)
        }
        val parser = org.json.JSONTokener(bytes.toString("UTF-8"))
        val root = parser.nextValue() as? JSONObject ?: error("Invalid backup.")
        require(parser.nextClean() == '\u0000') { "Unexpected trailing data." }
        require(root.opt("format") == "somnia-journal" && root.opt("version") == 1) {
            "Unsupported Somnia backup format."
        }
        val rows = root.getJSONArray("records")
        require(rows.length() <= MAX_BACKUP_RECORDS) { "Too many records." }
        return (0 until rows.length()).map { index ->
            val row = rows.getJSONObject(index)
            fun long(key: String): Long = when (val value = row.get(key)) {
                is Int -> value.toLong()
                is Long -> value
                else -> throw IllegalArgumentException("Invalid timestamp.")
            }
            val source = row.get("source") as? String ?: error("Invalid source.")
            val incomplete = row.get("incomplete") as? Boolean ?: error("Invalid quality.")
            PortableRecord(SleepInterval(long("start_ms"), long("end_ms")),
                if (source == "PROVIDER") null else ManualSource.valueOf(source), incomplete)
        }
    }
}
