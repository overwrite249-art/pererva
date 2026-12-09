package ua.pererva.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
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
            Intent.ACTION_MY_PACKAGE_REPLACED,
            ACTION_EXACT_ALARM_PERMISSION_CHANGED -> updateAll(context)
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

        /** AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED (API 31) — re-arm once granted. */
        private const val ACTION_EXACT_ALARM_PERMISSION_CHANGED =
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED"

        /** Small margin so the redraw always lands *after* the bell, never a hair before it. */
        private const val ALARM_SLACK_MS = 500L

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
                    val theme = (state as WidgetState.Countdown).theme
                    // "1:05:30" is wider than "24:59" — shrink it so it stays clear of the title
                    val sizeK = if (remaining.toMinutes() >= 60) 0.6f else 0.92f
                    // Card is centred inside the widget (fitCenter). Pad timer_box so that its
                    // content area is symmetric around the timer's spot — on top of the owl's head;
                    // the Chronometer is gravity=center inside it, so it stays centred over the owl
                    // whatever its width ("9:59", "24:59", "1:05:30").
                    val cx = (wPx - cardW) / 2f + WidgetRenderer.timerCx(theme) * k
                    val cy = (hPx - cardH) / 2f + WidgetRenderer.timerCy(theme, WidgetRenderer.TIMER_SIZE * sizeK) * k
                    val halfW = minOf(cx, wPx - cx)
                    val halfH = minOf(cy, hPx - cy)
                    setViewPadding(
                        R.id.timer_box,
                        (cx - halfW).toInt(), (cy - halfH).toInt(),
                        (wPx - cx - halfW).toInt(), (hPx - cy - halfH).toInt(),
                    )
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

        /**
         * Arms the next redraw. This is what keeps the widget in sync with the bells: the Chronometer
         * only counts down, it can't switch break → lesson by itself, so if this alarm is late the
         * widget shows a stale card with a negative timer ("-02:27") until something else redraws it.
         *
         * - RTC_WAKEUP (was RTC): a non-wakeup alarm is held back while the phone sleeps and is
         *   delivered only after the screen is already on — exactly when you look at the widget.
         * - exact + allow-while-idle, so Doze doesn't batch it to "some time later".
         */
        private fun scheduleRefresh(context: Context, at: LocalDateTime) {
            val am = alarmManager(context)
            val whenMs = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() + ALARM_SLACK_MS
            val pi = refreshIntent(context)
            am.cancel(pi)
            try {
                if (canScheduleExact(context)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenMs, pi)
                else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenMs, pi)
            } catch (_: SecurityException) {
                am.set(AlarmManager.RTC_WAKEUP, whenMs, pi)
            }
        }

        private fun canScheduleExact(context: Context): Boolean =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager(context).canScheduleExactAlarms()

        private fun isIgnoringBatteryOptimizations(context: Context): Boolean = runCatching {
            (context.getSystemService(Context.POWER_SERVICE) as PowerManager)
                .isIgnoringBatteryOptimizations(context.packageName)
        }.getOrDefault(true)

        /**
         * True when Android may delay or drop the bell-time redraw: no exact-alarm access, or the app is
         * battery-optimised (app-standby buckets throttle its alarms, and many OEM skins — Xiaomi,
         * Samsung, Huawei… — silently skip them). That is what made the widget drift until the app
         * was opened again.
         */
        fun needsBackgroundAccess(context: Context): Boolean =
            !canScheduleExact(context) || !isIgnoringBatteryOptimizations(context)

        /** Opens the system screen that fixes [needsBackgroundAccess]. */
        fun requestBackgroundAccess(context: Context) {
            val pkg = Uri.parse("package:" + context.packageName)
            val candidates = buildList {
                if (!canScheduleExact(context) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    add(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkg))
                }
                if (!isIgnoringBatteryOptimizations(context)) {
                    add(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkg))
                    add(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                }
                add(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg))
            }
            for (intent in candidates) {
                val ok = runCatching {
                    context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }.isSuccess
                if (ok) return
            }
        }
    }
}
