package app.somnia.sleep.tracking

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import com.google.android.gms.location.ActivityRecognition
import com.google.android.gms.location.SleepSegmentRequest

object SleepTracking {
    const val ACTION = "app.somnia.sleep.SLEEP_EVENT"
    fun prefs(context: Context) = context.getSharedPreferences("tracking", Context.MODE_PRIVATE)
    fun permitted(context: Context) = context.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED
    private fun callback(context: Context) = PendingIntent.getBroadcast(
        context, 1, Intent(context, SleepReceiver::class.java).setAction(ACTION),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
    )
    fun enable(context: Context, done: (Boolean) -> Unit = {}) {
        val app = context.applicationContext
        if (!permitted(app)) { done(false); return }
        val prefs = prefs(app)
        prefs.edit().putBoolean("enabled", true).putBoolean("registered", false).apply()
        try {
            ActivityRecognition.getClient(app).requestSleepSegmentUpdates(callback(app), SleepSegmentRequest.getDefaultSleepSegmentRequest())
                .addOnCompleteListener {
                    val active = prefs.getBoolean("enabled", false)
                    if (!active && it.isSuccessful) {
                        ActivityRecognition.getClient(app).removeSleepSegmentUpdates(callback(app))
                    }
                    prefs.edit().putBoolean("registered", active && it.isSuccessful).apply()
                    done(active && it.isSuccessful)
                }
        } catch (_: RuntimeException) { done(false) }
    }
    fun disable(context: Context, done: (Boolean) -> Unit) {
        val app = context.applicationContext
        prefs(app).edit().putBoolean("enabled", false).putBoolean("registered", false).apply()
        try {
            ActivityRecognition.getClient(app).removeSleepSegmentUpdates(callback(app))
                .addOnCompleteListener { done(it.isSuccessful) }
        } catch (_: RuntimeException) { done(false) }
    }
}
