package ua.pererva.reminders

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ua.pererva.data.DaysOff
import ua.pererva.data.Homework
import ua.pererva.data.HomeworkPlan
import ua.pererva.data.Lesson
import ua.pererva.data.Timetable
import java.time.DayOfWeek
import java.time.LocalDate

class ReminderPlannerTest {
    private val wed: LocalDate = LocalDate.of(2026, 9, 16)
    private val tt = Timetable(
        bells = Timetable.DEFAULT_BELLS,   // 8:15–9:00, 9:10–9:55, 10:25–11:10 …
        days = (1..5).associate { DayOfWeek.of(it) to listOf(Lesson("Алгебра"), Lesson("Фізика", room = "каб. 12")) },
    )

    @Test fun endOfLesson() {
        val day = ReminderPlanner.forDay(tt, emptyList(), ReminderSettings(beforeEnd = 5), wed)
        assertEquals(listOf(wed.atTime(8, 55), wed.atTime(9, 50)), day.map { it.at })
        assertEquals("5 хв до дзвінка", day[0].title)
        assertEquals("Алгебра до 9:00. Далі Фізика, каб. 12.", day[0].text)
        assertEquals("Фізика до 9:55. Це останній урок.", day[1].text)
        assertEquals(wed.atTime(9, 0), day[0].until)
    }

    @Test fun startOfLessonNeverInterruptsThePreviousOne() {
        val day = ReminderPlanner.forDay(tt, emptyList(), ReminderSettings(beforeStart = 10), wed)
        assertEquals(listOf(wed.atTime(8, 5), wed.atTime(9, 0)), day.map { it.at })
        // A five-minute break with a ten-minute lead: the reminder waits for the bell and says the real time.
        val tight = tt.copy(days = mapOf(DayOfWeek.WEDNESDAY to List(6) { Lesson("Урок") }))
        val last = ReminderPlanner.forDay(tight, emptyList(), ReminderSettings(beforeStart = 10), wed).last()
        assertEquals(wed.atTime(13, 0), last.at)
        assertEquals("За 5 хв Урок", last.title)
    }

    @Test fun morningReminder() {
        val r = ReminderPlanner.forDay(tt, emptyList(), ReminderSettings(beforeFirst = 30), wed).single()
        assertEquals(wed.atTime(7, 45), r.at)
        assertEquals("Перший урок о 8:15", r.title)
        assertEquals("Алгебра. Сьогодні 2 уроки, до 9:55.", r.text)
    }

    @Test fun homeworkIsRemindedTheEveningBefore() {
        val s = ReminderSettings(homeworkAt = 19 * 60)
        val hw = listOf(
            Homework(1, "Алгебра", wed.plusDays(1), "№ 345"),
            Homework(2, "Фізика", wed.plusDays(1), "§ 12", done = true),
            Homework(3, "Хімія", wed.plusDays(2), "§ 3"),
        )
        val r = ReminderPlanner.forDay(tt, hw, s, wed).single()
        assertEquals(wed.atTime(19, 0), r.at)
        assertEquals("На завтра 1 завдання", r.title)
        assertEquals("Алгебра: № 345", r.text)
        assertTrue(ReminderPlanner.forDay(tt, hw.map { it.copy(done = true) }, s, wed).isEmpty())
    }

    @Test fun nextSkipsWeekendsAndHolidays() {
        val s = ReminderSettings(beforeEnd = 5)
        val fri = wed.plusDays(2)
        assertEquals(fri.plusDays(3).atTime(8, 55), ReminderPlanner.next(tt, emptyList(), s, fri.atTime(12, 0))!!.at)
        val off = tt.withDaysOff(DaysOff(fri.plusDays(3), fri.plusDays(10)))
        assertEquals(fri.plusDays(11).atTime(8, 55), ReminderPlanner.next(off, emptyList(), s, fri.atTime(12, 0))!!.at)
        // "Strictly after": the one that has just fired isn't armed again.
        assertEquals(wed.atTime(9, 50), ReminderPlanner.next(tt, emptyList(), s, wed.atTime(8, 55))!!.at)
        assertNull(ReminderPlanner.next(tt, emptyList(), ReminderSettings(), wed.atTime(8, 0)))
        assertNull(ReminderPlanner.next(Timetable.EMPTY, emptyList(), s, wed.atTime(8, 0)))
    }

    @Test fun lateAlarmsSkipBellsThatHaveRung() {
        val s = ReminderSettings(beforeEnd = 5)
        fun due(since: Int, h: Int, m: Int) = ReminderPlanner.due(tt, emptyList(), s, wed.atTime(since, 0), wed.atTime(h, m)).map { it.at }
        assertEquals(listOf(wed.atTime(8, 55)), due(8, 8, 55))
        assertEquals(listOf(wed.atTime(8, 55)), due(8, 8, 58))
        assertTrue(due(8, 9, 5).isEmpty())
        assertEquals(listOf(wed.atTime(9, 50)), due(8, 9, 52))
    }

    @Test fun lessonDatesOfASubject() {
        val only = Timetable(Timetable.DEFAULT_BELLS, mapOf(DayOfWeek.MONDAY to listOf(Lesson("Хімія")), DayOfWeek.THURSDAY to listOf(null, Lesson("Хімія"))))
        assertEquals(
            listOf(wed.plusDays(1), wed.plusDays(5), wed.plusDays(8)),
            HomeworkPlan.lessonDates(only, "Хімія", wed, 3),
        )
        assertEquals(listOf(wed.plusDays(5)), HomeworkPlan.lessonDates(only.withDaysOff(DaysOff(wed.plusDays(1))), "Хімія", wed, 1))
        assertTrue(HomeworkPlan.lessonDates(only, "Музика", wed, 3).isEmpty())
    }

    @Test fun summaryLine() {
        assertEquals("Вимкнено", ReminderPlanner.summary(ReminderSettings()))
        assertEquals("За 5 хв до кінця уроку, про завдання о 19:00", ReminderPlanner.summary(ReminderSettings(beforeEnd = 5, homeworkAt = 19 * 60)))
    }
}
