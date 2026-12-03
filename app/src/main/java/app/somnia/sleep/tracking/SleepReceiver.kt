package app.somnia.sleep.tracking

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.android.gms.location.SleepClassifyEvent
import com.google.android.gms.location.SleepSegmentEvent
import kotlinx.coroutines.*

class SleepReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != SleepTracking.ACTION) return
        val app = context.applicationContext
        if (!SleepTracking.acceptsEvents(app)) return
        val pending = goAsync()
        scope.launch {
            try {
                withTimeout(8_000) {
                    if (!SleepTracking.acceptsEvents(app)) return@withTimeout
                    val now = System.currentTimeMillis()
                    val segments = mutableListOf<SleepSession>()
                    val samples = mutableListOf<SampleRow>()
                    var notDetected = false
                    var invalid = false
                    for (event in SleepSegmentEvent.extractEvents(intent)) {
                        when (event.status) {
                            SleepSegmentEvent.STATUS_NOT_DETECTED -> notDetected = true
                            SleepSegmentEvent.STATUS_SUCCESSFUL, SleepSegmentEvent.STATUS_MISSING_DATA -> {
                                val session = SleepSession.from(event.startTimeMillis, event.endTimeMillis,
                                    event.status == SleepSegmentEvent.STATUS_MISSING_DATA, now)
                                if (session == null) invalid = true else segments.add(session)
                            }
                            else -> invalid = true
                        }
                    }
                    for (event in SleepClassifyEvent.extractEvents(intent)) {
                        if (event.timestampMillis in 1..now && event.confidence in 0..100)
                            samples.add(SampleRow(event.timestampMillis, event.confidence, event.motion, event.light))
                        else invalid = true
                    }
                    if (segments.isEmpty() && samples.isEmpty() && !notDetected && !invalid) return@withTimeout
                    SleepStore(app).ingest(SleepBatch(segments, samples, notDetected, invalid, now))
                }
            } catch (e: TimeoutCancellationException) { Log.w("Somnia", "Sleep ingestion timed out") }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { Log.e("Somnia", "Sleep ingestion failed", e) }
            finally { pending.finish() }
        }
    }
    companion object { private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO) }
}
