package ua.pererva.ui.home

import ua.pererva.ui.components.inspection
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import ua.pererva.widget.WidgetPrefs
import ua.pererva.update.Updater
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.delay
import ua.pererva.data.SchoolStatus
import ua.pererva.data.ScheduleEngine
import ua.pererva.data.Slot
import ua.pererva.data.Timetable
import ua.pererva.ui.components.ConfettiBurst
import ua.pererva.ui.components.Hairline
import ua.pererva.ui.components.PrimaryButton
import ua.pererva.ui.components.SectionLabel
import ua.pererva.ui.components.Tag
import ua.pererva.ui.components.WidgetPreview
import ua.pererva.ui.components.bouncyClick
import ua.pererva.ui.components.staggerIn
import ua.pererva.ui.countdown.CountdownHero
import ua.pererva.ui.countdown.HeroKind
import ua.pererva.ui.countdown.HeroModel
import ua.pererva.ui.editors.BellsEditor
import ua.pererva.ui.editors.LessonsEditor
import ua.pererva.ui.theme.Corner
import ua.pererva.ui.theme.Ink
import ua.pererva.ui.theme.Palette
import ua.pererva.widget.SchoolWidgetProvider
import ua.pererva.widget.WidgetStateCalculator
import java.time.LocalDateTime
import java.time.ZoneId

private fun LocalDateTime.ms() = atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

/** Current time, ticking on every whole second. */
@Composable
fun rememberNow(): LocalDateTime {
    val now by produceState(LocalDateTime.now()) {
        while (true) {
            delay(1000 - System.currentTimeMillis() % 1000)
            value = LocalDateTime.now()
        }
    }
    return now
}

fun heroFor(st: SchoolStatus): HeroModel? = when (st) {
    is SchoolStatus.InLesson -> HeroModel(
        kind = HeroKind.LESSON,
        title = st.slot.lesson.name,
        tag = "УРОК ${st.today.indexOf(st.slot) + 1} З ${st.today.size}",
        teacher = st.slot.lesson.teacherShort,
        room = st.slot.lesson.room,
        note = st.slot.lesson.note,
        startMs = st.startedAt.ms(),
        endMs = st.endsAt.ms(),
        nextLabel = st.next?.let { "Далі: " + it.lesson.name } ?: "Останній урок — далі додому",
        nextTime = st.next?.let { ScheduleEngine.hm(it.start) } ?: ScheduleEngine.hm(st.slot.end),
    )
    is SchoolStatus.Break -> HeroModel(
        kind = if (st.prev == null) HeroKind.BEFORE else HeroKind.BREAK,
        title = if (st.prev == null) "Скоро уроки" else "Перерва",
        tag = if (st.prev == null) "ЗРАНКУ" else "ПЕРЕРВА",
        teacher = st.next.lesson.teacherShort,
        room = "",
        note = "",
        startMs = st.startedAt.ms(),
        endMs = st.endsAt.ms(),
        nextLabel = "Далі: " + st.next.lesson.name + (st.next.lesson.room.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""),
        nextTime = ScheduleEngine.hm(st.next.start),
    )
    else -> null
}

private enum class Tab(val label: String, val icon: ImageVector) {
    NOW("Зараз", Icons.Rounded.Timer),
    LESSONS("Уроки", Icons.Rounded.CalendarMonth),
    BELLS("Дзвінки", Icons.Rounded.NotificationsActive),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    tt: Timetable,
    onChange: (Timetable) -> Unit,
    onImportPdf: () -> Unit,
    onRestartSetup: () -> Unit,
    confettiTrigger: Int,
) {
    var tab by rememberSaveable { mutableStateOf(Tab.NOW) }
    var menu by remember { mutableStateOf(false) }
    var demoEnd by remember { mutableStateOf<Long?>(null) }
    var confetti by remember { mutableIntStateOf(0) }
    val now = rememberNow()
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
        if (System.currentTimeMillis() >= end) {
            demoEnd = null
            confetti++
        }
    }

    Box(Modifier.fillMaxSize().background(Ink.paper)) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Header(
                title = tab.label.takeIf { tab != Tab.NOW } ?: "Сьогодні",
                subtitle = ScheduleEngine.formatDate(now.toLocalDate()).replaceFirstChar { it.uppercase() } +
                    (tt.className.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""),
                onMenu = { menu = true },
            )
            AnimatedContent(
                targetState = tab,
                transitionSpec = {
                    val d = if (targetState.ordinal > initialState.ordinal) 1 else -1
                    (slideInHorizontally(spring(dampingRatio = 0.85f, stiffness = 280f)) { it / 4 * d } + fadeIn(tween(220))) togetherWith
                        (slideOutHorizontally(tween(220)) { -it / 4 * d } + fadeOut(tween(160)))
                },
                label = "tab",
                modifier = Modifier.weight(1f),
            ) { t ->
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp),
                ) {
                    if (t == Tab.NOW) UpdateCard()
                    when (t) {
                        Tab.NOW -> NowTab(tt, status, now, demoEnd, onDemo = { demoEnd = it }, onEdit = { tab = Tab.LESSONS })
                        Tab.LESSONS -> {
                            Spacer(Modifier.height(6.dp))
                            if (tt.source == Timetable.Source.NZ_UA) {
                                Text(
                                    "Імпортовано з nz.ua · повторюється щотижня",
                                    style = MaterialTheme.typography.labelMedium, color = Ink.soft, modifier = Modifier.padding(bottom = 12.dp, start = 4.dp),
                                )
                            }
                            LessonsEditor(tt, onChange)
                        }
                        Tab.BELLS -> {
                            Spacer(Modifier.height(6.dp))
                            BellsEditor(tt.bells, onChange = { onChange(tt.copy(bells = it)) })
                        }
                    }
                    Spacer(Modifier.height(28.dp))
                }
            }
            BottomNav(tab, { tab = it })
        }
        ConfettiBurst(confetti)
    }

    if (menu) {
        val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val context = LocalContext.current
        ModalBottomSheet(onDismissRequest = { menu = false }, sheetState = state, containerColor = Ink.paper) {
            Column(Modifier.padding(horizontal = 18.dp).navigationBarsPadding().padding(bottom = 18.dp)) {
                Text("Перерва", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(start = 4.dp, bottom = 12.dp))
                MenuRow(Icons.Rounded.PictureAsPdf, "Імпортувати з nz.ua", "Оновити розклад з нового PDF") { menu = false; onImportPdf() }
                if (SchoolWidgetProvider.isPinSupported(context)) {
                    MenuRow(Icons.Rounded.Widgets, "Додати віджет", "На головний екран") { menu = false; SchoolWidgetProvider.requestPin(context) }
                }
                MenuRow(Icons.Rounded.Bolt, "Демо таймера", "Останні 75 секунд уроку — подивитись анімацію") {
                    menu = false; tab = Tab.NOW; demoEnd = System.currentTimeMillis() + 75_000
                }
                var anim by remember { mutableStateOf(WidgetPrefs.animated(context)) }
                MenuRow(
                    Icons.Rounded.Widgets,
                    if (anim) "Анімації віджета: увімкнено" else "Анімації віджета: вимкнено",
                    if (anim) "Натисни, якщо лаунчер пише «Не вдається завантажити віджет»" else "Простий віджет без руху. Натисни, щоб увімкнути",
                ) { anim = !anim; WidgetPrefs.setAnimated(context, anim) }
                MenuRow(Icons.Rounded.Replay, "Налаштувати заново", "Пройти перший запуск ще раз") { menu = false; onRestartSetup() }
                Text(
                    "Версія " + Updater.currentVersion(context),
                    style = MaterialTheme.typography.bodySmall, color = Ink.faint, modifier = Modifier.padding(top = 10.dp, start = 4.dp),
                )
                Text(
                    "Порада: утримуй таймер, щоб запустити демо.",
                    style = MaterialTheme.typography.bodySmall, color = Ink.faint, modifier = Modifier.padding(top = 10.dp, start = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun Header(title: String, subtitle: String, onMenu: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 22.dp, end = 10.dp, top = 10.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(subtitle, style = MaterialTheme.typography.labelMedium, color = Ink.soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
            AnimatedContent(title, transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.9f)) togetherWith fadeOut() }, label = "title") {
                Text(it, style = MaterialTheme.typography.headlineLarge)
            }
        }
        Box(Modifier.size(48.dp).bouncyClick(onClick = onMenu), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.MoreHoriz, "Меню", tint = Ink.soft)
        }
    }
}

/** A plain row of the menu sheet: the list is separated by rules, not by a card around every item. */
@Composable
private fun MenuRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .bouncyClick(pressedScale = 0.98f, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Ink.soft, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(16.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Ink.soft)
        }
    }
    Hairline(Modifier.padding(start = 42.dp))
}

private val navMark = 24.dp

/** Bottom bar. The yellow mark on the top rule slides to the open tab. */
@Composable
private fun BottomNav(selected: Tab, onSelect: (Tab) -> Unit, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth().background(Ink.paper).navigationBarsPadding()) {
        val item = maxWidth / Tab.entries.size
        val markX by animateDpAsState(
            item * selected.ordinal + (item - navMark) / 2,
            spring(dampingRatio = 0.8f, stiffness = 400f), label = "navx",
        )
        Hairline()
        Box(Modifier.offset(x = markX).width(navMark).height(2.dp).background(Ink.accent))
        Row(Modifier.fillMaxWidth()) {
            Tab.entries.forEach { t ->
                val fg by animateColorAsState(if (t == selected) Ink.ink else Ink.soft, tween(200), label = "navfg")
                Column(
                    Modifier.weight(1f).height(62.dp).bouncyClick { onSelect(t) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(t.icon, null, tint = fg, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.height(3.dp))
                    Text(t.label, style = MaterialTheme.typography.labelMedium, color = fg)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- "Зараз" tab

@Composable
private fun NowTab(
    tt: Timetable,
    status: SchoolStatus,
    now: LocalDateTime,
    demoEnd: Long?,
    onDemo: (Long?) -> Unit,
    onEdit: () -> Unit,
) {
    val context = LocalContext.current
    val hero = if (demoEnd != null) HeroModel(
        kind = HeroKind.LESSON, title = "Демо: кінець уроку", tag = "ДЕМО · ТОРКНИСЬ, ЩОБ ВИЙТИ", teacher = "", room = "", note = "",
        startMs = demoEnd - 45 * 60_000L, endMs = demoEnd, nextLabel = "Далі: перерва", nextTime = "",
        demo = true,
    ) else heroFor(status)

    Spacer(Modifier.height(4.dp))
    when {
        hero != null -> CountdownHero(
            hero,
            modifier = Modifier.staggerIn(0),
            onLongPress = { onDemo(System.currentTimeMillis() + 75_000) },
            onClick = { if (hero.demo) onDemo(null) },
        )
        status is SchoolStatus.DayOver -> DayOverCard(tt, now)
        else -> EmptyCard(onEdit)
    }

    val (label, slots) = when (status) {
        is SchoolStatus.InLesson -> "Сьогодні" to status.today
        is SchoolStatus.Break -> "Сьогодні" to status.today
        is SchoolStatus.DayOver -> (status.nextDate?.let { "Наступні уроки · " + ScheduleEngine.dayFull[it.dayOfWeek] } ?: "") to status.nextDay
        SchoolStatus.Empty -> "" to emptyList()
    }
    if (slots.isNotEmpty()) {
        Spacer(Modifier.height(26.dp))
        SectionLabel(label, Modifier.padding(start = 6.dp, bottom = 10.dp))
        Timeline(slots, status, now)
    }

    // Previews / screenshot tests have no AlarmManager to ask, so the battery hint is skipped there.
    val preview = inspection()
    fun needsBackground() = !preview && SchoolWidgetProvider.needsBackgroundAccess(context)
    var widgets by remember { mutableIntStateOf(SchoolWidgetProvider.widgetCount(context)) }
    var needsBackground by remember { mutableStateOf(needsBackground()) }
    LifecycleResumeEffect(Unit) {
        widgets = SchoolWidgetProvider.widgetCount(context)
        needsBackground = needsBackground()
        onPauseOrDispose { }
    }
    if (widgets == 0 && SchoolWidgetProvider.isPinSupported(context) && status != SchoolStatus.Empty) {
        Spacer(Modifier.height(22.dp))
        HintCard(
            title = "Таймер на головному екрані",
            text = "Додай віджет — і дивись, скільки до дзвінка, не відкриваючи застосунок.",
            button = "Додати",
            onClick = { SchoolWidgetProvider.requestPin(context) },
        )
    }
    // Without this Android may postpone the bell-time redraw, and the widget keeps showing the
    // old card (with a negative timer) until the app is opened again.
    if (widgets > 0 && needsBackground) {
        Spacer(Modifier.height(22.dp))
        HintCard(
            title = "Щоб віджет не відставав",
            text = "Дозволь «Перерві» працювати у фоні без обмежень батареї — тоді віджет перемикається точно на дзвінок.",
            button = "Дозволити",
            onClick = { SchoolWidgetProvider.requestBackgroundAccess(context) },
        )
    }
}

/** A suggestion with one action. The action is accent text: a hint must not outshout the timer. */
@Composable
private fun HintCard(title: String, text: String, button: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(Corner.card)
            .background(Ink.card)
            .padding(start = 16.dp, top = 14.dp, bottom = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(2.dp))
            Text(text, style = MaterialTheme.typography.bodySmall, color = Ink.soft)
        }
        Text(
            button, style = MaterialTheme.typography.labelLarge, color = Ink.accent,
            modifier = Modifier.bouncyClick(onClick = onClick).padding(horizontal = 14.dp, vertical = 14.dp),
        )
    }
}

@Composable
private fun DayOverCard(tt: Timetable, now: LocalDateTime) {
    val state = remember(tt, now.toLocalDate()) { WidgetStateCalculator.compute(tt, now) }
    Column(Modifier.staggerIn(0)) {
        WidgetPreview(state, "", Modifier.clip(RoundedCornerShape(30.dp)))
        Spacer(Modifier.height(14.dp))
        Text(
            if (now.dayOfWeek.value >= 6) "Вихідний. Відпочивай — віджет сам прокинеться до першого дзвінка."
            else "На сьогодні все. Віджет сам перемкнеться на перший урок.",
            style = MaterialTheme.typography.bodyMedium, color = Ink.soft, modifier = Modifier.padding(horizontal = 6.dp),
        )
    }
}

@Composable
private fun EmptyCard(onEdit: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(Corner.card).background(Ink.card).padding(20.dp)) {
        Text("Розклад порожній", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(6.dp))
        Text("Додай уроки — і тут зʼявиться таймер до дзвінка.", style = MaterialTheme.typography.bodyMedium, color = Ink.soft)
        Spacer(Modifier.height(16.dp))
        PrimaryButton("Заповнити розклад", onClick = onEdit, modifier = Modifier.fillMaxWidth())
    }
}

// The day as one rail: solid along a lesson, dotted along a break. The part already behind is
// yellow, and the dot is "now" — it creeps down as the lesson (or the break) runs out.

private val timeColumn = 48.dp
private val railColumn = 28.dp

/** How much of the stretch [from]..[to] is behind us at [now], 0..1. */
private fun passed(from: LocalDateTime, to: LocalDateTime, now: LocalDateTime): Float {
    val total = java.time.Duration.between(from, to).seconds
    if (total <= 0) return if (now.isBefore(from)) 0f else 1f
    return (java.time.Duration.between(from, now).seconds.toFloat() / total).coerceIn(0f, 1f)
}

private fun Modifier.rail(done: Float, here: Boolean, dotted: Boolean): Modifier = drawBehind {
    val x = size.width / 2
    val y = size.height * done
    val stroke = 2.dp.toPx()
    val dots = if (dotted) PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 4.dp.toPx())) else null
    if (done < 1f) drawLine(Ink.faint.copy(alpha = 0.55f), Offset(x, y), Offset(x, size.height), stroke, pathEffect = dots)
    if (done > 0f) drawLine(Ink.accent, Offset(x, 0f), Offset(x, y), stroke, pathEffect = dots)
    if (here) {
        drawCircle(Ink.paper, 7.dp.toPx(), Offset(x, y))
        drawCircle(Ink.accent, 4.5.dp.toPx(), Offset(x, y))
    }
}

@Composable
private fun Timeline(slots: List<Slot>, status: SchoolStatus, now: LocalDateTime) {
    // Only today's lessons have a "now"; tomorrow's list (after school) is all ahead.
    val live = status is SchoolStatus.InLesson || status is SchoolStatus.Break
    val nextUp = (status as? SchoolStatus.Break)?.next
    fun here(from: LocalDateTime, to: LocalDateTime) = live && !now.isBefore(from) && now.isBefore(to)
    Column {
        slots.forEachIndexed { i, s ->
            if (i > 0) {
                val from = slots[i - 1].end
                TimelineGap(
                    minutes = java.time.Duration.between(from, s.start).toMinutes(),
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
                modifier = Modifier.staggerIn(i * 2 + 1, step = 40L, distance = 12.dp),
            )
        }
    }
}

@Composable
private fun TimelineGap(minutes: Long, done: Float, here: Boolean, modifier: Modifier) {
    val travelled by animateFloatAsState(done, tween(900, easing = LinearEasing), label = "rail")
    Row(modifier.height(30.dp), verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.width(timeColumn))
        Box(Modifier.width(railColumn).fillMaxHeight().rail(travelled, here, dotted = true))
        Spacer(Modifier.width(12.dp))
        Text(
            if (minutes >= 20) "велика перерва · $minutes хв" else "перерва · $minutes хв",
            style = MaterialTheme.typography.labelMedium,
            color = if (here) Ink.ink else Ink.faint,
        )
    }
}

@Composable
private fun TimelineRow(s: Slot, done: Float, here: Boolean, next: Boolean, modifier: Modifier) {
    // Finished lessons step back; the rail keeps its colour, so only the text is dimmed.
    val alpha by animateFloatAsState(if (done >= 1f) 0.45f else 1f, label = "a")
    val travelled by animateFloatAsState(done, tween(900, easing = LinearEasing), label = "rail")
    Row(modifier.fillMaxWidth().height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(timeColumn).graphicsLayer { this.alpha = alpha }, horizontalAlignment = Alignment.End) {
            Text(ScheduleEngine.hm(s.start), style = MaterialTheme.typography.labelLarge)
            Text(ScheduleEngine.hm(s.end), style = MaterialTheme.typography.labelMedium, color = Ink.soft)
        }
        Box(Modifier.width(railColumn).fillMaxHeight().rail(travelled, here, dotted = false))
        Row(
            Modifier
                .weight(1f)
                .padding(vertical = 3.dp)
                .clip(Corner.control)
                .background(if (here) Ink.card else Color.Transparent)
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .graphicsLayer { this.alpha = alpha },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("${s.number}", style = MaterialTheme.typography.titleSmall, color = Ink.faint, modifier = Modifier.width(20.dp))
            Column(Modifier.weight(1f)) {
                Text(s.lesson.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val sub = listOf(s.lesson.teacherShort, s.lesson.room).filter { it.isNotBlank() }.joinToString(" · ")
                if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.bodySmall, color = Ink.soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (s.lesson.note.isNotBlank()) {
                Spacer(Modifier.width(10.dp))
                Tag(s.lesson.note, fg = Palette.orange)
            }
            if (here || next) {
                Spacer(Modifier.width(10.dp))
                Tag(if (here) "ЗАРАЗ" else "ДАЛІ", fg = if (here) Ink.accent else Ink.soft)
            }
        }
    }
}

/** "Є нова версія" card: checks GitHub Releases once per app start, downloads + installs on tap. */
@Composable
private fun UpdateCard() {
    if (inspection()) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var release by remember { mutableStateOf<Updater.Release?>(null) }
    var progress by remember { mutableStateOf<Float?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { release = Updater.check(context) }
    val r = release ?: return
    Spacer(Modifier.height(6.dp))
    HintCard(
        title = "Нова версія " + r.version,
        text = when {
            error != null -> "Не вийшло: " + error + ". Спробуй ще раз"
            progress != null -> "Завантажую… " + ((progress!! * 100).toInt()) + "%"
            !Updater.canInstall(context) -> "Дозволь Перерві встановлювати оновлення, і повернись сюди"
            else -> "Скачати й встановити поверх, розклад збережеться"
        },
        button = if (!Updater.canInstall(context)) "Дозволити" else "Оновити",
        onClick = {
            if (!Updater.canInstall(context)) { Updater.openInstallPermission(context); return@HintCard }
            if (progress != null) return@HintCard
            error = null
            progress = 0f
            scope.launch {
                runCatching { Updater.downloadAndInstall(context, r) { progress = it } }
                    .onFailure { error = it.message ?: it.javaClass.simpleName }
                progress = null
            }
        },
    )
    Spacer(Modifier.height(10.dp))
}
