package ua.pererva.widget

import ua.pererva.R
import ua.pererva.data.SchoolStatus
import ua.pererva.data.ScheduleEngine
import ua.pererva.data.Slot
import ua.pererva.data.Timetable
import java.time.Duration
import java.time.LocalDateTime

/** The 6 designs of the widget (Figma "Phone widget" frames). */
enum class WidgetTheme(val background: Int) {
    BREAK(R.drawable.bg_break),             // "Перерва"
    NO_LESSONS(R.drawable.bg_no_lessons),   // "Немає уроків"
    LESSON_42(R.drawable.bg_lesson_42),     // > 30 min left
    LESSON_25(R.drawable.bg_lesson_25),     // 20–30 min left
    LESSON_15(R.drawable.bg_lesson_15),     // 10–20 min left
    LESSON_5(R.drawable.bg_lesson_5),       // < 10 min left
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
    ) : WidgetState()

    data class NoLessons(
        val title: String,
        val subtitle: String,
        val lessons: List<String>,
        override val nextChange: LocalDateTime,
    ) : WidgetState()
}

object WidgetStateCalculator {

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
                teacher = st.next.lesson.teacherShort,
                endsAt = st.endsAt,
                schedule = window(st.today, st.today.indexOf(st.next)),
                nextChange = st.endsAt,
            )
            is SchoolStatus.DayOver -> WidgetState.NoLessons(
                title = "Немає уроків",
                subtitle = st.nextDate?.let { "Розклад на " + ScheduleEngine.dayFull[it.dayOfWeek] } ?: "Наступний розклад",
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
