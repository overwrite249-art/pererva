package ua.pererva.ui

import android.app.Application
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import ua.pererva.MainActivity
import ua.pererva.data.HomeworkStore
import ua.pererva.data.Lesson
import ua.pererva.data.Timetable
import ua.pererva.data.TimetableStore
import ua.pererva.reminders.BellReminders
import ua.pererva.reminders.ReminderSettings
import java.time.DayOfWeek
import java.time.LocalDate

/**
 * Starts the real MainActivity and walks through the new screens: every tab, sheet and dialog opens,
 * and what's pressed in them ends up in storage. Doesn't depend on the day or hour it runs at.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppSmokeTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val app: Application = RuntimeEnvironment.getApplication()
    private lateinit var activity: ActivityScenario<MainActivity>

    @Before fun start() {
        // Tests must not talk to GitHub: the update check fails fast on a dead proxy.
        System.setProperty("https.proxyHost", "127.0.0.1")
        System.setProperty("https.proxyPort", "9")
        TimetableStore.save(
            app,
            Timetable(Timetable.DEFAULT_BELLS, DayOfWeek.entries.associateWith { listOf(Lesson("Алгебра", "Коваль Марія Михайлівна", "каб. 5"), Lesson("Фізика")) }),
        )
        TimetableStore.setOnboarded(app, true)
        HomeworkStore.save(app, emptyList())
        BellReminders.save(app, ReminderSettings())
        // The countdown draws every frame, so the app is never "idle": move the clock by hand.
        compose.mainClock.autoAdvance = false
        activity = ActivityScenario.launch(MainActivity::class.java)
        settle()
    }

    @After fun stop() {
        activity.close()
        System.clearProperty("https.proxyHost")
        System.clearProperty("https.proxyPort")
    }

    private fun settle() = repeat(12) { compose.mainClock.advanceTimeBy(150) }
    private fun find(m: SemanticsMatcher): SemanticsNodeInteraction = compose.onAllNodes(m).onFirst()
    private fun press(m: SemanticsMatcher) {
        runCatching { find(m).performScrollTo() }
        find(m).performClick()
        settle()
    }
    private fun press(text: String) = press(hasText(text))
    private fun see(text: String) = find(hasText(text, substring = true)).assertExists()
    private fun tab(name: String) = press(hasText(name) and SemanticsMatcher.expectValue(SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Tab))
    private fun menu(item: String) { press(hasContentDescription("Меню")); press(item) }

    @Test fun homeworkIsWrittenDownAndTicked() {
        tab("Завдання")
        see("Завдань поки немає")
        press("Записати завдання")
        see("Нове завдання")
        find(hasText("Зберегти")).assertIsNotEnabled()
        press("Фізика")
        find(hasSetTextAction()).performTextInput("§ 12, усно")
        settle()
        press("Зберегти")
        val task = HomeworkStore.load(app).single()
        assertEquals("Фізика" to "§ 12, усно", task.subject to task.text)
        assertEquals(LocalDate.now().plusDays(1), task.due)
        see("На завтра")
        press(hasContentDescription("Завдання: Фізика"))
        assertTrue(HomeworkStore.load(app).single().done)
        see("Усе зроблено")
    }

    @Test fun lessonOpensFromTheWeekAndOffersHomework() {
        tab("Тиждень")
        press(hasContentDescription("1-й урок, 8:15: Алгебра", substring = true))
        see("Коваль Марія Михайлівна")
        press("Записати завдання")
        see("Нове завдання")
    }

    @Test fun daysOffAreSavedFromTheMenu() {
        menu("Канікули і скорочені дні")
        press("Без уроків")
        press("До іншої дати")
        see("Останній день без уроків")
        press("Готово")
        press("Зберегти")
        val today = LocalDate.now()
        assertEquals(today, TimetableStore.load(app).daysOff.single().from)
        assertEquals(today.plusDays(1), TimetableStore.load(app).daysOff.single().to)
        see("без уроків")
    }

    @Test fun shortDayIsSavedFromTheMenu() {
        menu("Канікули і скорочені дні")
        press("Скорочені уроки")
        press(hasContentDescription("Урок: більше"))
        press("Зберегти")
        val bells = TimetableStore.load(app).shortDays.getValue(LocalDate.now())
        assertEquals(35L, bells.first().minutes)
        assertEquals("8:50", ua.pererva.data.ScheduleEngine.hm(bells.first().end))
    }

    @Test fun remindersAreSwitchedOn() {
        menu("Нагадування")
        see("До кінця уроку")
        press("5 хв")
        assertEquals(5, BellReminders.load(app).beforeEnd)
    }

    @Test fun backupAndEditorsOpen() {
        menu("Копія і обмін")
        see("Відновити з копії")
        activity.recreate()   // also: a rotation doesn't crash with a sheet open
        settle()
        tab("Розклад")
        press("Алгебра")
        see("Прибрати урок")
        activity.recreate()
        settle()
        press("Дзвінки")
        press(hasContentDescription("1-й урок, початок", substring = true))
        see("1-й урок, початок")
        press("Готово")
        assertEquals(Timetable.DEFAULT_BELLS, TimetableStore.load(app).bells)
    }

    @Test fun notificationOpensItsTab() {
        activity.close()
        activity = ActivityScenario.launch(
            android.content.Intent(app, MainActivity::class.java).putExtra(MainActivity.EXTRA_TAB, MainActivity.TAB_HOMEWORK),
        )
        settle()
        see("Завдань поки немає")
    }
}
