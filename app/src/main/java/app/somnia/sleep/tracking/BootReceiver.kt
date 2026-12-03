package app.somnia.sleep.tracking

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.*

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val pending = goAsync()
        val app = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                withTimeout(8000) {
                    val operation = SleepTracking.recover(app)
                    if (operation != null) runInterruptible { operation.result.get() }
                }
            } catch (e: Exception) { Log.w("Somnia", "Unable to schedule recovery", e) }
            finally { pending.finish() }
        }
    }
}
