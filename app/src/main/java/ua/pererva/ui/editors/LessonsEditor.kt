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
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import ua.pererva.data.Bell
import ua.pererva.data.Lesson
import ua.pererva.data.ScheduleEngine
import ua.pererva.data.Timetable
import ua.pererva.ui.components.Pill
import ua.pererva.ui.components.PrimaryButton
import ua.pererva.ui.components.bouncyClick
import ua.pererva.ui.components.staggerIn
import ua.pererva.ui.theme.Ink
import ua.pererva.ui.theme.Palette
import java.time.DayOfWeek
import java.time.LocalDate

private val COMMON_SUBJECTS = listOf(
    "Українська мова", "Українська література", "Зарубіжна література", "Англійська мова",
    "Алгебра", "Геометрія", "Математика", "Фізика", "Хімія", "Біологія", "Географія",
    "Історія України", "Всесвітня історія", "Інформатика", "Фізична культура", "Мистецтво",
    "Технології", "Правознавство", "Громадянська освіта", "Захист України", "Німецька мова",
)

@Composable
fun DayPicker(tt: Timetable, selected: DayOfWeek, onSelect: (DayOfWeek) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        DayOfWeek.entries.forEach { day ->
            val count = tt.lessonsOn(day).count { it != null }
            val isSel = day == selected
            val bg by animateColorAsState(if (isSel) Ink.ink else Ink.card, label = "daybg")
            val fg by animateColorAsState(if (isSel) Color.White else if (count == 0 && day.value >= 6) Ink.faint else Ink.ink, label = "dayfg")
            Column(
                Modifier
                    .bouncyClick { onSelect(day) }
                    .clip(RoundedCornerShape(18.dp))
                    .background(bg)
                    .border(1.dp, if (isSel) Ink.ink else Ink.line, RoundedCornerShape(18.dp))
                    .width(54.dp)
                    .padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(ScheduleEngine.dayShort.getValue(day), style = MaterialTheme.typography.titleSmall, color = fg)
                Spacer(Modifier.height(4.dp))
                Text(if (count == 0) "—" else "$count", style = MaterialTheme.typography.labelMedium, color = fg.copy(alpha = 0.6f))
            }
        }
    }
}

/** Lessons for one weekday, one row per bell. Tap a row to edit it. */
@Composable
fun LessonsEditor(
    tt: Timetable,
    onChange: (Timetable) -> Unit,
    modifier: Modifier = Modifier,
) {
    var day by rememberSaveable {
        mutableStateOf(LocalDate.now().dayOfWeek.let { if (it.value >= 6) DayOfWeek.MONDAY else it })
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
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (i in 0 until slots) {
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
                        "Натисни на рядок, щоб додати урок. Порожні рядки — вільні уроки.",
                        style = MaterialTheme.typography.bodySmall, color = Ink.soft, modifier = Modifier.padding(top = 4.dp, start = 4.dp),
                    )
                }
                val others = DayOfWeek.entries.filter { it != d && tt.lessonsOn(it).isNotEmpty() }
                if (others.isNotEmpty() && lessons.isEmpty()) {
                    Row(
                        Modifier
                            .padding(top = 6.dp)
                            .bouncyClick { copyMenu = !copyMenu }
                            .clip(RoundedCornerShape(14.dp))
                            .background(Ink.chip)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.ContentCopy, null, Modifier.size(16.dp), tint = Ink.ink)
                        Spacer(Modifier.width(8.dp))
                        Text("Скопіювати з іншого дня", style = MaterialTheme.typography.labelLarge)
                    }
                    if (copyMenu) {
                        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            others.forEach { src ->
                                Pill(
                                    ScheduleEngine.dayShort.getValue(src),
                                    Modifier.bouncyClick {
                                        onChange(tt.copy(days = tt.days + (d to tt.lessonsOn(src))))
                                        copyMenu = false
                                    },
                                    bg = Ink.ink, fg = Color.White,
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
            suggestions = (tt.days.values.flatten().mapNotNull { it?.name } + COMMON_SUBJECTS).distinct(),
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
            .bouncyClick(pressedScale = 0.98f, onClick = onClick)
            .clip(RoundedCornerShape(20.dp))
            .background(if (lesson != null) Ink.card else Ink.card.copy(alpha = 0.55f))
            .border(1.dp, Ink.line, RoundedCornerShape(20.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(34.dp).clip(CircleShape).background(if (lesson != null) Ink.ink else Ink.chip),
            contentAlignment = Alignment.Center,
        ) {
            Text("$number", style = MaterialTheme.typography.titleSmall, color = if (lesson != null) Color.White else Ink.soft)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            if (lesson != null) {
                Text(lesson.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val sub = listOf(lesson.teacherShort, lesson.room).filter { it.isNotBlank() }.joinToString(" · ")
                if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.bodySmall, color = Ink.soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
            } else {
                Text(
                    if (trailing) "Додати урок" else "Вільний урок",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (trailing) Ink.faint else Ink.soft,
                )
            }
        }
        if (lesson?.note?.isNotBlank() == true) {
            Pill(lesson.note, bg = Palette.orange.copy(alpha = 0.15f), fg = Palette.orange)
            Spacer(Modifier.width(8.dp))
        }
        if (bell != null) {
            Column(horizontalAlignment = Alignment.End) {
                Text(ScheduleEngine.hm(bell.start), style = MaterialTheme.typography.labelLarge, color = Ink.ink)
                Text(ScheduleEngine.hm(bell.end), style = MaterialTheme.typography.labelMedium, color = Ink.soft)
            }
        } else if (lesson == null) {
            Icon(Icons.Rounded.Add, null, tint = Ink.faint)
        }
    }
}

@Composable
fun AppTextField(value: String, onValue: (String) -> Unit, label: String, modifier: Modifier = Modifier, last: Boolean = false, onDone: () -> Unit = {}) {
    OutlinedTextField(
        value = value,
        onValueChange = onValue,
        label = { Text(label) },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.fillMaxWidth(),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = if (last) ImeAction.Done else ImeAction.Next,
        ),
        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { onDone() }),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Ink.ink,
            unfocusedBorderColor = Ink.line,
            focusedLabelColor = Ink.ink,
            cursorColor = Ink.ink,
            focusedContainerColor = Ink.card,
            unfocusedContainerColor = Ink.card,
        ),
        textStyle = MaterialTheme.typography.bodyLarge,
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun LessonSheet(
    day: DayOfWeek,
    number: Int,
    bell: Bell?,
    initial: Lesson?,
    suggestions: List<String>,
    onDismiss: () -> Unit,
    onSave: (Lesson?) -> Unit,
) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var teacher by remember { mutableStateOf(initial?.teacher.orEmpty()) }
    var room by remember { mutableStateOf(initial?.room.orEmpty()) }
    fun close(result: Lesson?, save: Boolean) {
        scope.launch { state.hide() }.invokeOnCompletion { if (save) onSave(result) else onDismiss() }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = Ink.paper) {
        Column(Modifier.padding(horizontal = 22.dp).navigationBarsPadding().padding(bottom = 16.dp)) {
            Text(
                "${ScheduleEngine.dayFull.getValue(day).replaceFirstChar { it.uppercase() }} · урок $number" +
                    (bell?.let { " · ${ScheduleEngine.hm(it.start)}–${ScheduleEngine.hm(it.end)}" } ?: ""),
                style = MaterialTheme.typography.labelMedium, color = Ink.soft,
            )
            Spacer(Modifier.height(4.dp))
            Text(if (initial == null) "Новий урок" else "Урок", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(16.dp))
            AppTextField(name, { name = it }, "Предмет")
            val filtered = suggestions.filter { it != name && (name.isBlank() || it.contains(name, ignoreCase = true)) }.take(10)
            if (filtered.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    filtered.forEach { s ->
                        Box(
                            Modifier
                                .bouncyClick { name = s }
                                .clip(RoundedCornerShape(12.dp))
                                .background(Ink.card)
                                .border(1.dp, Ink.line, RoundedCornerShape(12.dp))
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                        ) { Text(s, style = MaterialTheme.typography.labelMedium) }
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
                onClick = { close(Lesson(name.trim(), teacher.trim(), room.trim(), initial?.note.orEmpty()), true) },
                enabled = name.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            )
            if (initial != null) {
                Spacer(Modifier.height(6.dp))
                Box(
                    Modifier.fillMaxWidth().bouncyClick { close(null, true) }.padding(14.dp),
                    contentAlignment = Alignment.Center,
                ) { Text("Прибрати урок", style = MaterialTheme.typography.labelLarge, color = Ink.danger) }
            }
        }
    }
}
