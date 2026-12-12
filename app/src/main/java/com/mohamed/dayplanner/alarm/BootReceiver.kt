package com.mohamed.dayplanner.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.mohamed.dayplanner.data.AppDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Alarms do not survive a reboot, so after BOOT_COMPLETED (and after the
 * app is updated) every not-done, future item is re-scheduled.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) return
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val items = AppDatabase.get(appContext).dayItemDao().getAll()
                val now = System.currentTimeMillis()
                for (item in items) {
                    if (!item.isDone && item.startAtMillis > now) {
                        AlarmScheduler.schedule(appContext, item)
                    }
                }
            } catch (_: Exception) {
                // Never crash the boot receiver; the next app launch reschedules.
            } finally {
                pendingResult.finish()
            }
        }
    }
}
