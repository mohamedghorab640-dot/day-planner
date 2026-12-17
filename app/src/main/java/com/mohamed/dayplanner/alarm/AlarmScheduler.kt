package com.mohamed.dayplanner.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.mohamed.dayplanner.data.DayItem
import com.mohamed.dayplanner.ui.MainActivity

/**
 * Schedules / cancels the exact alarms for one day item.
 *
 * Each item can have up to three alarms, each with its own PendingIntent
 * request code so they never overwrite each other:
 * - main:   at the item's start time ("حان الآن ميعاد ...")
 * - pre:    the optional advance reminder, a few minutes before the start
 * - snooze: 10 minutes after Mohamed taps "غفوة 10 دقايق"
 *
 * Uses AlarmManager.setAlarmClock() — the most reliable API for an alarm
 * that must fire at an exact minute, wake the device from Doze / sleep,
 * and show a full-screen alarm UI over the lock screen.
 *
 * Requires SCHEDULE_EXACT_ALARM (Android 12+). The UI checks
 * AlarmManager.canScheduleExactAlarms() and guides Mohamed to grant it;
 * without it, scheduling is skipped instead of crashing.
 */
object AlarmScheduler {

    const val EXTRA_ITEM_ID = "item_id"
    const val EXTRA_TITLE = "title"
    const val EXTRA_NOTES = "notes"
    const val EXTRA_IS_PRE = "is_pre"
    const val EXTRA_PRE_MIN = "pre_min"
    const val EXTRA_IS_SNOOZE = "is_snooze"

    private const val KIND_MAIN = 1
    private const val KIND_PRE = 2
    private const val KIND_SNOOZE = 3

    fun canScheduleExact(context: Context): Boolean {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            am.canScheduleExactAlarms()
        } else {
            true
        }
    }

    private fun requestCode(itemId: Long, kind: Int): Int =
        ((itemId % 200_000_000L).toInt() * 10) + kind

    fun notificationId(itemId: Long, isPre: Boolean): Int =
        requestCode(itemId, if (isPre) KIND_PRE else KIND_MAIN)

    private fun alarmIntent(
        context: Context,
        item: DayItem,
        kind: Int,
        isPre: Boolean,
        isSnooze: Boolean
    ): Intent {
        return Intent(context, AlarmReceiver::class.java).apply {
            action = "com.mohamed.dayplanner.ALARM"
            // A unique data URI keeps the three alarms of one item distinct.
            data = Uri.parse("dayplanner://alarm/${item.id}/$kind")
            putExtra(EXTRA_ITEM_ID, item.id)
            putExtra(EXTRA_TITLE, item.title)
            putExtra(EXTRA_NOTES, item.notes)
            putExtra(EXTRA_IS_PRE, isPre)
            putExtra(EXTRA_PRE_MIN, item.remindBeforeMinutes)
            putExtra(EXTRA_IS_SNOOZE, isSnooze)
        }
    }

    private fun pendingIntent(
        context: Context,
        item: DayItem,
        kind: Int,
        isPre: Boolean,
        isSnooze: Boolean
    ): PendingIntent {
        return PendingIntent.getBroadcast(
            context,
            requestCode(item.id, kind),
            alarmIntent(context, item, kind, isPre, isSnooze),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun showIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        return PendingIntent.getActivity(
            context,
            900_001,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun scheduleOne(
        context: Context,
        item: DayItem,
        kind: Int,
        triggerAt: Long,
        isPre: Boolean,
        isSnooze: Boolean
    ) {
        if (triggerAt <= System.currentTimeMillis()) return
        if (!canScheduleExact(context)) return
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val info = AlarmManager.AlarmClockInfo(triggerAt, showIntent(context))
        am.setAlarmClock(info, pendingIntent(context, item, kind, isPre, isSnooze))
    }

    /**
     * Schedule the start alarm and the optional advance reminder for
     * [item]. For a repeating item (كل يوم / كل أسبوع) the next future
     * occurrence is scheduled, even when the stored first occurrence is
     * already in the past. When «تنبيه المنبّه» is off, nothing is
     * scheduled at all.
     */
    fun schedule(context: Context, item: DayItem) {
        scheduleAfter(context, item, System.currentTimeMillis())
    }

    /**
     * Like [schedule], but the occurrence must be after [afterMillis].
     * AlarmReceiver calls this right after a repeating alarm fires, so
     * the following occurrence is booked immediately and the repeat
     * continues even if Mohamed just dismisses the alarm screen.
     */
    fun scheduleAfter(context: Context, item: DayItem, afterMillis: Long) {
        if (item.isDone || !item.alarmEnabled) return
        val occurrence = item.nextOccurrenceMillis(afterMillis) ?: return
        scheduleOne(context, item, KIND_MAIN, occurrence, isPre = false, isSnooze = false)
        if (item.remindBeforeMinutes > 0) {
            val advanceAt = occurrence - item.remindBeforeMinutes * 60_000L
            scheduleOne(context, item, KIND_PRE, advanceAt, isPre = true, isSnooze = false)
        }
    }

    /** Cancel every alarm (start, advance, snooze) for one item. */
    fun cancel(context: Context, item: DayItem) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        for (kind in listOf(KIND_MAIN, KIND_PRE, KIND_SNOOZE)) {
            val pi = pendingIntent(
                context,
                item,
                kind,
                isPre = kind == KIND_PRE,
                isSnooze = kind == KIND_SNOOZE
            )
            am.cancel(pi)
            pi.cancel()
        }
    }

    /** Snooze: ring again for the same item [minutes] from now. */
    fun snooze(context: Context, item: DayItem, minutes: Int = 10) {
        val trigger = System.currentTimeMillis() + minutes * 60_000L
        scheduleOne(context, item, KIND_SNOOZE, trigger, isPre = false, isSnooze = true)
    }
}
