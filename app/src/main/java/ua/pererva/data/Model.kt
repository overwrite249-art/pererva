package ua.pererva.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/** One lesson in a timetable cell. */
data class Lesson(
    val name: String,
    val teacher: String = "",
    val room: String = "",
    /** Optional short remark shown as a chip (set by hand; nz.ua imports leave it empty). */
    val note: String = "",
) {
    /**
     * Ukrainian schools address teachers by first name + patronymic
     * ("Тістечок Надія Богданівна" → "Надія Богданівна").
     */
    val teacherShort: String
        get() {
            val parts = teacher.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            return if (parts.size == 3) "${parts[1]} ${parts[2]}" else teacher.trim()
        }
}

/** A bell pair: when lesson N starts and ends. */
data class Bell(val start: LocalTime, val end: LocalTime) {
    val minutes: Long get() = Duration.between(start, end).toMinutes()
}

/** A stretch without school: one free day or the holidays. Both ends are included. */
data class DaysOff(val from: LocalDate, val to: LocalDate = from) {
    operator fun contains(date: LocalDate) = !date.isBefore(from) && !date.isAfter(to)
    val length: Long get() = ChronoUnit.DAYS.between(from, to) + 1
}

data class Timetable(
    val bells: List<Bell>,
    /** Lessons per weekday. Index 0 = lesson 1. null = free period ("вікно"). */
    val days: Map<DayOfWeek, List<Lesson?>>,
    val source: Source = Source.MANUAL,
    /** e.g. "9 клас" — shown in the app header. */
    val className: String = "",
    /** One-off bells for a single date («скорочені уроки»). Every other date uses [bells]. */
    val shortDays: Map<LocalDate, List<Bell>> = emptyMap(),
    /** Days without school: holidays, a free day. Sorted, never overlapping. */
    val daysOff: List<DaysOff> = emptyList(),
) {
    enum class Source { MANUAL, NZ_UA }

    fun lessonsOn(day: DayOfWeek): List<Lesson?> = days[day].orEmpty()

    fun bellsOn(date: LocalDate): List<Bell> = shortDays[date] ?: bells
    fun offOn(date: LocalDate): DaysOff? = daysOff.firstOrNull { date in it }
    fun isShort(date: LocalDate): Boolean = date in shortDays

    /** Lessons on [date] follow the usual bells again. A holiday around [date] is split in two. */
    fun withNormalDay(date: LocalDate): Timetable = copy(
        shortDays = shortDays - date,
        daysOff = daysOff.flatMap { r ->
            if (date !in r) listOf(r)
            else listOf(DaysOff(r.from, date.minusDays(1)), DaysOff(date.plusDays(1), r.to)).filter { !it.to.isBefore(it.from) }
        },
    )

    fun withShortDay(date: LocalDate, bells: List<Bell>): Timetable =
        withNormalDay(date).let { it.copy(shortDays = it.shortDays + (date to bells)) }

    /** Marks [off] as free. Ranges that touch or overlap become one. */
    fun withDaysOff(off: DaysOff): Timetable {
        val (near, far) = daysOff.partition { !it.from.isAfter(off.to.plusDays(1)) && !it.to.isBefore(off.from.minusDays(1)) }
        val joined = DaysOff((near.map { it.from } + off.from).min(), (near.map { it.to } + off.to).max())
        return copy(
            shortDays = shortDays.filterKeys { it !in joined },
            daysOff = (far + joined).sortedBy { it.from },
        )
    }

    fun withoutDaysOff(off: DaysOff): Timetable = copy(daysOff = daysOff - off)

    /** A new timetable (PDF import) replaces lessons and bells, but the holidays stay. */
    fun keepingSpecialDaysOf(old: Timetable): Timetable = copy(shortDays = old.shortDays, daysOff = old.daysOff)

    val lessonCount: Int get() = days.values.sumOf { list -> list.count { it != null } }
    val schoolDays: Int get() = days.values.count { list -> list.any { it != null } }

    fun withLesson(day: DayOfWeek, index: Int, lesson: Lesson?): Timetable {
        val list = lessonsOn(day).toMutableList()
        while (list.size <= index) list.add(null)
        list[index] = lesson?.takeIf { it.name.isNotBlank() }
        while (list.isNotEmpty() && list.last() == null) list.removeAt(list.lastIndex)
        return copy(days = days + (day to list))
    }

    fun toJson(): String = JSONObject().apply {
        put("v", 1)
        put("source", source.name)
        put("className", className)
        put("bells", bellsJson(bells))
        put("days", JSONObject().apply {
            days.forEach { (day, list) ->
                put(day.name, JSONArray().apply {
                    list.forEach { l ->
                        if (l == null) put(JSONObject.NULL)
                        else put(JSONObject().put("n", l.name).put("t", l.teacher).put("r", l.room).put("x", l.note))
                    }
                })
            }
        })
        // Optional keys: 2.3.0 and older ignore them, and their files simply don't have them.
        if (shortDays.isNotEmpty()) put("short", JSONObject().apply {
            shortDays.forEach { (date, list) -> put(date.toString(), bellsJson(list)) }
        })
        if (daysOff.isNotEmpty()) put("off", JSONArray().apply {
            daysOff.forEach { put(JSONArray().put(it.from.toString()).put(it.to.toString())) }
        })
    }.toString()

    companion object {
        /**
         * Bell times from the school's nz.ua timetable (lessons 1–9).
         * Used as the starting point when the user fills the timetable by hand.
         */
        val DEFAULT_BELLS: List<Bell> = listOf(
            "08:15" to "09:00",
            "09:10" to "09:55",
            "10:25" to "11:10",
            "11:20" to "12:05",
            "12:15" to "13:00",
            "13:05" to "13:50",
            "13:55" to "14:40",
            "14:45" to "15:30",
            "15:35" to "16:20",
        ).map { (s, e) -> Bell(LocalTime.parse(s), LocalTime.parse(e)) }

        val EMPTY = Timetable(bells = DEFAULT_BELLS, days = emptyMap())

        /**
         * Bells for a shortened day: as many lessons as in [usual], each [lesson] minutes long with
         * [pause] minutes between them. Lessons that would run past midnight are left out.
         */
        fun shortBells(usual: List<Bell>, start: LocalTime, lesson: Int, pause: Int): List<Bell> {
            val from = start.hour * 60 + start.minute
            return usual.indices.mapNotNull { i ->
                val s = from + i * (lesson + pause)
                val e = s + lesson
                if (e >= 24 * 60) null else Bell(LocalTime.of(s / 60, s % 60), LocalTime.of(e / 60, e % 60))
            }
        }

        private fun bellsJson(list: List<Bell>) = JSONArray().apply {
            list.forEach { put(JSONArray().put(it.start.toString()).put(it.end.toString())) }
        }

        private fun bellsFrom(arr: JSONArray): List<Bell> = (0 until arr.length()).map {
            val p = arr.getJSONArray(it)
            Bell(LocalTime.parse(p.getString(0)), LocalTime.parse(p.getString(1)))
        }

        fun fromJson(json: String): Timetable {
            val o = JSONObject(json)
            val bells = bellsFrom(o.getJSONArray("bells"))
            val source = runCatching { Source.valueOf(o.optString("source")) }.getOrDefault(Source.MANUAL)
            // 1.0.0 stored the one-week «заміна» marks from nz.ua; the timetable repeats all year, so drop them.
            val keepNotes = source != Source.NZ_UA
            val daysObj = o.getJSONObject("days")
            val days = DayOfWeek.entries.mapNotNull { day ->
                if (!daysObj.has(day.name)) return@mapNotNull null
                val arr = daysObj.getJSONArray(day.name)
                day to (0 until arr.length()).map { i ->
                    if (arr.isNull(i)) null else arr.getJSONObject(i).let {
                        Lesson(it.optString("n"), it.optString("t"), it.optString("r"), if (keepNotes) it.optString("x") else "")
                    }
                }
            }.toMap()
            // A broken special day must never cost anyone their timetable: skip it and go on.
            val short = o.optJSONObject("short")?.let { all ->
                all.keys().asSequence().mapNotNull { key ->
                    runCatching { LocalDate.parse(key) to bellsFrom(all.getJSONArray(key)) }.getOrNull()
                }.toMap()
            }.orEmpty()
            val off = o.optJSONArray("off")?.let { arr ->
                (0 until arr.length()).mapNotNull { i ->
                    runCatching {
                        val p = arr.getJSONArray(i)
                        DaysOff(LocalDate.parse(p.getString(0)), LocalDate.parse(p.getString(1))).takeIf { !it.to.isBefore(it.from) }
                    }.getOrNull()
                }.sortedBy { it.from }
            }.orEmpty()
            return Timetable(
                bells = bells,
                days = days,
                source = source,
                className = o.optString("className"),
                shortDays = short,
                daysOff = off,
            )
        }
    }
}
