package ua.pererva.data

import org.json.JSONArray
import org.json.JSONObject
import ua.pererva.reminders.ReminderSettings
import java.time.DayOfWeek

/** Everything the app knows, in one file the user can keep or move to another phone. */
object Backup {
    private const val FORMAT = 1
    const val MIME = "application/json"
    /** Far more than a year of homework; anything bigger is not our file. */
    const val MAX_BYTES = 2 * 1024 * 1024

    data class Content(val timetable: Timetable, val homework: List<Homework>, val reminders: ReminderSettings)

    class BadFile(message: String) : Exception(message)

    fun write(c: Content): String = JSONObject()
        .put("pererva", FORMAT)
        .put("timetable", JSONObject(c.timetable.toJson()))
        .put("homework", HomeworkPlan.toJson(c.homework))
        .put("reminders", c.reminders.toJson())
        .toString(2)

    fun read(text: String): Content {
        val o = runCatching { JSONObject(text) }.getOrNull()
        val format = o?.optInt("pererva") ?: 0
        if (o == null || format < 1) throw BadFile("Це не копія з «Перерви». Обери файл, який зберіг застосунок.")
        if (format > FORMAT) throw BadFile("Копію зробила новіша версія. Онови «Перерву» і спробуй ще раз.")
        val tt = runCatching { Timetable.fromJson(o.getJSONObject("timetable").toString()) }.getOrNull()
            ?: throw BadFile("Файл пошкоджений: розклад не читається.")
        return Content(
            timetable = tt,
            homework = HomeworkPlan.fromJson(o.optJSONArray("homework") ?: JSONArray()),
            reminders = o.optJSONObject("reminders")?.let { ReminderSettings.fromJson(it) } ?: ReminderSettings(),
        )
    }

    fun fileName(tt: Timetable): String {
        val cls = tt.className.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), "-").trim('-')
        return if (cls.isEmpty()) "pererva.json" else "pererva-$cls.json"
    }

    /** The week as plain text, to paste into a class chat. */
    fun asText(tt: Timetable): String = buildString {
        append("Розклад уроків")
        if (tt.className.isNotBlank()) append(", ").append(tt.className)
        DayOfWeek.entries.forEach { day ->
            val lessons = tt.lessonsOn(day)
            if (lessons.all { it == null }) return@forEach
            append("\n\n").append(ScheduleEngine.dayFull.getValue(day).replaceFirstChar { it.uppercase() })
            lessons.forEachIndexed { i, l ->
                if (l == null) return@forEachIndexed
                append("\n").append(i + 1).append(". ")
                tt.bells.getOrNull(i)?.let { append(ScheduleEngine.hm(it.start)).append(' ') }
                append(l.name)
                if (l.room.isNotBlank()) append(" (").append(l.room).append(")")
            }
        }
    }
}
