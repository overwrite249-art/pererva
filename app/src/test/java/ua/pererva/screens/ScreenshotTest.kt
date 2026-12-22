package ua.pererva.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import ua.pererva.data.Bell
import ua.pererva.data.DaysOff
import ua.pererva.data.Homework
import ua.pererva.data.ScheduleEngine
import ua.pererva.data.Timetable
import ua.pererva.parser.NzTimetableParser
import ua.pererva.reminders.ReminderSettings
import ua.pererva.ui.components.LocalClock
import ua.pererva.ui.components.PrimaryButton
import ua.pererva.ui.components.SheetBody
import ua.pererva.ui.countdown.CountdownHero
import ua.pererva.ui.countdown.HeroKind
import ua.pererva.ui.countdown.HeroModel
import ua.pererva.ui.day.DayForm
import ua.pererva.ui.editors.BellsEditor
import ua.pererva.ui.editors.LessonsEditor
import ua.pererva.ui.home.HomeScreen
import ua.pererva.ui.home.HomeTab
import ua.pererva.ui.home.LessonInfo
import ua.pererva.ui.home.MenuContent
import ua.pererva.ui.homework.HomeworkForm
import ua.pererva.ui.importer.ImportController
import ua.pererva.ui.importer.ImportPreview
import ua.pererva.ui.settings.BackupForm
import ua.pererva.ui.settings.RemindersForm
import ua.pererva.ui.setup.SourceStep
import ua.pererva.ui.setup.StepPage
import ua.pererva.ui.setup.WelcomeStep
import ua.pererva.ui.setup.WidgetStep
import ua.pererva.ui.theme.Ink
import ua.pererva.ui.theme.PerervaTheme
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** Renders the main screens to PNG (see docs/screens). Run: ./gradlew recordPaparazziDebug */
class ScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_6, theme = "android:Theme.Material.NoActionBar", maxPercentDifference = 1.0)

    /** A Wednesday in September, 10:46: the third lesson has 24 minutes to go. */
    private val lessonTime: LocalDateTime = LocalDateTime.of(2026, 9, 16, 10, 46)

    /** Snapshot with LocalInspectionMode on, so entrance animations render in their settled state. */
    private fun snap(now: LocalDateTime? = null, device: DeviceConfig? = null, content: @Composable () -> Unit) {
        if (device != null) paparazzi.unsafeUpdateConfig(deviceConfig = device)
        paparazzi.snapshot {
            val ms = now?.atZone(ZoneId.systemDefault())?.toInstant()?.toEpochMilli()
            CompositionLocalProvider(
                LocalInspectionMode provides true,
                LocalClock provides (if (ms == null) ({ System.currentTimeMillis() }) else ({ ms })),
            ) { content() }
        }
    }

    /** 384×640 dp, about the smallest screen people still use. */
    private val small = DeviceConfig.NEXUS_4
    private val largeText = DeviceConfig.PIXEL_6.copy(fontScale = 1.6f)

    private fun homework() = listOf(
        Homework(1, "Українська література", LocalDate.of(2026, 9, 16), "Вивчити вірш напамʼять"),
        Homework(2, "Алгебра", LocalDate.of(2026, 9, 17), "№ 345, 346, 351"),
        Homework(3, "Фізика", LocalDate.of(2026, 9, 17), "§ 12, відповісти на запитання", done = true),
        Homework(4, "Біологія", LocalDate.of(2026, 9, 21), "Підготувати повідомлення про лишайники, 5–7 речень"),
        Homework(5, "Географія", LocalDate.of(2026, 9, 21), "Контурна карта, с. 8"),
    )

    @Composable
    private fun Home(tt: Timetable, tab: HomeTab = HomeTab.NOW, tasks: List<Homework> = emptyList()) =
        PerervaTheme { HomeScreen(tt, {}, {}, {}, 0, homework = tasks, startTab = tab) }

    private fun fixture(): Timetable {
        val words = mutableListOf<NzTimetableParser.Word>()
        val rules = mutableListOf<Float>()
        javaClass.classLoader!!.getResourceAsStream("nz_sample_words.tsv")!!.bufferedReader().forEachLine { line ->
            val p = line.split('\t')
            if (p.size < 2) return@forEachLine
            if (p[0] == "#RULE") rules += p[1].toFloat()
            else words += NzTimetableParser.Word(p[0], p[1].toFloat(), p[2].toFloat(), p[3].toFloat(), p[4].toFloat())
        }
        return NzTimetableParser.parse(words, rules).timetable
    }

    /** A timetable where lesson 3 is running right now. */
    private fun liveTimetable(): Timetable {
        val base = fixture()
        val now = LocalDateTime.now()
        val start3 = now.minusMinutes(21).toLocalTime()
        val bells = (0 until 7).map { i ->
            val s = start3.plusMinutes((i - 2) * 55L)
            Bell(s, s.plusMinutes(45))
        }
        val today = LocalDate.now().dayOfWeek
        return base.copy(bells = bells, days = base.days + (today to base.lessonsOn(DayOfWeek.MONDAY)))
    }

    @Composable
    private fun Page(content: @Composable () -> Unit) = PerervaTheme {
        Box(Modifier.fillMaxSize().background(Ink.paper)) {
            Box(Modifier.padding(top = 40.dp)) { content() }
        }
    }

    @Test fun setup1Welcome() = snap {
        Page { WelcomeStep(onStart = {}) }
    }

    @Test fun setup2Source() = snap {
        Page {
            val ctx = LocalContext.current
            val scope = rememberCoroutineScope()
            SourceStep(remember { ImportController(ctx, scope) }, {}, {}, {})
        }
    }

    @Test fun setup3Imported() = snap {
        Page {
            StepPage(
                "Заповни розклад\nабо скачай\nз Нових знань", "Готово! Ось що я знайшов у PDF. Перевір, і поїхали.",
                bottom = { PrimaryButton("Все вірно, далі", {}, Modifier.fillMaxWidth()) },
            ) { ImportPreview(fixture()) }
        }
    }

    @Test fun setup4Lessons() = snap {
        Page {
            StepPage("Заповни розклад уроків", "Обери день і натисни на рядок, щоб вписати предмет.", bottom = {
                PrimaryButton("Далі — дзвінки", {}, Modifier.fillMaxWidth())
            }) {
                val tt = fixture()
                LessonsEditor(tt.copy(days = tt.days - DayOfWeek.FRIDAY + (LocalDate.now().dayOfWeek to tt.lessonsOn(DayOfWeek.TUESDAY).take(4))), {})
            }
        }
    }

    @Test fun setup5Bells() = snap {
        Page {
            StepPage("Заповни розклад дзвінків", "Типові дзвінки вже стоять. Натисни на час, щоб змінити.", bottom = {
                PrimaryButton("Далі", {}, Modifier.fillMaxWidth())
            }) { BellsEditor(Timetable.DEFAULT_BELLS, {}) }
        }
    }

    @Test fun setup6Widget() = snap {
        Page { WidgetStep(liveTimetable(), onDone = {}) }
    }

    @Test fun homeNow() = snap(lessonTime) { Home(fixture(), tasks = homework()) }
    @Test fun homeNowSmall() = snap(lessonTime, small) { Home(fixture()) }
    @Test fun homeNowLargeText() = snap(lessonTime, largeText) { Home(fixture(), tasks = homework()) }
    @Test fun homeBreak() = snap(LocalDateTime.of(2026, 9, 16, 11, 14)) { Home(fixture()) }
    @Test fun homeDayOver() = snap(LocalDateTime.of(2026, 9, 16, 17, 20)) { Home(fixture(), tasks = homework()) }
    @Test fun homeHolidays() = snap(LocalDateTime.of(2026, 12, 28, 12, 0)) {
        Home(fixture().withDaysOff(DaysOff(LocalDate.of(2026, 12, 25), LocalDate.of(2027, 1, 10))))
    }
    @Test fun homeEmpty() = snap(lessonTime) { Home(Timetable.EMPTY) }

    /** Friday is short, the holidays start next week: both special days on one page. */
    private fun specialWeek() = fixture().let { tt ->
        val friday = LocalDate.of(2026, 9, 18)
        tt.withShortDay(friday, Timetable.shortBells(tt.bells, LocalTime.of(8, 15), 30, 5))
    }

    @Test fun homeWeek() = snap(lessonTime) { Home(specialWeek(), HomeTab.WEEK, homework()) }
    @Test fun homeWeekSmall() = snap(lessonTime, small) { Home(specialWeek().withDaysOff(DaysOff(LocalDate.of(2026, 9, 17))), HomeTab.WEEK, homework()) }
    @Test fun homeWeekLargeText() = snap(lessonTime, largeText) { Home(specialWeek(), HomeTab.WEEK, homework()) }
    @Test fun homeHomework() = snap(lessonTime) { Home(fixture(), HomeTab.HOMEWORK, homework()) }
    @Test fun homeHomeworkEmpty() = snap(lessonTime) { Home(fixture(), HomeTab.HOMEWORK) }
    @Test fun homeLessons() = snap(lessonTime) { Home(fixture(), HomeTab.EDIT) }
    @Test fun homeLessonsLargeText() = snap(lessonTime, largeText) { Home(fixture(), HomeTab.EDIT) }

    // What the bottom sheets show (the sheet window itself can't be drawn here).
    @Test fun sheetReminders() = snap(lessonTime) {
        Page { SheetBody { RemindersForm(ReminderSettings(beforeEnd = 5, beforeFirst = 30, homeworkAt = 19 * 60), allowed = false, onChange = {}, onAllow = {}) } }
    }
    @Test fun sheetDay() = snap(lessonTime) { Page { SheetBody { DayForm(specialWeek(), LocalDate.of(2026, 9, 18), lessonTime.toLocalDate(), {}) } } }
    @Test fun sheetDayOff() = snap(lessonTime) {
        Page { SheetBody { DayForm(fixture().withDaysOff(DaysOff(LocalDate.of(2026, 12, 25), LocalDate.of(2027, 1, 10))), LocalDate.of(2026, 12, 25), lessonTime.toLocalDate(), {}) } }
    }
    @Test fun sheetTask() = snap(lessonTime) {
        Page { SheetBody { HomeworkForm(fixture(), null, "Алгебра", LocalDate.of(2026, 9, 17), lessonTime.toLocalDate(), 9, {}, {}) } }
    }
    @Test fun sheetLesson() = snap(lessonTime) {
        val slot = ScheduleEngine.slotsFor(fixture(), lessonTime.toLocalDate())[3]
        Page { SheetBody { LessonInfo(slot, lessonTime.toLocalDate(), homework().take(1).map { it.copy(subject = slot.lesson.name) }, {}, {}, {}, {}) } }
    }
    @Test fun sheetMenu() = snap(lessonTime) {
        Page { SheetBody { MenuContent(ReminderSettings(beforeEnd = 5), {}, {}, {}, {}, {}, {}, {}) } }
    }
    @Test fun sheetBackup() = snap(lessonTime) { Page { SheetBody { BackupForm("Копію збережено.", false, true, {}, {}, {}) } } }

    private fun hero(leftMs: Long) = HeroModel(
        kind = HeroKind.LESSON, title = "Українська мова", tag = "Урок 3 з 7", teacher = "Тетяна Іванівна",
        room = "9 клас", note = "", startMs = System.currentTimeMillis() + leftMs - 45 * 60_000L,
        endMs = System.currentTimeMillis() + leftMs, nextLabel = "Далі Українська література", nextTime = "11:20",
    )

    @Test fun heroCalm() = snap { PerervaTheme { Column(Modifier.background(Ink.paper).padding(18.dp)) { CountdownHero(hero(36 * 60_000L)) } } }
    @Test fun heroWarm() = snap { PerervaTheme { Column(Modifier.background(Ink.paper).padding(18.dp)) { CountdownHero(hero(4 * 60_000L)) } } }
    @Test fun heroCrazy() = snap { PerervaTheme { Column(Modifier.background(Ink.paper).padding(18.dp)) { CountdownHero(hero(6_000L)) } } }

}
