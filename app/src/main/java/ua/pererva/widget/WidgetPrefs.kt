package ua.pererva.widget

import android.content.Context

/** Widget settings. Animations can be switched off if a launcher can't show them. */
object WidgetPrefs {
    private const val FILE = "widget"
    fun animated(context: Context): Boolean = context.getSharedPreferences(FILE, 0).getBoolean("animated", true)
    fun setAnimated(context: Context, on: Boolean) {
        context.getSharedPreferences(FILE, 0).edit().putBoolean("animated", on).apply()
        SchoolWidgetProvider.updateAll(context)
    }
}
