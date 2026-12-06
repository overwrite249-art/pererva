package ua.pererva.ui.editors

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Remove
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import ua.pererva.data.Bell
import ua.pererva.data.ScheduleEngine
import ua.pererva.ui.components.bouncyClick
import ua.pererva.ui.components.staggerIn
import ua.pererva.ui.theme.Ink
import ua.pererva.ui.theme.Palette
import java.time.Duration
import java.time.LocalTime

private data class Editing(val index: Int, val isStart: Boolean)

/** Bell schedule: tap a time to change it; breaks are shown between lessons. */
@Composable
fun BellsEditor(bells: List<Bell>, onChange: (List<Bell>) -> Unit, modifier: Modifier = Modifier) {
    var editing by remember { mutableStateOf<Editing?>(null) }
    var generator by remember { mutableStateOf(false) }

    Column(modifier) {
        Row(
            Modifier
                .bouncyClick { generator = true }
                .clip(RoundedCornerShape(14.dp))
                .background(Ink.chip)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(16.dp), tint = Ink.ink)
            Spacer(Modifier.width(8.dp))
            Text("Заповнити автоматично", style = MaterialTheme.typography.labelLarge)
        }
        Spacer(Modifier.height(14.dp))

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
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            RoundAction(Icons.Rounded.Add, "Додати урок") {
                val last = bells.lastOrNull()
                val len = last?.minutes?.takeIf { it in 20..90 } ?: 45L
                val start = last?.end?.plusMinutes(10) ?: LocalTime.of(8, 30)
                onChange(bells + Bell(start, start.plusMinutes(len)))
            }
            AnimatedVisibility(bells.size > 1, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                RoundAction(Icons.Rounded.Remove, "Прибрати останній") { onChange(bells.dropLast(1)) }
            }
        }
    }

    editing?.let { e ->
        val bell = bells[e.index]
        TimeDialog(
            title = "Урок ${e.index + 1} · " + if (e.isStart) "початок" else "кінець",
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
    Row(Modifier.padding(start = 30.dp).height(26.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(2.dp).height(26.dp).background(if (bad) Ink.danger else Ink.line))
        Spacer(Modifier.width(12.dp))
        Text(
            when {
                bad -> "уроки накладаються!"
                minutes == 0L -> "без перерви"
                minutes >= 20 -> "велика перерва · $minutes хв"
                else -> "перерва · $minutes хв"
            },
            style = MaterialTheme.typography.labelMedium,
            color = if (bad) Ink.danger else Ink.soft,
        )
    }
}

@Composable
private fun BellRow(number: Int, bell: Bell, modifier: Modifier, onStart: () -> Unit, onEnd: () -> Unit) {
    val wrong = !bell.end.isAfter(bell.start)
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Ink.card)
            .border(1.dp, if (wrong) Ink.danger else Ink.line, RoundedCornerShape(20.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(34.dp).clip(CircleShape).background(Ink.ink), contentAlignment = Alignment.Center) {
            Text("$number", style = MaterialTheme.typography.titleSmall, color = Color.White)
        }
        Spacer(Modifier.width(12.dp))
        TimeChip(bell.start, onStart)
        Text("  →  ", style = MaterialTheme.typography.titleMedium, color = Ink.faint)
        TimeChip(bell.end, onEnd)
        Spacer(Modifier.weight(1f))
        Text(
            if (wrong) "?" else "${bell.minutes} хв",
            style = MaterialTheme.typography.labelMedium,
            color = if (wrong) Ink.danger else Ink.soft,
        )
    }
}

@Composable
private fun TimeChip(time: LocalTime, onClick: () -> Unit) {
    Box(
        Modifier
            .bouncyClick(onClick = onClick)
            .clip(RoundedCornerShape(12.dp))
            .background(Palette.sun.top.copy(alpha = 0.22f))
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text("%02d:%02d".format(time.hour, time.minute), style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun RoundAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier
            .bouncyClick(onClick = onClick)
            .clip(RoundedCornerShape(16.dp))
            .border(1.5.dp, Ink.line, RoundedCornerShape(16.dp))
            .background(Ink.card)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(18.dp), tint = Ink.ink)
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelLarge)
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
                    selectorColor = Ink.ink,
                    timeSelectorSelectedContainerColor = Palette.sun.top,
                    timeSelectorUnselectedContainerColor = Ink.chip,
                    timeSelectorSelectedContentColor = Ink.ink,
                ),
            )
        },
        confirmButton = { TextButton(onClick = { onPick(LocalTime.of(state.hour, state.minute)) }) { Text("Готово", color = Ink.ink) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Скасувати", color = Ink.soft) } },
    )
}

@Composable
private fun Stepper(label: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Box(Modifier.size(34.dp).bouncyClick(onClick = onMinus).clip(CircleShape).background(Ink.chip), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Remove, null, Modifier.size(16.dp))
        }
        Text(value, style = MaterialTheme.typography.titleMedium, modifier = Modifier.width(70.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Box(Modifier.size(34.dp).bouncyClick(onClick = onPlus).clip(CircleShape).background(Ink.chip), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Add, null, Modifier.size(16.dp))
        }
    }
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
            Column {
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Перший дзвінок", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    TimeChip(LocalTime.of(startMin / 60, startMin % 60)) { pickStart = true }
                }
                Stepper("Уроків", "$count", { if (count > 1) count-- }, { if (count < 12) count++ })
                Stepper("Урок", "$length хв", { if (length > 20) length -= 5 }, { if (length < 90) length += 5 })
                Stepper("Перерва", "$pause хв", { if (pause > 0) pause -= 5 }, { if (pause < 40) pause += 5 })
                Stepper("Велика після", "$bigAfter-го", { if (bigAfter > 0) bigAfter-- }, { if (bigAfter < count) bigAfter++ })
                Stepper("Велика перерва", "$bigPause хв", { if (bigPause > 5) bigPause -= 5 }, { if (bigPause < 60) bigPause += 5 })
                val b = build()
                Text(
                    "${ScheduleEngine.hm(b.first().start)} – ${ScheduleEngine.hm(b.last().end)}",
                    style = MaterialTheme.typography.labelMedium, color = Ink.soft, modifier = Modifier.padding(top = 8.dp),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onApply(build()) }) { Text("Застосувати", color = Ink.ink) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Скасувати", color = Ink.soft) } },
    )
    if (pickStart) {
        TimeDialog("Перший дзвінок", LocalTime.of(startMin / 60, startMin % 60), { pickStart = false }) {
            startMin = it.hour * 60 + it.minute
            pickStart = false
        }
    }
}
