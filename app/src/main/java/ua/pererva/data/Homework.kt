package ua.pererva.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import ua.pererva.reminders.BellReminders
import java.time.LocalDate

/** What was set for [subject], to be ready by the lesson on [due]. */
data class Homework(
    val id: Long,
    val subject: String,
    val due: LocalDate,
    val text: String,
    val done: Boolean = false,
)

/** Pure homework logic: when it's due, what belongs to a lesson, what can be forgotten. */
object HomeworkPlan {
    /** Finished or long overdue tasks are dropped this many days after their date. */
    const val KEEP_DAYS = 30L

    /** The next [count] dates with a lesson of [subject], starting from [from] (included). Holidays are skipped. */
    fun lessonDates(tt: Timetable, subject: String, from: LocalDate, count: Int): List<LocalDate> {
        if (tt.days.values.none { list -> list.any { it?.name == subject } }) return emptyList()
        return (0L..200L).asSequence().map { from.plusDays(it) }
            .filter { d -> ScheduleEngine.slotsFor(tt, d).any { it.lesson.name == subject } }
            .take(count).toList()
    }

    fun forLesson(all: List<Homework>, date: LocalDate, subject: String): List<Homework> =
        all.filter { it.due == date && it.subject == subject }

    fun openOn(all: List<Homework>, date: LocalDate): List<Homework> = all.filter { it.due == date && !it.done }

    fun put(all: List<Homework>, item: Homework): List<Homework> =
        (all.filter { it.id != item.id } + item).sortedWith(compareBy({ it.due }, { it.id }))

    fun toggle(all: List<Homework>, id: Long): List<Homework> = all.map { if (it.id == id) it.copy(done = !it.done) else it }

    fun remove(all: List<Homework>, id: Long): List<Homework> = all.filter { it.id != id }

    fun tidy(all: List<Homework>, today: LocalDate): List<Homework> = all.filter { !it.due.isBefore(today.minusDays(KEEP_DAYS)) }

    fun newId(all: List<Homework>): Long = (all.maxOfOrNull { it.id } ?: 0L) + 1

    fun toJson(all: List<Homework>): JSONArray = JSONArray().apply {
        all.forEach {
            put(JSONObject().put("id", it.id).put("s", it.subject).put("d", it.due.toString()).put("t", it.text).put("ok", it.done))
        }
    }

    /** Entries that can't be read are skipped, the rest are kept. */
    fun fromJson(arr: JSONArray): List<Homework> = (0 until arr.length()).mapNotNull { i ->
        runCatching {
            val o = arr.getJSONObject(i)
            Homework(o.getLong("id"), o.getString("s"), LocalDate.parse(o.getString("d")), o.optString("t"), o.optBoolean("ok"))
        }.getOrNull()
    }
}

/** Homework list, stored next to the timetable. */
object HomeworkStore {
    private const val PREFS = "pererva"
    private const val KEY = "homework"

    private val _items = MutableStateFlow<List<Homework>?>(null)
    val items: StateFlow<List<Homework>?> = _items.asStateFlow()

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(context: Context): List<Homework> {
        _items.value?.let { return it }
        val list = prefs(context).getString(KEY, null)
            ?.let { runCatching { HomeworkPlan.fromJson(JSONArray(it)) }.getOrNull() }
            .orEmpty()
            .let { HomeworkPlan.tidy(it, LocalDate.now()) }
        _items.value = list
        return list
    }

    fun save(context: Context, list: List<Homework>) {
        _items.value = list
        prefs(context).edit().putString(KEY, HomeworkPlan.toJson(list).toString()).apply()
        BellReminders.reschedule(context)
    }
}
