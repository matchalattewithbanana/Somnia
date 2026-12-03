package app.somnia.sleep.tracking

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class SleepStore(context: Context) : SQLiteOpenHelper(context.applicationContext, "somnia.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE sessions (start_ms INTEGER NOT NULL, end_ms INTEGER NOT NULL, incomplete INTEGER NOT NULL, PRIMARY KEY(start_ms,end_ms), CHECK(end_ms > start_ms))")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        error("Missing migration from $oldVersion to $newVersion")
    }
    fun record(session: SleepSession) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val overlap = db.rawQuery("SELECT 1 FROM sessions WHERE start_ms < ? AND end_ms > ? AND NOT (start_ms = ? AND end_ms = ?) LIMIT 1",
                arrayOf(session.end.toString(), session.start.toString(), session.start.toString(), session.end.toString())).use { it.moveToFirst() }
            if (!overlap) {
                val values = ContentValues().apply {
                    put("start_ms", session.start)
                    put("end_ms", session.end)
                    put("incomplete", if (session.incomplete) 1 else 0)
                }
                db.insertWithOnConflict("sessions", null, values, SQLiteDatabase.CONFLICT_IGNORE)
                if (!session.incomplete) db.execSQL("UPDATE sessions SET incomplete=0 WHERE start_ms=? AND end_ms=?", arrayOf(session.start,session.end))
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }
    fun recent(): List<SleepSession> = readableDatabase.rawQuery(
        "SELECT start_ms,end_ms,incomplete FROM sessions ORDER BY end_ms DESC LIMIT 100", null
    ).use { cursor ->
        buildList {
            while (cursor.moveToNext()) add(SleepSession(cursor.getLong(0), cursor.getLong(1), cursor.getInt(2) != 0))
        }
    }
}
