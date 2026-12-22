package ua.pererva.ui.homework

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ua.pererva.R
import ua.pererva.data.Homework
import ua.pererva.data.HomeworkPlan
import ua.pererva.data.ScheduleEngine
import ua.pererva.data.Timetable
import ua.pererva.ui.components.AppSheet
import ua.pererva.ui.components.Choice
import ua.pererva.ui.components.Owl
import ua.pererva.ui.components.PrimaryButton
import ua.pererva.ui.components.SectionLabel
import ua.pererva.ui.components.SheetTitle
import ua.pererva.ui.components.TextAction
import ua.pererva.ui.editors.AppTextField
import ua.pererva.ui.home.TaskRow
import ua.pererva.ui.theme.Ink
import java.time.LocalDate

/** Everything to be done, by the day it's due. Finished tasks step aside but can be brought back. */
@Composable
fun HomeworkTab(
    homework: List<Homework>,
    today: LocalDate,
    onToggle: (Homework) -> Unit,
    onOpen: (Homework) -> Unit,
    onAdd: () -> Unit,
) {
    var showDone by rememberSaveable { mutableStateOf(false) }
    val open = homework.filter { !it.done }
    val done = homework.filter { it.done }.sortedByDescending { it.due }
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).animateContentSize(),
        ) {
            if (open.isEmpty()) NothingToDo(any = done.isNotEmpty())
            val (late, ahead) = open.partition { it.due.isBefore(today) }
            if (late.isNotEmpty()) Group("Не встигнуто", late, onToggle, onOpen)
            ahead.groupBy { it.due }.toSortedMap().forEach { (date, items) ->
                val phrase = ScheduleEngine.dayPhrase(date, today)
                val extra = if (phrase == "завтра") ", " + ScheduleEngine.dayFull.getValue(date.dayOfWeek) else ""
                Group("На " + onDay(phrase, date) + extra, items, onToggle, onOpen)
            }
            if (done.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                TextAction(
                    if (showDone) "Сховати зроблені" else "Показати зроблені (${done.size})",
                    onClick = { showDone = !showDone }, color = Ink.soft,
                )
                if (showDone) done.forEach { TaskRow(it, it.subject, { onToggle(it) }, { onOpen(it) }) }
            }
            Spacer(Modifier.height(16.dp))
        }
        Box(Modifier.background(Ink.paper).padding(horizontal = 18.dp, vertical = 12.dp)) {
            PrimaryButton("Записати завдання", onClick = onAdd, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** «сьогодні», «завтра», «середу», «12 січня» after «На …». */
private fun onDay(phrase: String, date: LocalDate) = when (phrase) {
    "сьогодні", "завтра" -> phrase
    ScheduleEngine.dayFull[date.dayOfWeek] -> ScheduleEngine.dayAcc.getValue(date.dayOfWeek)
    else -> ScheduleEngine.dayMonth(date)
}

@Composable
private fun Group(title: String, items: List<Homework>, onToggle: (Homework) -> Unit, onOpen: (Homework) -> Unit) {
    SectionLabel(title, Modifier.padding(start = 4.dp, top = 12.dp, bottom = 2.dp))
    items.forEach { TaskRow(it, it.subject, { onToggle(it) }, { onOpen(it) }, Modifier.offset(x = (-8).dp)) }
}

@Composable
private fun NothingToDo(any: Boolean) {
    Owl(R.drawable.owl_break_img, Modifier.padding(top = 28.dp).size(width = 190.dp, height = 138.dp))
    Spacer(Modifier.height(18.dp))
    Text(if (any) "Усе зроблено" else "Завдань поки немає", style = MaterialTheme.typography.headlineMedium)
    Spacer(Modifier.height(6.dp))
    Text(
        "Запиши домашнє тут або прямо з уроку на вкладці «Зараз». Воно зʼявиться біля уроку, на який його задали.",
        style = MaterialTheme.typography.bodyLarge, color = Ink.soft,
    )
}

/**
 * Writes down or edits a task. The date is picked among the coming lessons of the subject, so nobody
 * has to count days. [from] = the earliest date to offer.
 */
@Composable
fun HomeworkSheet(
    tt: Timetable, item: Homework?, subject: String?, from: LocalDate, today: LocalDate, newId: Long,
    onDismiss: () -> Unit, onSave: (Homework) -> Unit, onDelete: (Homework) -> Unit,
) = AppSheet(onDismiss) { HomeworkForm(tt, item, subject, from, today, newId, onSave, onDelete) }

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HomeworkForm(
    tt: Timetable, item: Homework?, subject: String?, from: LocalDate, today: LocalDate, newId: Long,
    onSave: (Homework) -> Unit, onDelete: (Homework) -> Unit,
) {
    val fixed = subject != null
    var picked by rememberSaveable { mutableStateOf(subject) }
    var text by rememberSaveable { mutableStateOf(item?.text.orEmpty()) }
    val dates = remember(picked, tt) {
        val ahead = picked?.let { HomeworkPlan.lessonDates(tt, it, from, 3) }.orEmpty()
        (listOfNotNull(item?.due) + ahead).distinct().sorted().ifEmpty { listOf(maxOf(from, today.plusDays(1))) }
    }
    var due by remember(picked) { mutableStateOf(item?.due ?: dates.first()) }

    Column {
        SheetTitle(if (item == null) "Нове завдання" else "Завдання", if (fixed) subject else null)
        if (!fixed) {
            // Subjects of the week, those met most often first.
            val subjects = remember(tt) {
                tt.days.values.flatten().mapNotNull { it?.name }.groupingBy { it }.eachCount().entries
                    .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).map { it.key }
            }
            if (subjects.isEmpty()) {
                Text("Спершу додай уроки на вкладці «Розклад».", style = MaterialTheme.typography.bodyLarge, color = Ink.soft)
                return@Column
            }
            Question("Предмет")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                subjects.forEach { s -> Choice(s, s == picked, { picked = s }) }
            }
            Spacer(Modifier.height(18.dp))
        }
        if (picked != null) {
            Question("На коли")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                dates.forEach { d ->
                    Choice(ScheduleEngine.dayPhrase(d, today).let { if (it.contains(',')) ScheduleEngine.dayMonth(d) else it }.replaceFirstChar { it.uppercase() }, d == due, { due = d })
                }
            }
            Spacer(Modifier.height(18.dp))
        }
        AppTextField(text, { text = it }, "Що задали", lines = 3)
        Spacer(Modifier.height(18.dp))
        PrimaryButton(
            "Зберегти",
            onClick = { onSave(Homework(item?.id ?: newId, picked!!, due, text.trim(), item?.done ?: false)) },
            enabled = picked != null && text.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        )
        if (item != null) {
            TextAction("Видалити завдання", onClick = { onDelete(item) }, Modifier.align(Alignment.CenterHorizontally).padding(top = 6.dp), color = Ink.danger)
        }
    }
}

@Composable
internal fun Question(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 8.dp))
}
