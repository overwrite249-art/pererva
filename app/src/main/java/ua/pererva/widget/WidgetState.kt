package ua.pererva.widget

import ua.pererva.R
import ua.pererva.data.SchoolStatus
import ua.pererva.data.ScheduleEngine
import ua.pererva.data.Slot
import ua.pererva.data.Timetable
import ua.pererva.data.lessonsCount
import java.time.Duration
import java.time.LocalDateTime

/**
 * The 6 designs of the widget (Figma "Phone widget" frames).
 *
 * [owlCx] / [owlTop] = where the mascot's head is in that art, in Figma px (703×395 frame),
 * measured from the PNGs. The timer sits right on top of the owl's head (see WidgetRenderer).
 */
enum class WidgetTheme(
    val background: Int,
    val owlCx: Float,
    val owlTop: Float,
    /** Home-screen widget: its own layout (with this design's animated owl), the art without the owl, */
    val layout: Int,
    val widgetBg: Int,
    /** and the owl's box (left, top, right, bottom) in Figma px. From tools/gen_owl_frames.py. */
    val owlBox: FloatArray,
) {
    BREAK(R.drawable.bg_break, 420f, 192f, R.layout.widget_break, R.drawable.wbg_break,
        floatArrayOf(269.0f, 182.0f, 572.5f, 404.0f)),                       // "Перерва"
    NO_LESSONS(R.drawable.bg_no_lessons, 502f, 40f, R.layout.widget_no_lessons, R.drawable.wbg_no_lessons,
        floatArrayOf(296.0f, 10.0f, 690.0f, 398.0f)),                           // "Немає уроків"
    LESSON_42(R.drawable.bg_lesson_42, 445f, 149f, R.layout.widget_lesson_42, R.drawable.wbg_lesson_42,
        floatArrayOf(291.0f, 139.0f, 699.0f, 399.0f)),                     // > 30 min
    LESSON_25(R.drawable.bg_lesson_25, 490f, 195f, R.layout.widget_lesson_25, R.drawable.wbg_lesson_25,
        floatArrayOf(387.0f, 185.0f, 594.0f, 401.5f)),                     // 20–30 min
    LESSON_15(R.drawable.bg_lesson_15, 455f, 195f, R.layout.widget_lesson_15, R.drawable.wbg_lesson_15,
        floatArrayOf(350.5f, 185.0f, 527.0f, 398.5f)),                     // 10–20 min
    LESSON_5(R.drawable.bg_lesson_5, 430f, 197f, R.layout.widget_lesson_5, R.drawable.wbg_lesson_5,
        floatArrayOf(343.0f, 187.5f, 499.5f, 398.5f)),                     // < 10 min
}

data class ScheduleLine(val text: String, val current: Boolean)

sealed class WidgetState {
    /** When the widget must be redrawn next (design / text changes). */
    abstract val nextChange: LocalDateTime

    data class Countdown(
        val theme: WidgetTheme,
        val title: String,
        val next: String,
        val teacher: String,
        val endsAt: LocalDateTime,
        val schedule: List<ScheduleLine>,
        override val nextChange: LocalDateTime,
        /** Second line, flipped with [next] on the widget: "ще 3 уроки · до 14:40". */
        val next2: String = "",
    ) : WidgetState()

    data class NoLessons(
        val title: String,
        val subtitle: String,
        val lessons: List<String>,
        override val nextChange: LocalDateTime,
    ) : WidgetState()
}

object WidgetStateCalculator {

    /** "ще N уроків · до H:MM": [left] lessons still to come after the current one. */
    fun restOfDay(left: Int, home: LocalDateTime): String =
        if (left <= 0) "останній урок · до " + ScheduleEngine.hm(home)
        else "ще " + lessonsCount(left) + " · до " + ScheduleEngine.hm(home)

    fun themeFor(left: Duration): WidgetTheme = when {
        left.seconds > 30 * 60 -> WidgetTheme.LESSON_42
        left.seconds > 20 * 60 -> WidgetTheme.LESSON_25
        left.seconds > 10 * 60 -> WidgetTheme.LESSON_15
        else -> WidgetTheme.LESSON_5
    }

    private fun window(slots: List<Slot>, idx: Int, size: Int = 5): List<ScheduleLine> {
        val from = maxOf(0, minOf(idx - 2, slots.size - size))
        return slots.drop(from).take(size).mapIndexed { i, s ->
            ScheduleLine("${ScheduleEngine.hm(s.start)} - ${ScheduleEngine.hm(s.end)}", from + i == idx)
        }
    }

    fun compute(tt: Timetable, now: LocalDateTime): WidgetState {
        return when (val st = ScheduleEngine.status(tt, now)) {
            is SchoolStatus.InLesson -> {
                val end = st.endsAt
                val switches = listOf(30L, 20L, 10L).map { end.minusMinutes(it) }.filter { it.isAfter(now) }
                WidgetState.Countdown(
                    theme = themeFor(Duration.between(now, end)),
                    title = st.slot.lesson.name,
                    next = "наступний: " + (st.next?.lesson?.name ?: "додому"),
                    next2 = restOfDay(st.today.size - 1 - st.today.indexOf(st.slot), st.today.last().end),
                    teacher = st.slot.lesson.teacherShort,
                    endsAt = end,
                    schedule = window(st.today, st.today.indexOf(st.slot)),
                    nextChange = (switches + end).min(),
                )
            }
            is SchoolStatus.Break -> WidgetState.Countdown(
                theme = WidgetTheme.BREAK,
                title = if (st.prev == null) "До уроків" else "Перерва",
                next = "наступний: " + st.next.lesson.name,
                next2 = st.next.lesson.room.takeIf { it.isNotBlank() }?.let { "кабінет: " + it }
                    ?: restOfDay(st.today.size - 1 - st.today.indexOf(st.next), st.today.last().end),
                teacher = st.next.lesson.teacherShort,
                endsAt = st.endsAt,
                schedule = window(st.today, st.today.indexOf(st.next)),
                nextChange = st.endsAt,
            )
            is SchoolStatus.DayOver -> WidgetState.NoLessons(
                title = "Немає уроків",
                subtitle = st.nextDate?.let {
                    // «на середу»; after the holidays the weekday alone would be ambiguous.
                    val far = it.isAfter(now.toLocalDate().plusDays(6))
                    "Розклад на " + if (far) ScheduleEngine.dayMonth(it) else ScheduleEngine.dayAcc.getValue(it.dayOfWeek)
                } ?: "Наступний розклад",
                lessons = st.nextDay.map { "${it.number}.${it.lesson.name}" },
                nextChange = ScheduleEngine.nextChange(st, now),
            )
            SchoolStatus.Empty -> WidgetState.NoLessons(
                title = "Немає уроків",
                subtitle = "Відкрий застосунок і заповни розклад",
                lessons = emptyList(),
                nextChange = now.toLocalDate().plusDays(1).atStartOfDay(),
            )
        }
    }
}
