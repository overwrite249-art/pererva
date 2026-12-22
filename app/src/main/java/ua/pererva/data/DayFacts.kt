package ua.pererva.data

import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

/** One-line answers about a day, for the header and the "no lessons" card. */
object DayFacts {

    /** «ще 4 уроки, додому о 14:40» — what is left of today. Null when there's nothing to say. */
    fun today(tt: Timetable, status: SchoolStatus, now: LocalDateTime): String? {
        val date = now.toLocalDate()
        val fact = when (status) {
            is SchoolStatus.InLesson -> {
                val left = status.today.size - 1 - status.today.indexOf(status.slot)
                (if (left == 0) "останній урок" else "ще ${lessonsCount(left)}") + ", додому о ${ScheduleEngine.hm(status.today.last().end)}"
            }
            is SchoolStatus.Break -> {
                val left = status.today.size - status.today.indexOf(status.next)
                (if (status.prev == null) lessonsCount(left) else "ще ${lessonsCount(left)}") +
                    ", додому о ${ScheduleEngine.hm(status.today.last().end)}"
            }
            is SchoolStatus.DayOver -> when {
                status.today.isNotEmpty() -> "уроки закінчились"
                else -> tt.offOn(date)?.let { offLabel(it) } ?: "без уроків"
            }
            SchoolStatus.Empty -> null
        }
        return if (tt.isShort(date) && fact != null && status !is SchoolStatus.DayOver) "$fact, скорочені уроки" else fact
    }

    /** «канікули до 11 січня» for a longer stretch, «без уроків» for a single day. */
    fun offLabel(off: DaysOff): String = if (off.length > 2) "канікули до ${ScheduleEngine.dayMonth(off.to)}" else "без уроків"

    /** Hours of one school day: «7 уроків, 8:15–14:40». */
    fun hours(slots: List<Slot>): String =
        if (slots.isEmpty()) "без уроків"
        else "${lessonsCount(slots.size)}, ${ScheduleEngine.hm(slots.first().start)}–${ScheduleEngine.hm(slots.last().end)}"

    /** How long the free time lasts, split into the big figure and what it counts to. */
    fun freeTime(now: LocalDateTime, next: LocalDateTime): String {
        val left = Duration.between(now, next)
        val days = Duration.between(now.toLocalDate().atStartOfDay(), next.toLocalDate().atStartOfDay()).toDays().toInt()
        return if (left.toHours() >= 48) daysCount(days) else hoursMinutes((left.seconds + 59) / 60)
    }

    /** «Уроки закінчились», «Вихідний», «Канікули». */
    fun freeTitle(tt: Timetable, today: List<Slot>, date: LocalDate): String {
        val off = tt.offOn(date)
        return when {
            today.isNotEmpty() -> "Уроки закінчились"
            off != null && off.length > 2 -> "Канікули"
            off != null || date.dayOfWeek.value < 6 -> "Сьогодні без уроків"
            else -> "Вихідний"
        }
    }
}
