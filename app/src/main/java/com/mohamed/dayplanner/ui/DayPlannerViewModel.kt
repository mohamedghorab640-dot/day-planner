package com.mohamed.dayplanner.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mohamed.dayplanner.alarm.AlarmScheduler
import com.mohamed.dayplanner.data.AppDatabase
import com.mohamed.dayplanner.data.DayItem
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class DayPlannerViewModel(application: Application) : AndroidViewModel(application) {

    private val dao = AppDatabase.get(application).dayItemDao()
    private val appContext: Context = application.applicationContext

    val items: StateFlow<List<DayItem>> = dao.getAllFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        // Re-schedule everything on launch: covers a fresh install, a
        // permission granted just now, and alarms lost to a reboot.
        rescheduleAll()
    }

    fun save(
        id: Long?,
        title: String,
        notes: String,
        importance: String,
        dateMillis: Long,
        hour12: Int,
        minute: Int,
        isPm: Boolean,
        durationMinutes: Int,
        remindBeforeMinutes: Int,
        category: String = "شخصي",
        repeatType: String = "مرة واحدة",
        alarmEnabled: Boolean = true,
        speakEnabled: Boolean = true,
        ringtoneUri: String = "",
        ringtoneName: String = ""
    ) {
        viewModelScope.launch {
            val existing = if (id == null) null else dao.getById(id)
            val item = DayItem(
                id = id ?: 0,
                title = title.trim(),
                notes = notes.trim(),
                importance = importance,
                dateMillis = DayItem.startOfDay(dateMillis),
                hour12 = hour12,
                minute = minute,
                isPm = isPm,
                startAtMillis = DayItem.calculateStartMillis(
                    dateMillis, hour12, minute, isPm
                ),
                durationMinutes = durationMinutes,
                remindBeforeMinutes = remindBeforeMinutes,
                isDone = existing?.isDone ?: false,
                createdAt = existing?.createdAt ?: System.currentTimeMillis(),
                category = category,
                repeatType = repeatType,
                alarmEnabled = alarmEnabled,
                speakEnabled = speakEnabled,
                ringtoneUri = ringtoneUri,
                ringtoneName = ringtoneName
            )
            val newId = dao.insert(item)
            val saved = item.copy(id = if (id == null) newId else id)
            AlarmScheduler.cancel(appContext, saved)
            AlarmScheduler.schedule(appContext, saved)
        }
    }

    fun markDone(item: DayItem, done: Boolean) {
        viewModelScope.launch {
            val updated = item.copy(isDone = done)
            dao.update(updated)
            if (done) {
                AlarmScheduler.cancel(appContext, updated)
            } else {
                AlarmScheduler.schedule(appContext, updated)
            }
        }
    }

    fun delete(item: DayItem) {
        viewModelScope.launch {
            AlarmScheduler.cancel(appContext, item)
            dao.delete(item)
        }
    }

    fun rescheduleAll() {
        viewModelScope.launch {
            // AlarmScheduler.schedule itself skips done items, items with
            // the alarm toggle off, and one-time items already past —
            // while still booking the next occurrence of repeating items
            // whose first occurrence is long gone.
            for (item in dao.getAll()) {
                AlarmScheduler.schedule(appContext, item)
            }
        }
    }
}
