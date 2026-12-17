package com.mohamed.dayplanner.alarm

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mohamed.dayplanner.data.AppDatabase
import com.mohamed.dayplanner.ui.DayColors
import com.mohamed.dayplanner.ui.Theme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Full-screen alarm screen.
 *
 * The manifest sets showWhenLocked + turnScreenOn, and onCreate adds
 * FLAG_KEEP_SCREEN_ON, so this screen appears over the lock screen and
 * wakes the device. It shows the item name big, with three actions:
 * خلصتها (done), غفوة 10 دقايق (snooze 10 min), انطق الاسم تاني (speak again).
 * The back button does not dismiss it — Mohamed picks one of the actions.
 */
class AlarmActivity : ComponentActivity() {

    private var itemId: Long = -1L
    private var isPre: Boolean = false
    private var preMin: Int = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
        )
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }

        itemId = intent.getLongExtra(AlarmScheduler.EXTRA_ITEM_ID, -1L)
        isPre = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_PRE, false)
        preMin = intent.getIntExtra(AlarmScheduler.EXTRA_PRE_MIN, 0)
        val extraTitle = intent.getStringExtra(AlarmScheduler.EXTRA_TITLE) ?: ""
        val extraNotes = intent.getStringExtra(AlarmScheduler.EXTRA_NOTES) ?: ""
        showUi(extraTitle.ifBlank { "حان وقت الميعاد" }, extraNotes)

        CoroutineScope(Dispatchers.IO).launch {
            val item = AppDatabase.get(this@AlarmActivity).dayItemDao().getById(itemId)
            if (item != null) {
                runOnUiThread { showUi(item.title, item.notes) }
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // No dismissing the alarm with the back button — choose an action.
    }

    private fun showUi(titleText: String, notesText: String) {
        setContent {
            Theme {
                Surface(modifier = Modifier.fillMaxSize(), color = DayColors.Bg) {
                    AlarmScreen(
                        title = titleText,
                        notes = notesText,
                        isPre = isPre,
                        preMin = preMin,
                        onDone = { onDoneClicked() },
                        onSnooze = { onSnoozeClicked() },
                        onSpeakAgain = { onSpeakAgainClicked() }
                    )
                }
            }
        }
    }

    private fun stopServiceAndFinish() {
        val stop = Intent(this, AlarmService::class.java).apply {
            action = AlarmService.ACTION_STOP
        }
        startService(stop)
        finish()
    }

    private fun onDoneClicked() {
        CoroutineScope(Dispatchers.IO).launch {
            val dao = AppDatabase.get(this@AlarmActivity).dayItemDao()
            val item = dao.getById(itemId)
            if (item != null && !item.isRepeating()) {
                dao.update(item.copy(isDone = true))
                AlarmScheduler.cancel(this@AlarmActivity, item)
            }
            // A repeating item stays alive: AlarmReceiver already booked
            // its next occurrence when this alarm fired, so «خلصتها» here
            // only stops the ringing. Ending the whole series is done
            // from the list (خلصتها / حذف on the card).
            runOnUiThread { stopServiceAndFinish() }
        }
    }

    private fun onSnoozeClicked() {
        CoroutineScope(Dispatchers.IO).launch {
            val dao = AppDatabase.get(this@AlarmActivity).dayItemDao()
            val item = dao.getById(itemId)
            if (item != null) {
                AlarmScheduler.snooze(this@AlarmActivity, item, 10)
            }
            runOnUiThread { stopServiceAndFinish() }
        }
    }

    private fun onSpeakAgainClicked() {
        val again = Intent(this, AlarmService::class.java).apply {
            action = AlarmService.ACTION_SPEAK_AGAIN
            putExtra(AlarmScheduler.EXTRA_ITEM_ID, itemId)
        }
        startService(again)
    }
}

@Composable
fun AlarmScreen(
    title: String,
    notes: String,
    isPre: Boolean,
    preMin: Int,
    onDone: () -> Unit,
    onSnooze: () -> Unit,
    onSpeakAgain: () -> Unit
) {
    val timeNow = remember {
        SimpleDateFormat("hh:mm a", Locale("ar")).format(Date())
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DayColors.Bg)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = if (isPre) "⏳ تذكير مبكر — باقي $preMin دقائق" else "⏰ حان الميعاد الآن",
            color = DayColors.Accent,
            fontSize = 24.sp,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(text = timeNow, fontSize = 20.sp, color = DayColors.Muted)
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = title,
            color = DayColors.Cream,
            fontSize = 32.sp,
            textAlign = TextAlign.Center,
            lineHeight = 40.sp
        )
        if (notes.isNotBlank()) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(text = notes, color = DayColors.Muted, fontSize = 18.sp, textAlign = TextAlign.Center)
        }
        Spacer(modifier = Modifier.height(32.dp))
        Button(
            onClick = onDone,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(50.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = DayColors.Accent,
                contentColor = DayColors.OnAccent
            )
        ) { Text(text = "خلصتها", fontSize = 20.sp) }
        Spacer(modifier = Modifier.height(12.dp))
        OutlinedButton(
            onClick = onSnooze,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(50.dp),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = DayColors.CardLight,
                contentColor = DayColors.Cream
            )
        ) { Text(text = "غفوة 10 دقايق", fontSize = 20.sp) }
        Spacer(modifier = Modifier.height(12.dp))
        OutlinedButton(
            onClick = onSpeakAgain,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(50.dp),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = DayColors.CardLight,
                contentColor = DayColors.Cream
            )
        ) { Text(text = "انطق الاسم تاني", fontSize = 20.sp) }
    }
}
