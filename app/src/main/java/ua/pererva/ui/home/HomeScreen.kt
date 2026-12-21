package ua.pererva.ui.home

import ua.pererva.ui.components.inspection
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import ua.pererva.widget.WidgetPrefs
import ua.pererva.update.Updater
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.delay
import ua.pererva.data.SchoolStatus
import ua.pererva.data.ScheduleEngine
import ua.pererva.data.Slot
import ua.pererva.data.Timetable
import ua.pererva.ui.components.ConfettiBurst
import ua.pererva.ui.components.Pill
import ua.pererva.ui.components.PrimaryButton
import ua.pererva.ui.components.SectionLabel
import ua.pererva.ui.components.WidgetPreview
import ua.pererva.ui.components.bouncyClick
import ua.pererva.ui.components.staggerIn
import ua.pererva.ui.countdown.CountdownHero
import ua.pererva.ui.countdown.HeroKind
import ua.pererva.ui.countdown.HeroModel
import ua.pererva.ui.editors.BellsEditor
import ua.pererva.ui.editors.LessonsEditor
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
                    Spacer(Modifier.height(120.dp))
                }
            }
        }

        BottomNav(tab, { tab = it }, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 14.dp))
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
        Modifier.fillMaxWidth().padding(start = 22.dp, end = 14.dp, top = 10.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(subtitle, style = MaterialTheme.typography.labelMedium, color = Ink.soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
            AnimatedContent(title, transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.9f)) togetherWith fadeOut() }, label = "title") {
                Text(it, style = MaterialTheme.typography.headlineLarge)
            }
        }
        Box(
            Modifier.size(46.dp).bouncyClick(onClick = onMenu).clip(CircleShape).background(Ink.card).border(1.dp, Ink.line, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.MoreHoriz, "Меню", tint = Ink.ink) }
    }
}

@Composable
private fun MenuRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .bouncyClick(pressedScale = 0.97f, onClick = onClick)
            .clip(RoundedCornerShape(20.dp))
            .background(Ink.card)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(Ink.chip), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Ink.ink, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Ink.soft)
        }
    }
}

@Composable
private fun BottomNav(selected: Tab, onSelect: (Tab) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .shadow(24.dp, RoundedCornerShape(30.dp), ambientColor = Color.Black.copy(alpha = 0.25f), spotColor = Color.Black.copy(alpha = 0.25f))
            .clip(RoundedCornerShape(30.dp))
            .background(Ink.card)
            .padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Tab.entries.forEach { t ->
            val sel = t == selected
            val bg by animateColorAsState(if (sel) Ink.ink else Color.Transparent, tween(250), label = "navbg")
            val fg by animateColorAsState(if (sel) Ink.onInk else Ink.soft, tween(250), label = "navfg")
            Row(
                Modifier
                    .height(50.dp)
                    .bouncyClick { onSelect(t) }
                    .clip(RoundedCornerShape(25.dp))
                    .background(bg)
                    .padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(t.icon, t.label, tint = fg, modifier = Modifier.size(22.dp))
                AnimatedVisibility(sel, enter = fadeIn() + expandHorizontally(), exit = fadeOut() + shrinkHorizontally()) {
                    Text(t.label, style = MaterialTheme.typography.labelLarge, color = fg, modifier = Modifier.padding(start = 8.dp))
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

    var widgets by remember { mutableIntStateOf(SchoolWidgetProvider.widgetCount(context)) }
    var needsBackground by remember { mutableStateOf(SchoolWidgetProvider.needsBackgroundAccess(context)) }
    LifecycleResumeEffect(Unit) {
        widgets = SchoolWidgetProvider.widgetCount(context)
        needsBackground = SchoolWidgetProvider.needsBackgroundAccess(context)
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

@Composable
private fun HintCard(title: String, text: String, button: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Ink.card)
            .border(1.dp, Ink.line, RoundedCornerShape(24.dp))
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(text, style = MaterialTheme.typography.bodySmall, color = Ink.soft)
        }
        Spacer(Modifier.width(12.dp))
        Box(
            Modifier.bouncyClick(onClick = onClick).clip(RoundedCornerShape(14.dp)).background(Ink.accent).padding(horizontal = 14.dp, vertical = 10.dp),
        ) { Text(button, style = MaterialTheme.typography.labelLarge, color = Ink.onInk) }
    }
}

@Composable
private fun DayOverCard(tt: Timetable, now: LocalDateTime) {
    val state = remember(tt, now.toLocalDate()) { WidgetStateCalculator.compute(tt, now) }
    val inf = rememberInfiniteTransition(label = "over")
    val t by inf.animateFloat(0f, (2 * Math.PI).toFloat(), infiniteRepeatable(tween(4800, easing = LinearEasing)), label = "t")
    val density = LocalDensity.current
    Column(Modifier.staggerIn(0)) {
        WidgetPreview(
            state, "",
            Modifier.graphicsLayer {
                translationY = kotlin.math.sin(t) * with(density) { 5.dp.toPx() }
                rotationZ = kotlin.math.sin(t + 1f) * 0.8f
                shadowElevation = with(density) { 16.dp.toPx() }
                shape = RoundedCornerShape(30.dp)
                clip = true
            },
        )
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
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(30.dp))
            .background(Ink.card)
            .border(1.dp, Ink.line, RoundedCornerShape(30.dp))
            .padding(22.dp),
    ) {
        Text("Розклад порожній", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(6.dp))
        Text("Додай уроки — і тут зʼявиться таймер до дзвінка.", style = MaterialTheme.typography.bodyMedium, color = Ink.soft)
        Spacer(Modifier.height(16.dp))
        PrimaryButton("Заповнити розклад", onClick = onEdit, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun Timeline(slots: List<Slot>, status: SchoolStatus, now: LocalDateTime) {
    val current = (status as? SchoolStatus.InLesson)?.slot
    val nextUp = (status as? SchoolStatus.Break)?.next
    Column {
        slots.forEachIndexed { i, s ->
            val past = (status is SchoolStatus.InLesson || status is SchoolStatus.Break) && !now.isBefore(s.end)
            val isCurrent = s == current
            if (i > 0) {
                val gap = java.time.Duration.between(slots[i - 1].end, s.start).toMinutes()
                val inThisBreak = status is SchoolStatus.Break && status.next == s && status.prev != null
                TimelineGap(gap, inThisBreak, Modifier.staggerIn(i * 2, step = 40L, distance = 12.dp))
            }
            TimelineRow(s, isCurrent, s == nextUp, past, now, Modifier.staggerIn(i * 2 + 1, step = 40L, distance = 12.dp))
        }
    }
}

@Composable
private fun TimelineGap(minutes: Long, active: Boolean, modifier: Modifier) {
    val inf = rememberInfiniteTransition(label = "gap")
    val pulse by inf.animateFloat(0.4f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "p")
    Row(modifier.padding(start = 64.dp).height(28.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(2.dp).fillMaxHeight().background(if (active) Palette.sun.top else Ink.line))
        Spacer(Modifier.width(14.dp))
        Text(
            if (minutes >= 20) "велика перерва · $minutes хв" else "перерва · $minutes хв",
            style = MaterialTheme.typography.labelMedium,
            color = if (active) Ink.ink.copy(alpha = pulse) else Ink.faint,
        )
    }
}

@Composable
private fun TimelineRow(s: Slot, current: Boolean, next: Boolean, past: Boolean, now: LocalDateTime, modifier: Modifier) {
    val alpha by animateFloatAsState(if (past) 0.45f else 1f, label = "a")
    val progress = if (current) {
        val total = java.time.Duration.between(s.start, s.end).seconds.toFloat()
        (java.time.Duration.between(s.start, now).seconds / total).coerceIn(0f, 1f)
    } else 0f
    val animProgress by animateFloatAsState(progress, tween(900), label = "pr")
    Row(modifier.fillMaxWidth().graphicsLayer { this.alpha = alpha }, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(52.dp), horizontalAlignment = Alignment.End) {
            Text(ScheduleEngine.hm(s.start), style = MaterialTheme.typography.labelLarge)
            Text(ScheduleEngine.hm(s.end), style = MaterialTheme.typography.labelMedium, color = Ink.soft)
        }
        Spacer(Modifier.width(12.dp))
        Box(
            Modifier
                .weight(1f)
                .clip(RoundedCornerShape(20.dp))
                .background(Ink.card)
                .border(if (current || next) 2.dp else 1.dp, if (current) Ink.ink else if (next) Palette.sun.top else Ink.line, RoundedCornerShape(20.dp)),
        ) {
            if (current) {
                Box(
                    Modifier
                        .fillMaxWidth(animProgress)
                        .height(4.dp)
                        .align(Alignment.BottomStart)
                        .background(Ink.accent),
                )
            }
            Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${s.number}", style = MaterialTheme.typography.titleSmall, color = Ink.faint, modifier = Modifier.width(20.dp))
                Column(Modifier.weight(1f)) {
                    Text(s.lesson.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val sub = listOf(s.lesson.teacherShort, s.lesson.room).filter { it.isNotBlank() }.joinToString(" · ")
                    if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.bodySmall, color = Ink.soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (s.lesson.note.isNotBlank()) Pill(s.lesson.note, bg = Palette.orange.copy(alpha = 0.15f), fg = Palette.orange)
                if (current) {
                    Spacer(Modifier.width(6.dp))
                    Pill("ЗАРАЗ", bg = Ink.accent, fg = Ink.onInk)
                }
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
