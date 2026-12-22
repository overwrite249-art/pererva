package ua.pererva.ui.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import ua.pererva.reminders.ReminderPlanner
import ua.pererva.reminders.ReminderSettings
import ua.pererva.ui.components.AppSheet
import ua.pererva.ui.components.Hairline
import ua.pererva.ui.components.SheetTitle
import ua.pererva.ui.components.bouncyClick
import ua.pererva.ui.theme.Ink
import ua.pererva.update.Updater
import ua.pererva.widget.SchoolWidgetProvider
import ua.pererva.widget.WidgetPrefs

@Composable
internal fun MenuSheet(
    reminders: ReminderSettings,
    onDismiss: () -> Unit,
    onImportPdf: () -> Unit,
    onReminders: () -> Unit,
    onDay: () -> Unit,
    onBackup: () -> Unit,
    onDemo: () -> Unit,
    onRestartSetup: () -> Unit,
) {
    AppSheet(onDismiss) { MenuContent(reminders, onDismiss, onImportPdf, onReminders, onDay, onBackup, onDemo, onRestartSetup) }
}

@Composable
internal fun MenuContent(
    reminders: ReminderSettings,
    onDismiss: () -> Unit,
    onImportPdf: () -> Unit,
    onReminders: () -> Unit,
    onDay: () -> Unit,
    onBackup: () -> Unit,
    onDemo: () -> Unit,
    onRestartSetup: () -> Unit,
) {
    val context = LocalContext.current
    Column {
        SheetTitle("Перерва")
        MenuRow(Icons.Rounded.NotificationsActive, "Нагадування", ReminderPlanner.summary(reminders), onReminders)
        MenuRow(Icons.Rounded.EventBusy, "Канікули і скорочені дні", "Коли дзвінки не такі, як завжди", onDay)
        MenuRow(Icons.Rounded.PictureAsPdf, "Імпортувати з nz.ua", "Оновити розклад з нового PDF", onImportPdf)
        MenuRow(Icons.Rounded.SaveAlt, "Копія і обмін", "Зберегти все у файл або надіслати розклад", onBackup)

        Spacer(Modifier.height(18.dp))
        if (SchoolWidgetProvider.isPinSupported(context)) {
            MenuRow(Icons.Rounded.Widgets, "Додати віджет", "На головний екран") { onDismiss(); SchoolWidgetProvider.requestPin(context) }
        }
        var anim by remember { mutableStateOf(WidgetPrefs.animated(context)) }
        MenuRow(
            Icons.Rounded.Animation, "Анімації віджета",
            if (anim) "Вимкни, якщо замість віджета написано «Не вдається завантажити віджет»" else "Простий віджет без руху",
            checked = anim,
        ) { anim = !anim; WidgetPrefs.setAnimated(context, anim) }
        MenuRow(Icons.Rounded.Bolt, "Демо таймера", "Останні 75 секунд уроку. Ще можна утримувати таймер", onDemo)
        MenuRow(Icons.Rounded.Replay, "Налаштувати заново", "Пройти перший запуск ще раз", onRestartSetup)
        Text(
            "Версія " + Updater.currentVersion(context),
            style = MaterialTheme.typography.bodySmall, color = Ink.faint, modifier = Modifier.padding(top = 14.dp, start = 4.dp),
        )
    }
}

@Composable
private fun MenuRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) = MenuRow(icon, title, subtitle, null, onClick)

/** A plain row: the list is separated by rules, not by a card around every item. [checked] adds a switch. */
@Composable
private fun MenuRow(icon: ImageVector, title: String, subtitle: String, checked: Boolean?, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .bouncyClick(pressedScale = 0.98f, role = if (checked == null) Role.Button else Role.Switch, onClick = onClick)
            .semantics { if (checked != null) stateDescription = if (checked) "увімкнено" else "вимкнено" }
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Ink.soft, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Ink.soft)
        }
        if (checked != null) {
            Spacer(Modifier.width(12.dp))
            Switch(
                checked, onCheckedChange = null,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Ink.onInk, checkedTrackColor = Ink.accent, checkedBorderColor = Ink.accent,
                    uncheckedThumbColor = Ink.faint, uncheckedTrackColor = Ink.chip, uncheckedBorderColor = Ink.faint,
                ),
            )
        }
    }
    Hairline(Modifier.padding(start = 42.dp))
}
