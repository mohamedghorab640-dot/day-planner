package com.mohamed.dayplanner.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat

/**
 * Fired by AlarmManager at the exact trigger time, even in Doze / sleep.
 *
 * Two things happen here:
 * 1. A high-priority notification with a full-screen intent is posted.
 *    On a locked phone this is what wakes the screen and opens
 *    AlarmActivity over the lock screen.
 * 2. The foreground service is started, which actually plays the tone
 *    and speaks the item name in Arabic, repeating every 10 seconds.
 */
class AlarmReceiver : BroadcastReceiver() {

    companion object {
        const val CHANNEL_ID = "day_planner_alarm_channel"

        fun createChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE)
                as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) != null) return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "منبهات جدول اليوم",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "قناة منبهات المواعيد والحاجات اللي في جدول اليوم"
                setBypassDnd(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            nm.createNotificationChannel(channel)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        val itemId = intent.getLongExtra(AlarmScheduler.EXTRA_ITEM_ID, -1L)
        if (itemId == -1L) return
        val title = intent.getStringExtra(AlarmScheduler.EXTRA_TITLE) ?: ""
        val notes = intent.getStringExtra(AlarmScheduler.EXTRA_NOTES) ?: ""
        val isPre = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_PRE, false)
        val preMin = intent.getIntExtra(AlarmScheduler.EXTRA_PRE_MIN, 0)
        val isSnooze = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_SNOOZE, false)

        createChannel(context)

        val alarmIntent = Intent(context, AlarmActivity::class.java).apply {
            putExtra(AlarmScheduler.EXTRA_ITEM_ID, itemId)
            putExtra(AlarmScheduler.EXTRA_TITLE, title)
            putExtra(AlarmScheduler.EXTRA_NOTES, notes)
            putExtra(AlarmScheduler.EXTRA_IS_PRE, isPre)
            putExtra(AlarmScheduler.EXTRA_PRE_MIN, preMin)
            putExtra(AlarmScheduler.EXTRA_IS_SNOOZE, isSnooze)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val notifId = AlarmScheduler.notificationId(itemId, isPre)
        val fullScreenPending = PendingIntent.getActivity(
            context,
            notifId,
            alarmIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(if (isPre) "تذكير مبكر" else "حان وقت الميعاد")
            .setContentText(title.ifBlank { "اضغط لعرض الميعاد" })
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setFullScreenIntent(fullScreenPending, true)
            .setAutoCancel(true)
            .build()

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE)
            as NotificationManager
        nm.notify(notifId, notification)

        // Start the foreground service that rings + speaks.
        val serviceIntent = Intent(context, AlarmService::class.java).apply {
            putExtra(AlarmScheduler.EXTRA_ITEM_ID, itemId)
            putExtra(AlarmScheduler.EXTRA_TITLE, title)
            putExtra(AlarmScheduler.EXTRA_NOTES, notes)
            putExtra(AlarmScheduler.EXTRA_IS_PRE, isPre)
            putExtra(AlarmScheduler.EXTRA_PRE_MIN, preMin)
            putExtra(AlarmScheduler.EXTRA_IS_SNOOZE, isSnooze)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(serviceIntent)
        } else {
            context.startService(serviceIntent)
        }
    }
}
