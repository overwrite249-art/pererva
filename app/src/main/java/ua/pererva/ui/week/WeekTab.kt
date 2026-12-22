package ua.pererva.ui.week

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ua.pererva.data.DayFacts
import ua.pererva.data.Homework
import ua.pererva.data.HomeworkPlan
import ua.pererva.data.ScheduleEngine
import ua.pererva.data.ShortSubject
import ua.pererva.data.Slot
import ua.pererva.data.Timetable
import ua.pererva.ui.components.PrimaryButton
import ua.pererva.ui.components.bouncyClick
import ua.pererva.ui.theme.Corner
import ua.pererva.ui.theme.Ink
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * The whole week on one screen: a column per day, a row per lesson. Today's column is raised, the
 * running lesson is filled with the bell yellow, a yellow dot means homework is waiting.
 * Tap a lesson to open it, tap a date to shorten that day or mark it as free.
 */
@Composable
fun WeekTab(
    tt: Timetable,
    monday: LocalDate,
    now: LocalDateTime,
    homework: List<Homework>,
    onLesson: (Slot) -> Unit,
    onDay: (LocalDate) -> Unit,
    onEdit: () -> Unit,
) {
    if (tt.lessonCount == 0) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 24.dp)) {
            Text("Тут буде весь тиждень", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(6.dp))
            Text("Спершу додай уроки, хоча б на один день.", style = MaterialTheme.typography.bodyLarge, color = Ink.soft)
            Spacer(Modifier.height(18.dp))
            PrimaryButton("Заповнити розклад", onClick = onEdit, modifier = Modifier.fillMaxWidth())
        }
        return
    }
    val dates = DayOfWeek.entries
        .filter { it.value <= 5 || tt.lessonsOn(it).any { l -> l != null } }
        .map { monday.plusDays((it.value - 1).toLong()) }
    val rows = tt.days.values.maxOf { it.size }.coerceAtMost(tt.bells.size).coerceAtLeast(1)
    val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    // Rows share the height left under the header, so a tall phone gets bigger targets, not an empty half.
    val spare = (LocalConfiguration.current.screenHeightDp - 330) / rows
    val rowHeight = maxOf(56.dp * scale.coerceAtMost(1.8f), spare.coerceAtMost(76).dp)
    val gutter = 38.dp * scale.coerceAtMost(1.8f)

    Column {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // Five days share the width; with a sixth day or very large text the grid scrolls sideways.
            val column = maxOf((maxWidth - gutter) / dates.size, if (scale > 1.15f) 64.dp * scale else 56.dp)
            // When it does, start with today in view (and yesterday beside it).
            val at = dates.indexOf(now.toLocalDate())
            val scroll = rememberScrollState(with(LocalDensity.current) { (column * (at - 1).coerceAtLeast(0)).roundToPx() })
            Row {
                Column(Modifier.width(gutter)) {
                    Spacer(Modifier.height(headHeight * scale.coerceAtMost(1.8f)))
                    repeat(rows) { i -> NumberCell(i + 1, tt.bells.getOrNull(i)?.start?.let { ScheduleEngine.hm(it) }.orEmpty(), rowHeight) }
                }
                Row(Modifier.weight(1f).horizontalScroll(scroll)) {
                    dates.forEach { date -> DayColumn(tt, date, now, homework, rows, column, rowHeight, onLesson, onDay) }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            "Натисни на дату, щоб скоротити день або зробити його вихідним." +
                if (dates.any { HomeworkPlan.openOn(homework, it).isNotEmpty() }) " Жовта крапка: є завдання." else "",
            style = MaterialTheme.typography.bodyMedium, color = Ink.soft, modifier = Modifier.padding(horizontal = 10.dp),
        )
    }
}

private val headHeight = 68.dp

@Composable
private fun NumberCell(n: Int, start: String, height: Dp) {
    Column(Modifier.height(height).fillMaxWidth(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("$n", style = MaterialTheme.typography.titleSmall, color = Ink.soft)
        Text(start, style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp), color = Ink.faint, maxLines = 1)
    }
}

@Composable
private fun DayColumn(
    tt: Timetable, date: LocalDate, now: LocalDateTime, homework: List<Homework>, rows: Int, width: Dp, rowHeight: Dp,
    onLesson: (Slot) -> Unit, onDay: (LocalDate) -> Unit,
) {
    val scale = LocalDensity.current.fontScale.coerceIn(1f, 1.8f)
    val slots = ScheduleEngine.slotsFor(tt, date)
    val today = date == now.toLocalDate()
    val off = tt.offOn(date)
    val short = tt.isShort(date)
    Column(
        Modifier
            .width(width)
            .clip(Corner.control)
            .background(if (today) Ink.card else Color.Transparent),
    ) {
        val name = ScheduleEngine.formatDate(date) + ": " + DayFacts.hours(slots) + if (short) ", скорочені уроки" else ""
        Column(
            Modifier
                .fillMaxWidth()
                .height(headHeight * scale)
                .bouncyClick(label = "змінити день") { onDay(date) }
                .clearAndSetSemantics { contentDescription = name },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(ScheduleEngine.dayShort.getValue(date.dayOfWeek), style = MaterialTheme.typography.labelMedium, color = Ink.soft)
            Text(
                "${date.dayOfMonth}", style = MaterialTheme.typography.titleLarge,
                color = if (today) Ink.accent else if (slots.isEmpty()) Ink.faint else Ink.ink,
            )
            Text(
                slots.lastOrNull()?.let { "до " + ScheduleEngine.hm(it.end) } ?: "вільно",
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp), maxLines = 1,
                color = if (short) Ink.accent else Ink.faint,
            )
        }
        if (slots.isEmpty()) {
            Box(Modifier.fillMaxWidth().height(rowHeight * rows), contentAlignment = Alignment.Center) {
                Text(
                    if (off != null && off.length > 2) "канікули" else "без уроків",
                    style = MaterialTheme.typography.titleMedium, color = Ink.faint, textAlign = TextAlign.Center, maxLines = 1,
                    modifier = Modifier.requiredWidth(rowHeight * rows).rotate(-90f),
                )
            }
        } else repeat(rows) { i ->
            val slot = slots.firstOrNull { it.number == i + 1 }
            Cell(slot, now, slot != null && HomeworkPlan.openOn(homework, date).any { it.subject == slot.lesson.name }, width, rowHeight, onLesson)
        }
    }
}

@Composable
private fun Cell(slot: Slot?, now: LocalDateTime, task: Boolean, width: Dp, height: Dp, onLesson: (Slot) -> Unit) {
    val rule = Modifier.fillMaxWidth().height(height).drawBehind { drawLine(Ink.line, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) }
    if (slot == null) {
        Box(rule)
        return
    }
    val here = !now.isBefore(slot.start) && now.isBefore(slot.end)
    val over = !slot.end.isAfter(now)
    val about = "${slot.number}-й урок, ${ScheduleEngine.hm(slot.start)}: ${slot.lesson.name}" + if (task) ", є завдання" else ""
    Box(
        rule
            .bouncyClick(label = "відкрити урок") { onLesson(slot) }
            .clearAndSetSemantics { contentDescription = about }
            .padding(2.dp)
            .clip(Corner.tag)
            .background(if (here) Ink.accent else Color.Transparent)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            ShortSubject.of(slot.lesson.name),
            style = MaterialTheme.typography.labelMedium.copy(fontSize = if (width < 64.dp) 11.sp else 12.sp, lineHeight = 14.sp),
            color = if (here) Ink.onInk else if (over) Ink.faint else Ink.ink,
            maxLines = 3, overflow = TextOverflow.Ellipsis,
        )
        if (task) Box(
            Modifier.align(Alignment.TopEnd).offset(x = 1.dp, y = 7.dp).size(7.dp).clip(CircleShape).background(if (here) Ink.onInk else Ink.accent),
        )
    }
}
