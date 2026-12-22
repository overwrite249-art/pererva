package ua.pererva.ui.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import ua.pererva.data.Homework
import ua.pererva.data.ScheduleEngine
import ua.pererva.data.Slot
import ua.pererva.ui.components.AppSheet
import ua.pererva.ui.components.DoneRing
import ua.pererva.ui.components.PrimaryButton
import ua.pererva.ui.components.SecondaryButton
import ua.pererva.ui.components.SectionLabel
import ua.pererva.ui.components.SheetTitle
import ua.pererva.ui.components.bouncyClick
import ua.pererva.ui.theme.Ink
import java.time.LocalDate

/** One lesson on one date: who, where, when, and its homework. */
@Composable
internal fun LessonInfoSheet(
    slot: Slot, today: LocalDate, homework: List<Homework>,
    onToggle: (Homework) -> Unit, onOpenTask: (Homework) -> Unit, onAddTask: () -> Unit, onEdit: () -> Unit, onDismiss: () -> Unit,
) = AppSheet(onDismiss) { LessonInfo(slot, today, homework, onToggle, onOpenTask, onAddTask, onEdit) }

@Composable
internal fun LessonInfo(
    slot: Slot, today: LocalDate, homework: List<Homework>,
    onToggle: (Homework) -> Unit, onOpenTask: (Homework) -> Unit, onAddTask: () -> Unit, onEdit: () -> Unit,
) {
    Column {
        val day = ScheduleEngine.dayPhrase(slot.start.toLocalDate(), today).replaceFirstChar { it.uppercase() }
        SheetTitle(slot.lesson.name, "$day, ${slot.number}-й урок, ${ScheduleEngine.hm(slot.start)}–${ScheduleEngine.hm(slot.end)}")
        if (slot.lesson.teacher.isNotBlank()) Fact("Вчитель", slot.lesson.teacher)
        if (slot.lesson.room.isNotBlank()) Fact("Кабінет", slot.lesson.room)
        if (slot.lesson.note.isNotBlank()) Fact("Примітка", slot.lesson.note)
        if (homework.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            SectionLabel("На цей урок")
            homework.forEach { TaskRow(it, title = null, onToggle = { onToggle(it) }, onOpen = { onOpenTask(it) }, Modifier.offset(x = (-12).dp)) }
        }
        Spacer(Modifier.height(20.dp))
        PrimaryButton("Записати завдання", onClick = onAddTask, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
        SecondaryButton("Змінити урок", onClick = onEdit, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun Fact(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = Ink.soft, modifier = Modifier.weight(0.32f))
        Text(value, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(0.68f))
    }
}

/** A task with its tick ring. [title] is the subject; leave it out where the subject is already on the page. */
@Composable
internal fun TaskRow(h: Homework, title: String?, onToggle: () -> Unit, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.Top) {
        DoneRing(h.done, "Завдання: ${h.subject}", onToggle)
        Column(
            Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .bouncyClick(pressedScale = 0.98f, label = "змінити завдання", onClick = onOpen)
                .padding(start = 6.dp, top = 12.dp, bottom = 10.dp),
        ) {
            if (title != null) Text(title, style = MaterialTheme.typography.titleMedium, color = if (h.done) Ink.faint else Ink.ink)
            Text(
                h.text, style = MaterialTheme.typography.bodyLarge, color = if (h.done) Ink.faint else if (title == null) Ink.ink else Ink.soft,
                textDecoration = if (h.done) TextDecoration.LineThrough else null,
            )
        }
    }
}
