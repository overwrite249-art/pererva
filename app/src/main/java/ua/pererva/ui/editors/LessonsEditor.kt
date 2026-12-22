package ua.pererva.ui.editors

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import ua.pererva.data.Bell
import ua.pererva.data.Lesson
import ua.pererva.data.ScheduleEngine
import ua.pererva.data.Timetable
import ua.pererva.data.lessonsCount
import ua.pererva.ui.components.Choice
import ua.pererva.ui.components.Hairline
import ua.pererva.ui.components.LocalClock
import ua.pererva.ui.components.SheetBody
import ua.pererva.ui.components.SheetTitle
import ua.pererva.ui.components.TextAction
import ua.pererva.ui.components.Tag
import ua.pererva.ui.components.PrimaryButton
import ua.pererva.ui.components.bouncyClick
import ua.pererva.ui.components.staggerIn
import ua.pererva.ui.theme.Corner
import ua.pererva.ui.theme.Ink
import ua.pererva.ui.theme.Palette
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId

private val COMMON_SUBJECTS = listOf(
    "Українська мова", "Українська література", "Зарубіжна література", "Англійська мова",
    "Алгебра", "Геометрія", "Математика", "Фізика", "Хімія", "Біологія", "Географія",
    "Історія України", "Всесвітня історія", "Інформатика", "Фізична культура", "Мистецтво",
    "Технології", "Правознавство", "Громадянська освіта", "Захист України", "Німецька мова",
)

/** Seven days in one row, always all on the screen. Below each: how many lessons it has. */
@Composable
fun DayPicker(tt: Timetable, selected: DayOfWeek, onSelect: (DayOfWeek) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        DayOfWeek.entries.forEach { day ->
            val count = tt.lessonsOn(day).count { it != null }
            val isSel = day == selected
            val bg by animateColorAsState(if (isSel) Ink.ink else Color.Transparent, label = "daybg")
            val fg by animateColorAsState(if (isSel) Ink.onInk else if (count == 0) Ink.faint else Ink.ink, label = "dayfg")
            val about = "${ScheduleEngine.dayFull.getValue(day)}, " + if (count == 0) "без уроків" else lessonsCount(count)
            Column(
                Modifier
                    .weight(1f)
                    .heightIn(min = 56.dp)
                    .bouncyClick(role = Role.Tab) { onSelect(day) }
                    .clearAndSetSemantics { contentDescription = about; this.selected = isSel }
                    .clip(Corner.control)
                    .background(bg)
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(ScheduleEngine.dayShort.getValue(day), style = MaterialTheme.typography.titleSmall, color = fg, maxLines = 1)
                Text(if (count == 0) "–" else "$count", style = MaterialTheme.typography.labelMedium, color = if (isSel) Ink.onInk else Ink.faint)
            }
        }
    }
}

/** Lessons for one weekday, one row per bell. Tap a row to edit it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LessonsEditor(
    tt: Timetable,
    onChange: (Timetable) -> Unit,
    modifier: Modifier = Modifier,
) {
    val clock = LocalClock.current
    var day by rememberSaveable {
        val today = Instant.ofEpochMilli(clock()).atZone(ZoneId.systemDefault()).dayOfWeek
        mutableStateOf(if (today.value >= 6) DayOfWeek.MONDAY else today)
    }
    var editing by remember { mutableStateOf<Int?>(null) }
    var copyMenu by remember { mutableStateOf(false) }

    Column(modifier) {
        DayPicker(tt, day, { day = it })
        Spacer(Modifier.height(16.dp))

        AnimatedContent(
            targetState = day,
            transitionSpec = {
                val dir = if (targetState.value > initialState.value) 1 else -1
                (slideInHorizontally(spring(dampingRatio = 0.8f, stiffness = 300f)) { it / 3 * dir } + fadeIn()) togetherWith
                    (slideOutHorizontally { -it / 3 * dir } + fadeOut())
            },
            label = "day",
        ) { d ->
            val lessons = tt.lessonsOn(d)
            val slots = maxOf(tt.bells.size, lessons.size)
            Column {
                for (i in 0 until slots) {
                    if (i > 0) Hairline(Modifier.padding(start = 40.dp))
                    LessonRow(
                        number = i + 1,
                        bell = tt.bells.getOrNull(i),
                        lesson = lessons.getOrNull(i),
                        trailing = i >= lessons.size,
                        modifier = Modifier.staggerIn(i, step = 35L, startDelay = 0L, distance = 14.dp),
                        onClick = { editing = i },
                    )
                }
                if (lessons.isEmpty()) {
                    Text(
                        "Натисни на рядок, щоб додати урок. Порожні рядки будуть вікнами.",
                        style = MaterialTheme.typography.bodyMedium, color = Ink.soft, modifier = Modifier.padding(top = 12.dp, start = 4.dp),
                    )
                }
                val others = DayOfWeek.entries.filter { it != d && tt.lessonsOn(it).isNotEmpty() }
                if (others.isNotEmpty() && lessons.isEmpty()) {
                    Row(
                        Modifier.padding(top = 4.dp).heightIn(min = 48.dp).bouncyClick { copyMenu = !copyMenu }.padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.ContentCopy, null, Modifier.size(18.dp), tint = Ink.accent)
                        Spacer(Modifier.width(10.dp))
                        Text("Скопіювати з іншого дня", style = MaterialTheme.typography.labelLarge, color = Ink.accent)
                    }
                    if (copyMenu) {
                        FlowRow(
                            Modifier.padding(top = 4.dp, start = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            others.forEach { src ->
                                Choice(
                                    ScheduleEngine.dayFull.getValue(src), selected = false,
                                    onClick = {
                                        onChange(tt.copy(days = tt.days + (d to tt.lessonsOn(src))))
                                        copyMenu = false
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    editing?.let { idx ->
        LessonSheet(
            day = day,
            number = idx + 1,
            bell = tt.bells.getOrNull(idx),
            initial = tt.lessonsOn(day).getOrNull(idx),
            tt = tt,
            onDismiss = { editing = null },
            onSave = { lesson ->
                onChange(tt.withLesson(day, idx, lesson))
                editing = null
            },
        )
    }
}

@Composable
private fun LessonRow(number: Int, bell: Bell?, lesson: Lesson?, trailing: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .bouncyClick(pressedScale = 0.98f, label = if (lesson == null) "додати урок" else "змінити урок", onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "$number", style = MaterialTheme.typography.titleLarge, color = if (lesson != null) Ink.soft else Ink.faint,
            modifier = Modifier.widthIn(min = 36.dp),
        )
        Column(Modifier.weight(1f)) {
            if (lesson != null) {
                Text(lesson.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val sub = listOf(lesson.teacherShort, lesson.room).filter { it.isNotBlank() }.joinToString(", ")
                if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.bodySmall, color = Ink.soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
            } else Row(verticalAlignment = Alignment.CenterVertically) {
                if (trailing) {
                    Icon(Icons.Rounded.Add, null, Modifier.size(18.dp), tint = Ink.faint)
                    Spacer(Modifier.width(6.dp))
                }
                Text(if (trailing) "Додати урок" else "Вікно", style = MaterialTheme.typography.bodyLarge, color = Ink.faint)
            }
        }
        if (lesson?.note?.isNotBlank() == true) {
            Tag(lesson.note, fg = Palette.orange)
        }
        if (bell != null) {
            Spacer(Modifier.width(10.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(ScheduleEngine.hm(bell.start), style = MaterialTheme.typography.labelLarge, color = if (lesson != null) Ink.ink else Ink.faint)
                Text(ScheduleEngine.hm(bell.end), style = MaterialTheme.typography.labelMedium, color = if (lesson != null) Ink.soft else Ink.faint)
            }
        }
    }
}

@Composable
fun AppTextField(value: String, onValue: (String) -> Unit, label: String, modifier: Modifier = Modifier, last: Boolean = false, lines: Int = 1, onDone: () -> Unit = {}) {
    OutlinedTextField(
        value = value,
        onValueChange = onValue,
        label = { Text(label) },
        singleLine = lines == 1,
        minLines = lines,
        shape = Corner.control,
        modifier = modifier.fillMaxWidth(),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = if (lines > 1) ImeAction.Default else if (last) ImeAction.Done else ImeAction.Next,
        ),
        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { onDone() }),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Ink.accent,
            unfocusedBorderColor = Ink.rail,
            focusedLabelColor = Ink.accent,
            unfocusedLabelColor = Ink.soft,
            cursorColor = Ink.accent,
            focusedContainerColor = Ink.card,
            unfocusedContainerColor = Ink.card,
        ),
        textStyle = MaterialTheme.typography.bodyLarge,
    )
}

/** Subject, teacher and room of one lesson. [onSave] gets null when the lesson is removed. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LessonSheet(
    day: DayOfWeek,
    number: Int,
    bell: Bell?,
    initial: Lesson?,
    tt: Timetable,
    onDismiss: () -> Unit,
    onSave: (Lesson?) -> Unit,
) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    fun close(result: Lesson?) {
        scope.launch { state.hide() }.invokeOnCompletion { onSave(result) }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = Ink.paper) {
        SheetBody { LessonForm(day, number, bell, initial, tt, ::close) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LessonForm(day: DayOfWeek, number: Int, bell: Bell?, initial: Lesson?, tt: Timetable, onSave: (Lesson?) -> Unit) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var teacher by remember { mutableStateOf(initial?.teacher.orEmpty()) }
    var room by remember { mutableStateOf(initial?.room.orEmpty()) }
    val known = remember(tt) { tt.days.values.flatten().filterNotNull() }
    val suggestions = remember(tt) { (known.map { it.name } + COMMON_SUBJECTS).distinct() }
    Column {
        SheetTitle(
            if (initial == null) "Новий урок" else "Урок",
            "${ScheduleEngine.dayFull.getValue(day).replaceFirstChar { it.uppercase() }}, $number-й урок" +
                (bell?.let { ", ${ScheduleEngine.hm(it.start)}–${ScheduleEngine.hm(it.end)}" } ?: ""),
        )
        AppTextField(name, { name = it }, "Предмет")
        val filtered = suggestions.filter { it != name && (name.isBlank() || it.contains(name, ignoreCase = true)) }.take(8)
        if (filtered.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                filtered.forEach { s ->
                    Choice(s, selected = false, onClick = {
                        name = s
                        // The same subject usually means the same teacher and room: fill them in, but never overwrite.
                        known.firstOrNull { it.name == s }?.let {
                            if (teacher.isBlank()) teacher = it.teacher
                            if (room.isBlank()) room = it.room
                        }
                    })
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        AppTextField(teacher, { teacher = it }, "Вчитель (необовʼязково)")
        Spacer(Modifier.height(10.dp))
        AppTextField(room, { room = it }, "Кабінет (необовʼязково)", last = true)
        Spacer(Modifier.height(20.dp))
        PrimaryButton(
            "Зберегти",
            onClick = { onSave(Lesson(name.trim(), teacher.trim(), room.trim(), initial?.note.orEmpty())) },
            enabled = name.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        )
        if (initial != null) {
            TextAction("Прибрати урок", onClick = { onSave(null) }, Modifier.align(Alignment.CenterHorizontally).padding(top = 6.dp), color = Ink.danger)
        }
    }
}
