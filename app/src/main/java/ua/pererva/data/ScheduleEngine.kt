package ua.pererva.data

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

/** A lesson placed on a concrete date. */
data class Slot(
    val number: Int,
    val lesson: Lesson,
    val start: LocalDateTime,
    val end: LocalDateTime,
)

/** What is happening at school right now. Shared by the app and the widget. */
sealed interface SchoolStatus {
    /** A lesson is running. */
    data class InLesson(val slot: Slot, val next: Slot?, val today: List<Slot>) : SchoolStatus {
        val endsAt get() = slot.end
        val startedAt get() = slot.start
    }

    /** Waiting for [next] (a break, or the morning before the first lesson when [prev] is null). */
    data class Break(val prev: Slot?, val next: Slot, val today: List<Slot>) : SchoolStatus {
        val endsAt get() = next.start
        /** Break start, or — before school — an hour before the first bell (for the progress ring). */
        val startedAt: LocalDateTime get() = prev?.end ?: maxOf(next.start.minusHours(1), next.start.toLocalDate().atStartOfDay())
    }

    /** School is over for today (or it's a day off). */
    data class DayOver(val today: List<Slot>, val nextDate: LocalDate?, val nextDay: List<Slot>) : SchoolStatus

    /** Nothing has been filled in yet. */
    data object Empty : SchoolStatus
}

object ScheduleEngine {

    fun slotsFor(tt: Timetable, date: LocalDate): List<Slot> =
        tt.lessonsOn(date.dayOfWeek).mapIndexedNotNull { i, lesson ->
            val bell = tt.bells.getOrNull(i)
            if (lesson == null || bell == null || !bell.end.isAfter(bell.start)) null
            else Slot(i + 1, lesson, date.atTime(bell.start), date.atTime(bell.end))
        }

    fun status(tt: Timetable, now: LocalDateTime): SchoolStatus {
        if (tt.lessonCount == 0 || tt.bells.isEmpty()) return SchoolStatus.Empty
        val today = slotsFor(tt, now.toLocalDate())

        today.forEachIndexed { i, s ->
            if (!now.isBefore(s.start) && now.isBefore(s.end)) {
                return SchoolStatus.InLesson(s, today.getOrNull(i + 1), today)
            }
        }
        today.forEachIndexed { i, s ->
            if (now.isBefore(s.start)) return SchoolStatus.Break(today.getOrNull(i - 1), s, today)
        }
        val date = now.toLocalDate()
        for (d in 1L..7L) {
            val next = slotsFor(tt, date.plusDays(d))
            if (next.isNotEmpty()) return SchoolStatus.DayOver(today, date.plusDays(d), next)
        }
        return SchoolStatus.DayOver(today, null, emptyList())
    }

    /** The next moment the status can change (used by the widget to schedule a redraw). */
    fun nextChange(status: SchoolStatus, now: LocalDateTime): LocalDateTime = when (status) {
        is SchoolStatus.InLesson -> status.endsAt
        is SchoolStatus.Break -> status.endsAt
        else -> now.toLocalDate().plusDays(1).atStartOfDay().plusMinutes(1)
    }

    fun remaining(now: LocalDateTime, until: LocalDateTime): Duration =
        Duration.between(now, until).let { if (it.isNegative) Duration.ZERO else it }

    val dayShort = mapOf(
        DayOfWeek.MONDAY to "Пн", DayOfWeek.TUESDAY to "Вт", DayOfWeek.WEDNESDAY to "Ср",
        DayOfWeek.THURSDAY to "Чт", DayOfWeek.FRIDAY to "Пт", DayOfWeek.SATURDAY to "Сб", DayOfWeek.SUNDAY to "Нд",
    )
    val dayFull = mapOf(
        DayOfWeek.MONDAY to "понеділок", DayOfWeek.TUESDAY to "вівторок", DayOfWeek.WEDNESDAY to "середа",
        DayOfWeek.THURSDAY to "четвер", DayOfWeek.FRIDAY to "пʼятниця", DayOfWeek.SATURDAY to "субота", DayOfWeek.SUNDAY to "неділя",
    )
    private val monthsGen = listOf(
        "січня", "лютого", "березня", "квітня", "травня", "червня",
        "липня", "серпня", "вересня", "жовтня", "листопада", "грудня",
    )

    fun formatDate(d: LocalDate) = "${dayFull[d.dayOfWeek]}, ${d.dayOfMonth} ${monthsGen[d.monthValue - 1]}"
    fun hm(t: java.time.LocalTime) = "%d:%02d".format(t.hour, t.minute)
    fun hm(t: LocalDateTime) = hm(t.toLocalTime())
}
