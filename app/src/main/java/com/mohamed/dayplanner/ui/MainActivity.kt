package com.mohamed.dayplanner.ui

import android.Manifest
import android.app.DatePickerDialog
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mohamed.dayplanner.alarm.AlarmScheduler
import com.mohamed.dayplanner.alarm.SoundHelper
import com.mohamed.dayplanner.data.DayItem
import kotlinx.coroutines.delay
import java.util.Calendar

/**
 * Main screen, redesigned to match the web trial version Mohamed tried:
 * dark teal background, lighter teal rounded cards, cream text and an
 * orange accent for the selected day / selected ringtone / save button.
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

/** «السبت، 12 ديسمبر» */
fun formatDateAr(millis: Long): String {
    val cal = Calendar.getInstance()
    cal.timeInMillis = millis
    val weekday = WEEKDAYS_AR[cal.get(Calendar.DAY_OF_WEEK) - 1]
    return "$weekday، ${cal.get(Calendar.DAY_OF_MONTH)} " +
        MONTHS_AR[cal.get(Calendar.MONTH)]
}

/** «2026/12/12» */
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

/** Live header clock: «10:19:41» plus its period word separately. */
fun formatClockWithSeconds(millis: Long): Pair<String, String> {
    val cal = Calendar.getInstance()
    cal.timeInMillis = millis
    val hour24 = cal.get(Calendar.HOUR_OF_DAY)
    val hour12 = when {
        hour24 == 0 -> 12
        hour24 > 12 -> hour24 - 12
        else -> hour24
    }
    val period = if (hour24 < 12) "صباحًا" else "مساءً"
    val clock = "$hour12:${"%02d".format(cal.get(Calendar.MINUTE))}:" +
        "%02d".format(cal.get(Calendar.SECOND))
    return clock to period
}

/** «فاضل عليها ساعة و10 دقايق» / «فاضل عليها 25 دقيقة» */
fun remainingLabel(fromMillis: Long, toMillis: Long): String {
    val totalMinutes = ((toMillis - fromMillis) / 60_000L).toInt()
    if (totalMinutes <= 0) return "دلوقتي"
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    val hourPart = when (hours) {
        0 -> ""
        1 -> "ساعة"
        2 -> "ساعتين"
        in 3..10 -> "$hours ساعات"
        else -> "$hours ساعة"
    }
    val minutePart = when (minutes) {
        0 -> ""
        1 -> "دقيقة"
        2 -> "دقيقتين"
        in 3..10 -> "$minutes دقايق"
        else -> "$minutes دقيقة"
    }
    val joined = listOf(hourPart, minutePart)
        .filter { it.isNotBlank() }
        .joinToString(" و")
    return "فاضل عليها $joined"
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

fun importanceColor(importance: String): Color = when (importance) {
    "عاجلة" -> Color(0xFFFF7A6B)
    "مهمة" -> DayColors.Accent
    else -> Color(0xFF6FCF97)
}

// ----------------------------------------------------------------------
// Bulk entry parser — one item per line with Arabic times,
// e.g. «اجتماع الساعة 3 العصر» or «دكتور 6 ونص مساءً» (web version feature)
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
 * With no period word, hours 1–6 are read as مساءً (like the web version's
 * everyday usage) and 7–12 as صباحًا.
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

    // Title = the line with the time expression and period words removed.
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
// Small styled building blocks (web-version look)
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
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) { content() }
    }
}

@Composable
fun dayTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = DayColors.Cream,
    unfocusedTextColor = DayColors.Cream,
    focusedContainerColor = DayColors.CardLight,
    unfocusedContainerColor = DayColors.CardLight,
    focusedBorderColor = DayColors.Accent,
    unfocusedBorderColor = DayColors.Field,
    focusedLabelColor = DayColors.Accent,
    unfocusedLabelColor = DayColors.Muted,
    cursorColor = DayColors.Accent
)

/** Dark pill dropdown (button + menu), used for hour/minute/etc. lists. */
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
        Text(text = label, fontSize = 13.sp, color = DayColors.Muted)
        Spacer(modifier = Modifier.height(4.dp))
        Box {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(DayColors.CardLight)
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

/** Rounded pill button; orange with dark text when [selected]. */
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
            .background(if (selected) DayColors.Accent else DayColors.CardLight)
            .clickable { onClick() }
            .padding(horizontal = 18.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (selected) DayColors.OnAccent else DayColors.Cream,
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
            .size(52.dp)
            .clip(CircleShape)
            .background(DayColors.CardLight)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = symbol,
            color = DayColors.Cream,
            fontSize = 24.sp,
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

    // Live clock (updates every second, also refreshes permission cards).
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }

    var selectedDate by remember { mutableStateOf(DayItem.todayStartMillis()) }

    // ---- Form state (date defaults to today) ----
    var editingId by remember { mutableStateOf<Long?>(null) }
    var title by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var importance by remember { mutableStateOf("عادية") }
    var formDate by remember { mutableStateOf(DayItem.todayStartMillis()) }
    var hour12 by remember { mutableStateOf(9) }
    var minute by remember { mutableStateOf(0) }
    var isPm by remember { mutableStateOf(false) }
    var durationMinutes by remember { mutableStateOf(60) }
    var remindBefore by remember { mutableStateOf(0) }
    var error by remember { mutableStateOf("") }
    var deletingItem by remember { mutableStateOf<DayItem?>(null) }
    var ringtoneKey by remember { mutableStateOf(SoundHelper.selectedKey(context)) }
    var bulkText by remember { mutableStateOf("") }
    var bulkFeedback by remember { mutableStateOf("") }

    LaunchedEffect(selectedDate) {
        if (editingId == null) formDate = selectedDate
    }

    fun resetForm(date: Long = selectedDate) {
        editingId = null
        title = ""
        notes = ""
        importance = "عادية"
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
        importance = item.importance
        formDate = item.dateMillis
        hour12 = item.hour12
        minute = item.minute
        isPm = item.isPm
        durationMinutes = item.durationMinutes
        remindBefore = item.remindBeforeMinutes
        error = ""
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

    // The selected day, organised: by start time, then importance.
    val dayItems = items
        .filter { it.dateMillis == selectedDate }
        .sortedWith(compareBy<DayItem> { it.startAtMillis }
            .thenBy { it.importanceRank() }
            .thenBy { it.id })
    val doneCount = dayItems.count { it.isDone }
    val upcomingCount = dayItems.count { !it.isDone && it.endMillis() > now }

    // «اللي جاية» is about today, whatever day is being viewed.
    val today = DayItem.todayStartMillis()
    val todayItems = items
        .filter { it.dateMillis == today && !it.isDone }
        .sortedBy { it.startAtMillis }
    val ongoingItem = todayItems.firstOrNull {
        it.startAtMillis <= now && it.endMillis() > now
    }
    val nextTodayItem = todayItems.firstOrNull { it.startAtMillis > now }

    // Overlap detection: an item starting before an earlier one ends.
    val overlapIds = mutableSetOf<Long>()
    var maxEnd = Long.MIN_VALUE
    var maxEndItem: DayItem? = null
    for (item in dayItems) {
        if (item.startAtMillis < maxEnd) {
            overlapIds.add(item.id)
            maxEndItem?.let { overlapIds.add(it.id) }
        }
        if (item.endMillis() > maxEnd) {
            maxEnd = item.endMillis()
            maxEndItem = item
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

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(DayColors.Bg)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { Spacer(modifier = Modifier.height(6.dp)) }

        // ---- Header card: day label, big date, live clock, day nav ----
        item {
            SectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when (selectedDate) {
                                today -> "جدول النهاردة"
                                DayItem.addDays(today, 1) -> "جدول بكرة"
                                else -> "جدول اليوم"
                            },
                            color = DayColors.Accent,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = formatDateAr(selectedDate),
                            color = DayColors.Cream,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "الوقت دلوقتي",
                            color = DayColors.Muted,
                            fontSize = 13.sp
                        )
                        val (clock, period) = formatClockWithSeconds(now)
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = period,
                                color = DayColors.Cream,
                                fontSize = 14.sp
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = clock,
                                color = DayColors.Cream,
                                fontSize = 26.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // RTL: right arrow goes to the previous day, like the web.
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
                        onClick = { selectedDate = DayItem.addDays(today, 1) },
                        modifier = Modifier.weight(1f)
                    )
                    ArrowButton(symbol = "‹") {
                        selectedDate = DayItem.addDays(selectedDate, 1)
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(DayColors.CardLight)
                        .clickable {
                            pickDate(selectedDate) { selectedDate = it }
                        }
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(text = "📅", fontSize = 18.sp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = formatDateNumeric(selectedDate),
                            color = DayColors.Cream,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(text = "▾", color = DayColors.Accent, fontSize = 16.sp)
                }
                Spacer(modifier = Modifier.height(14.dp))

                // «اللي جاية» inner card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(DayColors.CardLight)
                        .padding(16.dp)
                ) {
                    Text(
                        text = "اللي جاية",
                        color = DayColors.Accent,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    when {
                        ongoingItem != null -> {
                            Text(
                                text = ongoingItem.title,
                                color = DayColors.Cream,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "شغالة دلوقتي • بتخلص " +
                                    formatClock(ongoingItem.endMillis()),
                                color = DayColors.Muted,
                                fontSize = 15.sp
                            )
                        }
                        nextTodayItem != null -> {
                            Text(
                                text = nextTodayItem.title,
                                color = DayColors.Cream,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = formatClock(nextTodayItem.startAtMillis) +
                                    " • " + remainingLabel(
                                        now, nextTodayItem.startAtMillis
                                    ),
                                color = DayColors.Muted,
                                fontSize = 15.sp
                            )
                        }
                        else -> {
                            Text(
                                text = "مفيش حاجة جاية – يومك فاضي أو خلّصت كله",
                                color = DayColors.Cream,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "عدد الحاجات: ${dayItems.size} • " +
                            "خلص: $doneCount • اللي جاي: $upcomingCount",
                        color = DayColors.Muted,
                        fontSize = 14.sp
                    )
                    Text(
                        text = "تفعيل كل التنبيهات",
                        color = DayColors.Accent,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50.dp))
                            .clickable { vm.rescheduleAll() }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // ---- Permission guidance (compact, hidden once granted) ----
        if (!canExact) {
            item {
                PermissionCard(
                    text = "لازم تسمح بالمنبهات الدقيقة عشان التذكير يرن في " +
                        "وقته بالظبط حتى لو التليفون نايم.",
                    buttonText = "السماح بالمنبه الدقيق",
                    onClick = {
                        openSettings(
                            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                                .apply {
                                    data = Uri.parse("package:${context.packageName}")
                                }
                        )
                    }
                )
            }
        }
        if (!batteryOk) {
            item {
                PermissionCard(
                    text = "فعّل «تجاهل تحسين البطارية» للتطبيق عشان " +
                        "أندرويد ما يوقفش التذكير في الخلفية.",
                    buttonText = "تجاهل تحسين البطارية",
                    onClick = {
                        openSettings(
                            Intent(
                                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS
                            ).apply {
                                data = Uri.parse("package:${context.packageName}")
                            }
                        )
                    }
                )
            }
        }
        if (!fullScreenOk) {
            item {
                PermissionCard(
                    text = "اسمح بتنبيه ملء الشاشة عشان شاشة المنبه تظهر " +
                        "والتليفون مقفول.",
                    buttonText = "السماح بتنبيه ملء الشاشة",
                    onClick = {
                        openSettings(
                            Intent(
                                Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT
                            ).apply {
                                data = Uri.parse("package:${context.packageName}")
                            }
                        )
                    }
                )
            }
        }

        // ---- Ringtone picker: 2-column grid, tap to hear + choose ----
        item {
            SectionCard {
                Text(
                    text = "🔊 صوت رنة التنبيه",
                    color = DayColors.Cream,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "دوس على أي رنة عشان تسمعها وتختارها، " +
                        "وهترن بيها كل تنبيهاتك",
                    color = DayColors.Muted,
                    fontSize = 14.sp
                )
                Spacer(modifier = Modifier.height(12.dp))
                for (rowOptions in SoundHelper.OPTIONS.chunked(2)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        for (option in rowOptions) {
                            val isSelected = option.key == ringtoneKey
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(
                                        if (isSelected) {
                                            DayColors.Accent
                                        } else {
                                            DayColors.CardLight
                                        }
                                    )
                                    .clickable {
                                        ringtoneKey = option.key
                                        SoundHelper.saveSelectedKey(
                                            context, option.key
                                        )
                                        SoundHelper.playPreview(option.key)
                                    }
                                    .padding(
                                        horizontal = 14.dp, vertical = 16.dp
                                    ),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = option.labelAr,
                                    color = if (isSelected) {
                                        DayColors.OnAccent
                                    } else {
                                        DayColors.Cream
                                    },
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                if (isSelected) {
                                    Text(
                                        text = "✓",
                                        color = DayColors.OnAccent,
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(DayColors.Card),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "▶",
                                            color = DayColors.Cream,
                                            fontSize = 13.sp
                                        )
                                    }
                                }
                            }
                        }
                        if (rowOptions.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }
                Text(
                    text = "الرنة المختارة دلوقتي: " +
                        SoundHelper.labelFor(ringtoneKey),
                    color = DayColors.Muted,
                    fontSize = 14.sp
                )
            }
        }

        // ---- Bulk entry: write everything at once, one item per line ----
        item {
            SectionCard {
                Text(
                    text = "اكتب اللي وراك مرة واحدة",
                    color = DayColors.Cream,
                    fontSize = 20.sp,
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
                    label = { Text(text = "اللي وراك النهاردة…") },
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
                        for (line in lines) {
                            val parsed = parseBulkLine(line)
                            if (parsed == null) {
                                notUnderstood.add(line)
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
                            added > 0 && notUnderstood.isEmpty() ->
                                "تمام، اتضافت $added حاجة واترتّبت في الجدول ✓"
                            added > 0 ->
                                "اتضافت $added حاجة، بس ما فهمتش دول: " +
                                    notUnderstood.joinToString(" / ")
                            else ->
                                "ما فهمتش الوقت، اكتبه زي: اجتماع الساعة 3 العصر"
                        }
                        if (added > 0 && notUnderstood.isEmpty()) bulkText = ""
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

        // ---- Add / edit form ----
        item {
            SectionCard {
                Text(
                    text = if (editingId == null) {
                        "إضافة حاجة جديدة"
                    } else {
                        "تعديل الحاجة"
                    },
                    color = DayColors.Cream,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(text = "اسم الميعاد أو الحاجة اللي وراك") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = dayTextFieldColors()
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(DayColors.CardLight)
                        .clickable { pickDate(formDate) { formDate = it } }
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(text = "📅", fontSize = 18.sp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "التاريخ: ${formatDateAr(formDate)}",
                            color = DayColors.Cream,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(text = "▾", color = DayColors.Accent, fontSize = 16.sp)
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PillButton(
                        text = "النهاردة",
                        selected = formDate == today,
                        onClick = {
                            formDate = today
                            selectedDate = today
                        },
                        modifier = Modifier.weight(1f)
                    )
                    PillButton(
                        text = "بكرة",
                        selected = formDate == DayItem.addDays(today, 1),
                        onClick = {
                            formDate = DayItem.addDays(today, 1)
                            selectedDate = formDate
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DropdownField(
                        label = "الساعة",
                        options = hourOptions,
                        selected = hour12.toString(),
                        onSelect = { hour12 = it.toInt() },
                        modifier = Modifier.weight(1f)
                    )
                    DropdownField(
                        label = "الدقيقة",
                        options = minuteOptions,
                        selected = "%02d".format(minute),
                        onSelect = { minute = it.toInt() },
                        modifier = Modifier.weight(1f)
                    )
                    DropdownField(
                        label = "صباحًا / مساءً",
                        options = listOf("صباحًا", "مساءً"),
                        selected = if (isPm) "مساءً" else "صباحًا",
                        onSelect = { isPm = it == "مساءً" },
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "الأهمية",
                    color = DayColors.Muted,
                    fontSize = 13.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    for (level in listOf("عادية", "مهمة", "عاجلة")) {
                        val isSelected = importance == level
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(50.dp))
                                .background(
                                    if (isSelected) {
                                        importanceColor(level)
                                    } else {
                                        DayColors.CardLight
                                    }
                                )
                                .clickable { importance = level }
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = level,
                                color = if (isSelected) {
                                    DayColors.OnAccent
                                } else {
                                    DayColors.Cream
                                },
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DropdownField(
                        label = "المدة",
                        options = durationOptions.map { it.second },
                        selected = durationLabel(durationMinutes),
                        onSelect = { label ->
                            durationMinutes = durationOptions
                                .firstOrNull { it.second == label }?.first ?: 60
                        },
                        modifier = Modifier.weight(1f)
                    )
                    DropdownField(
                        label = "التذكير قبلها",
                        options = advanceOptions.map { advanceLabel(it) },
                        selected = advanceLabel(remindBefore),
                        onSelect = { label ->
                            remindBefore = advanceOptions
                                .firstOrNull { advanceLabel(it) == label } ?: 0
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(text = "ملحوظة (اختياري)") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = dayTextFieldColors()
                )
                if (error.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = error,
                        color = DayColors.Danger,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            if (title.isBlank()) {
                                error = "اكتب اسم الميعاد أو الحاجة الأول"
                            } else {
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
                                    remindBeforeMinutes = remindBefore
                                )
                                selectedDate = saveDate
                                resetForm(saveDate)
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(50.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = DayColors.Accent,
                            contentColor = DayColors.OnAccent
                        )
                    ) {
                        Text(
                            text = if (editingId == null) {
                                "احفظ ورتّب"
                            } else {
                                "احفظ التعديل"
                            },
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(vertical = 6.dp)
                        )
                    }
                    if (editingId != null) {
                        PillButton(
                            text = "إلغاء التعديل",
                            selected = false,
                            onClick = { resetForm() },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // ---- Timeline ----
        item {
            Text(
                text = "جدول ${formatDateAr(selectedDate)}",
                color = DayColors.Cream,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
        }

        if (dayItems.isEmpty()) {
            item {
                SectionCard {
                    Text(
                        text = "مفيش حاجات في اليوم ده لسه. " +
                            "اكتب أول حاجة فوق واحفظها.",
                        color = DayColors.Muted,
                        fontSize = 16.sp
                    )
                }
            }
        }

        itemsIndexed(dayItems, key = { _, item -> item.id }) { index, item ->
            Column {
                if (index > 0) {
                    val previous = dayItems[index - 1]
                    val gapMinutes =
                        ((item.startAtMillis - previous.endMillis()) / 60_000L)
                            .toInt()
                    if (gapMinutes > 0) {
                        Text(
                            text = "وقت فاضي: $gapMinutes دقيقة",
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            color = DayColors.Muted,
                            fontSize = 15.sp,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
                DayItemCard(
                    item = item,
                    hasOverlap = overlapIds.contains(item.id),
                    onToggleDone = { done -> vm.markDone(item, done) },
                    onEdit = { startEdit(item) },
                    onDelete = { deletingItem = item }
                )
            }
        }

        item {
            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    deletingItem?.let { item ->
        AlertDialog(
            onDismissRequest = { deletingItem = null },
            containerColor = DayColors.Card,
            title = {
                Text(text = "حذف الحاجة؟", color = DayColors.Cream)
            },
            text = {
                Text(
                    text = "هتمسح «${item.title}» من الجدول " +
                        "ومش هتتذكّر بيها.",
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

/** Compact dark permission-guidance card with an orange action button. */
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

@Composable
fun DayItemCard(
    item: DayItem,
    hasOverlap: Boolean,
    onToggleDone: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (hasOverlap) {
                DayColors.DangerCard
            } else {
                DayColors.Card
            },
            contentColor = DayColors.Cream
        ),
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
                Checkbox(
                    checked = item.isDone,
                    onCheckedChange = onToggleDone,
                    colors = CheckboxDefaults.colors(
                        checkedColor = DayColors.Accent,
                        checkmarkColor = DayColors.OnAccent,
                        uncheckedColor = DayColors.Muted
                    )
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        color = if (item.isDone) {
                            DayColors.Muted
                        } else {
                            DayColors.Cream
                        },
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        textDecoration = if (item.isDone) {
                            TextDecoration.LineThrough
                        } else {
                            TextDecoration.None
                        }
                    )
                    Text(
                        text = "من ${formatClock(item.startAtMillis)} " +
                            "إلى ${formatClock(item.endMillis())}",
                        color = DayColors.Accent,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "المدة: ${durationLabel(item.durationMinutes)}" +
                            " • الأهمية: ${item.importance}" +
                            " • التذكير: ${advanceLabel(item.remindBeforeMinutes)}",
                        color = DayColors.Muted,
                        fontSize = 14.sp
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "●",
                    color = importanceColor(item.importance),
                    fontSize = 22.sp
                )
            }
            if (item.notes.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = item.notes,
                    color = DayColors.Cream,
                    fontSize = 15.sp
                )
            }
            if (hasOverlap) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "⚠️ تعارض: الحاجة دي بتتداخل في الوقت " +
                        "مع حاجة تانية في الجدول.",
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
                    text = if (item.isDone) "رجّعها" else "خلصتها",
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
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(50.dp))
                        .background(DayColors.CardLight)
                        .clickable { onDelete() }
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "حذف",
                        color = DayColors.Danger,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
