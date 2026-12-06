package ua.pererva.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalTime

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

data class Timetable(
    val bells: List<Bell>,
    /** Lessons per weekday. Index 0 = lesson 1. null = free period ("вікно"). */
    val days: Map<DayOfWeek, List<Lesson?>>,
    val source: Source = Source.MANUAL,
    /** e.g. "9 клас" — shown in the app header. */
    val className: String = "",
) {
    enum class Source { MANUAL, NZ_UA }

    fun lessonsOn(day: DayOfWeek): List<Lesson?> = days[day].orEmpty()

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
        put("bells", JSONArray().apply {
            bells.forEach { put(JSONArray().put(it.start.toString()).put(it.end.toString())) }
        })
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

        fun fromJson(json: String): Timetable {
            val o = JSONObject(json)
            val bells = o.getJSONArray("bells").let { arr ->
                (0 until arr.length()).map {
                    val p = arr.getJSONArray(it)
                    Bell(LocalTime.parse(p.getString(0)), LocalTime.parse(p.getString(1)))
                }
            }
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
            return Timetable(
                bells = bells,
                days = days,
                source = source,
                className = o.optString("className"),
            )
        }
    }
}
