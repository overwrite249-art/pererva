package ua.pererva.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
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
 * 30/20/10 minutes left) — the seconds are ticked by Android's Chronometer, so it costs no battery.
 */
class SchoolWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        updateAll(context)
    }

    /** Launcher resized the widget (or rotated) → re-fit the design to the new size. */
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, newOptions: Bundle) {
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
                val (w, h) = WidgetScaler.sizeDp(context, manager, id)
                manager.updateAppWidget(id, build(context, state, now, w, h))
            }

            var next = state.nextChange
            if (state is WidgetState.Countdown && !liveSeconds) {
                val secs = Duration.between(now, state.endsAt).seconds
                val tick = now.plusSeconds(if (secs % 60 == 0L) 60 else secs % 60)
                if (tick.isBefore(next)) next = tick
            }
            scheduleRefresh(context, next)
        }

        private fun build(context: Context, state: WidgetState, now: LocalDateTime, wDp: Float, hDp: Float): RemoteViews =
            when (state) {
                is WidgetState.NoLessons -> RemoteViews(context.packageName, R.layout.widget_no_lessons).apply {
                    setImageViewResource(R.id.bg, WidgetTheme.NO_LESSONS.background)
                    setTextViewText(R.id.title, state.title)
                    setTextViewText(R.id.subtitle, state.subtitle)
                    setTextViewText(R.id.list, state.lessons.joinToString("\n"))
                    WidgetScaler.applyNoLessons(context, this, wDp, hDp)
                    setOnClickPendingIntent(R.id.root, openAppIntent(context))
                }

                is WidgetState.Countdown -> RemoteViews(context.packageName, R.layout.widget_lesson).apply {
                    setImageViewResource(R.id.bg, state.theme.background)
                    setTextViewText(R.id.title, state.title)
                    setTextViewText(R.id.next, state.next)
                    setTextViewText(R.id.teacher, state.teacher)
                    setTextViewText(R.id.schedule, scheduleText(state.schedule))
                    WidgetScaler.applyLesson(context, this, wDp, hDp, state.title)

                    val left = Duration.between(now, state.endsAt)
                    if (liveSeconds && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                        val base = SystemClock.elapsedRealtime() + left.toMillis()
                        setViewVisibility(R.id.timer_live, View.VISIBLE)
                        setViewVisibility(R.id.timer_text, View.GONE)
                        setChronometer(R.id.timer_live, base, null, true)
                        setChronometerCountDown(R.id.timer_live, true)
                    } else {
                        setViewVisibility(R.id.timer_live, View.GONE)
                        setViewVisibility(R.id.timer_text, View.VISIBLE)
                        setTextViewText(R.id.timer_text, formatMinutes(left))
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

        private fun scheduleText(lines: List<ScheduleLine>): CharSequence {
            val sb = SpannableStringBuilder()
            lines.forEachIndexed { i, line ->
                if (i > 0) sb.append('\n')
                val start = sb.length
                sb.append(line.text)
                if (line.current) {
                    val end = sb.length
                    sb.setSpan(StyleSpan(Typeface.BOLD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    sb.setSpan(TypefaceSpan("sans-serif-black"), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    sb.setSpan(RelativeSizeSpan(1.5f), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
            }
            return sb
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
