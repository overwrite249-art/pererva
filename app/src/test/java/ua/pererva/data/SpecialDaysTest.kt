package ua.pererva.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ua.pererva.widget.WidgetState
import ua.pererva.widget.WidgetStateCalculator
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

/** Holidays, free days and shortened days, and that everything built on ScheduleEngine follows them. */
class SpecialDaysTest {
    private val wed: LocalDate = LocalDate.of(2026, 9, 16)
    private val thu = wed.plusDays(1)
    private val fri = wed.plusDays(2)

    private val week = Timetable(
        bells = Timetable.DEFAULT_BELLS,
        days = (1..5).associate { DayOfWeek.of(it) to listOf(Lesson("Алгебра"), Lesson("Фізика", room = "каб. 12"), null, Lesson("Хімія")) },
    )

    @Test fun dayOffHasNoLessons() {
        val tt = week.withDaysOff(DaysOff(wed))
        assertTrue(ScheduleEngine.slotsFor(tt, wed).isEmpty())
        assertEquals(3, ScheduleEngine.slotsFor(tt, thu).size)
        val st = ScheduleEngine.status(tt, wed.atTime(9, 0)) as SchoolStatus.DayOver
        assertTrue(st.today.isEmpty())
        assertEquals(thu, st.nextDate)
    }

    @Test fun nextSchoolDayIsFoundBeyondLongHolidays() {
        val tt = week.withDaysOff(DaysOff(LocalDate.of(2026, 5, 30), LocalDate.of(2026, 8, 31)))
        val st = ScheduleEngine.status(tt, LocalDate.of(2026, 6, 15).atTime(12, 0)) as SchoolStatus.DayOver
        assertEquals(LocalDate.of(2026, 9, 1), st.nextDate)
        assertEquals("канікули до 31 серпня", DayFacts.today(tt, st, LocalDate.of(2026, 6, 15).atTime(12, 0)))
    }

    @Test fun rangesThatTouchAreJoined() {
        val tt = week.withDaysOff(DaysOff(wed)).withDaysOff(DaysOff(fri)).withDaysOff(DaysOff(thu))
        assertEquals(listOf(DaysOff(wed, fri)), tt.daysOff)
    }

    @Test fun oneNormalDaySplitsTheHolidays() {
        val tt = week.withDaysOff(DaysOff(wed, fri)).withNormalDay(thu)
        assertEquals(listOf(DaysOff(wed), DaysOff(fri)), tt.daysOff)
        assertEquals(listOf(DaysOff(thu, fri)), week.withDaysOff(DaysOff(wed, fri)).withNormalDay(wed).daysOff)
        assertTrue(week.withDaysOff(DaysOff(wed)).withNormalDay(wed).daysOff.isEmpty())
    }

    @Test fun shortDayMovesOnlyThatDate() {
        val short = Timetable.shortBells(week.bells, LocalTime.of(8, 15), 30, 5)
        assertEquals(week.bells.size, short.size)
        assertEquals(LocalTime.of(8, 50), short[1].start)
        val tt = week.withShortDay(wed, short)
        assertEquals(wed.atTime(10, 30), ScheduleEngine.slotsFor(tt, wed).last().end)
        assertEquals(thu.atTime(12, 5), ScheduleEngine.slotsFor(tt, thu).last().end)
        // The widget counts to the short bell without knowing about special days.
        val w = WidgetStateCalculator.compute(tt, wed.atTime(8, 20)) as WidgetState.Countdown
        assertEquals(wed.atTime(8, 45), w.endsAt)
    }

    @Test fun shortBellsStopAtMidnight() {
        val late = Timetable.shortBells(week.bells, LocalTime.of(22, 30), 40, 5)
        assertEquals(listOf(Bell(LocalTime.of(22, 30), LocalTime.of(23, 10)), Bell(LocalTime.of(23, 15), LocalTime.of(23, 55))), late)
    }

    @Test fun daysOffAndShortDaysReplaceEachOther() {
        val short = Timetable.shortBells(week.bells, LocalTime.of(9, 0), 30, 10)
        assertNull(week.withDaysOff(DaysOff(wed)).withShortDay(wed, short).offOn(wed))
        assertTrue(week.withShortDay(wed, short).withDaysOff(DaysOff(wed, fri)).shortDays.isEmpty())
    }

    @Test fun importKeepsTheHolidays() {
        val old = week.withDaysOff(DaysOff(wed, fri))
        val new = Timetable(Timetable.DEFAULT_BELLS, mapOf(DayOfWeek.MONDAY to listOf(Lesson("Музика")))).keepingSpecialDaysOf(old)
        assertEquals(old.daysOff, new.daysOff)
        assertEquals(1, new.lessonCount)
    }

    @Test fun widgetNamesTheNextDayInTheRightCase() {
        val tue = wed.minusDays(1)
        val w = WidgetStateCalculator.compute(week, tue.atTime(18, 0)) as WidgetState.NoLessons
        assertEquals("Розклад на середу", w.subtitle)
        val far = WidgetStateCalculator.compute(week.withDaysOff(DaysOff(wed, wed.plusDays(20))), tue.atTime(18, 0)) as WidgetState.NoLessons
        assertEquals("Розклад на 7 жовтня", far.subtitle)
    }

    @Test fun headerFacts() {
        fun fact(h: Int, m: Int, tt: Timetable = week) = wed.atTime(h, m).let { DayFacts.today(tt, ScheduleEngine.status(tt, it), it) }
        assertEquals("3 уроки, додому о 12:05", fact(7, 30))
        assertEquals("ще 2 уроки, додому о 12:05", fact(8, 30))
        assertEquals("ще 1 урок, додому о 12:05", fact(10, 30))
        assertEquals("останній урок, додому о 12:05", fact(11, 30))
        assertEquals("уроки закінчились", fact(13, 0))
        assertEquals("без уроків", fact(9, 0, week.withDaysOff(DaysOff(wed))))
        assertEquals("14 год 15 хв", DayFacts.freeTime(wed.atTime(18, 0), thu.atTime(8, 15)))
        assertEquals("5 днів", DayFacts.freeTime(wed.atTime(18, 0), wed.plusDays(5).atTime(8, 15)))
    }

    @Test fun datesReadNaturally() {
        assertEquals("завтра", ScheduleEngine.dayPhrase(thu, wed))
        assertEquals("пʼятниця", ScheduleEngine.dayPhrase(fri, wed))
        assertEquals("у пʼятницю", ScheduleEngine.whenPhrase(fri, wed))
        assertEquals("середа, 23 вересня", ScheduleEngine.dayPhrase(wed.plusDays(7), wed))
        assertEquals("14–20 вересня", ScheduleEngine.dateRange(LocalDate.of(2026, 9, 14), LocalDate.of(2026, 9, 20)))
        assertEquals("28 грудня – 3 січня", ScheduleEngine.dateRange(LocalDate.of(2026, 12, 28), LocalDate.of(2027, 1, 3)))
    }

    @Test fun shortSubjects() {
        assertEquals("Укр. мова", ShortSubject.of("Українська мова"))
        assertEquals("Алгебра", ShortSubject.of("Алгебра"))
        assertEquals("Геогр.", ShortSubject.of("Географія"))
        assertEquals("Інформ.", ShortSubject.of("Інформатика"))
        assertEquals("Мистец.", ShortSubject.of("Мистецтво: образотворче мистецтво"))
    }
}
