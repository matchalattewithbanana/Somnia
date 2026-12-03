package app.somnia.sleep.tracking

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process
import androidx.work.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

data class PhoneTrackingState(val enabled: Boolean, val permitted: Boolean, val lastScan: Long)

object PhoneTracking {
    private const val PERIODIC = "somnia.phone.periodic"
    private const val IMMEDIATE = "somnia.phone.scan"
    private const val WINDOW = 48L * 60 * 60 * 1000
    private val mutex = Mutex()
    private fun prefs(context: Context) = context.getSharedPreferences("phone_tracking", Context.MODE_PRIVATE)
    private fun permitted(context: Context): Boolean {
        val ops = context.getSystemService(AppOpsManager::class.java)
        return ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(), context.packageName) == AppOpsManager.MODE_ALLOWED
    }
    fun state(context: Context): PhoneTrackingState {
        val p = prefs(context)
        return PhoneTrackingState(p.getLong("since", 0) > 0, permitted(context), p.getLong("scan", 0))
    }
    suspend fun setEnabled(context: Context, enabled: Boolean) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val p = prefs(context)
            if (enabled && p.getLong("since", 0) == 0L) {
                check(p.edit().putLong("since", System.currentTimeMillis()).commit())
            } else if (!enabled) {
                check(p.edit().remove("since").remove("scan").commit())
                val work = WorkManager.getInstance(context)
                work.cancelUniqueWork(PERIODIC)
                work.cancelUniqueWork(IMMEDIATE)
            }
            if (enabled && permitted(context)) schedule(context)
        }
    }
    fun refresh(context: Context) {
        val current = state(context)
        if (current.enabled && current.permitted) schedule(context)
    }
    private fun schedule(context: Context) {
        val work = WorkManager.getInstance(context)
        work.enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<PhoneScanWorker>(30, TimeUnit.MINUTES).build())
        work.enqueueUniqueWork(IMMEDIATE, ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<PhoneScanWorker>().build())
    }
    suspend fun scan(context: Context): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            val p = prefs(context)
            val since = p.getLong("since", 0)
            if (since <= 0 || !permitted(context)) return@withLock true
            val now = System.currentTimeMillis()
            val from = maxOf(since, now - WINDOW)
            if (from >= now) return@withLock true
            val manager = context.getSystemService(UsageStatsManager::class.java)
            val events = manager.queryEvents(from, now) ?: return@withLock false
            val evidence = mutableListOf<PhoneEvent>()
            val event = UsageEvents.Event()
            while (events.hasNextEvent()) {
                if (!events.getNextEvent(event)) break
                val kind = when (event.eventType) {
                    UsageEvents.Event.SCREEN_NON_INTERACTIVE -> PhoneEventKind.SCREEN_OFF
                    UsageEvents.Event.SCREEN_INTERACTIVE -> PhoneEventKind.SCREEN_ON
                    UsageEvents.Event.DEVICE_SHUTDOWN, UsageEvents.Event.DEVICE_STARTUP -> PhoneEventKind.RESET
                    else -> continue
                }
                if (event.timeStamp in from until now) evidence.add(PhoneEvent(event.timeStamp, kind))
            }
            if (!permitted(context)) return@withLock true
            // An empty OS result cannot establish coverage; preserve existing evidence.
            if (evidence.isNotEmpty()) SleepStore(context).replacePhoneEvidence(from, now, phoneInactivityCandidates(evidence))
            p.edit().putLong("scan", now).apply()
            true
        }
    }
}

class PhoneScanWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        if (PhoneTracking.scan(applicationContext)) Result.success()
        else if (runAttemptCount < 3) Result.retry() else Result.failure()
    } catch (e: kotlinx.coroutines.CancellationException) { throw e }
    catch (_: Exception) { if (runAttemptCount < 3) Result.retry() else Result.failure() }
}
