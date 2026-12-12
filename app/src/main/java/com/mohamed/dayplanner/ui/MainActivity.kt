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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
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
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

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
                Surface(modifier = Modifier.fillMaxSize()) {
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

/** Small dropdown built from a button + DropdownMenu (no experimental APIs). */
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
        Text(text = label, fontSize = 13.sp, color = MaterialTheme.colorScheme.secondary)
        Spacer(modifier = Modifier.height(4.dp))
        OutlinedButton(
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth()
        ) { Text(text = selected) }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            for (option in options) {
                DropdownMenuItem(
                    text = { Text(text = option) },
                    onClick = { onSelect(option); expanded = false }
                )
            }
        }
    }
}

fun formatDateAr(millis: Long): String =
    SimpleDateFormat("EEEE، d MMMM yyyy", Locale("ar")).format(Date(millis))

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
    "عاجلة" -> Color(0xFFD32F2F)
    "مهمة" -> Color(0xFFF57C00)
    else -> Color(0xFF1976D2)
}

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
    val nextItem = dayItems.firstOrNull { !it.isDone && it.startAtMillis > now }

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
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(text = "جدول اليوم", fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Text(
                text = SimpleDateFormat("hh:mm:ss a", Locale("ar")).format(Date(now)),
                fontSize = 20.sp,
                color = MaterialTheme.colorScheme.secondary
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { selectedDate = DayItem.addDays(selectedDate, -1) },
                    modifier = Modifier.weight(1f)
                ) { Text(text = "اليوم السابق") }
                Button(
                    onClick = { selectedDate = DayItem.todayStartMillis() },
                    modifier = Modifier.weight(1f)
                ) { Text(text = "النهاردة") }
                OutlinedButton(
                    onClick = { selectedDate = DayItem.addDays(selectedDate, 1) },
                    modifier = Modifier.weight(1f)
                ) { Text(text = "اليوم التالي") }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = formatDateAr(selectedDate),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        }

        // ---- Permission guidance (Arabic) ----
        if (!canExact) {
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "لازم تسمح بالمنبهات الدقيقة عشان التذكير يرن في وقته بالظبط حتى لو التليفون نايم.",
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(onClick = {
                            openSettings(
                                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                    data = Uri.parse("package:${context.packageName}")
                                }
                            )
                        }) { Text(text = "السماح بالمنبه الدقيق") }
                    }
                }
            }
        }
        if (!batteryOk) {
            item {
                Card {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "فعّل «تجاهل تحسين البطارية» للتطبيق عشان أندرويد ما يوقفش التذكير في الخلفية.",
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(onClick = {
                            openSettings(
                                Intent(
                                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS
                                ).apply {
                                    data = Uri.parse("package:${context.packageName}")
                                }
                            )
                        }) { Text(text = "تجاهل تحسين البطارية") }
                    }
                }
            }
        }
        if (!fullScreenOk) {
            item {
                Card {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "اسمح بتنبيه ملء الشاشة عشان شاشة المنبه تظهر والتليفون مقفول.",
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(onClick = {
                            openSettings(
                                Intent(
                                    Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT
                                ).apply {
                                    data = Uri.parse("package:${context.packageName}")
                                }
                            )
                        }) { Text(text = "السماح بتنبيه ملء الشاشة") }
                    }
                }
            }
        }

        // ---- Day summary ----
        item {
            Card {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = "عدد الحاجات: ${dayItems.size} • خلص: $doneCount • اللي جاي: $upcomingCount",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (nextItem != null) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "اللي جاي: ${nextItem.title} — ${formatClock(nextItem.startAtMillis)}",
                            fontSize = 16.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(onClick = { vm.rescheduleAll() }) {
                        Text(text = "تفعيل كل التنبيهات")
                    }
                }
            }
        }

        // ---- Ringtone choice (same request as the web trial) ----
        item {
            Card {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = "صوت رنة التنبيه",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    DropdownField(
                        label = "اختار الرنة",
                        options = SoundHelper.OPTIONS.map { it.labelAr },
                        selected = SoundHelper.labelFor(ringtoneKey),
                        onSelect = { label ->
                            ringtoneKey = SoundHelper.keyForLabel(label)
                            SoundHelper.saveSelectedKey(context, ringtoneKey)
                            SoundHelper.playPreview(ringtoneKey)
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "الرنة المختارة هتشتغل مع كل تنبيهاتك، وهتسمعها أول ما تختارها.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }
        }

        // ---- Add / edit form ----
        item {
            Card {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = if (editingId == null) "إضافة حاجة جديدة" else "تعديل الحاجة",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text(text = "اسم الميعاد أو الحاجة اللي وراك") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            val cal = Calendar.getInstance()
                            cal.timeInMillis = formDate
                            DatePickerDialog(
                                context,
                                { _, year, month, day ->
                                    val picked = Calendar.getInstance()
                                    picked.set(year, month, day, 0, 0, 0)
                                    picked.set(Calendar.MILLISECOND, 0)
                                    formDate = DayItem.startOfDay(picked.timeInMillis)
                                },
                                cal.get(Calendar.YEAR),
                                cal.get(Calendar.MONTH),
                                cal.get(Calendar.DAY_OF_MONTH)
                            ).show()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(text = "التاريخ: ${formatDateAr(formDate)}") }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                formDate = DayItem.todayStartMillis()
                                selectedDate = formDate
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text(text = "النهاردة") }
                        OutlinedButton(
                            onClick = {
                                formDate = DayItem.addDays(DayItem.todayStartMillis(), 1)
                                selectedDate = formDate
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text(text = "بكرة") }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                            label = "الأهمية",
                            options = listOf("عادية", "مهمة", "عاجلة"),
                            selected = importance,
                            onSelect = { importance = it },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    DropdownField(
                        label = "التذكير قبلها",
                        options = advanceOptions.map { advanceLabel(it) },
                        selected = advanceLabel(remindBefore),
                        onSelect = { label ->
                            remindBefore = advanceOptions
                                .firstOrNull { advanceLabel(it) == label } ?: 0
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text(text = "ملحوظة (اختياري)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (error.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = error,
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = if (editingId == null) "احفظ ورتّب" else "احفظ التعديل",
                                fontSize = 17.sp
                            )
                        }
                        if (editingId != null) {
                            OutlinedButton(
                                onClick = { resetForm() },
                                modifier = Modifier.weight(1f)
                            ) { Text(text = "إلغاء التعديل") }
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "جدول ${formatDateAr(selectedDate)}",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
        }

        if (dayItems.isEmpty()) {
            item {
                Card {
                    Text(
                        text = "مفيش حاجات في اليوم ده لسه. اكتب أول حاجة فوق واحفظها.",
                        modifier = Modifier.padding(16.dp),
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
                        ((item.startAtMillis - previous.endMillis()) / 60_000L).toInt()
                    if (gapMinutes > 0) {
                        Text(
                            text = "وقت فاضي: $gapMinutes دقيقة",
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            color = MaterialTheme.colorScheme.secondary,
                            fontSize = 15.sp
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
            title = { Text(text = "حذف الحاجة؟") },
            text = { Text(text = "هتمسح «${item.title}» من الجدول ومش هتتذكّر بيها.") },
            confirmButton = {
                TextButton(onClick = {
                    vm.delete(item)
                    deletingItem = null
                }) { Text(text = "احذف") }
            },
            dismissButton = {
                TextButton(onClick = { deletingItem = null }) {
                    Text(text = "إلغاء")
                }
            }
        )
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
        colors = if (hasOverlap) {
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.errorContainer
            )
        } else {
            CardDefaults.cardColors()
        }
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = item.isDone,
                    onCheckedChange = onToggleDone
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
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
                        fontSize = 16.sp
                    )
                    Text(
                        text = "المدة: ${durationLabel(item.durationMinutes)} • " +
                            "الأهمية: ${item.importance} • " +
                            "التذكير: ${advanceLabel(item.remindBeforeMinutes)}",
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.secondary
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
                Spacer(modifier = Modifier.height(4.dp))
                Text(text = item.notes, fontSize = 15.sp)
            }
            if (hasOverlap) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "⚠️ تعارض: الحاجة دي بتتداخل في الوقت مع حاجة تانية في الجدول.",
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { onToggleDone(!item.isDone) },
                    modifier = Modifier.weight(1f)
                ) { Text(text = if (item.isDone) "رجّعها" else "خلصتها") }
                OutlinedButton(
                    onClick = onEdit,
                    modifier = Modifier.weight(1f)
                ) { Text(text = "تعديل") }
                OutlinedButton(
                    onClick = onDelete,
                    modifier = Modifier.weight(1f)
                ) { Text(text = "حذف") }
            }
        }
    }
}
