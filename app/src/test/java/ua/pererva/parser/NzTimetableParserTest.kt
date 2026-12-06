package ua.pererva.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalTime

/**
 * Runs the parser on the words of a real nz.ua export (teacher names anonymised).
 * The fixture was made with pdfplumber; see README → "Parser test fixture".
 */
class NzTimetableParserTest {

    private fun fixture(): Pair<List<NzTimetableParser.Word>, List<Float>> {
        val words = mutableListOf<NzTimetableParser.Word>()
        val rules = mutableListOf<Float>()
        javaClass.classLoader!!.getResourceAsStream("nz_sample_words.tsv")!!.bufferedReader().forEachLine { line ->
            val p = line.split('\t')
            if (p.size < 2) return@forEachLine
            if (p[0] == "#RULE") rules += p[1].toFloat()
            else words += NzTimetableParser.Word(p[0], p[1].toFloat(), p[2].toFloat(), p[3].toFloat(), p[4].toFloat())
        }
        return words to rules
    }

    private fun check(result: NzTimetableParser.Result) {
        val tt = result.timetable
        assertEquals("9 клас", tt.className)
        assertEquals(9, tt.bells.size)
        assertEquals(LocalTime.of(8, 15), tt.bells[0].start)
        assertEquals(LocalTime.of(9, 0), tt.bells[0].end)
        assertEquals(LocalTime.of(10, 25), tt.bells[2].start)
        assertEquals(LocalTime.of(16, 20), tt.bells[8].end)
        assertEquals(5, tt.schoolDays)
        assertEquals(35, tt.lessonCount)

        val mon = tt.lessonsOn(DayOfWeek.MONDAY)
        assertEquals(listOf("Географія", "Зарубіжна література", "Українська мова", "Українська література",
            "Історія України", "Громадянська освіта", "Фізична культура"), mon.map { it?.name })
        assertEquals("Коваль Марія Михайлівна", mon[0]!!.teacher)
        assertEquals("1 клас", mon[0]!!.room)
        assertEquals("", mon[6]!!.note)   // «(заміна)» is week-specific, not kept
        assertEquals("Фізична культура", mon[6]!!.name)
        assertEquals("спортивна кімната", mon[6]!!.room)

        val tue = tt.lessonsOn(DayOfWeek.TUESDAY)
        assertEquals("Мистецтво: образотворче мистецтво", tue[3]!!.name)
        assertEquals("Лисенко Ярослава Михайлівна", tue[3]!!.teacher)
        assertEquals("Підприємництво і фінансова грамотність", tue[6]!!.name)
        assertEquals("кабінет інформатики", tue[4]!!.room)

        val wed = tt.lessonsOn(DayOfWeek.WEDNESDAY)
        assertEquals("Фізична культура", wed[0]!!.name)
        assertEquals("Бойко Ганна Іванівна", wed[0]!!.teacher)
        assertEquals("Здоров'я, безпека та добробут", wed[4]!!.name)
        assertEquals("Савчук Наталія Михайлівна", wed[4]!!.teacher)

        assertEquals("Інформатика", tt.lessonsOn(DayOfWeek.FRIDAY)[6]!!.name)
        assertTrue(tt.lessonsOn(DayOfWeek.SATURDAY).isEmpty())
    }

    @Test fun parsesWithTableBorders() {
        val (words, rules) = fixture()
        check(NzTimetableParser.parse(words, rules))
    }

    @Test fun parsesWithoutTableBorders() {
        val (words, _) = fixture()
        check(NzTimetableParser.parse(words, emptyList()))
    }

    @Test fun teacherShortName() {
        assertEquals("Надія Богданівна", ua.pererva.data.Lesson("Фізика", "Тістечок Надія Богданівна").teacherShort)
    }
}
