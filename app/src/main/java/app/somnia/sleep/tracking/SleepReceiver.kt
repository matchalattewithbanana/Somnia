package app.somnia.sleep.tracking

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.google.android.gms.location.SleepClassifyEvent
import com.google.android.gms.location.SleepSegmentEvent
import java.util.concurrent.Executors

class SleepReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != SleepTracking.ACTION) return
        val app = context.applicationContext
        if (!SleepTracking.prefs(app).getBoolean("enabled", false) || !SleepTracking.permitted(app)) return
        val pending = goAsync()
        executor.execute {
            try {
                if (!SleepTracking.prefs(app).getBoolean("enabled", false) || !SleepTracking.permitted(app)) return@execute
                val now = System.currentTimeMillis()
                val prefs = SleepTracking.prefs(app)
                val events = SleepSegmentEvent.extractEvents(intent)
                SleepStore(app).use { store ->
                    for (event in events) {
                        if (event.status != SleepSegmentEvent.STATUS_SUCCESSFUL && event.status != SleepSegmentEvent.STATUS_MISSING_DATA) continue
                        SleepSession.from(event.startTimeMillis, event.endTimeMillis,
                            event.status == SleepSegmentEvent.STATUS_MISSING_DATA, now)?.let(store::record)
                    }
                }
                val latest = SleepClassifyEvent.extractEvents(intent).filter { it.timestampMillis in 1..now }.maxByOrNull { it.timestampMillis }
                val edit = prefs.edit().putLong("last_delivery", now)
                if (latest != null && latest.timestampMillis >= prefs.getLong("last_sample", 0)) {
                    edit.putLong("last_sample", latest.timestampMillis).putInt("confidence", latest.confidence)
                }
                edit.apply()
            } finally { pending.finish() }
        }
    }
    companion object { private val executor = Executors.newSingleThreadExecutor() }
}
