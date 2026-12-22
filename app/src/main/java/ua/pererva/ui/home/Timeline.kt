package ua.pererva.ui.home

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ua.pererva.data.Homework
import ua.pererva.data.HomeworkPlan
import ua.pererva.data.SchoolStatus
import ua.pererva.data.ScheduleEngine
import ua.pererva.data.Slot
import ua.pererva.data.lessonsCount
import ua.pererva.ui.components.Tag
import ua.pererva.ui.components.bouncyClick
import ua.pererva.ui.components.staggerIn
import ua.pererva.ui.theme.Corner
import ua.pererva.ui.theme.Ink
import ua.pererva.ui.theme.Palette
import java.time.Duration
import java.time.LocalDateTime

// The day as one rail: solid along a lesson, dotted along a break. The part already behind is
// yellow, and the dot is "now" — it creeps down as the lesson (or the break) runs out.

private val railColumn = 28.dp

/** The column of bell times grows with the system text size, so «10:25» never wraps. */
@Composable
private fun timeColumn() = 46.dp * LocalDensity.current.fontScale.coerceIn(1f, 2f)

/** How much of the stretch [from]..[to] is behind us at [now], 0..1. */
private fun passed(from: LocalDateTime, to: LocalDateTime, now: LocalDateTime): Float {
    val total = Duration.between(from, to).seconds
    if (total <= 0) return if (now.isBefore(from)) 0f else 1f
    return (Duration.between(from, now).seconds.toFloat() / total).coerceIn(0f, 1f)
}

private fun Modifier.rail(done: Float, here: Boolean, dotted: Boolean): Modifier = drawBehind {
    val x = size.width / 2
    val y = size.height * done
    val stroke = 2.dp.toPx()
    val dots = if (dotted) PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 4.dp.toPx())) else null
    if (done < 1f) drawLine(Ink.rail, Offset(x, y), Offset(x, size.height), stroke, pathEffect = dots)
    if (done > 0f) drawLine(Ink.accent, Offset(x, 0f), Offset(x, y), stroke, pathEffect = dots)
    if (here) {
        drawCircle(Ink.paper, 7.dp.toPx(), Offset(x, y))
        drawCircle(Ink.accent, 4.5.dp.toPx(), Offset(x, y))
    }
}

/**
 * One school day. Lessons that are over fold into a single line, so what's running and what's next
 * are on the first screen; tapping the line unfolds them. [onLesson] opens a lesson.
 */
@Composable
fun Timeline(slots: List<Slot>, status: SchoolStatus, now: LocalDateTime, homework: List<Homework>, onLesson: (Slot) -> Unit) {
    // Only today's lessons have a "now"; tomorrow's list (after school) is all ahead.
    val live = status is SchoolStatus.InLesson || status is SchoolStatus.Break
    val nextUp = (status as? SchoolStatus.Break)?.next
    fun here(from: LocalDateTime, to: LocalDateTime) = live && !now.isBefore(from) && now.isBefore(to)
    val over = if (live) slots.count { !it.end.isAfter(now) } else 0
    var unfolded by rememberSaveable { mutableStateOf(false) }
    val folded = over >= 2 && !unfolded

    Column(Modifier.animateContentSize()) {
        if (over >= 2) FoldedRow(over, unfolded) { unfolded = !unfolded }
        slots.forEachIndexed { i, s ->
            if (folded && i < over) return@forEachIndexed
            if (i > 0) {
                val from = slots[i - 1].end
                TimelineGap(
                    minutes = Duration.between(from, s.start).toMinutes(),
                    done = if (live) passed(from, s.start, now) else 0f,
                    here = here(from, s.start),
                    modifier = Modifier.staggerIn(i * 2, step = 40L, distance = 12.dp),
                )
            }
            TimelineRow(
                s,
                done = if (live) passed(s.start, s.end, now) else 0f,
                here = here(s.start, s.end),
                next = s == nextUp,
                homework = HomeworkPlan.forLesson(homework, s.start.toLocalDate(), s.lesson.name),
                modifier = Modifier.staggerIn(i * 2 + 1, step = 40L, distance = 12.dp),
                onClick = { onLesson(s) },
            )
        }
    }
}

@Composable
private fun FoldedRow(count: Int, unfolded: Boolean, onClick: () -> Unit) {
    val turn by animateFloatAsState(if (unfolded) 180f else 0f, label = "turn")
    Row(
        Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .bouncyClick(pressedScale = 0.98f, label = if (unfolded) "згорнути" else "показати", onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(timeColumn()))
        Box(Modifier.width(railColumn).fillMaxHeight().rail(1f, here = false, dotted = false))
        Row(Modifier.heightIn(min = 48.dp).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Позаду ${lessonsCount(count)}", style = MaterialTheme.typography.bodyMedium, color = Ink.soft)
            Spacer(Modifier.width(4.dp))
            Icon(
                Icons.Rounded.KeyboardArrowDown, null, tint = Ink.soft,
                modifier = Modifier.size(20.dp).rotate(turn),
            )
        }
    }
}

@Composable
private fun TimelineGap(minutes: Long, done: Float, here: Boolean, modifier: Modifier) {
    val travelled by animateFloatAsState(done, tween(900, easing = LinearEasing), label = "rail")
    Row(modifier.height(IntrinsicSize.Min).heightIn(min = 28.dp), verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.width(timeColumn()))
        Box(Modifier.width(railColumn).fillMaxHeight().heightIn(min = 28.dp).rail(travelled, here, dotted = true))
        Spacer(Modifier.width(12.dp))
        Text(
            when {
                minutes <= 0 -> "без перерви"
                minutes >= 20 -> "велика перерва, $minutes хв"
                else -> "перерва, $minutes хв"
            },
            style = MaterialTheme.typography.labelMedium,
            color = if (here) Ink.ink else Ink.faint,
        )
    }
}

@Composable
private fun TimelineRow(
    s: Slot, done: Float, here: Boolean, next: Boolean, homework: List<Homework>, modifier: Modifier, onClick: () -> Unit,
) {
    // Finished lessons step back by colour, not by transparency: they stay readable.
    val over = done >= 1f
    val main = if (over) Ink.faint else Ink.ink
    val second = if (over) Ink.faint else Ink.soft
    val travelled by animateFloatAsState(done, tween(900, easing = LinearEasing), label = "rail")
    Row(
        modifier.fillMaxWidth().height(IntrinsicSize.Min).bouncyClick(pressedScale = 0.98f, label = "відкрити урок", onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.width(timeColumn()), horizontalAlignment = Alignment.End) {
            Text(ScheduleEngine.hm(s.start), style = MaterialTheme.typography.labelLarge, color = main, maxLines = 1)
            Text(ScheduleEngine.hm(s.end), style = MaterialTheme.typography.labelMedium, color = second, maxLines = 1)
        }
        Box(Modifier.width(railColumn).fillMaxHeight().rail(travelled, here, dotted = false))
        Row(
            Modifier
                .weight(1f)
                .heightIn(min = 52.dp)
                .padding(vertical = 2.dp)
                .clip(Corner.control)
                .background(if (here) Ink.card else Color.Transparent)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("${s.number}", style = MaterialTheme.typography.titleSmall, color = Ink.faint, modifier = Modifier.width(20.dp))
            Column(Modifier.weight(1f)) {
                Text(s.lesson.name, style = MaterialTheme.typography.titleMedium, color = main, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val sub = listOf(s.lesson.teacherShort, s.lesson.room).filter { it.isNotBlank() }.joinToString(", ")
                if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.bodySmall, color = second, maxLines = 1, overflow = TextOverflow.Ellipsis)
                homework.forEach { HomeworkLine(it) }
            }
            if (s.lesson.note.isNotBlank()) {
                Spacer(Modifier.width(10.dp))
                Tag(s.lesson.note, fg = Palette.orange)
            }
            if (here || next) {
                Spacer(Modifier.width(10.dp))
                Tag(if (here) "зараз" else "далі", fg = if (here) Ink.accent else Ink.soft)
            }
        }
    }
}

/** Homework under a lesson: an open ring while it waits, a quiet struck line once it's done. */
@Composable
fun HomeworkLine(h: Homework, modifier: Modifier = Modifier) {
    Row(modifier.padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            if (h.done) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            if (h.done) "Завдання зроблене" else "Завдання", Modifier.size(15.dp), tint = if (h.done) Ink.faint else Ink.accent,
        )
        Spacer(Modifier.width(6.dp))
        Text(
            h.text, style = MaterialTheme.typography.bodyMedium, color = if (h.done) Ink.faint else Ink.ink,
            textDecoration = if (h.done) TextDecoration.LineThrough else null, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
    }
}
