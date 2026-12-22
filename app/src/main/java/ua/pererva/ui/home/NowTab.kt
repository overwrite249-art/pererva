package ua.pererva.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import ua.pererva.R
import ua.pererva.data.DayFacts
import ua.pererva.data.Homework
import ua.pererva.data.SchoolStatus
import ua.pererva.data.ScheduleEngine
import ua.pererva.data.Slot
import ua.pererva.data.Timetable
import ua.pererva.ui.components.LocalClock
import ua.pererva.ui.components.Owl
import ua.pererva.ui.components.PrimaryButton
import ua.pererva.ui.components.SecondaryButton
import ua.pererva.ui.components.SectionLabel
import ua.pererva.ui.components.TextAction
import ua.pererva.ui.components.inspection
import ua.pererva.ui.components.staggerIn
import ua.pererva.ui.countdown.CountdownHero
import ua.pererva.ui.countdown.HeroKind
import ua.pererva.ui.countdown.HeroModel
import ua.pererva.ui.theme.Corner
import ua.pererva.ui.theme.Ink
import ua.pererva.ui.theme.Inter
import ua.pererva.ui.theme.Palette
import ua.pererva.widget.SchoolWidgetProvider
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

private fun LocalDateTime.ms() = atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

fun heroFor(st: SchoolStatus): HeroModel? = when (st) {
    is SchoolStatus.InLesson -> HeroModel(
        kind = HeroKind.LESSON,
        title = st.slot.lesson.name,
        tag = "Урок ${st.today.indexOf(st.slot) + 1} з ${st.today.size}",
        teacher = st.slot.lesson.teacherShort,
        room = st.slot.lesson.room,
        note = st.slot.lesson.note,
        startMs = st.startedAt.ms(),
        endMs = st.endsAt.ms(),
        nextLabel = st.next?.let { "Далі " + it.lesson.name } ?: "Останній урок, далі додому",
        nextTime = st.next?.let { ScheduleEngine.hm(it.start) } ?: ScheduleEngine.hm(st.slot.end),
    )
    is SchoolStatus.Break -> HeroModel(
        kind = if (st.prev == null) HeroKind.BEFORE else HeroKind.BREAK,
        title = if (st.prev == null) "Скоро уроки" else "Перерва",
        tag = if (st.prev == null) "Зранку" else "Після ${st.today.indexOf(st.prev) + 1}-го уроку",
        teacher = st.next.lesson.teacherShort,
        room = "",
        note = "",
        startMs = st.startedAt.ms(),
        endMs = st.endsAt.ms(),
        nextLabel = "Далі " + st.next.lesson.name + (st.next.lesson.room.takeIf { it.isNotBlank() }?.let { ", $it" } ?: ""),
        nextTime = ScheduleEngine.hm(st.next.start),
    )
    else -> null
}

/** The timer card takes about half of a small screen and never more than its full size on a big one. */
@Composable
private fun ringHeight() = (LocalConfiguration.current.screenHeightDp * 0.28f).coerceIn(176f, 270f).dp

@Composable
internal fun NowTab(
    tt: Timetable,
    status: SchoolStatus,
    now: LocalDateTime,
    homework: List<Homework>,
    demoEnd: Long?,
    remindersOn: Boolean,
    onDemo: (Long?) -> Unit,
    onImport: () -> Unit,
    onEdit: () -> Unit,
    onLesson: (Slot) -> Unit,
    onDay: (LocalDate) -> Unit,
) {
    val context = LocalContext.current
    val clock = LocalClock.current
    val today = now.toLocalDate()
    val hero = if (demoEnd != null) HeroModel(
        kind = HeroKind.LESSON, title = "Демо: кінець уроку", tag = "Торкнись, щоб вийти", teacher = "", room = "", note = "",
        startMs = demoEnd - 45 * 60_000L, endMs = demoEnd, nextLabel = "Далі перерва", nextTime = "",
        demo = true,
    ) else heroFor(status)

    Spacer(Modifier.height(4.dp))
    when {
        hero != null -> CountdownHero(
            hero,
            modifier = Modifier.staggerIn(0),
            ringHeight = ringHeight(),
            onLongPress = { onDemo(clock() + 75_000) },
            onClick = { if (hero.demo) onDemo(null) },
        )
        status is SchoolStatus.DayOver -> FreeCard(tt, status, now)
        else -> EmptyCard(onImport, onEdit)
    }

    val slots = when (status) {
        is SchoolStatus.InLesson -> status.today
        is SchoolStatus.Break -> status.today
        is SchoolStatus.DayOver -> status.nextDay
        SchoolStatus.Empty -> emptyList()
    }
    if (slots.isNotEmpty()) {
        Spacer(Modifier.height(20.dp))
        // The header already names today; only another day needs a heading of its own.
        if (status is SchoolStatus.DayOver && status.nextDate != null) {
            val phrase = ScheduleEngine.dayPhrase(status.nextDate, today)
            val weekday = ScheduleEngine.dayFull.getValue(status.nextDate.dayOfWeek)
            SectionLabel(
                (if (phrase == "завтра") "$phrase, $weekday" else phrase).replaceFirstChar { it.uppercase() },
                Modifier.padding(start = 4.dp),
            )
            Text(
                DayFacts.hours(slots), style = MaterialTheme.typography.bodyMedium, color = Ink.soft,
                modifier = Modifier.padding(start = 4.dp, top = 2.dp, bottom = 10.dp),
            )
        }
        Timeline(slots, status, now, homework, onLesson)
        Spacer(Modifier.height(8.dp))
        if (homework.isEmpty()) {
            Text(
                "Натисни на урок, щоб записати домашнє завдання.",
                style = MaterialTheme.typography.bodyMedium, color = Ink.soft, modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
            )
        }
        val day = (status as? SchoolStatus.DayOver)?.nextDate ?: today
        TextAction(
            if (tt.isShort(day)) "Змінити скорочений день" else if (day == today) "Сьогодні скорочені уроки?" else "Скорочені уроки чи вихідний?",
            onClick = { onDay(day) },
        )
    } else if (status is SchoolStatus.DayOver) {
        TextAction("Змінити вихідні", onClick = { onDay(today) })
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
        Spacer(Modifier.height(16.dp))
        HintCard(
            title = "Таймер на головному екрані",
            text = "Додай віджет і дивись, скільки до дзвінка, не відкриваючи застосунок.",
            button = "Додати",
            onClick = { SchoolWidgetProvider.requestPin(context) },
        )
    }
    // Without this Android may postpone the bell-time alarms: the widget keeps showing the old card
    // (with a negative timer) until the app is opened again, and reminders come late.
    if ((widgets > 0 || remindersOn) && needsBackground) {
        Spacer(Modifier.height(16.dp))
        HintCard(
            title = if (widgets > 0) "Щоб віджет не відставав" else "Щоб нагадування не запізнювались",
            text = "Дозволь «Перерві» працювати у фоні без обмежень батареї, і все спрацьовуватиме точно на дзвінок.",
            button = "Дозволити",
            onClick = { SchoolWidgetProvider.requestBackgroundAccess(context) },
        )
    }
}

/** A suggestion with one action. The action is accent text: a hint must not outshout the timer. */
@Composable
internal fun HintCard(title: String, text: String, button: String, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(Corner.card)
            .background(Ink.card)
            .padding(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 2.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(2.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = Ink.soft)
        TextAction(button, onClick, Modifier.offset(x = (-6).dp))
    }
}

/** No lessons right now: how long the freedom lasts and what it ends with. The owl is off duty too. */
@Composable
private fun FreeCard(tt: Timetable, status: SchoolStatus.DayOver, now: LocalDateTime) {
    val duo = Palette.lime
    val on = duo.onColor
    val first = status.nextDay.firstOrNull()
    Box(
        Modifier
            .staggerIn(0)
            .fillMaxWidth()
            .clip(Corner.hero)
            .background(Brush.verticalGradient(listOf(duo.top, duo.bottom)))
            .semantics(mergeDescendants = true) { },
    ) {
        Owl(R.drawable.owl_no_lessons_img, Modifier.align(Alignment.BottomEnd).offset(x = 22.dp, y = 16.dp).size(160.dp))
        Column(Modifier.heightIn(min = 208.dp).padding(horizontal = 22.dp, vertical = 20.dp)) {
            Text(
                DayFacts.freeTitle(tt, status.today, now.toLocalDate()),
                style = MaterialTheme.typography.headlineLarge, color = on,
            )
            if (first != null) {
                Spacer(Modifier.height(18.dp))
                Text(
                    DayFacts.freeTime(now, first.start),
                    style = MaterialTheme.typography.headlineMedium.copy(fontFamily = Inter, fontWeight = FontWeight.Black), color = on,
                )
                Text("до першого уроку", style = MaterialTheme.typography.bodyMedium, color = on.copy(alpha = 0.8f))
                Spacer(Modifier.height(12.dp))
                Text(
                    ScheduleEngine.whenPhrase(first.start.toLocalDate(), now.toLocalDate()).replaceFirstChar { it.uppercase() } +
                        " о ${ScheduleEngine.hm(first.start)},\n${first.lesson.name}",
                    style = MaterialTheme.typography.titleSmall, color = on, modifier = Modifier.padding(end = 132.dp),
                )
            }
        }
    }
}

@Composable
private fun EmptyCard(onImport: () -> Unit, onEdit: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(Corner.hero).background(Ink.card).padding(horizontal = 22.dp, vertical = 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Розклад порожній", style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(6.dp))
                Text("Додай уроки, і тут зʼявиться таймер до дзвінка.", style = MaterialTheme.typography.bodyMedium, color = Ink.soft)
            }
            Owl(R.drawable.owl_lesson_15_img, Modifier.padding(start = 12.dp).size(width = 78.dp, height = 94.dp))
        }
        Spacer(Modifier.height(18.dp))
        PrimaryButton("Імпортувати з nz.ua", onClick = onImport, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
        SecondaryButton("Заповнити вручну", onClick = onEdit, modifier = Modifier.fillMaxWidth())
    }
}
