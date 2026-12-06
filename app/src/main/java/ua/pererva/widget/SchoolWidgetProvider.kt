package ua.pererva.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.SystemClock
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import ua.pererva.MainActivity
import ua.pererva.R
import ua.pererva.data.TimetableStore
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Home-screen widget. Redraws only when something visible changes (lesson/break start or end,
 * 30/20/10 minutes left) or when it's resized — the seconds are ticked by Android's Chronometer,
 * so it costs no battery. Text is drawn by [WidgetRenderer] so it scales and keeps its fonts.
 */
class SchoolWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        updateAll(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_REFRESH,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> updateAll(context)
        }
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, newOptions: android.os.Bundle) {
        updateAll(context)   // resized → redraw at the new size
    }

    override fun onDisabled(context: Context) {
        alarmManager(context).cancel(refreshIntent(context))
    }

    companion object {
        const val ACTION_REFRESH = "ua.pererva.ACTION_REFRESH"

        /** Chronometer count-down needs API 24; older phones get "25хв" text refreshed every minute. */
        private val liveSeconds get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N

        fun isPinSupported(context: Context): Boolean = runCatching {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                AppWidgetManager.getInstance(context).isRequestPinAppWidgetSupported
        }.getOrDefault(false)

        fun requestPin(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !isPinSupported(context)) return false
            return AppWidgetManager.getInstance(context)
                .requestPinAppWidget(ComponentName(context, SchoolWidgetProvider::class.java), null, null)
        }

        fun widgetCount(context: Context): Int = runCatching {
            AppWidgetManager.getInstance(context)
                .getAppWidgetIds(ComponentName(context, SchoolWidgetProvider::class.java)).size
        }.getOrDefault(0)

        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, SchoolWidgetProvider::class.java))
            if (ids.isEmpty()) return

            val now = LocalDateTime.now()
            val state = WidgetStateCalculator.compute(TimetableStore.load(context), now)
            ids.forEach { id ->
                runCatching { manager.updateAppWidget(id, build(context, manager, id, state, now)) }
            }

            var next = state.nextChange
            if (state is WidgetState.Countdown && !liveSeconds) {
                val secs = Duration.between(now, state.endsAt).seconds
                val tick = now.plusSeconds(if (secs % 60 == 0L) 60 else secs % 60)
                if (tick.isBefore(next)) next = tick
            }
            scheduleRefresh(context, next)
        }

        /** Widget size in px as the launcher reports it (portrait: min width × max height). */
        private fun sizePx(context: Context, manager: AppWidgetManager, id: Int): Pair<Int, Int> {
            val o = manager.getAppWidgetOptions(id)
            val portrait = context.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT
            var wDp = o.getInt(if (portrait) AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH else AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH)
            var hDp = o.getInt(if (portrait) AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT else AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
            if (wDp <= 0 || hDp <= 0) { wDp = 316; hDp = 178 }
            val d = context.resources.displayMetrics.density
            return (wDp * d).toInt() to (hDp * d).toInt()
        }

        private fun build(context: Context, manager: AppWidgetManager, id: Int, state: WidgetState, now: LocalDateTime): RemoteViews {
            val (wPx, hPx) = sizePx(context, manager, id)
            val k = WidgetRenderer.scaleFor(wPx, hPx)
            val cardW = WidgetRenderer.FRAME_W * k
            val cardH = WidgetRenderer.FRAME_H * k
            val remaining = (state as? WidgetState.Countdown)?.let { Duration.between(now, it.endsAt) }
            val useChrono = remaining != null && liveSeconds

            return RemoteViews(context.packageName, R.layout.widget_card).apply {
                val bg = when (state) {
                    is WidgetState.Countdown -> state.theme.background
                    is WidgetState.NoLessons -> WidgetTheme.NO_LESSONS.background
                }
                setImageViewResource(R.id.bg, bg)
                val textBmp = WidgetRenderer.render(
                    context, state, cardW.toInt(),
                    timerText = if (remaining != null && !useChrono) formatMinutes(remaining!!) else null,
                )
                setImageViewBitmap(R.id.text, textBmp)

                if (useChrono && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    // Card is centred inside the widget (fitCenter); put the timer at its Figma spot.
                    val padL = ((wPx - cardW) / 2f + WidgetRenderer.TIMER_X * k).toInt()
                    val padT = ((hPx - cardH) / 2f + WidgetRenderer.TIMER_Y * k).toInt()
                    setViewPadding(R.id.timer_box, padL, padT, 0, 0)
                    // "1:05:30" is wider than "24:59" — shrink it so it stays on the card
                    val sizeK = if (remaining.toMinutes() >= 60) 0.66f else 0.92f
                    setTextViewTextSize(R.id.timer_live, TypedValue.COMPLEX_UNIT_PX, WidgetRenderer.TIMER_SIZE * k * sizeK)
                    setViewVisibility(R.id.timer_live, View.VISIBLE)
                    setChronometer(R.id.timer_live, SystemClock.elapsedRealtime() + remaining!!.toMillis(), null, true)
                    setChronometerCountDown(R.id.timer_live, true)
                } else {
                    setViewVisibility(R.id.timer_live, View.GONE)
                }
                setOnClickPendingIntent(R.id.root, openAppIntent(context))
            }
        }

        /** "25хв" style (seconds rounded up to the minute). */
        fun formatMinutes(left: Duration): String {
            val totalMin = (left.seconds + 59) / 60
            val h = totalMin / 60
            val m = totalMin % 60
            return if (h > 0) "${h}год ${m}хв" else "${m}хв"
        }

        private fun alarmManager(context: Context) =
            context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        private fun refreshIntent(context: Context): PendingIntent {
            val intent = Intent(context, SchoolWidgetProvider::class.java).setAction(ACTION_REFRESH)
            return PendingIntent.getBroadcast(
                context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private fun openAppIntent(context: Context): PendingIntent = PendingIntent.getActivity(
            context, 1,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        private fun scheduleRefresh(context: Context, at: LocalDateTime) {
            val am = alarmManager(context)
            val whenMs = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            val pi = refreshIntent(context)
            val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
            try {
                if (canExact) am.setExactAndAllowWhileIdle(AlarmManager.RTC, whenMs, pi)
                else am.setAndAllowWhileIdle(AlarmManager.RTC, whenMs, pi)
            } catch (_: SecurityException) {
                am.set(AlarmManager.RTC, whenMs, pi)
            }
        }
    }
}
