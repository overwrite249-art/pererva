package ua.pererva.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import ua.pererva.reminders.ReminderSettings
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

/** What is on disk: timetables saved by older versions must keep loading. (Robolectric only for the real org.json.) */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StorageTest {
    /** Exactly what 2.3.0 writes to SharedPreferences. */
    private val v230 = """{"v":1,"source":"NZ_UA","className":"9 клас","bells":[["08:15","09:00"],["09:10","09:55"]],""" +
        """"days":{"MONDAY":[{"n":"Географія","t":"Коваль Марія Михайлівна","r":"1 клас","x":"заміна"},null],"TUESDAY":[null,{"n":"Фізика","t":"","r":"","x":""}]}}"""

    private val full = Timetable.fromJson(v230)
        .withDaysOff(DaysOff(LocalDate.of(2026, 12, 25), LocalDate.of(2027, 1, 10)))
        .withShortDay(LocalDate.of(2026, 12, 24), Timetable.shortBells(Timetable.DEFAULT_BELLS.take(2), LocalTime.of(8, 15), 30, 5))

    @Test fun timetableFrom230Loads() {
        val tt = Timetable.fromJson(v230)
        assertEquals("9 клас", tt.className)
        assertEquals(Timetable.Source.NZ_UA, tt.source)
        assertEquals(2, tt.bells.size)
        assertEquals("Марія Михайлівна", tt.lessonsOn(DayOfWeek.MONDAY)[0]!!.teacherShort)
        assertEquals("Фізика", tt.lessonsOn(DayOfWeek.TUESDAY)[1]!!.name)
        assertTrue(tt.daysOff.isEmpty() && tt.shortDays.isEmpty())
    }

    /** Nothing new is written until a special day is used, so the file stays the same as before. */
    @Test fun plainTimetableIsSavedAsBefore() {
        val keys = JSONObject(Timetable.fromJson(v230).toJson()).keys().asSequence().toSet()
        assertEquals(setOf("v", "source", "className", "bells", "days"), keys)
    }

    @Test fun specialDaysSurviveSaving() {
        assertEquals(full, Timetable.fromJson(full.toJson()))
    }

    @Test fun brokenSpecialDaysDontLoseTheTimetable() {
        val o = JSONObject(full.toJson())
        o.getJSONArray("off").put("nonsense")
        o.getJSONObject("short").put("not-a-date", 5)
        assertEquals(full, Timetable.fromJson(o.toString()))
    }

    @Test fun homeworkSurvivesSavingAndSkipsBrokenEntries() {
        val hw = listOf(Homework(1, "Алгебра", LocalDate.of(2026, 9, 17), "№ 345"), Homework(2, "Фізика", LocalDate.of(2026, 9, 18), "§ 12", done = true))
        val arr = HomeworkPlan.toJson(hw)
        assertEquals(hw, HomeworkPlan.fromJson(arr))
        assertEquals(hw, HomeworkPlan.fromJson(arr.put("broken").put(JSONObject().put("id", 7))))
    }

    @Test fun homeworkEdits() {
        val a = Homework(1, "Алгебра", LocalDate.of(2026, 9, 18), "№ 1")
        val b = Homework(2, "Фізика", LocalDate.of(2026, 9, 17), "§ 1")
        val all = HomeworkPlan.put(HomeworkPlan.put(emptyList(), a), b)
        assertEquals(listOf(b, a), all)
        assertEquals("№ 2", HomeworkPlan.put(all, a.copy(text = "№ 2")).last().text)
        assertTrue(HomeworkPlan.toggle(all, 2).first().done)
        assertEquals(listOf(b), HomeworkPlan.remove(all, 1))
        assertEquals(listOf(a), HomeworkPlan.tidy(all, LocalDate.of(2026, 10, 18)))
    }

    @Test fun backupRoundTrip() {
        val c = Backup.Content(
            full, listOf(Homework(3, "Хімія", LocalDate.of(2026, 9, 21), "§ 3, усно")),
            ReminderSettings(beforeEnd = 5, beforeStart = 3, beforeFirst = 30, homeworkAt = 19 * 60),
        )
        assertEquals(c, Backup.read(Backup.write(c)))
        assertEquals("pererva-9-клас.json", Backup.fileName(full))
    }

    @Test fun foreignFilesAreRefusedWithAReason() {
        listOf("", "hello", "{}", "[1,2]", v230).forEach { text ->
            assertTrue(assertThrows(Backup.BadFile::class.java) { Backup.read(text) }.message!!.startsWith("Це не копія"))
        }
        val newer = """{"pererva":99,"timetable":$v230}"""
        assertTrue(assertThrows(Backup.BadFile::class.java) { Backup.read(newer) }.message!!.contains("новіша"))
        assertThrows(Backup.BadFile::class.java) { Backup.read("""{"pererva":1,"timetable":{"bells":"?"}}""") }
    }

    @Test fun unknownReminderValuesFallBackToOff() {
        assertFalse(ReminderSettings.fromJson(JSONObject("""{"end":7,"start":-1,"first":"x","homework":61}""")).enabled)
    }

    @Test fun weekAsText() {
        assertEquals(
            "Розклад уроків, 9 клас\n\nПонеділок\n1. 8:15 Географія (1 клас)\n\nВівторок\n2. 9:10 Фізика",
            Backup.asText(Timetable.fromJson(v230)),
        )
    }
}
