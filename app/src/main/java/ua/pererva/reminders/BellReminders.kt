package ua.pererva.reminders

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import ua.pererva.MainActivity
import ua.pererva.R
import ua.pererva.data.HomeworkStore
import ua.pererva.data.TimetableStore
import ua.pererva.widget.SchoolWidgetProvider
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Bell reminders. One alarm is armed at a time, for the next [Reminder]; when it goes off the
 * receiver shows it and arms the following one. Anything that moves the bells (a new timetable, a
 * shortened day, a reboot, a clock change) simply calls [reschedule].
 */
object BellReminders {
    const val ACTION_REMIND = "ua.pererva.ACTION_REMIND"
    private const val PREFS = "reminders"
    private const val KEY_SETTINGS = "settings"
    private const val KEY_HANDLED = "handled"
    private const val CHANNEL_BELLS = "bells"
    private const val CHANNEL_HOMEWORK = "homework"
    private const val ID_BELL = 1
    private const val ID_HOMEWORK = 2

    private val _settings = MutableStateFlow<ReminderSettings?>(null)
    val settings: StateFlow<ReminderSettings?> = _settings.asStateFlow()

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun LocalDateTime.ms() = atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    fun load(context: Context): ReminderSettings {
        _settings.value?.let { return it }
        val s = prefs(context).getString(KEY_SETTINGS, null)
            ?.let { runCatching { ReminderSettings.fromJson(JSONObject(it)) }.getOrNull() } ?: ReminderSettings()
        _settings.value = s
        return s
    }

    fun save(context: Context, settings: ReminderSettings) {
        _settings.value = settings
        prefs(context).edit().putString(KEY_SETTINGS, settings.toJson().toString()).apply()
        reschedule(context)
    }

    /** Can a notification actually appear? False until POST_NOTIFICATIONS is granted (Android 13+). */
    fun canNotify(context: Context): Boolean =
        (Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()

    /** The system page with this app's notification switches. */
    fun openNotificationSettings(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName))
        }
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    /** Arms the alarm for the next reminder after [now], or cancels it when there is none. */
    fun reschedule(context: Context, now: LocalDateTime = LocalDateTime.now()) {
        prefs(context).edit().putLong(KEY_HANDLED, now.ms()).apply()
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = PendingIntent.getBroadcast(
            context, 0, Intent(context, ReminderReceiver::class.java).setAction(ACTION_REMIND),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        am.cancel(pi)
        val next = ReminderPlanner.next(TimetableStore.load(context), HomeworkStore.load(context), load(context), now) ?: return
        val at = next.at.ms()
        try {
            if (SchoolWidgetProvider.canScheduleExact(context)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } catch (_: SecurityException) {
            am.set(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    /** The alarm went off: show what is due and arm the next one. */
    fun onAlarm(context: Context, now: LocalDateTime = LocalDateTime.now()) {
        val handled = prefs(context).getLong(KEY_HANDLED, 0L)
        val since = LocalDateTime.ofInstant(Instant.ofEpochMilli(handled), ZoneId.systemDefault())
        ReminderPlanner.due(TimetableStore.load(context), HomeworkStore.load(context), load(context), since, now)
            .forEach { show(context, it, now) }
        reschedule(context, now)
    }

    private fun channels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_BELLS, context.getString(R.string.channel_bells), NotificationManager.IMPORTANCE_HIGH).apply {
                description = context.getString(R.string.channel_bells_about)
                // It goes off during a lesson: vibrate, but never make a sound.
                setSound(null, null)
                enableVibration(true)
                vibrationPattern = VIBRATION
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_HOMEWORK, context.getString(R.string.channel_homework), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = context.getString(R.string.channel_homework_about)
            },
        )
    }

    private val VIBRATION = longArrayOf(0, 120, 90, 120)

    private fun show(context: Context, r: Reminder, now: LocalDateTime) {
        if (!canNotify(context)) return
        channels(context)
        val homework = r.kind == ReminderKind.HOMEWORK
        val open = PendingIntent.getActivity(
            context, if (homework) 3 else 2,
            Intent(context, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_TAB, if (homework) MainActivity.TAB_HOMEWORK else MainActivity.TAB_NOW)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val b = NotificationCompat.Builder(context, if (homework) CHANNEL_HOMEWORK else CHANNEL_BELLS)
            .setSmallIcon(R.drawable.ic_stat_bell)
            .setColor(0xFFFFD536.toInt())
            .setContentTitle(r.title)
            .setContentText(r.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(r.text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(if (homework) NotificationCompat.PRIORITY_DEFAULT else NotificationCompat.PRIORITY_HIGH)
        if (!homework) {
            // Live countdown in the shade, and the notification clears itself on the bell.
            b.setVibrate(VIBRATION)
                .setWhen(r.until.ms())
                .setShowWhen(true)
                .setTimeoutAfter(Duration.between(now, r.until).toMillis())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) b.setUsesChronometer(true).setChronometerCountDown(true)
        }
        try {
            NotificationManagerCompat.from(context).notify(if (homework) ID_HOMEWORK else ID_BELL, b.build())
        } catch (_: SecurityException) {
            // The permission was taken away between the check and here.
        }
    }
}

/** Fires the reminders and re-arms them after a reboot, an update or a clock change. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == BellReminders.ACTION_REMIND) BellReminders.onAlarm(context)
        else BellReminders.reschedule(context)
    }
}
