package ua.pererva.ui.day

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ua.pererva.data.DayFacts
import ua.pererva.data.DaysOff
import ua.pererva.data.ScheduleEngine
import ua.pererva.data.Timetable
import ua.pererva.data.daysCount
import ua.pererva.data.hoursMinutes
import ua.pererva.ui.components.AppSheet
import ua.pererva.ui.components.Choice
import ua.pererva.ui.components.PrimaryButton
import ua.pererva.ui.components.Stepper
import ua.pererva.ui.components.TextAction
import ua.pererva.ui.components.bouncyClick
import ua.pererva.ui.editors.TimeChip
import ua.pererva.ui.editors.TimeDialog
import ua.pererva.ui.theme.Ink
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

private enum class Kind(val title: String) { NORMAL("Звичайний день"), SHORT("Скорочені уроки"), OFF("Без уроків") }

/** Makes one date different from the usual timetable: shorter lessons, a free day, or the start of the holidays. */
@Composable
fun DaySheet(tt: Timetable, date: LocalDate, today: LocalDate, onDismiss: () -> Unit, onSave: (Timetable) -> Unit) =
    AppSheet(onDismiss) { DayForm(tt, date, today, onSave) }

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun DayForm(tt: Timetable, start: LocalDate, today: LocalDate, onSave: (Timetable) -> Unit) {
    var date by remember { mutableStateOf(start) }
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    ScheduleEngine.dayFull.getValue(date.dayOfWeek).replaceFirstChar { it.uppercase() },
                    style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() },
                )
                Text(
                    ScheduleEngine.dayMonth(date) + if (date == today) ", сьогодні" else "",
                    style = MaterialTheme.typography.bodyMedium, color = Ink.soft,
                )
            }
            Arrow(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Попередній день") { date = date.minusDays(1) }
            Arrow(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Наступний день") { date = date.plusDays(1) }
        }
        Spacer(Modifier.height(10.dp))

        val off = tt.offOn(date)
        val saved = tt.shortDays[date]
        val usual = remember(tt, date) { ScheduleEngine.slotsFor(tt.withNormalDay(date), date) }
        var kind by remember(tt, date) { mutableStateOf(if (off != null) Kind.OFF else if (saved != null) Kind.SHORT else Kind.NORMAL) }
        var lesson by remember(tt, date) { mutableIntStateOf(saved?.firstOrNull()?.minutes?.toInt() ?: 30) }
        var pause by remember(tt, date) {
            mutableIntStateOf(saved?.takeIf { it.size > 1 }?.let { Duration.between(it[0].end, it[1].start).toMinutes().toInt() } ?: 5)
        }
        var first by remember(tt, date) { mutableStateOf((saved ?: tt.bells).firstOrNull()?.start ?: LocalTime.of(8, 30)) }
        var from by remember(tt, date) { mutableStateOf(off?.from ?: date) }
        var until by remember(tt, date) { mutableStateOf(off?.to ?: date) }
        var pickFirst by remember { mutableStateOf(false) }
        var pickUntil by remember { mutableStateOf(false) }

        Kind.entries.forEach { k ->
            KindRow(
                k.title,
                when (k) {
                    Kind.NORMAL -> DayFacts.hours(usual).replaceFirstChar { it.uppercase() }
                    Kind.SHORT -> "Інші дзвінки лише на цю дату"
                    Kind.OFF -> "Вихідний, свято чи канікули"
                },
                k == kind,
            ) { kind = k }
        }

        AnimatedContent(kind, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "kind") { k ->
            Column(Modifier.fillMaxWidth()) {
                when (k) {
                    Kind.NORMAL -> if (off != null && off.length > 1) {
                        Text(
                            "Решта днів (${ScheduleEngine.dateRange(off.from, off.to)}) залишиться без уроків.",
                            style = MaterialTheme.typography.bodyMedium, color = Ink.soft, modifier = Modifier.padding(top = 8.dp),
                        )
                        TextAction("Прибрати всі ці вихідні", onClick = { onSave(tt.withoutDaysOff(off)) })
                    }
                    Kind.SHORT -> {
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Перший дзвінок", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            TimeChip(first, "Перший дзвінок") { pickFirst = true }
                        }
                        Stepper("Урок", "$lesson хв", { if (lesson > 15) lesson -= 5 }, { if (lesson < 60) lesson += 5 })
                        Stepper("Перерва", "$pause хв", { if (pause > 0) pause -= 5 }, { if (pause < 30) pause += 5 })
                        val day = ScheduleEngine.slotsFor(tt.withShortDay(date, Timetable.shortBells(tt.bells, first, lesson, pause)), date)
                        val earlier = if (day.isEmpty() || usual.isEmpty()) 0L else Duration.between(day.last().end, usual.last().end).toMinutes()
                        Text(
                            DayFacts.hours(day).replaceFirstChar { it.uppercase() } +
                                if (earlier > 0) ". Додому на ${hoursMinutes(earlier)} раніше." else ".",
                            style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                    Kind.OFF -> {
                        Spacer(Modifier.height(10.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Choice("Лише цей день", until == date && from == date, { from = date; until = date })
                            Choice(
                                if (until == date) "До іншої дати" else "До ${ScheduleEngine.dayMonth(until)}",
                                until != date || from != date, { pickUntil = true },
                            )
                        }
                        val range = DaysOff(from, until)
                        if (range.length > 1) Text(
                            "${ScheduleEngine.dateRange(range.from, range.to).replaceFirstChar { it.uppercase() }}, ${daysCount(range.length.toInt())}. " +
                                "Таймер, віджет і нагадування відпочиватимуть теж.",
                            style = MaterialTheme.typography.bodyMedium, color = Ink.soft, modifier = Modifier.padding(top = 10.dp),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        PrimaryButton(
            "Зберегти",
            onClick = {
                onSave(
                    when (kind) {
                        Kind.NORMAL -> tt.withNormalDay(date)
                        Kind.SHORT -> tt.withShortDay(date, Timetable.shortBells(tt.bells, first, lesson, pause))
                        Kind.OFF -> (if (off != null) tt.withoutDaysOff(off) else tt).withDaysOff(DaysOff(from, until))
                    },
                )
            },
            modifier = Modifier.fillMaxWidth(),
        )

        if (pickFirst) TimeDialog("Перший дзвінок", first, { pickFirst = false }) { first = it; pickFirst = false }
        if (pickUntil) {
            val min = date.toEpochDay() * DAY_MS
            val state = rememberDatePickerState(
                initialSelectedDateMillis = maxOf(until, date.plusDays(1)).toEpochDay() * DAY_MS,
                selectableDates = object : SelectableDates {
                    override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis >= min
                },
            )
            val colors = DatePickerDefaults.colors(
                containerColor = Ink.paper, selectedDayContainerColor = Ink.accent, selectedDayContentColor = Ink.onInk,
                todayDateBorderColor = Ink.soft, todayContentColor = Ink.ink,
            )
            DatePickerDialog(
                onDismissRequest = { pickUntil = false },
                confirmButton = {
                    TextButton(onClick = {
                        state.selectedDateMillis?.let { until = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                        pickUntil = false
                    }) { Text("Готово", color = Ink.accent) }
                },
                dismissButton = { TextButton(onClick = { pickUntil = false }) { Text("Скасувати", color = Ink.soft) } },
                colors = colors,
            ) {
                DatePicker(
                    state, colors = colors, showModeToggle = false,
                    title = { Text("Останній день без уроків", Modifier.padding(start = 24.dp, top = 18.dp), style = MaterialTheme.typography.titleMedium) },
                )
            }
        }
    }
}

private const val DAY_MS = 86_400_000L

@Composable
private fun Arrow(icon: androidx.compose.ui.graphics.vector.ImageVector, about: String, onClick: () -> Unit) {
    Box(Modifier.size(48.dp).bouncyClick(onClick = onClick), contentAlignment = Alignment.Center) { Icon(icon, about, tint = Ink.soft) }
}

@Composable
private fun KindRow(title: String, subtitle: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .bouncyClick(pressedScale = 0.98f, role = Role.RadioButton, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected, onClick = null, colors = RadioButtonDefaults.colors(selectedColor = Ink.accent, unselectedColor = Ink.faint))
        Spacer(Modifier.width(14.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Ink.soft)
        }
    }
}
