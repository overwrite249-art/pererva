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
import ua.pererva.data.Timetable
import ua.pererva.parser.NzTimetableParser
import ua.pererva.ui.components.DriftingBlobs
import ua.pererva.ui.components.PrimaryButton
import ua.pererva.ui.countdown.CountdownHero
import ua.pererva.ui.countdown.HeroKind
import ua.pererva.ui.countdown.HeroModel
import ua.pererva.ui.editors.BellsEditor
import ua.pererva.ui.editors.LessonsEditor
import ua.pererva.ui.home.HomeScreen
import ua.pererva.ui.importer.ImportController
import ua.pererva.ui.importer.ImportPreview
import ua.pererva.ui.setup.SourceStep
import ua.pererva.ui.setup.StepPage
import ua.pererva.ui.setup.WelcomeStep
import ua.pererva.ui.setup.WidgetStep
import ua.pererva.ui.theme.Ink
import ua.pererva.ui.theme.Palette
import ua.pererva.ui.theme.PerervaTheme
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime

/** Renders the main screens to PNG (see docs/screens). Run: ./gradlew recordPaparazziDebug */
class ScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_6, theme = "android:Theme.Material.Light.NoActionBar", maxPercentDifference = 1.0)

    /** Snapshot with LocalInspectionMode on, so entrance animations render in their settled state. */
    private fun snap(content: @Composable () -> Unit) = paparazzi.snapshot {
        CompositionLocalProvider(LocalInspectionMode provides true) { content() }
    }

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
    private fun Page(blobs: List<androidx.compose.ui.graphics.Color>, content: @Composable () -> Unit) = PerervaTheme {
        Box(Modifier.fillMaxSize().background(Ink.paper)) {
            DriftingBlobs(blobs)
            Box(Modifier.padding(top = 40.dp)) { content() }
        }
    }

    @Test fun setup1Welcome() = snap {
        Page(listOf(Palette.sun.top, Palette.pink, Palette.mint.top)) { WelcomeStep(onStart = {}) }
    }

    @Test fun setup2Source() = snap {
        Page(listOf(Palette.sky.bottom, Palette.sun.bottom, Palette.lime.bottom)) {
            val ctx = LocalContext.current
            val scope = rememberCoroutineScope()
            SourceStep(remember { ImportController(ctx, scope) }, {}, {}, {})
        }
    }

    @Test fun setup3Imported() = snap {
        Page(listOf(Palette.sky.bottom, Palette.sun.bottom, Palette.lime.bottom)) {
            StepPage(
                "Заповни розклад\nабо скачай\nз Нових знань", "Готово! Ось що я знайшов у PDF. Перевір, і поїхали.",
                bottom = { PrimaryButton("Все вірно, далі", {}, Modifier.fillMaxWidth()) },
            ) { ImportPreview(fixture()) }
        }
    }

    @Test fun setup4Lessons() = snap {
        Page(listOf(Palette.mint.bottom, Palette.sky.top, Palette.pink)) {
            StepPage("Заповни розклад уроків", "Обери день і натисни на рядок, щоб вписати предмет.", bottom = {
                PrimaryButton("Далі — дзвінки", {}, Modifier.fillMaxWidth())
            }) {
                val tt = fixture()
                LessonsEditor(tt.copy(days = tt.days - DayOfWeek.FRIDAY + (LocalDate.now().dayOfWeek to tt.lessonsOn(DayOfWeek.TUESDAY).take(4))), {})
            }
        }
    }

    @Test fun setup5Bells() = snap {
        Page(listOf(Palette.lemon.top, Palette.mint.top, Palette.sky.bottom)) {
            StepPage("Заповни розклад дзвінків", "Типові дзвінки вже стоять. Натисни на час, щоб змінити.", bottom = {
                PrimaryButton("Далі", {}, Modifier.fillMaxWidth())
            }) { BellsEditor(Timetable.DEFAULT_BELLS, {}) }
        }
    }

    @Test fun setup6Widget() = snap {
        Page(listOf(Palette.lime.bottom, Palette.sun.top, Palette.crimson.bottom)) { WidgetStep(liveTimetable(), onDone = {}) }
    }

    @Test fun homeNow() = snap {
        PerervaTheme { HomeScreen(liveTimetable(), {}, {}, {}, 0) }
    }

    @Test fun homeDayOver() = snap {
        val tt = fixture()
        val tomorrow = LocalDate.now().plusDays(1).dayOfWeek
        PerervaTheme { HomeScreen(tt.copy(days = mapOf(tomorrow to tt.lessonsOn(DayOfWeek.MONDAY))), {}, {}, {}, 0) }
    }

    @Test fun homeLessons() = snap {
        PerervaTheme {
            Box(Modifier.fillMaxSize().background(Ink.paper).padding(18.dp)) { LessonsEditor(fixture(), {}) }
        }
    }

    private fun hero(leftMs: Long) = HeroModel(
        kind = HeroKind.LESSON, title = "Українська мова", tag = "УРОК 3 З 7", teacher = "Тетяна Іванівна",
        room = "9 клас", note = "", startMs = System.currentTimeMillis() + leftMs - 45 * 60_000L,
        endMs = System.currentTimeMillis() + leftMs, nextLabel = "Далі: Українська література", nextTime = "11:20",
    )

    @Test fun heroCalm() = snap { PerervaTheme { Column(Modifier.background(Ink.paper).padding(18.dp)) { CountdownHero(hero(36 * 60_000L)) } } }
    @Test fun heroWarm() = snap { PerervaTheme { Column(Modifier.background(Ink.paper).padding(18.dp)) { CountdownHero(hero(4 * 60_000L)) } } }
    @Test fun heroCrazy() = snap { PerervaTheme { Column(Modifier.background(Ink.paper).padding(18.dp)) { CountdownHero(hero(6_000L)) } } }

}
