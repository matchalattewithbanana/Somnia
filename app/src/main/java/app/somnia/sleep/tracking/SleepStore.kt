package app.somnia.sleep.tracking

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.Dispatchers
import java.util.UUID

// Keep every distinct segment as evidence, not as a canonical projection.
@Entity(tableName = "sessions", primaryKeys = ["start_ms", "end_ms"],
    indices = [Index(value = ["end_ms"])])
data class SegmentRow(
    @ColumnInfo(name = "start_ms") val start: Long,
    @ColumnInfo(name = "end_ms") val end: Long,
    val incomplete: Boolean
)
@Entity(tableName = "samples", primaryKeys = ["timestamp", "confidence", "motion", "light"])
data class SampleRow(val timestamp: Long, val confidence: Int, val motion: Int, val light: Int)
@Entity(tableName = "diagnostics")
data class DeliveryRow(@PrimaryKey val id: Int = 1, val received: Long,
    val lastNotDetected: Long?, val lastInvalid: Long?)

@Entity(tableName = "manual_sessions", indices = [Index(value = ["end"])])
data class ManualRow(@PrimaryKey val id: String, val start: Long, val end: Long, val source: String) {
    fun domain() = ManualSession(id, SleepInterval(start, end), ManualSource.valueOf(source))
}
@Entity(tableName = "suppressed_intervals", primaryKeys = ["start", "end"])
data class SuppressedRow(val start: Long, val end: Long)

@Entity(tableName = "phone_intervals", primaryKeys = ["start", "end"])
data class PhoneIntervalRow(val start: Long, val end: Long)

@Entity(tableName = "history_boundary")
data class HistoryBoundary(@PrimaryKey val id: Int = 1, val cutoff: Long)

@Dao
interface SleepDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSegment(row: SegmentRow)
    @Query("UPDATE sessions SET incomplete=0 WHERE start_ms=:start AND end_ms=:end")
    suspend fun markComplete(start: Long, end: Long)
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSamples(rows: List<SampleRow>)
    @Query("DELETE FROM samples WHERE timestamp < :cutoff")
    suspend fun pruneSamples(cutoff: Long)
    @Query("SELECT * FROM diagnostics WHERE id=1")
    fun delivery(): Flow<DeliveryRow?>
    @Query("SELECT * FROM diagnostics WHERE id=1")
    suspend fun readDelivery(): DeliveryRow?
    @Upsert
    suspend fun writeDelivery(row: DeliveryRow)
    @Query("SELECT * FROM samples ORDER BY timestamp ASC")
    suspend fun samples(): List<SampleRow>
    @Query("SELECT * FROM sessions ORDER BY end_ms DESC")
    suspend fun readSegments(): List<SegmentRow>
    @Query("SELECT * FROM manual_sessions")
    suspend fun manualRows(): List<ManualRow>
    @Query("SELECT * FROM suppressed_intervals")
    suspend fun suppressedRows(): List<SuppressedRow>
    @Upsert
    suspend fun saveManual(row: ManualRow)
    @Query("DELETE FROM manual_sessions WHERE id=:id")
    suspend fun deleteManual(id: String)
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun suppress(row: SuppressedRow)
    @Query("SELECT * FROM phone_intervals ORDER BY start ASC")
    suspend fun phoneIntervals(): List<PhoneIntervalRow>
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPhoneIntervals(rows: List<PhoneIntervalRow>)
    @Query("DELETE FROM phone_intervals WHERE start >= :from")
    suspend fun replacePhoneWindow(from: Long)
    @Query("DELETE FROM phone_intervals WHERE end < :cutoff")
    suspend fun prunePhoneIntervals(cutoff: Long)
    @Query("SELECT cutoff FROM history_boundary WHERE id=1")
    suspend fun historyCutoff(): Long?
    @Upsert
    suspend fun setHistoryBoundary(row: HistoryBoundary)
    @Query("DELETE FROM sessions")
    suspend fun clearSegments()
    @Query("DELETE FROM samples")
    suspend fun clearSamples()
    @Query("DELETE FROM diagnostics")
    suspend fun clearDiagnostics()
    @Query("DELETE FROM manual_sessions")
    suspend fun clearManual()
    @Query("DELETE FROM suppressed_intervals")
    suspend fun clearSuppressed()
    @Query("DELETE FROM phone_intervals")
    suspend fun clearPhone()
}
@Database(entities = [SegmentRow::class, SampleRow::class, DeliveryRow::class, ManualRow::class, SuppressedRow::class, PhoneIntervalRow::class, HistoryBoundary::class],
    version = 5, exportSchema = true)
abstract class SomniaDatabase : RoomDatabase() {
    abstract fun sleepDao(): SleepDao
    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS index_sessions_end_ms ON sessions(end_ms)")
                db.execSQL("CREATE TABLE IF NOT EXISTS samples (timestamp INTEGER NOT NULL, confidence INTEGER NOT NULL, motion INTEGER NOT NULL, light INTEGER NOT NULL, PRIMARY KEY(timestamp,confidence,motion,light))")
                db.execSQL("CREATE TABLE IF NOT EXISTS diagnostics (id INTEGER NOT NULL PRIMARY KEY, received INTEGER NOT NULL, lastNotDetected INTEGER, lastInvalid INTEGER)")
            }
        }
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS manual_sessions (id TEXT NOT NULL PRIMARY KEY, start INTEGER NOT NULL, end INTEGER NOT NULL, source TEXT NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_manual_sessions_end ON manual_sessions(end)")
                db.execSQL("CREATE TABLE IF NOT EXISTS suppressed_intervals (start INTEGER NOT NULL, end INTEGER NOT NULL, PRIMARY KEY(start,end))")
            }
        }
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS phone_intervals (start INTEGER NOT NULL, end INTEGER NOT NULL, PRIMARY KEY(start,end))")
            }
        }
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS history_boundary (id INTEGER NOT NULL PRIMARY KEY, cutoff INTEGER NOT NULL)")
            }
        }
        @Volatile private var instance: SomniaDatabase? = null
        fun get(context: Context): SomniaDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, SomniaDatabase::class.java, "somnia.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5).build().also { instance = it }
        }
    }
}
data class SleepBatch(val segments: List<SleepSession>, val samples: List<SampleRow>,
    val notDetected: Boolean, val invalid: Boolean, val received: Long)

class SleepStore(private val db: SomniaDatabase) {
    constructor(context: Context) : this(SomniaDatabase.get(context))
    private val dao = db.sleepDao()
    // Read all inputs in one transaction so a user action cannot appear half applied.
    val journal: Flow<JournalSnapshot> = db.invalidationTracker
        .createFlow("sessions", "samples", "manual_sessions", "suppressed_intervals", "phone_intervals")
        .map { db.withTransaction { readJournal() } }.flowOn(Dispatchers.Default)

    private suspend fun readJournal(): JournalSnapshot = projectJournal(
        dao.readSegments().map { SleepSession(it.start, it.end, it.incomplete) },
        dao.samples().map { ConfidenceSample(it.timestamp, it.confidence) },
        dao.manualRows().map { it.domain() },
        dao.suppressedRows().map { SleepInterval(it.start, it.end) },
        dao.phoneIntervals().map { SleepCandidate(it.start, it.end, 0, CandidateSource.PHONE_INACTIVITY) }
    )

    /** User decisions are durable, atomic, and checked against current evidence. */
    suspend fun apply(command: JournalCommand) = db.withTransaction {
        val snapshot = readJournal()
        suspend fun suppress(interval: SleepInterval) {
            dao.suppress(SuppressedRow(interval.start, interval.end))
        }
        suspend fun save(interval: SleepInterval, source: ManualSource, existingId: String? = null) {
            require(SleepSession.from(interval.start, interval.end, false, System.currentTimeMillis()) != null) {
                "Choose a valid past interval of at most 48 hours."
            }
            require(snapshot.entries.none { it.source != null && it.id != existingId && it.interval.overlaps(interval) }) {
                "This overlaps another user-entered record."
            }
            dao.saveManual(ManualRow(existingId ?: UUID.randomUUID().toString(), interval.start, interval.end, source.name))
        }
        fun current(entry: JournalEntry) {
            require(snapshot.entries.contains(entry)) { "This record changed. Open it again." }
        }
        fun currentCandidate(candidate: SleepCandidate) {
            require(snapshot.candidates.contains(candidate)) { "This estimate changed. Review the latest evidence." }
        }
        when (command) {
            is JournalCommand.Add -> save(command.interval, ManualSource.MANUAL)
            is JournalCommand.Edit -> {
                current(command.entry)
                val id = command.entry.id.takeIf { command.entry.source != null }
                save(command.interval, ManualSource.CORRECTED, id)
                suppress(command.entry.interval)
            }
            is JournalCommand.Delete -> {
                current(command.entry)
                suppress(command.entry.interval)
                if (command.entry.source != null) dao.deleteManual(command.entry.id)
            }
            is JournalCommand.Accept -> {
                currentCandidate(command.candidate)
                save(command.candidate.interval(), ManualSource.ACCEPTED)
            }
            is JournalCommand.Dismiss -> {
                currentCandidate(command.candidate)
                suppress(command.candidate.interval())
            }
        }
    }
    suspend fun exportJournal(): List<JournalEntry> = db.withTransaction { readJournal().entries }

    suspend fun importJournal(records: List<PortableRecord>): ImportPlan = db.withTransaction {
        val before = readJournal()
        val plan = planImport(records, before.entries, System.currentTimeMillis())
        for (record in plan.additions) {
            val (start, end) = record.interval
            if (record.source == null) {
                dao.insertSegment(SegmentRow(start, end, record.incomplete))
                if (!record.incomplete) dao.markComplete(start, end)
            } else {
                dao.saveManual(ManualRow(UUID.randomUUID().toString(), start, end, record.source.name))
            }
        }
        // Never silently displace a local record or restore an estimate hidden
        // by a previous user decision. Throwing rolls the entire import back.
        val after = readJournal().entries
        val afterIntervals = after.map { it.interval }.toSet()
        require(before.entries.all { it.interval in afterIntervals } &&
            plan.additions.all { it.interval in afterIntervals }) {
            "Import conflicts with retained evidence or a previous removal. No changes saved."
        }
        plan
    }

    suspend fun clearHistory() = db.withTransaction {
        val cutoff = maxOf(System.currentTimeMillis(), dao.historyCutoff() ?: 0)
        dao.setHistoryBoundary(HistoryBoundary(cutoff = cutoff))
        dao.clearSegments()
        dao.clearSamples()
        dao.clearDiagnostics()
        dao.clearManual()
        dao.clearSuppressed()
        dao.clearPhone()
    }

    suspend fun replacePhoneEvidence(from: Long, now: Long, candidates: List<SleepCandidate>) = db.withTransaction {
        val cutoff = dao.historyCutoff() ?: 0
        if (now <= cutoff) return@withTransaction
        val lower = maxOf(from, cutoff)
        dao.replacePhoneWindow(lower)
        dao.insertPhoneIntervals(candidates.filter { it.start >= lower && it.end <= now }
            .map { PhoneIntervalRow(it.start, it.end) })
        dao.prunePhoneIntervals(now - SAMPLE_RETENTION_MS)
    }
    val delivery = dao.delivery()
    suspend fun ingest(batch: SleepBatch) = db.withTransaction {
        val boundary = dao.historyCutoff() ?: 0
        if (batch.received <= boundary) return@withTransaction
        for (s in batch.segments.filter { it.start >= boundary }) {
            dao.insertSegment(SegmentRow(s.start, s.end, s.incomplete))
            if (!s.incomplete) dao.markComplete(s.start, s.end)
        }
        val cutoff = maxOf(boundary, batch.received - SAMPLE_RETENTION_MS)
        dao.insertSamples(batch.samples.filter { it.timestamp >= cutoff })
        dao.pruneSamples(cutoff)
        val previous = dao.readDelivery()
        dao.writeDelivery(DeliveryRow(received = maxOf(batch.received, previous?.received ?: 0),
            lastNotDetected = if (batch.notDetected) maxOf(batch.received, previous?.lastNotDetected ?: 0) else previous?.lastNotDetected,
            lastInvalid = if (batch.invalid) maxOf(batch.received, previous?.lastInvalid ?: 0) else previous?.lastInvalid))
    }
    companion object { const val SAMPLE_RETENTION_MS = 30L * 24 * 60 * 60 * 1000 }
}
