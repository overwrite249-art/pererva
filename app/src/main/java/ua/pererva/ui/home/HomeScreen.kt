package ua.pererva.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.EditCalendar
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ua.pererva.MainActivity
import ua.pererva.data.Backup
import ua.pererva.data.DayFacts
import ua.pererva.data.Homework
import ua.pererva.data.HomeworkPlan
import ua.pererva.data.SchoolStatus
import ua.pererva.data.ScheduleEngine
import ua.pererva.data.Slot
import ua.pererva.data.Timetable
import ua.pererva.data.tasksCount
import ua.pererva.reminders.ReminderSettings
import ua.pererva.ui.components.ConfettiBurst
import ua.pererva.ui.components.Hairline
import ua.pererva.ui.components.LocalClock
import ua.pererva.ui.components.Segmented
import ua.pererva.ui.components.bouncyClick
import ua.pererva.ui.components.rememberNow
import ua.pererva.ui.day.DaySheet
import ua.pererva.ui.editors.BellsEditor
import ua.pererva.ui.editors.LessonSheet
import ua.pererva.ui.editors.LessonsEditor
import ua.pererva.ui.homework.HomeworkSheet
import ua.pererva.ui.homework.HomeworkTab
import ua.pererva.ui.settings.BackupSheet
import ua.pererva.ui.settings.RemindersSheet
import ua.pererva.ui.theme.Ink
import ua.pererva.ui.week.WeekTab
import java.time.DayOfWeek
import java.time.LocalDate

/** Three tabs to look at every day and one to edit: the timetable itself changes about once a year. */
enum class HomeTab(val label: String, val icon: ImageVector) {
    NOW("Зараз", Icons.Rounded.Timer),
    WEEK("Тиждень", Icons.Rounded.CalendarMonth),
    HOMEWORK("Завдання", Icons.Rounded.TaskAlt),
    EDIT("Розклад", Icons.Rounded.EditCalendar),
}

/** What is open on top of the tabs. One at a time. */
private sealed interface Sheet {
    data object Menu : Sheet
    data object Reminders : Sheet
    data object Backup : Sheet
    data class Lesson(val slot: Slot) : Sheet
    data class EditLesson(val day: DayOfWeek, val index: Int) : Sheet
    data class Day(val date: LocalDate) : Sheet
    data class Task(val item: Homework?, val subject: String?, val from: LocalDate) : Sheet
}

@Composable
fun HomeScreen(
    tt: Timetable,
    onChange: (Timetable) -> Unit,
    onImportPdf: () -> Unit,
    onRestartSetup: () -> Unit,
    confettiTrigger: Int,
    homework: List<Homework> = emptyList(),
    onHomework: (List<Homework>) -> Unit = {},
    reminders: ReminderSettings = ReminderSettings(),
    onReminders: (ReminderSettings) -> Unit = {},
    onRestore: (Backup.Content) -> Unit = {},
    startTab: HomeTab = HomeTab.NOW,
    /** A tab asked for from outside (a notification): [MainActivity.EXTRA_TAB]. */
    incomingTab: String? = null,
    onTabHandled: () -> Unit = {},
) {
    var tab by rememberSaveable { mutableStateOf(startTab) }
    var sheet by remember { mutableStateOf<Sheet?>(null) }
    var demoEnd by remember { mutableStateOf<Long?>(null) }
    var confetti by remember { mutableIntStateOf(0) }
    var weekShift by rememberSaveable { mutableIntStateOf(0) }
    val clock = LocalClock.current
    val now = rememberNow()
    val today = now.toLocalDate()
    val status = remember(tt, now) { ScheduleEngine.status(tt, now) }

    // Lesson just ended → party.
    var wasInLesson by remember { mutableStateOf(status is SchoolStatus.InLesson) }
    LaunchedEffect(status) {
        val inLesson = status is SchoolStatus.InLesson
        if (wasInLesson && !inLesson) confetti++
        wasInLesson = inLesson
    }
    LaunchedEffect(confettiTrigger) { if (confettiTrigger > 0) confetti++ }
    LaunchedEffect(demoEnd, now) {
        val end = demoEnd ?: return@LaunchedEffect
        if (clock() >= end) {
            demoEnd = null
            confetti++
        }
    }
    LaunchedEffect(incomingTab) {
        if (incomingTab == null) return@LaunchedEffect
        sheet = null
        tab = if (incomingTab == MainActivity.TAB_HOMEWORK) HomeTab.HOMEWORK else HomeTab.NOW
        onTabHandled()
    }
    // Back returns to the timer first, and only then leaves the app.
    BackHandler(enabled = tab != HomeTab.NOW) { tab = HomeTab.NOW }

    val monday = weekStart(today).plusWeeks(weekShift.toLong())

    Box(Modifier.fillMaxSize().background(Ink.paper)) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            when (tab) {
                HomeTab.NOW -> Header(
                    title = ScheduleEngine.dayFull.getValue(today.dayOfWeek).replaceFirstChar { it.uppercase() },
                    subtitle = listOfNotNull(ScheduleEngine.dayMonth(today), DayFacts.today(tt, status, now)).joinToString(", "),
                    onMenu = { sheet = Sheet.Menu },
                )
                HomeTab.WEEK -> Header(
                    title = "Тиждень",
                    subtitle = ScheduleEngine.dateRange(monday, monday.plusDays(6)) + ", " + weekName(weekShift),
                    onMenu = { sheet = Sheet.Menu },
                ) {
                    HeaderButton(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Попередній тиждень") { weekShift-- }
                    HeaderButton(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Наступний тиждень") { weekShift++ }
                }
                HomeTab.HOMEWORK -> {
                    val open = homework.count { !it.done && !it.due.isBefore(today) }
                    Header(
                        title = "Завдання",
                        subtitle = if (open == 0) null else "Залишилось ${tasksCount(open)}",
                        onMenu = { sheet = Sheet.Menu },
                    )
                }
                HomeTab.EDIT -> Header(
                    title = "Розклад",
                    subtitle = listOfNotNull(
                        tt.className.takeIf { it.isNotBlank() },
                        if (tt.source == Timetable.Source.NZ_UA) "імпортовано з nz.ua" else "повторюється щотижня",
                    ).joinToString(", ").replaceFirstChar { it.uppercase() },
                    onMenu = { sheet = Sheet.Menu },
                )
            }
            AnimatedContent(
                targetState = tab,
                transitionSpec = {
                    val d = if (targetState.ordinal > initialState.ordinal) 1 else -1
                    (slideInHorizontally(spring(dampingRatio = 0.9f, stiffness = 380f)) { it / 6 * d } + fadeIn(tween(200))) togetherWith
                        (slideOutHorizontally(tween(180)) { -it / 6 * d } + fadeOut(tween(120)))
                },
                label = "tab",
                modifier = Modifier.weight(1f),
            ) { t ->
                when (t) {
                    HomeTab.NOW -> TabPage {
                        UpdateCard()
                        NowTab(
                            tt, status, now, homework, demoEnd,
                            remindersOn = reminders.enabled,
                            onDemo = { demoEnd = it },
                            onImport = onImportPdf,
                            onEdit = { tab = HomeTab.EDIT },
                            onLesson = { sheet = Sheet.Lesson(it) },
                            onDay = { sheet = Sheet.Day(it) },
                        )
                    }
                    HomeTab.WEEK -> AnimatedContent(
                        targetState = weekShift,
                        transitionSpec = {
                            val d = if (targetState > initialState) 1 else -1
                            (slideInHorizontally(spring(dampingRatio = 0.9f, stiffness = 380f)) { it / 3 * d } + fadeIn(tween(200))) togetherWith
                                (slideOutHorizontally(tween(180)) { -it / 3 * d } + fadeOut(tween(120)))
                        },
                        label = "week",
                    ) { shift ->
                        TabPage(sides = 12) {
                            WeekTab(
                                tt, weekStart(today).plusWeeks(shift.toLong()), now, homework,
                                onLesson = { sheet = Sheet.Lesson(it) },
                                onDay = { sheet = Sheet.Day(it) },
                                onEdit = { tab = HomeTab.EDIT },
                            )
                        }
                    }
                    HomeTab.HOMEWORK -> HomeworkTab(
                        homework, today,
                        onToggle = { onHomework(HomeworkPlan.toggle(homework, it.id)) },
                        onOpen = { sheet = Sheet.Task(it, it.subject, today) },
                        onAdd = { sheet = Sheet.Task(null, null, today.plusDays(1)) },
                    )
                    HomeTab.EDIT -> {
                        var bells by rememberSaveable { mutableIntStateOf(0) }
                        TabPage {
                            Segmented(listOf("Уроки", "Дзвінки"), bells, { bells = it })
                            Spacer(Modifier.height(16.dp))
                            if (bells == 0) LessonsEditor(tt, onChange)
                            else BellsEditor(tt.bells, onChange = { onChange(tt.copy(bells = it)) })
                        }
                    }
                }
            }
            BottomNav(tab) { picked ->
                if (picked == HomeTab.WEEK && tab == HomeTab.WEEK) weekShift = 0
                tab = picked
            }
        }
        ConfettiBurst(confetti)
    }

    val close = { sheet = null }
    when (val s = sheet) {
        null -> {}
        Sheet.Menu -> MenuSheet(
            reminders = reminders,
            onDismiss = close,
            onImportPdf = { close(); onImportPdf() },
            onReminders = { sheet = Sheet.Reminders },
            onDay = { sheet = Sheet.Day(today) },
            onBackup = { sheet = Sheet.Backup },
            onDemo = { close(); tab = HomeTab.NOW; demoEnd = clock() + 75_000 },
            onRestartSetup = { close(); onRestartSetup() },
        )
        Sheet.Reminders -> RemindersSheet(reminders, onReminders, close)
        Sheet.Backup -> BackupSheet(Backup.Content(tt, homework, reminders), onRestore, close)
        is Sheet.Day -> DaySheet(tt, s.date, today, onDismiss = close, onSave = { onChange(it); close() })
        is Sheet.Lesson -> LessonInfoSheet(
            slot = s.slot,
            today = today,
            homework = HomeworkPlan.forLesson(homework, s.slot.start.toLocalDate(), s.slot.lesson.name),
            onToggle = { onHomework(HomeworkPlan.toggle(homework, it.id)) },
            onOpenTask = { sheet = Sheet.Task(it, it.subject, today) },
            onAddTask = {
                // A lesson still ahead: the task is for it. One that has begun: for the next one.
                val date = s.slot.start.toLocalDate()
                sheet = Sheet.Task(null, s.slot.lesson.name, if (s.slot.start.isAfter(now)) date else maxOf(date, today).plusDays(1))
            },
            onEdit = { sheet = Sheet.EditLesson(s.slot.start.dayOfWeek, s.slot.number - 1) },
            onDismiss = close,
        )
        is Sheet.EditLesson -> LessonSheet(
            day = s.day,
            number = s.index + 1,
            bell = tt.bells.getOrNull(s.index),
            initial = tt.lessonsOn(s.day).getOrNull(s.index),
            tt = tt,
            onDismiss = close,
            onSave = { onChange(tt.withLesson(s.day, s.index, it)); close() },
        )
        is Sheet.Task -> HomeworkSheet(
            tt = tt,
            item = s.item,
            subject = s.subject,
            from = s.from,
            today = today,
            newId = HomeworkPlan.newId(homework),
            onDismiss = close,
            onSave = { onHomework(HomeworkPlan.put(homework, it)); close() },
            onDelete = { onHomework(HomeworkPlan.remove(homework, it.id)); close() },
        )
    }
}

fun weekStart(date: LocalDate): LocalDate = date.minusDays((date.dayOfWeek.value - 1).toLong())

private fun weekName(shift: Int) = when (shift) {
    0 -> "цей тиждень"
    1 -> "наступний тиждень"
    -1 -> "минулий тиждень"
    else -> if (shift > 0) "за $shift тиж." else "${-shift} тиж. тому"
}

@Composable
private fun TabPage(sides: Int = 18, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = sides.dp)) {
        content()
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun Header(title: String, subtitle: String?, onMenu: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(start = 22.dp, end = 10.dp, top = 8.dp, bottom = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title, style = MaterialTheme.typography.headlineLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.height(2.dp))
            if (subtitle != null) Text(
                subtitle, style = MaterialTheme.typography.bodyMedium, color = Ink.soft, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        actions()
        HeaderButton(Icons.Rounded.MoreHoriz, "Меню", onMenu)
    }
}

@Composable
private fun HeaderButton(icon: ImageVector, about: String, onClick: () -> Unit) {
    Box(Modifier.size(48.dp).bouncyClick(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, about, tint = Ink.soft)
    }
}

private val navMark = 24.dp

/** Bottom bar. The yellow mark on the top rule slides to the open tab. */
@Composable
private fun BottomNav(selected: HomeTab, onSelect: (HomeTab) -> Unit) {
    // Labels follow the system text size a little; past that four tabs would no longer fit in a row.
    val scale = LocalDensity.current.fontScale
    val label = MaterialTheme.typography.labelMedium.let { it.copy(fontSize = it.fontSize * (scale.coerceAtMost(1.2f) / scale)) }
    BoxWithConstraints(Modifier.fillMaxWidth().background(Ink.paper).navigationBarsPadding()) {
        val item = maxWidth / HomeTab.entries.size
        val markX by animateDpAsState(
            item * selected.ordinal + (item - navMark) / 2,
            spring(dampingRatio = 0.8f, stiffness = 400f), label = "navx",
        )
        Hairline()
        Box(Modifier.offset(x = markX).width(navMark).height(2.dp).background(Ink.accent))
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            HomeTab.entries.forEach { t ->
                val fg by animateColorAsState(if (t == selected) Ink.ink else Ink.soft, tween(200), label = "navfg")
                Column(
                    Modifier
                        .weight(1f)
                        .height(62.dp)
                        .bouncyClick(role = Role.Tab) { onSelect(t) }
                        .semantics { this.selected = t == selected },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(t.icon, null, tint = fg, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.height(3.dp))
                    Text(t.label, style = label, color = fg, maxLines = 1)
                }
            }
        }
    }
}
