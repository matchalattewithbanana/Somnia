package app.somnia.sleep.tracking

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.work.*
import com.google.android.gms.location.ActivityRecognition
import com.google.android.gms.location.SleepSegmentRequest
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit

enum class TrackingPhase { OFF, PENDING, REGISTERED, NEEDS_PERMISSION, ERROR }
data class TrackingState(val enabled: Boolean, val phase: TrackingPhase)

object SleepTracking {
    const val ACTION = "app.somnia.sleep.SLEEP_EVENT"
    private const val WORK = "somnia.subscription.recovery"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val providerMutex = Mutex()
    private val intentMutex = Mutex()
    private val mutableState = MutableStateFlow(TrackingState(false, TrackingPhase.OFF))
    val state = mutableState.asStateFlow()
    private fun prefs(context: Context) = context.getSharedPreferences("tracking", Context.MODE_PRIVATE)
    fun permitted(context: Context) = context.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED
    fun acceptsEvents(context: Context) = prefs(context).getBoolean("enabled", false) && permitted(context)
    private fun callback(context: Context) = PendingIntent.getBroadcast(
        context, 1, Intent(context, SleepReceiver::class.java).setAction(ACTION),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
    )

    fun refresh(context: Context) {
        val app = context.applicationContext
        scope.launch {
            intentMutex.withLock {
                val p = prefs(app)
                val desired = p.getBoolean("enabled", false)
                if (desired && !permitted(app)) mutableState.value = TrackingState(true, TrackingPhase.NEEDS_PERMISSION)
                else if ((desired && mutableState.value.phase != TrackingPhase.REGISTERED) || p.getBoolean("cleanup", false)) {
                    mutableState.value = TrackingState(desired, TrackingPhase.PENDING)
                    schedule(app, ExistingWorkPolicy.KEEP)
                } else if (!desired) mutableState.value = TrackingState(false, TrackingPhase.OFF)
            }
        }
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        val app = context.applicationContext
        scope.launch {
            intentMutex.withLock {
                val saved = withContext(Dispatchers.IO) {
                    prefs(app).edit().putBoolean("enabled", enabled).putBoolean("cleanup", !enabled).commit()
                }
                if (!saved) {
                    mutableState.value = TrackingState(prefs(app).getBoolean("enabled", false), TrackingPhase.ERROR)
                    return@withLock
                }
                mutableState.value = TrackingState(enabled, TrackingPhase.PENDING)
                schedule(app, ExistingWorkPolicy.APPEND_OR_REPLACE)
            }
        }
    }

    fun recover(context: Context): Operation? {
        val p = prefs(context)
        return if (p.getBoolean("enabled", false) || p.getBoolean("cleanup", false))
            schedule(context, ExistingWorkPolicy.KEEP) else null
    }

    private fun schedule(context: Context, policy: ExistingWorkPolicy): Operation {
        val request = OneTimeWorkRequestBuilder<SubscriptionWorker>()
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build()
        return WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(WORK, policy, request)
    }

    // A canceled worker waiter cannot release the mutex while a provider task is pending.
    suspend fun reconcile(context: Context): Boolean = scope.async {
        providerMutex.withLock {
            val app = context.applicationContext
            val p = prefs(app)
            val enabled = p.getBoolean("enabled", false)
            if (enabled && !permitted(app)) {
                mutableState.value = TrackingState(true, TrackingPhase.NEEDS_PERMISSION)
                return@withLock true
            }
            mutableState.value = TrackingState(enabled, TrackingPhase.PENDING)
            try {
                val client = ActivityRecognition.getClient(app)
                if (enabled) client.requestSleepSegmentUpdates(callback(app), SleepSegmentRequest.getDefaultSleepSegmentRequest()).await()
                else {
                    client.removeSleepSegmentUpdates(callback(app)).await()
                }
                intentMutex.withLock {
                    // A user can opt out while the external operation is pending.
                    // A queued worker reconciles any newer intent.
                    if (p.getBoolean("enabled", false) == enabled) {
                        if (!enabled) check(withContext(Dispatchers.IO) { p.edit().putBoolean("cleanup", false).commit() })
                        mutableState.value = TrackingState(enabled, if (enabled) TrackingPhase.REGISTERED else TrackingPhase.OFF)
                    }
                }
                true
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) {
                intentMutex.withLock {
                    if (p.getBoolean("enabled", false) != enabled) true
                    else {
                        mutableState.value = TrackingState(enabled, TrackingPhase.ERROR)
                        false
                    }
                }
            }
        }
    }.await()
}

class SubscriptionWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result =
        if (SleepTracking.reconcile(applicationContext)) Result.success()
        else if (runAttemptCount < 5) Result.retry() else Result.success()
}
