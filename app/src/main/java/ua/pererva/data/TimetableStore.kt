package ua.pererva.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import ua.pererva.reminders.BellReminders
import ua.pererva.widget.SchoolWidgetProvider

/**
 * Single source of truth for the timetable. Backed by SharedPreferences so the
 * home-screen widget (a BroadcastReceiver) can read it synchronously.
 */
object TimetableStore {
    private const val PREFS = "pererva"
    private const val KEY_TIMETABLE = "timetable"
    private const val KEY_ONBOARDED = "onboarded"

    private val _timetable = MutableStateFlow<Timetable?>(null)
    val timetable: StateFlow<Timetable?> = _timetable.asStateFlow()

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Reads from disk (cheap; cached after the first call in this process). */
    fun load(context: Context): Timetable {
        _timetable.value?.let { return it }
        val json = prefs(context).getString(KEY_TIMETABLE, null)
        val tt = json?.let { runCatching { Timetable.fromJson(it) }.getOrNull() } ?: Timetable.EMPTY
        _timetable.value = tt
        return tt
    }

    fun save(context: Context, timetable: Timetable) {
        _timetable.value = timetable
        prefs(context).edit().putString(KEY_TIMETABLE, timetable.toJson()).apply()
        SchoolWidgetProvider.updateAll(context)
        BellReminders.reschedule(context)
    }

    fun update(context: Context, block: (Timetable) -> Timetable) = save(context, block(load(context)))

    fun isOnboarded(context: Context) = prefs(context).getBoolean(KEY_ONBOARDED, false)

    fun setOnboarded(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_ONBOARDED, value).apply()
    }
}
