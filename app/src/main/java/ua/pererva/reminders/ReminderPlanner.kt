package ua.pererva.reminders

import org.json.JSONObject
import ua.pererva.data.Homework
import ua.pererva.data.HomeworkPlan
import ua.pererva.data.ScheduleEngine
import ua.pererva.data.Timetable
import ua.pererva.data.lessonsCount
import ua.pererva.data.tasksCount
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

/** Lead times in minutes; [homeworkAt] is a minute of the day. 0 switches that reminder off. */
data class ReminderSettings(
    val beforeEnd: Int = 0,
    val beforeStart: Int = 0,
    val beforeFirst: Int = 0,
    val homeworkAt: Int = 0,
) {
    val enabled: Boolean get() = beforeEnd > 0 || beforeStart > 0 || beforeFirst > 0 || homeworkAt > 0

    fun toJson(): JSONObject = JSONObject()
        .put("end", beforeEnd).put("start", beforeStart).put("first", beforeFirst).put("homework", homeworkAt)

    companion object {
        val END_CHOICES = listOf(0, 1, 3, 5, 10)
        val START_CHOICES = listOf(0, 1, 3, 5, 10)
        val FIRST_CHOICES = listOf(0, 15, 30, 60)
        val HOMEWORK_CHOICES = listOf(0, 17 * 60, 19 * 60, 21 * 60)

        /** Unknown values (a hand-edited backup) fall back to "off". */
        fun fromJson(o: JSONObject) = ReminderSettings(
            beforeEnd = o.optInt("end").takeIf { it in END_CHOICES } ?: 0,
            beforeStart = o.optInt("start").takeIf { it in START_CHOICES } ?: 0,
            beforeFirst = o.optInt("first").takeIf { it in FIRST_CHOICES } ?: 0,
            homeworkAt = o.optInt("homework").takeIf { it in HOMEWORK_CHOICES } ?: 0,
        )
    }
}

enum class ReminderKind { LESSON_END, LESSON_START, DAY_START, HOMEWORK }

/** A notification to show at [at]. It is useless after [until] (the bell itself). */
data class Reminder(val kind: ReminderKind, val at: LocalDateTime, val until: LocalDateTime, val title: String, val text: String)

/** Works out what to remind about and when. No Android here, so all of it is unit-tested. */
object ReminderPlanner {
    private const val LOOK_AHEAD_DAYS = 200L

    /** All reminders of [date], in order. */
    fun forDay(tt: Timetable, homework: List<Homework>, s: ReminderSettings, date: LocalDate): List<Reminder> {
        val slots = ScheduleEngine.slotsFor(tt, date)
        val out = mutableListOf<Reminder>()
        fun minutes(from: LocalDateTime, to: LocalDateTime) = Duration.between(from, to).toMinutes()

        if (s.beforeFirst > 0) slots.firstOrNull()?.let { first ->
            out += Reminder(
                ReminderKind.DAY_START, first.start.minusMinutes(s.beforeFirst.toLong()), first.start,
                "Перший урок о ${ScheduleEngine.hm(first.start)}",
                sentence(first.lesson.name, first.lesson.room) + " Сьогодні ${lessonsCount(slots.size)}, до ${ScheduleEngine.hm(slots.last().end)}.",
            )
        }
        slots.forEachIndexed { i, slot ->
            if (s.beforeStart > 0) {
                // On a break shorter than the lead time, wait for the previous lesson to end.
                val at = maxOf(slot.start.minusMinutes(s.beforeStart.toLong()), slots.getOrNull(i - 1)?.end ?: LocalDateTime.MIN)
                if (at.isBefore(slot.start)) {
                    val open = HomeworkPlan.openOn(homework, date).any { it.subject == slot.lesson.name }
                    out += Reminder(
                        ReminderKind.LESSON_START, at, slot.start,
                        "За ${minutes(at, slot.start)} хв ${slot.lesson.name}",
                        sentence("Початок о ${ScheduleEngine.hm(slot.start)}", slot.lesson.room) + if (open) " Завдання ще не зроблене." else "",
                    )
                }
            }
            if (s.beforeEnd > 0) {
                val at = slot.end.minusMinutes(s.beforeEnd.toLong())
                if (at.isAfter(slot.start)) {
                    val next = slots.getOrNull(i + 1)
                    out += Reminder(
                        ReminderKind.LESSON_END, at, slot.end,
                        "${s.beforeEnd} хв до дзвінка",
                        "${slot.lesson.name} до ${ScheduleEngine.hm(slot.end)}. " +
                            (next?.let { sentence("Далі ${it.lesson.name}", it.lesson.room) } ?: "Це останній урок."),
                    )
                }
            }
        }
        if (s.homeworkAt > 0) {
            val open = HomeworkPlan.openOn(homework, date.plusDays(1))
            if (open.isNotEmpty()) out += Reminder(
                ReminderKind.HOMEWORK, date.atStartOfDay().plusMinutes(s.homeworkAt.toLong()), date.plusDays(1).atStartOfDay(),
                "На завтра ${tasksCount(open.size)}",
                open.joinToString("\n") { if (it.text.isBlank()) it.subject else "${it.subject}: ${it.text}" },
            )
        }
        return out.sortedBy { it.at }
    }

    /** The first reminder strictly after [after], or null if there is nothing to wait for. */
    fun next(tt: Timetable, homework: List<Homework>, s: ReminderSettings, after: LocalDateTime): Reminder? {
        if (!s.enabled) return null
        val from = after.toLocalDate()
        return (0..LOOK_AHEAD_DAYS).asSequence()
            .flatMap { forDay(tt, homework, s, from.plusDays(it)).asSequence() }
            .firstOrNull { it.at.isAfter(after) }
    }

    /**
     * Reminders that came due in ([since], [now]] and still make sense. A late alarm (Doze, a phone that
     * was off) skips every bell that has already rung.
     */
    fun due(tt: Timetable, homework: List<Homework>, s: ReminderSettings, since: LocalDateTime, now: LocalDateTime): List<Reminder> {
        if (!s.enabled || !since.isBefore(now)) return emptyList()
        return forDay(tt, homework, s, now.toLocalDate()).filter { it.at.isAfter(since) && !it.at.isAfter(now) && it.until.isAfter(now) }
    }

    /** «за 5 хв до кінця уроку» — the menu line. */
    fun summary(s: ReminderSettings): String = listOfNotNull(
        "за ${s.beforeEnd} хв до кінця уроку".takeIf { s.beforeEnd > 0 },
        "за ${s.beforeStart} хв до початку".takeIf { s.beforeStart > 0 },
        "за ${s.beforeFirst} хв до першого уроку".takeIf { s.beforeFirst > 0 },
        "про завдання о ${s.homeworkAt / 60}:00".takeIf { s.homeworkAt > 0 },
    ).joinToString(", ").replaceFirstChar { it.uppercase() }.ifEmpty { "Вимкнено" }

    private fun sentence(main: String, room: String) = if (room.isBlank()) "$main." else "$main, $room."
}
