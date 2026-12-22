package ua.pererva.reminders

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import ua.pererva.data.DaysOff
import ua.pererva.data.HomeworkStore
import ua.pererva.data.Lesson
import ua.pererva.data.Timetable
import ua.pererva.data.TimetableStore
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** The Android half of the reminders: one alarm at a time, the notification itself, the permission. On the oldest Android too. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [23, 34])
class BellRemindersTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val alarms = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    private val shade = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val wed: LocalDate = LocalDate.of(2026, 9, 16)
    private fun ms(t: LocalDateTime) = t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Before fun setUp() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        HomeworkStore.save(app, emptyList())
        TimetableStore.save(
            app, Timetable(Timetable.DEFAULT_BELLS, (1..5).associate { DayOfWeek.of(it) to listOf(Lesson("Алгебра"), Lesson("Фізика")) }),
        )
        BellReminders.save(app, ReminderSettings(beforeEnd = 5))
    }

    private fun armed() = shadowOf(alarms).scheduledAlarms.filter { shadowOf(it.operation).savedIntent.action == BellReminders.ACTION_REMIND }

    @Test fun armsOneExactAlarmForTheNextBell() {
        BellReminders.reschedule(app, wed.atTime(8, 0))
        assertEquals(listOf(ms(wed.atTime(8, 55))), armed().map { it.triggerAtTime })
        BellReminders.reschedule(app, wed.atTime(9, 0))
        assertEquals(listOf(ms(wed.atTime(9, 50))), armed().map { it.triggerAtTime })
    }

    @Test fun showsTheReminderAndArmsTheFollowingOne() {
        BellReminders.reschedule(app, wed.atTime(8, 0))
        BellReminders.onAlarm(app, wed.atTime(8, 55))
        val n = shadowOf(shade).allNotifications.single()
        assertEquals("5 хв до дзвінка", shadowOf(n).contentTitle)
        assertEquals(ms(wed.atTime(9, 0)), n.`when`)
        if (Build.VERSION.SDK_INT >= 26) {
            assertEquals(5 * 60_000L, n.timeoutAfter)
            assertNull("no sound during a lesson", shade.getNotificationChannel(n.channelId).sound)
        }
        assertEquals(listOf(ms(wed.atTime(9, 50))), armed().map { it.triggerAtTime })
    }

    @Test fun aRepeatedAlarmDoesNotRepeatTheReminder() {
        BellReminders.reschedule(app, wed.atTime(8, 0))
        BellReminders.onAlarm(app, wed.atTime(8, 55))
        shade.cancelAll()
        BellReminders.onAlarm(app, wed.atTime(8, 56))
        assertTrue(shadowOf(shade).allNotifications.isEmpty())
    }

    @Test fun switchingOffCancelsTheAlarm() {
        BellReminders.save(app, ReminderSettings())
        assertTrue(armed().isEmpty())
    }

    @Test @Config(sdk = [34]) fun withoutPermissionNothingIsShownAndNothingCrashes() {
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        BellReminders.reschedule(app, wed.atTime(8, 0))
        BellReminders.onAlarm(app, wed.atTime(8, 55))
        assertTrue(shadowOf(shade).allNotifications.isEmpty())
        assertEquals(1, armed().size)
    }

    @Test fun aDayOffMovesTheAlarm() {
        TimetableStore.update(app) { it.withDaysOff(DaysOff(wed, wed.plusDays(1))) }
        BellReminders.reschedule(app, wed.atTime(8, 0))
        assertEquals(ms(wed.plusDays(2).atTime(8, 55)), armed().single().triggerAtTime)
    }

    @Test fun rebootArmsTheAlarmAgain() {
        armed().forEach { alarms.cancel(it.operation) }
        assertTrue(armed().isEmpty())
        ReminderReceiver().onReceive(app, Intent(Intent.ACTION_BOOT_COMPLETED))
        assertNotNull(armed().single())
    }

    @Test fun settingsAreRemembered() {
        val json = app.getSharedPreferences("reminders", 0).getString("settings", null)!!
        assertEquals(ReminderSettings(beforeEnd = 5), ReminderSettings.fromJson(org.json.JSONObject(json)))
    }
}
