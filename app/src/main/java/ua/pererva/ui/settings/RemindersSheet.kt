package ua.pererva.ui.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import ua.pererva.data.hoursMinutes
import ua.pererva.reminders.BellReminders
import ua.pererva.reminders.ReminderSettings
import ua.pererva.ui.components.AppSheet
import ua.pererva.ui.components.Choice
import ua.pererva.ui.components.SheetTitle
import ua.pererva.ui.home.HintCard
import ua.pererva.ui.homework.Question
import ua.pererva.ui.theme.Ink

/** Which bells to warn about. Android is asked for the notification permission on the first "yes". */
@Composable
fun RemindersSheet(settings: ReminderSettings, onChange: (ReminderSettings) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(BellReminders.canNotify(context)) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = BellReminders.canNotify(context) }
    // Coming back from the system settings.
    LifecycleResumeEffect(Unit) {
        allowed = BellReminders.canNotify(context)
        onPauseOrDispose { }
    }
    AppSheet(onDismiss) {
        RemindersForm(
            settings, allowed,
            onChange = {
                onChange(it)
                if (it.enabled && !allowed && Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
            },
            onAllow = { BellReminders.openNotificationSettings(context) },
        )
    }
}

@Composable
internal fun RemindersForm(s: ReminderSettings, allowed: Boolean, onChange: (ReminderSettings) -> Unit, onAllow: () -> Unit) {
    Column {
        SheetTitle("Нагадування", "Під час уроків телефон лише вібрує, без звуку.")
        if (s.enabled && !allowed) {
            HintCard(
                title = "Сповіщення вимкнені",
                text = "Android не показує сповіщень від «Перерви». Увімкни їх у налаштуваннях.",
                button = "Відкрити налаштування", onClick = onAllow,
            )
            Spacer(Modifier.height(16.dp))
        }
        fun lead(n: Int) = if (n == 0) "Ні" else hoursMinutes(n.toLong())
        Options("До кінця уроку", ReminderSettings.END_CHOICES, s.beforeEnd, ::lead) { onChange(s.copy(beforeEnd = it)) }
        Options("До початку уроку", ReminderSettings.START_CHOICES, s.beforeStart, ::lead) { onChange(s.copy(beforeStart = it)) }
        Options("Зранку, до першого уроку", ReminderSettings.FIRST_CHOICES, s.beforeFirst, ::lead) { onChange(s.copy(beforeFirst = it)) }
        Options(
            "Увечері, якщо на завтра є завдання", ReminderSettings.HOMEWORK_CHOICES, s.homeworkAt,
            { if (it == 0) "Ні" else "О ${it / 60}:00" },
        ) { onChange(s.copy(homeworkAt = it)) }
        Text(
            "У вихідні, канікули та скорочені дні нагадування самі підлаштовуються.",
            style = MaterialTheme.typography.bodyMedium, color = Ink.soft, modifier = Modifier.padding(top = 2.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Options(title: String, values: List<Int>, selected: Int, name: (Int) -> String, onPick: (Int) -> Unit) {
    Question(title)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        values.forEach { v -> Choice(name(v), v == selected, { onPick(v) }) }
    }
    Spacer(Modifier.height(20.dp))
}
