package ua.pererva.ui.editors

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ua.pererva.data.Bell
import ua.pererva.data.ScheduleEngine
import ua.pererva.ui.components.Stepper
import ua.pererva.ui.components.TextAction
import ua.pererva.ui.components.bouncyClick
import ua.pererva.ui.components.staggerIn
import ua.pererva.ui.theme.Corner
import ua.pererva.ui.theme.Ink
import java.time.Duration
import java.time.LocalTime

private data class Editing(val index: Int, val isStart: Boolean)

/** Bell schedule: tap a time to change it; breaks are shown between lessons. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BellsEditor(bells: List<Bell>, onChange: (List<Bell>) -> Unit, modifier: Modifier = Modifier) {
    var editing by remember { mutableStateOf<Editing?>(null) }
    var generator by remember { mutableStateOf(false) }

    Column(modifier) {
        Row(
            Modifier.heightIn(min = 48.dp).bouncyClick { generator = true }.padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(18.dp), tint = Ink.accent)
            Spacer(Modifier.width(10.dp))
            Text("Заповнити автоматично", style = MaterialTheme.typography.labelLarge, color = Ink.accent)
        }
        Spacer(Modifier.height(6.dp))

        bells.forEachIndexed { i, bell ->
            if (i > 0) {
                val gap = Duration.between(bells[i - 1].end, bell.start).toMinutes()
                BreakLabel(gap)
            }
            BellRow(
                number = i + 1,
                bell = bell,
                modifier = Modifier.staggerIn(i, step = 35L, startDelay = 0L, distance = 14.dp),
                onStart = { editing = Editing(i, true) },
                onEnd = { editing = Editing(i, false) },
            )
        }

        Spacer(Modifier.height(14.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            TextAction("Додати дзвінок", onClick = {
                val last = bells.lastOrNull()
                val len = last?.minutes?.takeIf { it in 20..90 } ?: 45L
                val start = last?.end?.plusMinutes(10) ?: LocalTime.of(8, 30)
                onChange(bells + Bell(start, start.plusMinutes(len)))
            })
            if (bells.size > 1) TextAction("Прибрати останній", onClick = { onChange(bells.dropLast(1)) }, color = Ink.soft)
        }
    }

    editing?.let { e ->
        val bell = bells[e.index]
        TimeDialog(
            title = "${e.index + 1}-й урок, " + if (e.isStart) "початок" else "кінець",
            initial = if (e.isStart) bell.start else bell.end,
            onDismiss = { editing = null },
            onPick = { t ->
                val updated = if (e.isStart) {
                    // Keep the lesson length when moving the start.
                    Bell(t, t.plusMinutes(bell.minutes.coerceAtLeast(1)))
                } else Bell(bell.start, t)
                onChange(bells.toMutableList().also { it[e.index] = updated })
                editing = null
            },
        )
    }
    if (generator) GeneratorDialog(onDismiss = { generator = false }, onApply = { onChange(it); generator = false })
}

@Composable
private fun BreakLabel(minutes: Long) {
    val bad = minutes < 0
    Row(Modifier.padding(start = 40.dp).heightIn(min = 24.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            when {
                bad -> "уроки накладаються, перевір час"
                minutes == 0L -> "без перерви"
                minutes >= 20 -> "велика перерва, $minutes хв"
                else -> "перерва, $minutes хв"
            },
            style = MaterialTheme.typography.labelMedium,
            color = if (bad) Ink.danger else if (minutes >= 20) Ink.soft else Ink.faint,
        )
    }
}

/** Two time plates on one line. The plates are the thing to press, so they are the only filled shapes. */
@Composable
private fun BellRow(number: Int, bell: Bell, modifier: Modifier, onStart: () -> Unit, onEnd: () -> Unit) {
    val wrong = !bell.end.isAfter(bell.start)
    Row(modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("$number", style = MaterialTheme.typography.titleLarge, color = Ink.soft, modifier = Modifier.widthIn(min = 36.dp))
        TimeChip(bell.start, "$number-й урок, початок", onStart)
        Box(Modifier.width(18.dp), contentAlignment = Alignment.Center) { Text("–", style = MaterialTheme.typography.titleMedium, color = Ink.faint) }
        TimeChip(bell.end, "$number-й урок, кінець", onEnd)
        Spacer(Modifier.weight(1f))
        Text(
            if (wrong) "кінець раніше за початок" else "${bell.minutes} хв",
            style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End,
            color = if (wrong) Ink.danger else Ink.soft, modifier = Modifier.padding(start = 10.dp),
        )
    }
}

/** A time to press. [about] tells TalkBack which bell it is. */
@Composable
fun TimeChip(time: LocalTime, about: String, onClick: () -> Unit) {
    Box(
        Modifier
            .heightIn(min = 48.dp)
            .bouncyClick(label = "змінити час", onClick = onClick)
            .semantics { contentDescription = "$about, ${ScheduleEngine.hm(time)}" }
            .clip(Corner.control)
            .background(Ink.chip)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text("%02d:%02d".format(time.hour, time.minute), style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeDialog(title: String, initial: LocalTime, onDismiss: () -> Unit, onPick: (LocalTime) -> Unit) {
    val state = rememberTimePickerState(initial.hour, initial.minute, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Ink.paper,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = {
            TimePicker(
                state = state,
                colors = TimePickerDefaults.colors(
                    clockDialColor = Ink.chip,
                    selectorColor = Ink.accent,
                    clockDialSelectedContentColor = Ink.onInk,
                    clockDialUnselectedContentColor = Ink.ink,
                    timeSelectorSelectedContainerColor = Ink.accent,
                    timeSelectorUnselectedContainerColor = Ink.chip,
                    timeSelectorSelectedContentColor = Ink.onInk,
                    timeSelectorUnselectedContentColor = Ink.ink,
                ),
            )
        },
        confirmButton = { TextButton(onClick = { onPick(LocalTime.of(state.hour, state.minute)) }) { Text("Готово", color = Ink.accent) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Скасувати", color = Ink.soft) } },
    )
}

/** Generates a whole bell schedule from a few numbers. */
@Composable
private fun GeneratorDialog(onDismiss: () -> Unit, onApply: (List<Bell>) -> Unit) {
    var startMin by remember { mutableIntStateOf(8 * 60 + 15) }
    var count by remember { mutableIntStateOf(7) }
    var length by remember { mutableIntStateOf(45) }
    var pause by remember { mutableIntStateOf(10) }
    var bigAfter by remember { mutableIntStateOf(2) }
    var bigPause by remember { mutableIntStateOf(20) }
    var pickStart by remember { mutableStateOf(false) }

    fun build(): List<Bell> {
        var t = LocalTime.of(startMin / 60, startMin % 60)
        return (1..count).map { n ->
            val b = Bell(t, t.plusMinutes(length.toLong()))
            t = b.end.plusMinutes((if (n == bigAfter) bigPause else pause).toLong())
            b
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Ink.paper,
        title = { Text("Автозаповнення", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Перший дзвінок", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    TimeChip(LocalTime.of(startMin / 60, startMin % 60), "Перший дзвінок") { pickStart = true }
                }
                Stepper("Уроків", "$count", { if (count > 1) count-- }, { if (count < 12) count++ })
                Stepper("Урок", "$length хв", { if (length > 20) length -= 5 }, { if (length < 90) length += 5 })
                Stepper("Перерва", "$pause хв", { if (pause > 0) pause -= 5 }, { if (pause < 40) pause += 5 })
                Stepper("Велика після", "$bigAfter-го", { if (bigAfter > 0) bigAfter-- }, { if (bigAfter < count) bigAfter++ })
                Stepper("Велика перерва", "$bigPause хв", { if (bigPause > 5) bigPause -= 5 }, { if (bigPause < 60) bigPause += 5 })
                val b = build()
                Text(
                    "Уроки з ${ScheduleEngine.hm(b.first().start)} до ${ScheduleEngine.hm(b.last().end)}",
                    style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onApply(build()) }) { Text("Застосувати", color = Ink.accent) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Скасувати", color = Ink.soft) } },
    )
    if (pickStart) {
        TimeDialog("Перший дзвінок", LocalTime.of(startMin / 60, startMin % 60), { pickStart = false }) {
            startMin = it.hour * 60 + it.minute
            pickStart = false
        }
    }
}
