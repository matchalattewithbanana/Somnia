package app.somnia.sleep.tracking

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.Dispatchers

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
    @Query("SELECT * FROM sessions ORDER BY end_ms DESC")
    fun segments(): Flow<List<SegmentRow>>
    @Query("SELECT * FROM diagnostics WHERE id=1")
    fun delivery(): Flow<DeliveryRow?>
    @Query("SELECT * FROM diagnostics WHERE id=1")
    suspend fun readDelivery(): DeliveryRow?
    @Upsert
    suspend fun writeDelivery(row: DeliveryRow)
    @Query("SELECT * FROM samples ORDER BY timestamp ASC")
    suspend fun samples(): List<SampleRow>
    @Query("SELECT * FROM samples ORDER BY timestamp ASC")
    fun observeSamples(): Flow<List<SampleRow>>
}
@Database(entities = [SegmentRow::class, SampleRow::class, DeliveryRow::class],
    version = 2, exportSchema = true)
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
        @Volatile private var instance: SomniaDatabase? = null
        fun get(context: Context): SomniaDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, SomniaDatabase::class.java, "somnia.db")
                .addMigrations(MIGRATION_1_2).build().also { instance = it }
        }
    }
}
data class SleepBatch(val segments: List<SleepSession>, val samples: List<SampleRow>,
    val notDetected: Boolean, val invalid: Boolean, val received: Long)

class SleepStore(private val db: SomniaDatabase) {
    constructor(context: Context) : this(SomniaDatabase.get(context))
    private val dao = db.sleepDao()
    val history: Flow<ReconciledHistory> = dao.segments().map { rows ->
        reconcileSessions(rows.map { SleepSession(it.start, it.end, it.incomplete) })
    }
    // Candidates are a separate, disposable review projection, never journal totals.
    val candidates: Flow<List<SleepCandidate>> = combine(dao.observeSamples(), dao.segments()) { samples, segments ->
        uncoveredCandidates(
            inferSleepCandidates(samples.map { ConfidenceSample(it.timestamp, it.confidence) }),
            segments.map { SleepSession(it.start, it.end, it.incomplete) }
        )
    }.flowOn(Dispatchers.Default)
    val delivery = dao.delivery()
    suspend fun ingest(batch: SleepBatch) = db.withTransaction {
        for (s in batch.segments) {
            dao.insertSegment(SegmentRow(s.start, s.end, s.incomplete))
            if (!s.incomplete) dao.markComplete(s.start, s.end)
        }
        val cutoff = batch.received - SAMPLE_RETENTION_MS
        dao.insertSamples(batch.samples.filter { it.timestamp >= cutoff })
        dao.pruneSamples(cutoff)
        val previous = dao.readDelivery()
        dao.writeDelivery(DeliveryRow(received = maxOf(batch.received, previous?.received ?: 0),
            lastNotDetected = if (batch.notDetected) maxOf(batch.received, previous?.lastNotDetected ?: 0) else previous?.lastNotDetected,
            lastInvalid = if (batch.invalid) maxOf(batch.received, previous?.lastInvalid ?: 0) else previous?.lastInvalid))
    }
    companion object { const val SAMPLE_RETENTION_MS = 30L * 24 * 60 * 60 * 1000 }
}
