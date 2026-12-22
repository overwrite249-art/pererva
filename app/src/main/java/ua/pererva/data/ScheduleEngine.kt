package ua.pererva.data

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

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

    /** How far ahead to look for the next school day: long enough to see past the summer holidays. */
    private const val LOOK_AHEAD_DAYS = 200L

    /** Lessons on [date], with that day's bells. Empty on days off. */
    fun slotsFor(tt: Timetable, date: LocalDate): List<Slot> {
        if (tt.offOn(date) != null) return emptyList()
        val bells = tt.bellsOn(date)
        return tt.lessonsOn(date.dayOfWeek).mapIndexedNotNull { i, lesson ->
            val bell = bells.getOrNull(i)
            if (lesson == null || bell == null || !bell.end.isAfter(bell.start)) null
            else Slot(i + 1, lesson, date.atTime(bell.start), date.atTime(bell.end))
        }
    }

    /** The first date after [date] that has lessons. */
    fun nextSchoolDay(tt: Timetable, date: LocalDate): LocalDate? {
        if (tt.lessonCount == 0) return null
        return (1..LOOK_AHEAD_DAYS).asSequence().map { date.plusDays(it) }.firstOrNull { slotsFor(tt, it).isNotEmpty() }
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
        val next = nextSchoolDay(tt, now.toLocalDate())
        return SchoolStatus.DayOver(today, next, next?.let { slotsFor(tt, it) }.orEmpty())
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
    /** «на середу», «у пʼятницю». */
    val dayAcc = mapOf(
        DayOfWeek.MONDAY to "понеділок", DayOfWeek.TUESDAY to "вівторок", DayOfWeek.WEDNESDAY to "середу",
        DayOfWeek.THURSDAY to "четвер", DayOfWeek.FRIDAY to "пʼятницю", DayOfWeek.SATURDAY to "суботу", DayOfWeek.SUNDAY to "неділю",
    )
    private val monthsGen = listOf(
        "січня", "лютого", "березня", "квітня", "травня", "червня",
        "липня", "серпня", "вересня", "жовтня", "листопада", "грудня",
    )

    /** «21 грудня» */
    fun dayMonth(d: LocalDate) = "${d.dayOfMonth} ${monthsGen[d.monthValue - 1]}"

    /** «21–25 грудня», «28 грудня – 1 січня» */
    fun dateRange(from: LocalDate, to: LocalDate) = when {
        from == to -> dayMonth(from)
        from.month == to.month && from.year == to.year -> "${from.dayOfMonth}–${dayMonth(to)}"
        else -> "${dayMonth(from)} – ${dayMonth(to)}"
    }

    /** A day as people say it: «сьогодні», «завтра», «четвер», and with the date once it's a week or more away. */
    fun dayPhrase(date: LocalDate, today: LocalDate): String = when (ChronoUnit.DAYS.between(today, date)) {
        0L -> "сьогодні"
        1L -> "завтра"
        in 2L..6L -> dayFull.getValue(date.dayOfWeek)
        else -> formatDate(date)
    }

    /** Answers «коли?»: «завтра», «у четвер», «12 січня». */
    fun whenPhrase(date: LocalDate, today: LocalDate): String = when (ChronoUnit.DAYS.between(today, date)) {
        0L -> "сьогодні"
        1L -> "завтра"
        in 2L..6L -> "у " + dayAcc.getValue(date.dayOfWeek)
        else -> dayMonth(date)
    }

    fun formatDate(d: LocalDate) = "${dayFull[d.dayOfWeek]}, ${d.dayOfMonth} ${monthsGen[d.monthValue - 1]}"
    fun hm(t: java.time.LocalTime) = "%d:%02d".format(t.hour, t.minute)
    fun hm(t: LocalDateTime) = hm(t.toLocalTime())
}
