package app.somnia.sleep.tracking

import org.junit.Assert.*
import org.junit.Test

class JournalTransferTest {
    private val now = 1_700_000_000_000L
    private fun row(a: Long, b: Long) = PortableRecord(SleepInterval(a,b), ManualSource.MANUAL,false)
    private fun entry(r: PortableRecord) = JournalEntry("id",r.interval,r.source,r.incomplete)
    @Test fun duplicatesSkipWithoutReplacingLocalMetadata() {
        val a = row(100,200)
        val b = row(200,300)
        val result = planImport(listOf(a,a,b),listOf(entry(a)),now)
        assertEquals(listOf(b),result.additions)
        assertEquals(2,result.duplicates)
    }
    @Test fun overlappingBackupRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            planImport(listOf(row(100,200),row(150,250)),emptyList(),now)
        }
    }
    @Test fun overlappingLocalHistoryRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            planImport(listOf(row(100,200)),listOf(entry(row(150,250))),now)
        }
    }
    @Test fun futureAndInvalidRecordsRejected() {
        for (r in listOf(row(200,100),row(now,now+1),row(0,100),row(100,200).copy(incomplete=true))) {
            assertThrows(IllegalArgumentException::class.java) { planImport(listOf(r),emptyList(),now) }
        }
    }
    @Test fun csvUsesUtcAndExplicitSource() {
        val csv = journalCsv(listOf(entry(row(1000,61000))))
        assertTrue(csv.contains("1970-01-01T00:00:01Z,1970-01-01T00:01:01Z,60,MANUAL,false"))
    }
}
