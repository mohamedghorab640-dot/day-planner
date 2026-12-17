package com.mohamed.dayplanner.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.Calendar

/**
 * One appointment / task in Mohamed's day schedule.
 *
 * The date is stored as start-of-day millis (midnight) in the device time
 * zone. The start time is stored exactly as he picks it from dropdowns:
 * hour 1..12, minute 0..59, isPm = صباحًا / مساءً. [startAtMillis] is the
 * same start moment as epoch millis, kept for sorting and scheduling.
 */
@Entity(tableName = "day_items")
data class DayItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val notes: String = "",
    /** عادية | مهمة | عاجلة */
    val importance: String = "عادية",
    /** Start-of-day millis for the chosen day/date. Defaults to today. */
    val dateMillis: Long,
    val hour12: Int,
    val minute: Int,
    val isPm: Boolean,
    /** Start moment as epoch millis (kept in sync with the fields above). */
    val startAtMillis: Long,
    /** How long the item takes, in minutes. */
    val durationMinutes: Int = 60,
    /** Minutes to ring before the start time (0 = only at the start itself). */
    val remindBeforeMinutes: Int = 0,
    val isDone: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    // ---- Added in v2.0 («مواعيدي» design). All have defaults so the
    // Room migration can add them to existing rows without losing data. ----
    /** شخصي | شغل | صحة */
    val category: String = "شخصي",
    /** مرة واحدة | كل يوم | كل أسبوع */
    val repeatType: String = "مرة واحدة",
    /** «تنبيه المنبّه» toggle: when false, no alarm is scheduled at all. */
    val alarmEnabled: Boolean = true,
    /** «انطق اسم الموعد» toggle: speak the name while ringing. */
    val speakEnabled: Boolean = true,
    /**
     * Device ringtone chosen from RingtoneManager's picker, as a URI
     * string. "" = not chosen yet (fall back to the old built-in tone),
     * "silent" = صامت (no tone, speech only).
     */
    val ringtoneUri: String = "",
    /** Display name of the chosen device ringtone. */
    val ringtoneName: String = ""
) {
    /** End moment as epoch millis. */
    fun endMillis(): Long = startAtMillis + durationMinutes * 60_000L

    /** Advance-reminder moment, or null when no advance reminder is set. */
    fun advanceMillis(): Long? =
        if (remindBeforeMinutes > 0) startAtMillis - remindBeforeMinutes * 60_000L else null

    /** Sort weight: urgent first when two items start at the same minute. */
    fun importanceRank(): Int = when (importance) {
        "عاجلة" -> 0
        "مهمة" -> 1
        else -> 2
    }

    fun isRepeating(): Boolean = repeatType == "كل يوم" || repeatType == "كل أسبوع"

    /** Days between two occurrences (1 = daily, 7 = weekly, 0 = once). */
    fun repeatStepDays(): Int = when (repeatType) {
        "كل يوم" -> 1
        "كل أسبوع" -> 7
        else -> 0
    }

    /**
     * Start moment of the first occurrence strictly after [afterMillis],
     * or null when there is none (a one-time item already in the past).
     * For a repeating item the stored [startAtMillis] is the first
     * occurrence; later ones are stepped forward by whole days/weeks,
     * keeping the same wall-clock time across DST changes.
     */
    fun nextOccurrenceMillis(afterMillis: Long): Long? {
        if (startAtMillis > afterMillis) return startAtMillis
        val step = repeatStepDays()
        if (step == 0) return null
        var occurrence = startAtMillis
        // Step in chunks first so a very old daily item does not loop
        // thousands of times; then walk the last few steps exactly.
        val stepMillis = step * 86_400_000L
        val missed = (afterMillis - occurrence) / stepMillis
        if (missed > 1) {
            occurrence = addDaysToMoment(occurrence, (missed - 1).toInt() * step)
        }
        while (occurrence <= afterMillis) {
            occurrence = addDaysToMoment(occurrence, step)
        }
        return occurrence
    }

    /** Does this item occur on the day starting at [dayStartMillis]? */
    fun occursOn(dayStartMillis: Long): Boolean {
        val day = startOfDay(dayStartMillis)
        if (day == dateMillis) return true
        val step = repeatStepDays()
        if (step == 0 || day < dateMillis) return false
        val diffDays = ((day - dateMillis) / 86_400_000L).toInt()
        return diffDays % step == 0
    }

    /** Start moment of this item's occurrence on [dayStartMillis]. */
    fun occurrenceStartMillis(dayStartMillis: Long): Long =
        calculateStartMillis(dayStartMillis, hour12, minute, isPm)

    companion object {
        /** Today at midnight, in the device time zone. */
        fun todayStartMillis(): Long = startOfDay(System.currentTimeMillis())

        /** [millis] moved to midnight at the start of its day. */
        fun startOfDay(millis: Long): Long {
            val cal = Calendar.getInstance()
            cal.timeInMillis = millis
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            return cal.timeInMillis
        }

        /** Start-of-day millis [days] days after [dateMillis] (DST-safe). */
        fun addDays(dateMillis: Long, days: Int): Long {
            val cal = Calendar.getInstance()
            cal.timeInMillis = dateMillis
            cal.add(Calendar.DATE, days)
            return startOfDay(cal.timeInMillis)
        }

        /** Hour in 24h form, e.g. 1 مساءً -> 13, 12 صباحًا -> 0. */
        fun hour24(hour12: Int, isPm: Boolean): Int = when {
            isPm && hour12 != 12 -> hour12 + 12
            !isPm && hour12 == 12 -> 0
            else -> hour12
        }

        /** Start moment as epoch millis for the picked date + dropdown time. */
        fun calculateStartMillis(
            dateMillis: Long,
            hour12: Int,
            minute: Int,
            isPm: Boolean
        ): Long {
            val cal = Calendar.getInstance()
            cal.timeInMillis = startOfDay(dateMillis)
            cal.set(Calendar.HOUR_OF_DAY, hour24(hour12, isPm))
            cal.set(Calendar.MINUTE, minute)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            return cal.timeInMillis
        }

        /** [millis] moved [days] calendar days, keeping the wall-clock time. */
        fun addDaysToMoment(millis: Long, days: Int): Long {
            val cal = Calendar.getInstance()
            cal.timeInMillis = millis
            cal.add(Calendar.DATE, days)
            return cal.timeInMillis
        }
    }
}
