package com.mohamed.dayplanner.ui

import android.Manifest
import android.app.Activity
import android.app.DatePickerDialog
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mohamed.dayplanner.alarm.AlarmScheduler
import com.mohamed.dayplanner.alarm.RingtoneHelper
import com.mohamed.dayplanner.alarm.SoundHelper
import com.mohamed.dayplanner.alarm.TtsHelper
import com.mohamed.dayplanner.data.DayItem
import kotlinx.coroutines.delay
import java.util.Calendar

/**
 * «مواعيدي» design (v2.0), matching the web trial Mohamed approved:
 * purple gradient header with «أهلاً بيك» and glass stat cards, light
 * lavender body, white appointment cards with category chips and filter
 * chips, a big «+ أضف موعد جديد» button, and a «موعد جديد» form screen
 * with the fields stacked under each other — including picking the alarm
 * tone from the device's own ringtones.
 */
class MainActivity : ComponentActivity() {

    private val requestNotificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this, Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        setContent {
            Theme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = DayColors.Bg
                ) {
                    val factory = object : ViewModelProvider.Factory {
                        @Suppress("UNCHECKED_CAST")
                        override fun <T : ViewModel> create(modelClass: Class<T>): T {
                            return DayPlannerViewModel(application) as T
                        }
                    }
                    val vm: DayPlannerViewModel = viewModel(factory = factory)
                    DayPlannerScreen(vm = vm)
                }
            }
        }
    }
}

// ----------------------------------------------------------------------
// Formatting helpers (western digits, like the web version)
// ----------------------------------------------------------------------

private val WEEKDAYS_AR = listOf(
    "الأحد", "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت"
)
private val MONTHS_AR = listOf(
    "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
    "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
)

/** «الأربعاء، 16 ديسمبر 2026» */
fun formatDateAr(millis: Long, withYear: Boolean = false): String {
    val cal = Calendar.getInstance()
    cal.timeInMillis = millis
    val weekday = WEEKDAYS_AR[cal.get(Calendar.DAY_OF_WEEK) - 1]
    val base = "$weekday، ${cal.get(Calendar.DAY_OF_MONTH)} " +
        MONTHS_AR[cal.get(Calendar.MONTH)]
    return if (withYear) "$base ${cal.get(Calendar.YEAR)}" else base
}

/** «2026/12/16» */
fun formatDateNumeric(millis: Long): String {
    val cal = Calendar.getInstance()
    cal.timeInMillis = millis
    return "${cal.get(Calendar.YEAR)}/" +
        "${"%02d".format(cal.get(Calendar.MONTH) + 1)}/" +
        "%02d".format(cal.get(Calendar.DAY_OF_MONTH))
}

/** «10:19 صباحًا» */
fun formatClock(millis: Long): String {
    val cal = Calendar.getInstance()
    cal.timeInMillis = millis
    val hour24 = cal.get(Calendar.HOUR_OF_DAY)
    val hour12 = when {
        hour24 == 0 -> 12
        hour24 > 12 -> hour24 - 12
        else -> hour24
    }
    val period = if (hour24 < 12) "صباحًا" else "مساءً"
    return "$hour12:${"%02d".format(cal.get(Calendar.MINUTE))} $period"
}

/** Short card time: «9:30» (period shown separately, small). */
fun formatClockShort(millis: Long): Pair<String, String> {
    val cal = Calendar.getInstance()
    cal.timeInMillis = millis
    val hour24 = cal.get(Calendar.HOUR_OF_DAY)
    val hour12 = when {
        hour24 == 0 -> 12
        hour24 > 12 -> hour24 - 12
        else -> hour24
    }
    val period = if (hour24 < 12) "صباحًا" else "مساءً"
    return "$hour12:${"%02d".format(cal.get(Calendar.MINUTE))}" to period
}

fun durationLabel(minutes: Int): String = when (minutes) {
    60 -> "ساعة"
    90 -> "ساعة ونص"
    120 -> "ساعتين"
    else -> "$minutes دقيقة"
}

fun advanceLabel(minutes: Int): String = when (minutes) {
    0 -> "في الوقت نفسه"
    5 -> "قبلها بـ 5 دقائق"
    10 -> "قبلها بـ 10 دقائق"
    60 -> "قبلها بساعة"
    else -> "قبلها بـ $minutes دقيقة"
}

/** Category chip colours: شغل purple, صحة green, شخصي orange. */
fun categoryBarColor(category: String): Color = when (category) {
    "شغل" -> DayColors.Accent
    "صحة" -> Color(0xFF2FA36B)
    else -> Color(0xFFF08A1D)
}

fun categoryChipBg(category: String): Color = when (category) {
    "شغل" -> Color(0xFFECE7FD)
    "صحة" -> Color(0xFFDFF5E9)
    else -> Color(0xFFFDEEDD)
}

fun categoryChipText(category: String): Color = when (category) {
    "شغل" -> DayColors.Purple
    "صحة" -> Color(0xFF1E7A4C)
    else -> Color(0xFFB45F06)
}

// ----------------------------------------------------------------------
// Bulk entry parser — one item per line with Arabic times,
// e.g. «اجتماع الساعة 3 العصر» or «دكتور 6 ونص مساءً» (kept from v1.1)
// ----------------------------------------------------------------------

data class ParsedBulkItem(
    val title: String,
    val hour12: Int,
    val minute: Int,
    val isPm: Boolean
)

/** Arabic-Indic digits (٠١٢٣…) to western digits, so ٣ parses like 3. */
private fun normalizeDigits(text: String): String {
    val builder = StringBuilder(text.length)
    for (ch in text) {
        builder.append(
            when (ch) {
                in '٠'..'٩' -> '0' + (ch - '٠')
                in '۰'..'۹' -> '0' + (ch - '۰')
                else -> ch
            }
        )
    }
    return builder.toString()
}

private val PM_WORDS = listOf(
    "العصر", "المغرب", "مساءً", "مساء", "بالليل", "الليل", "الظهر", "الضهر"
)
private val AM_WORDS = listOf(
    "الصبح", "صباحًا", "صباحا", "صباح", "الفجر"
)

/**
 * Parse one bulk line into title + dropdown time, or null when no time is
 * found. Understands: «الساعة 3», «3 العصر», «3:30 مساءً», «3 ونص»,
 * «3 وربع», «3 إلا ربع», «12 الظهر», «7 الصبح», «9 بالليل».
 * With no period word, hours 1–6 are read as مساءً and 7–12 as صباحًا.
 */
fun parseBulkLine(rawLine: String): ParsedBulkItem? {
    val line = normalizeDigits(rawLine).trim()
    if (line.isBlank()) return null

    val timeRegex = Regex("""(\d{1,2})(?:\s*[:.]\s*(\d{1,2}))?""")
    val match = timeRegex.find(line) ?: return null
    var hour = match.groupValues[1].toIntOrNull() ?: return null
    var minute = match.groupValues[2].toIntOrNull() ?: 0
    if (hour !in 1..12 || minute !in 0..59) return null

    val hasHalf = line.contains("ونص") || line.contains("ونصف")
    val hasQuarter = line.contains("وربع")
    val hasMinusQuarter = line.contains("إلا ربع") || line.contains("الا ربع")
    if (match.groupValues[2].isEmpty()) {
        when {
            hasHalf -> minute = 30
            hasQuarter -> minute = 15
            hasMinusQuarter -> {
                minute = 45
                hour = if (hour == 1) 12 else hour - 1
            }
        }
    }

    val isPm = when {
        PM_WORDS.any { line.contains(it) } -> true
        AM_WORDS.any { line.contains(it) } -> false
        hour in 1..6 -> true
        else -> false
    }

    var title = line.replace(match.value, " ")
    for (word in listOf(
        "الساعة", "الساعه", "ونص", "ونصف", "وربع", "إلا ربع", "الا ربع"
    ) + PM_WORDS + AM_WORDS) {
        title = title.replace(word, " ")
    }
    title = title.replace(Regex("""\s+"""), " ").trim(' ', '-', '–', ':', '،')
    if (title.isBlank()) title = "ميعاد"

    return ParsedBulkItem(title = title, hour12 = hour, minute = minute, isPm = isPm)
}

// ----------------------------------------------------------------------
// Small styled building blocks («مواعيدي» look)
// ----------------------------------------------------------------------

@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = DayColors.Card,
            contentColor = DayColors.Cream
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) { content() }
    }
}

@Composable
fun dayTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = DayColors.Cream,
    unfocusedTextColor = DayColors.Cream,
    focusedContainerColor = DayColors.Card,
    unfocusedContainerColor = DayColors.Card,
    focusedBorderColor = DayColors.Accent,
    unfocusedBorderColor = DayColors.Field,
    focusedLabelColor = DayColors.Accent,
    unfocusedLabelColor = DayColors.Muted,
    cursorColor = DayColors.Accent
)

/** Light pill dropdown (button + menu), used for hour/minute/etc. lists. */
@Composable
fun DropdownField(
    label: String,
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    Column(modifier = modifier) {
        if (label.isNotBlank()) {
            Text(text = label, fontSize = 13.sp, color = DayColors.Muted)
            Spacer(modifier = Modifier.height(4.dp))
        }
        Box {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(DayColors.Card)
                    .border(1.dp, DayColors.Field, RoundedCornerShape(16.dp))
                    .clickable { expanded = true }
                    .padding(horizontal = 12.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = selected,
                    color = DayColors.Cream,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(text = "▾", color = DayColors.Accent, fontSize = 16.sp)
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                for (option in options) {
                    DropdownMenuItem(
                        text = { Text(text = option) },
                        onClick = { onSelect(option); expanded = false }
                    )
                }
            }
        }
    }
}

/** Rounded pill; filled purple with white text when [selected]. */
@Composable
fun PillButton(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50.dp))
            .background(if (selected) DayColors.Accent else DayColors.Card)
            .border(
                1.dp,
                if (selected) DayColors.Accent else DayColors.Field,
                RoundedCornerShape(50.dp)
            )
            .clickable { onClick() }
            .padding(horizontal = 18.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (selected) DayColors.OnAccent else DayColors.Muted,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

/** Round day-navigation arrow button. */
@Composable
fun ArrowButton(symbol: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(DayColors.Card)
            .border(1.dp, DayColors.Field, CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = symbol,
            color = DayColors.Accent,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

/** Big full-width purple-gradient button («+ أضف موعد جديد» / «حفظ الموعد»). */
@Composable
fun GradientButton(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(DayColors.ButtonGradient)
            .clickable { onClick() }
            .padding(vertical = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = Color.White,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

// ----------------------------------------------------------------------
// Main screen
// ----------------------------------------------------------------------

@Composable
fun DayPlannerScreen(vm: DayPlannerViewModel) {
    val context = LocalContext.current
    val items by vm.items.collectAsState()

    // Refresh "today" / permission cards every minute.
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(30_000)
        }
    }

    var selectedDate by remember { mutableStateOf(DayItem.todayStartMillis()) }
    var categoryFilter by remember { mutableStateOf("الكل") }
    var sortAscending by remember { mutableStateOf(true) }
    var showForm by remember { mutableStateOf(false) }
    var deletingItem by remember { mutableStateOf<DayItem?>(null) }

    // ---- Form state (date defaults to today) ----
    var editingId by remember { mutableStateOf<Long?>(null) }
    var title by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("شخصي") }
    var importance by remember { mutableStateOf("عادية") }
    var repeatType by remember { mutableStateOf("مرة واحدة") }
    var alarmEnabled by remember { mutableStateOf(true) }
    var speakEnabled by remember { mutableStateOf(true) }
    var ringtoneUri by remember { mutableStateOf("") }
    var ringtoneName by remember { mutableStateOf("") }
    var formDate by remember { mutableStateOf(DayItem.todayStartMillis()) }
    var hour12 by remember { mutableStateOf(9) }
    var minute by remember { mutableStateOf(0) }
    var isPm by remember { mutableStateOf(false) }
    var durationMinutes by remember { mutableStateOf(60) }
    var remindBefore by remember { mutableStateOf(0) }
    var error by remember { mutableStateOf("") }

    // Voice test: lets Mohamed hear the spoken name on demand.
    val voiceTest = remember { TtsHelper(context) }
    DisposableEffect(voiceTest) {
        onDispose { voiceTest.shutdown() }
    }
    var bulkText by remember { mutableStateOf("") }
    var bulkFeedback by remember { mutableStateOf("") }

    fun resetForm(date: Long = selectedDate) {
        editingId = null
        title = ""
        notes = ""
        category = "شخصي"
        importance = "عادية"
        repeatType = "مرة واحدة"
        alarmEnabled = true
        speakEnabled = true
        ringtoneUri = ""
        ringtoneName = ""
        formDate = date
        hour12 = 9
        minute = 0
        isPm = false
        durationMinutes = 60
        remindBefore = 0
        error = ""
    }

    fun startEdit(item: DayItem) {
        editingId = item.id
        title = item.title
        notes = item.notes
        category = item.category
        importance = item.importance
        repeatType = item.repeatType
        alarmEnabled = item.alarmEnabled
        speakEnabled = item.speakEnabled
        ringtoneUri = item.ringtoneUri
        ringtoneName = item.ringtoneName
        formDate = item.dateMillis
        hour12 = item.hour12
        minute = item.minute
        isPm = item.isPm
        durationMinutes = item.durationMinutes
        remindBefore = item.remindBeforeMinutes
        error = ""
        showForm = true
    }

    fun openSettings(intent: Intent) {
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            // Some phones hide a settings screen; never crash over it.
        }
    }

    fun pickDate(initial: Long, onPicked: (Long) -> Unit) {
        val cal = Calendar.getInstance()
        cal.timeInMillis = initial
        DatePickerDialog(
            context,
            { _, year, month, day ->
                val picked = Calendar.getInstance()
                picked.set(year, month, day, 0, 0, 0)
                picked.set(Calendar.MILLISECOND, 0)
                onPicked(DayItem.startOfDay(picked.timeInMillis))
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    // Device ringtone picker (system UI): alarm tones + default + silent.
    val ringtonePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val data = result.data
            val picked: Uri? = if (data == null) {
                null
            } else {
                IntentCompat.getParcelableExtra(
                    data,
                    RingtoneManager.EXTRA_RINGTONE_PICKED_URI,
                    Uri::class.java
                )
            }
            if (picked == null) {
                // Null URI from the picker means Mohamed chose صامت.
                ringtoneUri = RingtoneHelper.SILENT
                ringtoneName = "صامت"
            } else {
                ringtoneUri = picked.toString()
                ringtoneName = RingtoneHelper.titleFor(context, ringtoneUri)
            }
        }
    }

    fun openRingtonePicker() {
        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
            putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "اختار نغمة المنبه")
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
            if (ringtoneUri.isNotBlank() && ringtoneUri != RingtoneHelper.SILENT) {
                putExtra(
                    RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                    Uri.parse(ringtoneUri)
                )
            }
        }
        try {
            ringtonePicker.launch(intent)
        } catch (_: Exception) {
            error = "مش قادر أفتح نغمات الجهاز على التليفون ده"
        }
    }

    // Permission status (re-read on every recomposition).
    val canExact = AlarmScheduler.canScheduleExact(context)
    val batteryOk = run {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        pm.isIgnoringBatteryOptimizations(context.packageName)
    }
    val fullScreenOk = if (Build.VERSION.SDK_INT >= 34) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE)
            as NotificationManager
        nm.canUseFullScreenIntent()
    } else {
        true
    }

    val today = DayItem.todayStartMillis(now)

    // Header stats are always about today, whatever day is being viewed.
    val todayItems = items.filter { it.occursOn(today) }
    val todayCount = todayItems.size
    val todayAlarmCount = todayItems.count { it.alarmEnabled && !it.isDone }

    // The selected day, organised by occurrence start time.
    val dayItemsUnsorted = items
        .filter { it.occursOn(selectedDate) }
        .filter { categoryFilter == "الكل" || it.category == categoryFilter }
    val dayItems = if (sortAscending) {
        dayItemsUnsorted.sortedWith(
            compareBy<DayItem> { it.occurrenceStartMillis(selectedDate) }
                .thenBy { it.importanceRank() }
                .thenBy { it.id }
        )
    } else {
        dayItemsUnsorted.sortedWith(
            compareByDescending<DayItem> { it.occurrenceStartMillis(selectedDate) }
                .thenBy { it.importanceRank() }
                .thenBy { it.id }
        )
    }

    // Overlap detection on the selected day's occurrences.
    val overlapIds = mutableSetOf<Long>()
    var maxEnd = Long.MIN_VALUE
    var maxEndItem: DayItem? = null
    for (item in dayItems.sortedBy { it.occurrenceStartMillis(selectedDate) }) {
        val start = item.occurrenceStartMillis(selectedDate)
        if (start < maxEnd) {
            overlapIds.add(item.id)
            maxEndItem?.let { overlapIds.add(it.id) }
        }
        val end = start + item.durationMinutes * 60_000L
        if (end > maxEnd) {
            maxEnd = end
            maxEndItem = item
        }
    }

    if (showForm) {
        AppointmentForm(
            isEditing = editingId != null,
            title = title,
            onTitleChange = { title = it },
            formDate = formDate,
            onDateChange = { formDate = it },
            onPickDate = { pickDate(formDate) { formDate = it } },
            hour12 = hour12,
            onHourChange = { hour12 = it },
            minute = minute,
            onMinuteChange = { minute = it },
            isPm = isPm,
            onIsPmChange = { isPm = it },
            category = category,
            onCategoryChange = { category = it },
            importance = importance,
            onImportanceChange = { importance = it },
            repeatType = repeatType,
            onRepeatChange = { repeatType = it },
            alarmEnabled = alarmEnabled,
            onAlarmEnabledChange = { alarmEnabled = it },
            speakEnabled = speakEnabled,
            onSpeakEnabledChange = { speakEnabled = it },
            durationMinutes = durationMinutes,
            onDurationChange = { durationMinutes = it },
            remindBefore = remindBefore,
            onRemindBeforeChange = { remindBefore = it },
            notes = notes,
            onNotesChange = { notes = it },
            ringtoneName = ringtoneName,
            onPickRingtone = { openRingtonePicker() },
            onPreviewRingtone = {
                val played = RingtoneHelper.playPreview(context, ringtoneUri)
                if (!played) {
                    SoundHelper.playPreview(SoundHelper.selectedKey(context))
                }
            },
            error = error,
            onClose = {
                RingtoneHelper.stopPreview()
                SoundHelper.stopPreview()
                showForm = false
            },
            onSave = {
                val startMillis = DayItem.calculateStartMillis(
                    formDate, hour12, minute, isPm
                )
                when {
                    title.isBlank() ->
                        error = "اكتب اسم الموعد الأول"
                    repeatType == "مرة واحدة" &&
                        startMillis <= System.currentTimeMillis() ->
                        // A past one-time time would never ring; say so
                        // instead of saving silently. The usual cause is
                        // صباحًا chosen instead of مساءً.
                        error = "الوقت ده عدّى خلاص ومش هيرن. " +
                            "لو قصدك بالليل اختار مساءً، أو اختار وقت جاي"
                    else -> {
                        val saveDate = formDate
                        vm.save(
                            id = editingId,
                            title = title,
                            notes = notes,
                            importance = importance,
                            dateMillis = formDate,
                            hour12 = hour12,
                            minute = minute,
                            isPm = isPm,
                            durationMinutes = durationMinutes,
                            remindBeforeMinutes = remindBefore,
                            category = category,
                            repeatType = repeatType,
                            alarmEnabled = alarmEnabled,
                            speakEnabled = speakEnabled,
                            ringtoneUri = ringtoneUri,
                            ringtoneName = ringtoneName
                        )
                        RingtoneHelper.stopPreview()
                        SoundHelper.stopPreview()
                        selectedDate = saveDate
                        showForm = false
                        resetForm(saveDate)
                    }
                }
            }
        )
    } else {
        Column(modifier = Modifier.fillMaxSize().background(DayColors.Bg)) {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // ---- Purple gradient header ----
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(
                                RoundedCornerShape(
                                    bottomStart = 32.dp, bottomEnd = 32.dp
                                )
                            )
                            .background(DayColors.HeaderGradient)
                            .padding(horizontal = 20.dp, vertical = 22.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(text = "🕐", fontSize = 18.sp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "مواعيدي",
                                color = Color.White,
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.height(18.dp))
                        Text(
                            text = formatDateAr(today, withYear = true),
                            color = Color(0xFFD9D2F7),
                            fontSize = 15.sp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "أهلاً بيك 👋",
                            color = Color.White,
                            fontSize = 34.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "خلّي مواعيدك كلها في مكان واحد",
                            color = Color(0xFFD9D2F7),
                            fontSize = 16.sp
                        )
                        Spacer(modifier = Modifier.height(18.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            GlassStatCard(
                                count = todayCount,
                                label = "مواعيد النهاردة",
                                modifier = Modifier.weight(1f)
                            )
                            GlassStatCard(
                                count = todayAlarmCount,
                                label = "عليها منبه",
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // ---- Permission guidance (hidden once granted) ----
                if (!canExact) {
                    item {
                        Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                            PermissionCard(
                                text = "لازم تسمح بالمنبهات الدقيقة عشان " +
                                    "التذكير يرن في وقته بالظبط حتى لو " +
                                    "التليفون نايم.",
                                buttonText = "السماح بالمنبه الدقيق",
                                onClick = {
                                    openSettings(
                                        Intent(
                                            Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM
                                        ).apply {
                                            data = Uri.parse(
                                                "package:${context.packageName}"
                                            )
                                        }
                                    )
                                }
                            )
                        }
                    }
                }
                if (!batteryOk) {
                    item {
                        Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                            PermissionCard(
                                text = "فعّل «تجاهل تحسين البطارية» للتطبيق " +
                                    "عشان أندرويد ما يوقفش التذكير في الخلفية.",
                                buttonText = "تجاهل تحسين البطارية",
                                onClick = {
                                    openSettings(
                                        Intent(
                                            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS
                                        ).apply {
                                            data = Uri.parse(
                                                "package:${context.packageName}"
                                            )
                                        }
                                    )
                                }
                            )
                        }
                    }
                }
                if (!fullScreenOk) {
                    item {
                        Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                            PermissionCard(
                                text = "اسمح بتنبيه ملء الشاشة عشان شاشة " +
                                    "المنبه تظهر والتليفون مقفول.",
                                buttonText = "السماح بتنبيه ملء الشاشة",
                                onClick = {
                                    openSettings(
                                        Intent(
                                            Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT
                                        ).apply {
                                            data = Uri.parse(
                                                "package:${context.packageName}"
                                            )
                                        }
                                    )
                                }
                            )
                        }
                    }
                }

                // ---- Day navigation ----
                item {
                    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // RTL: right arrow = previous day, like the web.
                            ArrowButton(symbol = "›") {
                                selectedDate = DayItem.addDays(selectedDate, -1)
                            }
                            PillButton(
                                text = "النهاردة",
                                selected = selectedDate == today,
                                onClick = { selectedDate = today },
                                modifier = Modifier.weight(1f)
                            )
                            PillButton(
                                text = "بكرة",
                                selected = selectedDate == DayItem.addDays(today, 1),
                                onClick = {
                                    selectedDate = DayItem.addDays(today, 1)
                                },
                                modifier = Modifier.weight(1f)
                            )
                            ArrowButton(symbol = "‹") {
                                selectedDate = DayItem.addDays(selectedDate, 1)
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(DayColors.Card)
                                .border(1.dp, DayColors.Field, RoundedCornerShape(16.dp))
                                .clickable {
                                    pickDate(selectedDate) { selectedDate = it }
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(text = "📅", fontSize = 17.sp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = formatDateAr(selectedDate) +
                                        "  •  " + formatDateNumeric(selectedDate),
                                    color = DayColors.Cream,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = "▾",
                                color = DayColors.Accent,
                                fontSize = 16.sp
                            )
                        }
                    }
                }

                // ---- List title + sort + filter chips ----
                item {
                    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = when (selectedDate) {
                                    today -> "مواعيدك النهاردة"
                                    DayItem.addDays(today, 1) -> "مواعيدك بكرة"
                                    else -> "مواعيدك ${formatDateAr(selectedDate)}"
                                },
                                color = DayColors.Cream,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "حسب الوقت ↕",
                                color = DayColors.Accent,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50.dp))
                                    .clickable { sortAscending = !sortAscending }
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            for (filter in listOf("الكل", "شغل", "شخصي", "صحة")) {
                                PillButton(
                                    text = filter,
                                    selected = categoryFilter == filter,
                                    onClick = { categoryFilter = filter },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                if (dayItems.isEmpty()) {
                    item {
                        Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                            SectionCard {
                                Text(
                                    text = "مفيش مواعيد في اليوم ده لسه. " +
                                        "دوس «+ أضف موعد جديد» تحت واكتب أول موعد.",
                                    color = DayColors.Muted,
                                    fontSize = 16.sp
                                )
                            }
                        }
                    }
                }

                itemsIndexed(dayItems, key = { _, item -> item.id }) { index, item ->
                    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                        if (sortAscending && index > 0) {
                            val previous = dayItems[index - 1]
                            val gapMinutes = (
                                (item.occurrenceStartMillis(selectedDate) -
                                    (previous.occurrenceStartMillis(selectedDate) +
                                        previous.durationMinutes * 60_000L)) /
                                    60_000L
                                ).toInt()
                            if (gapMinutes > 0) {
                                Text(
                                    text = "وقت فاضي: $gapMinutes دقيقة",
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 2.dp),
                                    color = DayColors.Muted,
                                    fontSize = 14.sp,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                            }
                        }
                        AppointmentCard(
                            item = item,
                            occurrenceStart = item.occurrenceStartMillis(selectedDate),
                            hasOverlap = overlapIds.contains(item.id),
                            onToggleDone = { done -> vm.markDone(item, done) },
                            onEdit = { startEdit(item) },
                            onDelete = { deletingItem = item }
                        )
                    }
                }

                // ---- Bulk entry (kept from v1.1) ----
                item {
                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        SectionCard {
                            Text(
                                text = "اكتب اللي وراك مرة واحدة",
                                color = DayColors.Cream,
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "كل حاجة في سطر بالوقت، زي: اجتماع الساعة 3 العصر",
                                color = DayColors.Muted,
                                fontSize = 14.sp
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            OutlinedTextField(
                                value = bulkText,
                                onValueChange = { bulkText = it },
                                label = { Text(text = "اللي وراك…") },
                                placeholder = {
                                    Text(
                                        text = "اجتماع الساعة 3 العصر\nدكتور 6 ونص مساءً",
                                        color = DayColors.Muted
                                    )
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(120.dp),
                                shape = RoundedCornerShape(16.dp),
                                colors = dayTextFieldColors()
                            )
                            if (bulkFeedback.isNotBlank()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = bulkFeedback,
                                    color = DayColors.Accent,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = {
                                    val lines = bulkText.lines()
                                        .map { it.trim() }
                                        .filter { it.isNotBlank() }
                                    var added = 0
                                    val notUnderstood = mutableListOf<String>()
                                    val alreadyPassed = mutableListOf<String>()
                                    for (line in lines) {
                                        val parsed = parseBulkLine(line)
                                        if (parsed == null) {
                                            notUnderstood.add(line)
                                        } else if (
                                            DayItem.calculateStartMillis(
                                                selectedDate, parsed.hour12,
                                                parsed.minute, parsed.isPm
                                            ) <= System.currentTimeMillis()
                                        ) {
                                            alreadyPassed.add(line)
                                        } else {
                                            vm.save(
                                                id = null,
                                                title = parsed.title,
                                                notes = "",
                                                importance = "عادية",
                                                dateMillis = selectedDate,
                                                hour12 = parsed.hour12,
                                                minute = parsed.minute,
                                                isPm = parsed.isPm,
                                                durationMinutes = 60,
                                                remindBeforeMinutes = 0
                                            )
                                            added++
                                        }
                                    }
                                    bulkFeedback = when {
                                        lines.isEmpty() ->
                                            "اكتب حاجة واحدة على الأقل بالوقت بتاعها"
                                        alreadyPassed.isNotEmpty() ->
                                            "الوقت ده عدّى خلاص ومش هيرن: " +
                                                alreadyPassed.joinToString(" / ") +
                                                " — لو قصدك بالليل اكتب مساءً، " +
                                                "أو اختار وقت جاي"
                                        added > 0 && notUnderstood.isEmpty() ->
                                            "تمام، اتضافت $added حاجة واترتّبت ✓"
                                        added > 0 ->
                                            "اتضافت $added حاجة، بس ما فهمتش دول: " +
                                                notUnderstood.joinToString(" / ")
                                        else ->
                                            "ما فهمتش الوقت، اكتبه زي: اجتماع الساعة 3 العصر"
                                    }
                                    if (added > 0 && notUnderstood.isEmpty() &&
                                        alreadyPassed.isEmpty()
                                    ) bulkText = ""
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(50.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = DayColors.Accent,
                                    contentColor = DayColors.OnAccent
                                )
                            ) {
                                Text(
                                    text = "رتّبهم وضيفهم",
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                // ---- Voice test + re-enable alarms ----
                item {
                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        SectionCard {
                            Text(
                                text = "🎙️ الصوت بيقول اسم الموعد بس لما " +
                                    "المنبه يرن، وبيكرره كل 10 ثواني",
                                color = DayColors.Cream,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = { voiceTest.speak("مشوار تجريبي") },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(50.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = DayColors.Accent,
                                        contentColor = DayColors.OnAccent
                                    )
                                ) {
                                    Text(
                                        text = "جرّب الصوت",
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                PillButton(
                                    text = "تفعيل كل التنبيهات",
                                    selected = false,
                                    onClick = { vm.rescheduleAll() },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(10.dp)) }
            }

            // ---- Big add button, always visible at the bottom ----
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DayColors.Bg)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                GradientButton(text = "+ أضف موعد جديد") {
                    resetForm(selectedDate)
                    showForm = true
                }
            }
        }
    }

    deletingItem?.let { item ->
        AlertDialog(
            onDismissRequest = { deletingItem = null },
            containerColor = DayColors.Card,
            title = {
                Text(text = "حذف الموعد؟", color = DayColors.Cream)
            },
            text = {
                Text(
                    text = "هتمسح «${item.title}» ومش هتتذكّر بيه" +
                        if (item.isRepeating()) "، والتكرار بتاعه هيقف." else ".",
                    color = DayColors.Muted
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.delete(item)
                    deletingItem = null
                }) {
                    Text(text = "احذف", color = DayColors.Danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingItem = null }) {
                    Text(text = "إلغاء", color = DayColors.Cream)
                }
            }
        )
    }
}

/** Translucent glass stat card inside the purple header. */
@Composable
fun GlassStatCard(count: Int, label: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(DayColors.Glass)
            .border(1.dp, Color(0x55FFFFFF), RoundedCornerShape(20.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Text(
            text = count.toString(),
            color = Color.White,
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(text = label, color = Color(0xFFD9D2F7), fontSize = 15.sp)
    }
}

/** Compact permission-guidance card with a purple action button. */
@Composable
fun PermissionCard(text: String, buttonText: String, onClick: () -> Unit) {
    SectionCard {
        Text(
            text = text,
            color = DayColors.Cream,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(10.dp))
        Button(
            onClick = onClick,
            shape = RoundedCornerShape(50.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = DayColors.Accent,
                contentColor = DayColors.OnAccent
            )
        ) {
            Text(
                text = buttonText,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

/**
 * White appointment card: purple time on the right, coloured vertical
 * bar, bold title, category chip + priority/reminder text, pink delete
 * square on the left. Tapping the card edits it; خلصتها/تعديل stay as
 * buttons so no old function is lost.
 */
@Composable
fun AppointmentCard(
    item: DayItem,
    occurrenceStart: Long,
    hasOverlap: Boolean,
    onToggleDone: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onEdit() },
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (hasOverlap) DayColors.DangerCard else DayColors.Card,
            contentColor = DayColors.Cream
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = if (hasOverlap) {
            BorderStroke(1.5.dp, DayColors.Danger)
        } else {
            null
        }
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val (clock, period) = formatClockShort(occurrenceStart)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = clock,
                        color = DayColors.Accent,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = period,
                        color = DayColors.Muted,
                        fontSize = 12.sp
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(56.dp)
                        .clip(RoundedCornerShape(50.dp))
                        .background(categoryBarColor(item.category))
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        color = if (item.isDone) DayColors.Muted else DayColors.Cream,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        textDecoration = if (item.isDone) {
                            TextDecoration.LineThrough
                        } else {
                            TextDecoration.None
                        }
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50.dp))
                                .background(categoryChipBg(item.category))
                                .padding(horizontal = 10.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = item.category,
                                color = categoryChipText(item.category),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        val meta = mutableListOf<String>()
                        when (item.importance) {
                            "عاجلة" -> meta.add("● أولوية عالية")
                            "مهمة" -> meta.add("● أولوية مهمة")
                        }
                        if (item.remindBeforeMinutes > 0) {
                            meta.add(
                                "تذكير قبلها بـ ${item.remindBeforeMinutes} دقيقة"
                            )
                        }
                        if (item.isRepeating()) meta.add("🔁 ${item.repeatType}")
                        if (!item.alarmEnabled) meta.add("المنبه مقفول")
                        if (meta.isNotEmpty()) {
                            Text(
                                text = meta.joinToString(" • "),
                                color = DayColors.Muted,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(DayColors.DangerCard)
                        .clickable { onDelete() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = "🗑️", fontSize = 19.sp)
                }
            }
            if (item.notes.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = item.notes,
                    color = DayColors.Muted,
                    fontSize = 15.sp
                )
            }
            if (hasOverlap) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "⚠️ تعارض: الموعد ده بيتداخل في الوقت " +
                        "مع موعد تاني في الجدول.",
                    color = DayColors.Danger,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PillButton(
                    text = if (item.isDone) "رجّعها" else "خلصتها ✓",
                    selected = !item.isDone,
                    onClick = { onToggleDone(!item.isDone) },
                    modifier = Modifier.weight(1f)
                )
                PillButton(
                    text = "تعديل",
                    selected = false,
                    onClick = onEdit,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

// ----------------------------------------------------------------------
// «موعد جديد» form screen — fields stacked under each other, scrollable
// ----------------------------------------------------------------------

@Composable
fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = DayColors.Cream,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
            Text(text = subtitle, color = DayColors.Muted, fontSize = 14.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = DayColors.Accent,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = Color(0xFFCFC9E8),
                uncheckedBorderColor = Color(0xFFCFC9E8)
            )
        )
    }
}

@Composable
fun AppointmentForm(
    isEditing: Boolean,
    title: String,
    onTitleChange: (String) -> Unit,
    formDate: Long,
    onDateChange: (Long) -> Unit,
    onPickDate: () -> Unit,
    hour12: Int,
    onHourChange: (Int) -> Unit,
    minute: Int,
    onMinuteChange: (Int) -> Unit,
    isPm: Boolean,
    onIsPmChange: (Boolean) -> Unit,
    category: String,
    onCategoryChange: (String) -> Unit,
    importance: String,
    onImportanceChange: (String) -> Unit,
    repeatType: String,
    onRepeatChange: (String) -> Unit,
    alarmEnabled: Boolean,
    onAlarmEnabledChange: (Boolean) -> Unit,
    speakEnabled: Boolean,
    onSpeakEnabledChange: (Boolean) -> Unit,
    durationMinutes: Int,
    onDurationChange: (Int) -> Unit,
    remindBefore: Int,
    onRemindBeforeChange: (Int) -> Unit,
    notes: String,
    onNotesChange: (String) -> Unit,
    ringtoneName: String,
    onPickRingtone: () -> Unit,
    onPreviewRingtone: () -> Unit,
    error: String,
    onClose: () -> Unit,
    onSave: () -> Unit
) {
    // Stop any tone preview when leaving the form.
    DisposableEffect(Unit) {
        onDispose {
            RingtoneHelper.stopPreview()
            SoundHelper.stopPreview()
        }
    }

    val hourOptions = (1..12).map { it.toString() }
    val minuteOptions = (0..59).map { "%02d".format(it) }
    val durationOptions = listOf(
        15 to "15 دقيقة",
        30 to "30 دقيقة",
        45 to "45 دقيقة",
        60 to "ساعة",
        90 to "ساعة ونص",
        120 to "ساعتين"
    )
    val advanceOptions = listOf(0, 5, 10, 15, 30, 60)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DayColors.Bg)
    ) {
        // Title + close X
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (isEditing) "تعديل الموعد" else "موعد جديد",
                color = DayColors.Cream,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold
            )
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(DayColors.CardLight)
                    .clickable { onClose() },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "✕",
                    color = DayColors.Cream,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // اسم الموعد
            Column {
                Text(
                    text = "اسم الموعد",
                    color = DayColors.Muted,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = title,
                    onValueChange = onTitleChange,
                    placeholder = {
                        Text(text = "اسم الموعد", color = DayColors.Muted)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = dayTextFieldColors()
                )
            }

            // التاريخ والوقت جنب بعض — الوقت قوائم منسدلة
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "التاريخ",
                        color = DayColors.Muted,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(DayColors.Card)
                            .border(1.dp, DayColors.Field, RoundedCornerShape(16.dp))
                            .clickable { onPickDate() }
                            .padding(horizontal = 12.dp, vertical = 15.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = formatDateNumeric(formDate),
                            color = DayColors.Cream,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(text = "📅", fontSize = 16.sp)
                    }
                }
                Column(modifier = Modifier.weight(1.4f)) {
                    Text(
                        text = "الوقت",
                        color = DayColors.Muted,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DropdownField(
                            label = "",
                            options = hourOptions,
                            selected = hour12.toString(),
                            onSelect = { onHourChange(it.toInt()) },
                            modifier = Modifier.weight(0.8f)
                        )
                        DropdownField(
                            label = "",
                            options = minuteOptions,
                            selected = "%02d".format(minute),
                            onSelect = { onMinuteChange(it.toInt()) },
                            modifier = Modifier.weight(0.8f)
                        )
                        DropdownField(
                            label = "",
                            options = listOf("صباحًا", "مساءً"),
                            selected = if (isPm) "مساءً" else "صباحًا",
                            onSelect = { onIsPmChange(it == "مساءً") },
                            modifier = Modifier.weight(1.1f)
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val today = DayItem.todayStartMillis()
                PillButton(
                    text = "النهاردة",
                    selected = formDate == today,
                    onClick = { onDateChange(today) },
                    modifier = Modifier.weight(1f)
                )
                PillButton(
                    text = "بكرة",
                    selected = formDate == DayItem.addDays(today, 1),
                    onClick = { onDateChange(DayItem.addDays(today, 1)) },
                    modifier = Modifier.weight(1f)
                )
                PillButton(
                    text = formatDateAr(formDate),
                    selected = false,
                    onClick = { onPickDate() },
                    modifier = Modifier.weight(1.6f)
                )
            }

            // التصنيف والأولوية جنب بعض
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                DropdownField(
                    label = "التصنيف",
                    options = listOf("شخصي", "شغل", "صحة"),
                    selected = category,
                    onSelect = onCategoryChange,
                    modifier = Modifier.weight(1f)
                )
                DropdownField(
                    label = "الأولوية",
                    options = listOf("عادية", "مهمة", "عاجلة"),
                    selected = importance,
                    onSelect = onImportanceChange,
                    modifier = Modifier.weight(1f)
                )
            }

            // التكرار
            DropdownField(
                label = "التكرار",
                options = listOf("مرة واحدة", "كل يوم", "كل أسبوع"),
                selected = repeatType,
                onSelect = onRepeatChange,
                modifier = Modifier.fillMaxWidth()
            )

            // تنبيه المنبّه / انطق اسم الموعد
            ToggleRow(
                title = "تنبيه المنبّه",
                subtitle = "فعّل تنبيه الموعد",
                checked = alarmEnabled,
                onCheckedChange = onAlarmEnabledChange
            )
            ToggleRow(
                title = "انطق اسم الموعد",
                subtitle = "هيقول الاسم اللي إنت كتبته فقط",
                checked = speakEnabled,
                onCheckedChange = onSpeakEnabledChange
            )

            // المدة والتذكير قبلها (وظائف موجودة من النسخة اللي فاتت)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                DropdownField(
                    label = "المدة",
                    options = durationOptions.map { it.second },
                    selected = durationLabel(durationMinutes),
                    onSelect = { label ->
                        onDurationChange(
                            durationOptions.firstOrNull { it.second == label }?.first
                                ?: 60
                        )
                    },
                    modifier = Modifier.weight(1f)
                )
                DropdownField(
                    label = "التذكير قبلها",
                    options = advanceOptions.map { advanceLabel(it) },
                    selected = advanceLabel(remindBefore),
                    onSelect = { label ->
                        onRemindBeforeChange(
                            advanceOptions.firstOrNull {
                                advanceLabel(it) == label
                            } ?: 0
                        )
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            // ملحوظة
            Column {
                Text(
                    text = "ملحوظة (اختياري)",
                    color = DayColors.Muted,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = notes,
                    onValueChange = onNotesChange,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = dayTextFieldColors()
                )
            }

            // نغمة المنبّه — من نغمات الجهاز
            Column {
                Text(
                    text = "نغمة المنبّه",
                    color = DayColors.Muted,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(DayColors.Card)
                            .border(1.dp, DayColors.Field, RoundedCornerShape(16.dp))
                            .clickable { onPickRingtone() }
                            .padding(horizontal = 14.dp, vertical = 15.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = ringtoneName.ifBlank { "النغمة الافتراضية" },
                            color = DayColors.Cream,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "▾",
                            color = DayColors.Accent,
                            fontSize = 16.sp
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(DayColors.Card)
                            .border(1.dp, DayColors.Field, RoundedCornerShape(16.dp))
                            .clickable { onPreviewRingtone() }
                            .padding(horizontal = 16.dp, vertical = 15.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "▶ معاينة",
                            color = DayColors.Accent,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "دوس على النغمة عشان تختار من نغمات الجهاز نفسه.",
                    color = DayColors.Muted,
                    fontSize = 13.sp
                )
            }

            // صندوق المعلومات
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(DayColors.InfoBox)
                    .padding(16.dp)
            ) {
                Text(
                    text = "النطق بيقرأ عنوان الموعد اللي كتبته فقط، " +
                        "من غير إضافة وقت أو جملة ثابتة. " +
                        "صوت النطق بيعتمد على إعدادات اللغة في الجهاز.",
                    color = DayColors.Purple,
                    fontSize = 15.sp,
                    lineHeight = 23.sp
                )
            }

            if (error.isNotBlank()) {
                Text(
                    text = error,
                    color = DayColors.Danger,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }

            GradientButton(text = "حفظ الموعد") { onSave() }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}
