package app.somnia.sleep.tracking

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SleepStoreTest {
    @Test fun repeatedBatchesAreIdempotentAndRetainConflicts() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, SomniaDatabase::class.java).build()
        try {
            val store = SleepStore(db)
            val now = System.currentTimeMillis()
            val old = SleepSession(now - 10000, now - 1000, true)
            val revised = SleepSession(now - 9000, now - 2000, false)
            val sample = SampleRow(now - 1000, 80, 1, 2)
            val batch = SleepBatch(listOf(old, revised), listOf(sample), true, false, now)
            store.ingest(batch)
            store.ingest(batch)
            assertEquals(2, db.sleepDao().readSegments().size)
            assertEquals(listOf(sample), db.sleepDao().samples())
            val journal = store.journal.first()
            assertEquals(SleepInterval(revised.start, revised.end), journal.entries.single().interval)
            assertEquals(1, journal.conflicts)
            assertEquals(now, store.delivery.first()!!.lastNotDetected!!)
        } finally { db.close() }
    }
    @Test fun removalSurvivesReplayedAndRevisedEvidence() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, SomniaDatabase::class.java).build()
        try {
            val store = SleepStore(db)
            val now = System.currentTimeMillis()
            val s = SleepSession(now - 10000, now - 1000, false)
            val batch = SleepBatch(listOf(s), emptyList(), false, false, now)
            store.ingest(batch)
            store.apply(JournalCommand.Delete(store.journal.first().entries.single()))
            store.ingest(batch.copy(segments = listOf(s, s.copy(start = s.start - 500))))
            assertTrue(store.journal.first().entries.isEmpty())
            assertEquals(2, db.sleepDao().readSegments().size)
            store.apply(JournalCommand.Add(SleepInterval(s.start, s.end)))
            val entry = store.journal.first().entries.single()
            store.apply(JournalCommand.Edit(entry, SleepInterval(s.start, s.end - 100)))
            assertEquals(entry.id, store.journal.first().entries.single().id)
        } finally { db.close() }
    }
    @Test fun phoneEvidenceCanBeAcceptedAndDoesNotReappear() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, SomniaDatabase::class.java).build()
        try {
            val store = SleepStore(db)
            val now = System.currentTimeMillis()
            val candidate = SleepCandidate(now - 7200000, now - 3600000, 0, CandidateSource.PHONE_INACTIVITY)
            store.replacePhoneEvidence(now - 10800000, now, listOf(candidate))
            assertEquals(listOf(candidate), store.journal.first().candidates)
            store.apply(JournalCommand.Accept(candidate))
            store.replacePhoneEvidence(now - 10800000, now, listOf(candidate))
            assertTrue(store.journal.first().candidates.isEmpty())
            assertEquals(ManualSource.ACCEPTED, store.journal.first().entries.single().source)
        } finally { db.close() }
    }
    @Test fun resetRejectsOldEvidenceAndAllowsExplicitRestore() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, SomniaDatabase::class.java).build()
        try {
            val store = SleepStore(db)
            val now = System.currentTimeMillis()
            val segment = SleepSession(now - 7200000, now - 3600000, false)
            val sample = SampleRow(now - 1000, 90, 1, 2)
            val batch = SleepBatch(listOf(segment), listOf(sample), false, false, now)
            store.ingest(batch)
            val records = store.exportJournal().map { PortableRecord(it.interval, it.source, it.incomplete) }
            store.clearHistory()
            store.ingest(batch.copy(received = System.currentTimeMillis() + 1))
            store.replacePhoneEvidence(now - 10800000, System.currentTimeMillis() + 1,
                listOf(SleepCandidate(segment.start, segment.end, 0, CandidateSource.PHONE_INACTIVITY)))
            assertTrue(store.exportJournal().isEmpty())
            assertTrue(db.sleepDao().samples().isEmpty())
            assertTrue(db.sleepDao().phoneIntervals().isEmpty())
            assertEquals(1, store.importJournal(records).additions.size)
            assertEquals(1, store.importJournal(records).duplicates)
            assertEquals(records.single().interval, store.exportJournal().single().interval)
        } finally { db.close() }
    }
    @Test fun backupRoundTripAndConflictRollback() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, SomniaDatabase::class.java).build()
        try {
            val store = SleepStore(db)
            val now = System.currentTimeMillis()
            val original = SleepInterval(now - 7200000, now - 3600000)
            store.apply(JournalCommand.Add(original))
            val json = JournalBackupCodec.encode(store.exportJournal())
            val rows = JournalBackupCodec.decode(json.byteInputStream())
            assertEquals(listOf(PortableRecord(original, ManualSource.MANUAL, false)), rows)
            assertEquals(1, store.importJournal(rows).duplicates)
            val newRecord = PortableRecord(SleepInterval(now - 18000000, now - 14400000), ManualSource.MANUAL, false)
            val conflict = PortableRecord(SleepInterval(original.start - 1000, original.end), null, false)
            try {
                store.importJournal(listOf(newRecord, conflict))
                fail("Conflicting import should fail")
            } catch (_: IllegalArgumentException) { }
            assertEquals(original, store.exportJournal().single().interval)
        } finally { db.close() }
    }
    @Test fun migratesExistingSqliteHistoryWithoutDeletion() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "somnia-migration-test.db"
        context.deleteDatabase(name)
        context.openOrCreateDatabase(name, 0, null).use { legacy ->
            legacy.execSQL("CREATE TABLE sessions (start_ms INTEGER NOT NULL, end_ms INTEGER NOT NULL, incomplete INTEGER NOT NULL, PRIMARY KEY(start_ms,end_ms), CHECK(end_ms > start_ms))")
            legacy.execSQL("INSERT INTO sessions VALUES (1000,2000,1)")
            legacy.version = 1
        }
        val db = Room.databaseBuilder(context, SomniaDatabase::class.java, name)
            .addMigrations(SomniaDatabase.MIGRATION_1_2, SomniaDatabase.MIGRATION_2_3, SomniaDatabase.MIGRATION_3_4, SomniaDatabase.MIGRATION_4_5).build()
        try {
            val entry = SleepStore(db).journal.first().entries.single()
            assertEquals(SleepInterval(1000, 2000), entry.interval)
            assertTrue(entry.incomplete)
        } finally { db.close(); context.deleteDatabase(name) }
    }
}
