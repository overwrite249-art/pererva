package ua.pererva.parser

import ua.pererva.data.Bell
import ua.pererva.data.Lesson
import ua.pererva.data.Timetable
import java.time.DayOfWeek
import java.time.LocalTime
import kotlin.math.abs

/**
 * Turns the words of an nz.ua ("Нові знання") weekly timetable PDF into a [Timetable].
 *
 * The nz.ua export is a grid:
 *
 *     Урок   | 30 понеділок | 1 вівторок | …
 *     1.     | Географія    | Фізика     |
 *     08:15  | Кіт Марія …  | Тістечок … |
 *     09:00  | 1 клас[1]    | 9 клас[9]  |
 *
 * Every cell is "subject / (заміна) / teacher (may wrap) / room[id]".
 *
 * The weekly grid is the school's timetable for the whole year: the same lessons repeat every
 * week, so the dates in the header and one-off remarks such as «(заміна)» are not kept.
 *
 * This class is pure Kotlin (no Android APIs) so it can be unit-tested on the JVM;
 * [PdfImporter] feeds it the words and ruling lines it pulls out of the PDF.
 */
object NzTimetableParser {

    /** A word on the page. Coordinates are PDF points, origin at the top-left. */
    data class Word(val text: String, val x: Float, val x2: Float, val top: Float, val size: Float) {
        val centerY get() = top + size * 0.5f
        val centerX get() = (x + x2) / 2f
    }

    data class Result(val timetable: Timetable, val title: String)

    class ParseException(message: String) : Exception(message)

    private val dayStems = listOf(
        "понеділ" to DayOfWeek.MONDAY,
        "вівтор" to DayOfWeek.TUESDAY,
        "серед" to DayOfWeek.WEDNESDAY,
        "четвер" to DayOfWeek.THURSDAY,
        "ятниц" to DayOfWeek.FRIDAY,
        "субот" to DayOfWeek.SATURDAY,
        "неділ" to DayOfWeek.SUNDAY,
    )

    private val lessonNumber = Regex("""^(\d{1,2})\.?$""")
    private val clock = Regex("""^(\d{1,2})[:.](\d{2})$""")
    private val roomLine = Regex("""\[[^\]]*]\s*$""")
    private val noteLine = Regex("""^\(.*\)$""")

    fun dayOf(text: String): DayOfWeek? {
        val t = text.lowercase()
        return dayStems.firstOrNull { t.contains(it.first) }?.second
    }

    private class Column(val day: DayOfWeek, val left: Float, val right: Float)
    private class Row(val number: Int, val centerY: Float, val bell: Bell?, var top: Float = Float.NaN, var bottom: Float = Float.NaN)
    private class Line(val text: String, val y: Float, val size: Float)

    /**
     * @param words all words of one page
     * @param horizontalRules y positions (top-left origin) of horizontal table borders; may be empty
     */
    fun parse(words: List<Word>, horizontalRules: List<Float> = emptyList()): Result {
        if (words.isEmpty()) throw ParseException("PDF не містить тексту")

        // 1) Header line with the weekday names
        val dayWords = words.filter { dayOf(it.text) != null }
        val headerY = dayWords.groupBy { (it.top / 3f).toInt() }
            .maxByOrNull { it.value.size }?.value?.map { it.top }?.average()?.toFloat()
            ?: throw ParseException("Не знайшов днів тижня — це точно розклад з nz.ua?")
        val headerDays = dayWords.filter { abs(it.top - headerY) < 3f }.sortedBy { it.x }
        if (headerDays.size < 3) throw ParseException("Не знайшов днів тижня — це точно розклад з nz.ua?")

        // The header of a column is e.g. "30 понеділок": include the date number on the left.
        val headerLine = words.filter { abs(it.top - headerY) < 3f }.sortedBy { it.x }
        val centers = headerDays.map { dw ->
            val idx = headerLine.indexOf(dw)
            val prev = headerLine.getOrNull(idx - 1)
            val left = if (prev != null && prev.text.all { it.isDigit() } && dw.x - prev.x2 < dw.size * 2) prev.x else dw.x
            (left + dw.x2) / 2f
        }
        val columns = headerDays.mapIndexed { i, dw ->
            val spacing = when {
                i + 1 < centers.size -> centers[i + 1] - centers[i]
                else -> centers[i] - centers[i - 1]
            }
            val prevSpacing = if (i > 0) centers[i] - centers[i - 1] else spacing
            Column(dayOf(dw.text)!!, centers[i] - prevSpacing / 2f, centers[i] + spacing / 2f)
        }
        val firstLeft = columns.first().left

        // 2) Lesson numbers and bell times in the left-most column
        val body = words.filter { it.top > headerY + 2f }
        val labels = body.filter { it.x2 <= firstLeft + 2f }.sortedBy { it.top }
        val numbers = labels.mapNotNull { w -> lessonNumber.matchEntire(w.text)?.let { w to it.groupValues[1].toInt() } }
            .filter { it.second in 1..15 }
        if (numbers.isEmpty()) throw ParseException("Не знайшов номерів уроків")

        val rows = numbers.mapIndexed { i, (w, n) ->
            val until = numbers.getOrNull(i + 1)?.first?.top ?: Float.MAX_VALUE
            val times = labels.filter { it.top > w.top - 0.5f && it.top < until - 0.5f && clock.matches(it.text) }
            val parsed = times.mapNotNull { parseClock(it.text) }
            val bell = if (parsed.size >= 2 && parsed[1].isAfter(parsed[0])) Bell(parsed[0], parsed[1]) else null
            val group = listOf(w) + times.take(2)
            Row(n, group.map { it.centerY }.average().toFloat(), bell)
        }

        // 3) Vertical extent of every row: between table borders when we have them
        val rules = horizontalRules.sorted().fold(mutableListOf<Float>()) { acc, y ->
            if (acc.isEmpty() || y - acc.last() > 1f) acc.add(y); acc
        }
        if (rules.size >= 2) {
            rows.forEach { r ->
                r.top = rules.lastOrNull { it < r.centerY } ?: Float.NaN
                r.bottom = rules.firstOrNull { it > r.centerY } ?: Float.NaN
            }
        }
        val bandsOk = rows.all { !it.top.isNaN() && !it.bottom.isNaN() } &&
            rows.zipWithNext().all { (a, b) -> a.bottom <= b.top + 0.5f }

        val medianSize = body.map { it.size }.sorted().let { it[it.size / 2] }

        // 4) Cells
        val days = mutableMapOf<DayOfWeek, MutableList<Lesson?>>()
        for (col in columns) {
            val colWords = body.filter { it.centerX >= col.left && it.centerX < col.right }
            val lines = toLines(colWords)
            val byRow = mutableMapOf<Int, MutableList<Line>>()
            if (bandsOk) {
                lines.forEach { l ->
                    val c = l.y + l.size * 0.5f
                    rows.firstOrNull { c > it.top && c < it.bottom }?.let { byRow.getOrPut(it.number) { mutableListOf() }.add(l) }
                }
            } else {
                // No borders: split the column into blocks by vertical gaps, give each block to the nearest row.
                blocks(lines, medianSize).forEach { block ->
                    val c = (block.first().y + block.last().y + block.last().size) / 2f
                    val row = rows.minByOrNull { abs(it.centerY - c) } ?: return@forEach
                    byRow.getOrPut(row.number) { mutableListOf() }.addAll(block)
                }
            }
            val list = days.getOrPut(col.day) { mutableListOf() }
            byRow.toSortedMap().forEach { (n, cellLines) ->
                val lesson = parseCell(cellLines, medianSize) ?: return@forEach
                while (list.size < n) list.add(null)
                list[n - 1] = lesson
            }
        }
        days.values.forEach { l -> while (l.isNotEmpty() && l.last() == null) l.removeAt(l.lastIndex) }

        // 5) Bells
        val maxRow = rows.maxOf { it.number }
        val bells = (1..maxRow).map { n ->
            rows.firstOrNull { it.number == n }?.bell ?: Timetable.DEFAULT_BELLS.getOrNull(n - 1)
            ?: throw ParseException("Не вистачає часу для уроку $n")
        }

        val lessonCount = days.values.sumOf { l -> l.count { it != null } }
        if (lessonCount == 0) throw ParseException("Розклад порожній — на цьому тижні немає уроків?")

        // 6) Title: "Розклад на тиждень для 9 класу (30 листопада — 6 грудня)"
        val titleLine = toLines(words.filter { it.top < headerY - 2f }).firstOrNull { it.text.contains("Розклад", true) }?.text.orEmpty()
        val className = Regex("""для\s+(.+?)\s+класу""").find(titleLine)?.groupValues?.get(1)?.let { "$it клас" }.orEmpty()

        return Result(
            Timetable(
                bells = bells,
                days = days.filterValues { it.isNotEmpty() },
                source = Timetable.Source.NZ_UA,
                className = className,
            ),
            titleLine,
        )
    }

    private fun parseClock(s: String): LocalTime? = clock.matchEntire(s)?.let {
        val h = it.groupValues[1].toInt(); val m = it.groupValues[2].toInt()
        if (h in 0..23 && m in 0..59) LocalTime.of(h, m) else null
    }

    private fun toLines(words: List<Word>): List<Line> {
        val sorted = words.sortedWith(compareBy({ it.top }, { it.x }))
        val lines = mutableListOf<MutableList<Word>>()
        for (w in sorted) {
            val last = lines.lastOrNull()
            if (last != null && abs(last.first().top - w.top) < w.size * 0.45f) last.add(w) else lines.add(mutableListOf(w))
        }
        return lines.map { ws ->
            val s = ws.sortedBy { it.x }
            // Some PDF engines split a word at a kerning gap ("Геометр" + "ія"): glue pieces that touch.
            val text = StringBuilder()
            s.forEachIndexed { i, w ->
                if (i > 0 && w.x - s[i - 1].x2 > w.size * 0.15f) text.append(' ')
                text.append(w.text)
            }
            Line(text.toString(), s.minOf { it.top }, s.maxOf { it.size })
        }
    }

    private fun blocks(lines: List<Line>, medianSize: Float): List<List<Line>> {
        val out = mutableListOf<MutableList<Line>>()
        lines.forEach { l ->
            val last = out.lastOrNull()?.lastOrNull()
            if (last != null && l.y - last.y < medianSize * 1.5f) out.last().add(l) else out.add(mutableListOf(l))
        }
        return out
    }

    /** "Фізика / Тістечок Надія / Богданівна / 9 клас[9]" → Lesson. Handles split groups too. */
    private fun parseCell(lines: List<Line>, medianSize: Float): Lesson? {
        // Smaller-font remarks like «(заміна)» only apply to the exported week — skip them.
        val content = mutableListOf<String>()
        lines.sortedBy { it.y }.forEach { l ->
            val t = l.text.trim()
            if (t.isEmpty()) return@forEach
            if (!noteLine.matches(t) && l.size >= medianSize * 0.95f) content += t
        }
        if (content.isEmpty()) return null

        // A cell can hold several groups (e.g. English split in two); each ends with a room line.
        val groups = mutableListOf<MutableList<String>>(mutableListOf())
        content.forEach { t ->
            groups.last().add(t)
            if (roomLine.containsMatchIn(t)) groups.add(mutableListOf())
        }
        val parsed = groups.filter { it.isNotEmpty() }.mapNotNull { g ->
            val room = g.lastOrNull()?.takeIf { roomLine.containsMatchIn(it) }
            val rest = if (room != null) g.dropLast(1) else g
            if (rest.isEmpty()) return@mapNotNull null
            // Teacher = trailing lines with ≤ 3 words in total (Прізвище Ім'я По батькові); line 1 is always the subject.
            var teacherFrom = rest.size
            var words = 0
            while (teacherFrom - 1 >= 1) {
                val w = rest[teacherFrom - 1].split(' ').count { it.isNotBlank() }
                if (words + w > 3) break
                words += w
                teacherFrom--
            }
            Lesson(
                name = rest.subList(0, teacherFrom).joinToString(" ").replace(Regex("\\s+"), " ").trim(),
                teacher = rest.subList(teacherFrom, rest.size).joinToString(" ").trim(),
                room = room?.replace(roomLine, "")?.trim().orEmpty(),
            )
        }
        if (parsed.isEmpty()) return null
        val names = parsed.map { it.name }.distinct()
        return Lesson(
            name = names.joinToString(" / "),
            teacher = parsed.map { it.teacher }.filter { it.isNotBlank() }.distinct().joinToString(" / "),
            room = parsed.map { it.room }.filter { it.isNotBlank() }.distinct().joinToString(" / "),
        )
    }
}
