package ua.pererva.ui.setup

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.delay
import ua.pererva.data.ScheduleEngine
import ua.pererva.data.Timetable
import ua.pererva.data.TimetableStore
import ua.pererva.ui.components.DriftingBlobs
import ua.pererva.ui.components.PrimaryButton
import ua.pererva.ui.components.SecondaryButton
import ua.pererva.ui.components.StepDots
import ua.pererva.ui.components.WidgetPreview
import ua.pererva.ui.components.bouncyClick
import ua.pererva.ui.components.inspection
import ua.pererva.ui.components.staggerIn
import ua.pererva.ui.editors.BellsEditor
import ua.pererva.ui.editors.LessonsEditor
import ua.pererva.ui.importer.ImportController
import ua.pererva.ui.importer.ImportPreview
import ua.pererva.ui.importer.ImportState
import ua.pererva.ui.importer.ScanningDocument
import ua.pererva.ui.theme.Ink
import ua.pererva.ui.theme.Kelly
import ua.pererva.ui.theme.Palette
import ua.pererva.widget.ScheduleLine
import ua.pererva.widget.SchoolWidgetProvider
import ua.pererva.widget.WidgetState
import ua.pererva.widget.WidgetStateCalculator
import ua.pererva.widget.WidgetTheme
import java.time.LocalDateTime

private enum class Step { WELCOME, SOURCE, LESSONS, BELLS, WIDGET }

/**
 * First-run setup:
 *   Welcome → "Заповни розклад або скачай з Нових знань" → (manual: lessons → bells) → widget.
 * Importing from nz.ua fills lessons *and* bells, so those two steps are skipped.
 */
@Composable
fun SetupFlow(importer: ImportController, onPickPdf: () -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    var step by rememberSaveable { mutableStateOf(Step.WELCOME) }
    var manual by rememberSaveable { mutableStateOf(false) }
    var draft by remember { mutableStateOf(TimetableStore.load(context)) }

    // A PDF shared into the app jumps straight to the import step.
    LaunchedEffect(importer.state) {
        if (importer.state != ImportState.Idle && step == Step.WELCOME) step = Step.SOURCE
    }

    val order = if (manual) listOf(Step.WELCOME, Step.SOURCE, Step.LESSONS, Step.BELLS, Step.WIDGET)
    else listOf(Step.WELCOME, Step.SOURCE, Step.WIDGET)

    fun go(to: Step) {
        if (to == Step.WIDGET) TimetableStore.save(context, draft)
        step = to
    }
    fun back() {
        val i = order.indexOf(step)
        if (i > 0) step = order[i - 1]
        if (step == Step.SOURCE && importer.state is ImportState.Done) importer.reset()
    }
    BackHandler(enabled = step != Step.WELCOME) { back() }

    val blobColors = when (step) {
        Step.WELCOME -> listOf(Palette.sun.top, Palette.pink, Palette.mint.top)
        Step.SOURCE -> listOf(Palette.sky.bottom, Palette.sun.bottom, Palette.lime.bottom)
        Step.LESSONS -> listOf(Palette.mint.bottom, Palette.sky.top, Palette.pink)
        Step.BELLS -> listOf(Palette.lemon.top, Palette.mint.top, Palette.sky.bottom)
        Step.WIDGET -> listOf(Palette.lime.bottom, Palette.sun.top, Palette.crimson.bottom.copy(alpha = 0.6f))
    }

    Box(Modifier.fillMaxSize().background(Ink.paper)) {
        DriftingBlobs(blobColors)
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
            Row(
                Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AnimatedVisibility(step != Step.WELCOME, enter = fadeIn() + scaleIn(), exit = fadeOut() + scaleOut()) {
                    Box(
                        Modifier.size(44.dp).bouncyClick { back() }.clip(CircleShape).background(Ink.card.copy(alpha = 0.8f)),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Назад", tint = Ink.ink) }
                }
                Spacer(Modifier.weight(1f))
                StepDots(order.size, order.indexOf(step).coerceAtLeast(0), Modifier.padding(end = 10.dp))
            }

            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    val forward = targetState.ordinal > initialState.ordinal
                    val d = if (forward) 1 else -1
                    (slideInHorizontally(spring(dampingRatio = 0.85f, stiffness = 260f)) { it / 2 * d } + fadeIn(tween(260)) +
                        scaleIn(initialScale = 0.96f)) togetherWith
                        (slideOutHorizontally(tween(260)) { -it / 3 * d } + fadeOut(tween(200)) + scaleOut(targetScale = 0.96f))
                },
                label = "step",
                modifier = Modifier.weight(1f),
            ) { s ->
                when (s) {
                    Step.WELCOME -> WelcomeStep(onStart = { go(Step.SOURCE) })
                    Step.SOURCE -> SourceStep(
                        importer = importer,
                        onPickPdf = onPickPdf,
                        onManual = {
                            manual = true
                            if (draft.source == Timetable.Source.NZ_UA || draft.bells.isEmpty()) draft = Timetable.EMPTY
                            go(Step.LESSONS)
                        },
                        onImported = { tt ->
                            manual = false
                            draft = tt
                            go(Step.WIDGET)
                        },
                    )
                    Step.LESSONS -> StepPage(
                        title = "Заповни розклад уроків",
                        subtitle = "Обери день і натисни на рядок, щоб вписати предмет. Вчитель і кабінет — за бажанням.",
                        bottom = {
                            PrimaryButton(
                                if (draft.lessonCount == 0) "Додай хоча б один урок" else "Далі — дзвінки",
                                onClick = { go(Step.BELLS) },
                                enabled = draft.lessonCount > 0,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        },
                    ) {
                        LessonsEditor(draft, onChange = { draft = it }, modifier = Modifier.staggerIn(2))
                    }
                    Step.BELLS -> StepPage(
                        title = "Заповни розклад дзвінків",
                        subtitle = "Типові дзвінки вже стоять. Натисни на час, щоб змінити, або згенеруй усе за кілька секунд.",
                        bottom = { PrimaryButton("Далі", onClick = { go(Step.WIDGET) }, modifier = Modifier.fillMaxWidth()) },
                    ) {
                        BellsEditor(draft.bells, onChange = { draft = draft.copy(bells = it) }, modifier = Modifier.staggerIn(2))
                    }
                    Step.WIDGET -> WidgetStep(draft, onDone = onDone)
                }
            }
        }
    }
}

@Composable
internal fun StepPage(
    title: String,
    subtitle: String,
    bottom: @Composable () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp),
        ) {
            Spacer(Modifier.height(8.dp))
            Text(title, style = MaterialTheme.typography.headlineLarge, modifier = Modifier.staggerIn(0))
            Spacer(Modifier.height(8.dp))
            Text(subtitle, style = MaterialTheme.typography.bodyLarge, color = Ink.soft, modifier = Modifier.staggerIn(1))
            Spacer(Modifier.height(22.dp))
            content()
            Spacer(Modifier.height(24.dp))
        }
        Box(
            Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Ink.paper.copy(alpha = 0f), Ink.paper, Ink.paper)))
                .padding(horizontal = 22.dp, vertical = 14.dp),
        ) { bottom() }
    }
}

// ---------------------------------------------------------------- Welcome

@Composable
internal fun WelcomeStep(onStart: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 22.dp)) {
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            FloatingCards()
        }
        BouncyTitle("Перерва")
        Spacer(Modifier.height(10.dp))
        Text(
            "Розклад, дзвінки і живий таймер до кінця уроку — у застосунку та у віджеті на головному екрані.",
            style = MaterialTheme.typography.bodyLarge, color = Ink.soft,
            modifier = Modifier.staggerIn(8, startDelay = 120L),
        )
        Spacer(Modifier.height(28.dp))
        PrimaryButton("Почати", onClick = onStart, modifier = Modifier.fillMaxWidth().staggerIn(10, startDelay = 120L))
        Spacer(Modifier.height(18.dp))
    }
}

/** Title whose letters drop in one by one and settle with a spring. */
@Composable
private fun BouncyTitle(text: String) {
    val density = LocalDensity.current
    val preview = inspection()
    Row {
        text.forEachIndexed { i, ch ->
            val a = remember { Animatable(if (preview) 1f else 0f) }
            LaunchedEffect(Unit) {
                delay(250L + i * 70L)
                a.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 260f))
            }
            Text(
                ch.toString(),
                style = TextStyle(fontFamily = Kelly, fontSize = 64.sp, color = Ink.ink),
                modifier = Modifier.graphicsLayer {
                    alpha = a.value.coerceIn(0f, 1f)
                    translationY = (1f - a.value) * with(density) { -70.dp.toPx() }
                    rotationZ = (1f - a.value) * (if (i % 2 == 0) -25f else 25f)
                },
            )
        }
    }
}

private fun sampleLesson(theme: WidgetTheme, title: String, next: String, teacher: String) = WidgetState.Countdown(
    theme = theme, title = title, next = next, teacher = teacher,
    endsAt = LocalDateTime.now(),
    schedule = listOf(
        ScheduleLine("8:15 - 9:00", false), ScheduleLine("9:10 - 9:55", false),
        ScheduleLine("10:25 - 11:10", true), ScheduleLine("11:20 - 12:05", false), ScheduleLine("12:15 - 13:00", false),
    ),
    nextChange = LocalDateTime.now(),
)

@Composable
private fun FloatingCards() {
    val preview = inspection()
    val inf = rememberInfiniteTransition(label = "float")
    val t by inf.animateFloat(0f, (2 * Math.PI).toFloat(), infiniteRepeatable(tween(5200, easing = LinearEasing)), label = "t")
    val back = remember { sampleLesson(WidgetTheme.LESSON_42, "Алгебра", "наступний: Фізика", "Галина Петрівна") }
    val front = remember { sampleLesson(WidgetTheme.BREAK, "Перерва", "наступний: Біологія", "Наталія Михайлівна") }
    val enter = remember { Animatable(if (preview) 1f else 0f) }
    LaunchedEffect(Unit) { enter.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 120f)) }
    val density = LocalDensity.current
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        WidgetPreview(
            back, "42:05",
            Modifier
                .fillMaxWidth(0.86f)
                .graphicsLayer {
                    val px = with(density) { 1.dp.toPx() }
                    translationY = (-70 + kotlin.math.sin(t) * 8) * px + (1 - enter.value) * 200 * px
                    translationX = 26 * px
                    rotationZ = 7f + kotlin.math.sin(t) * 1.5f
                    alpha = enter.value.coerceIn(0f, 1f)
                    shadowElevation = 18 * px
                    shape = RoundedCornerShape(28.dp)
                    clip = true
                },
        )
        WidgetPreview(
            front, "5:00",
            Modifier
                .fillMaxWidth(0.86f)
                .graphicsLayer {
                    val px = with(density) { 1.dp.toPx() }
                    translationY = (60 + kotlin.math.sin(t + 2.2f) * 10) * px + (1 - enter.value) * 320 * px
                    translationX = -20 * px
                    rotationZ = -5f + kotlin.math.sin(t + 1f) * 1.8f
                    alpha = enter.value.coerceIn(0f, 1f)
                    shadowElevation = 28 * px
                    shape = RoundedCornerShape(28.dp)
                    clip = true
                },
        )
    }
}

// ---------------------------------------------------------------- Source

@Composable
internal fun SourceStep(
    importer: ImportController,
    onPickPdf: () -> Unit,
    onManual: () -> Unit,
    onImported: (Timetable) -> Unit,
) {
    val state = importer.state
    StepPage(
        title = "Заповни розклад\nабо скачай\nз Нових знань",
        subtitle = when (state) {
            is ImportState.Done -> "Готово! Ось що я знайшов у PDF. Перевір, і поїхали."
            ImportState.Working -> "Секунду, читаю таблицю…"
            else -> "Збережи розклад з nz.ua у PDF один раз — я розберу уроки, вчителів, кабінети й дзвінки, і вони повторюватимуться кожного тижня."
        },
        bottom = {
            when (state) {
                is ImportState.Done -> PrimaryButton("Все вірно, далі", onClick = { onImported(state.timetable) }, modifier = Modifier.fillMaxWidth())
                else -> {}
            }
        },
    ) {
        AnimatedContent(
            targetState = when (state) {
                ImportState.Working -> 1
                is ImportState.Done -> 2
                else -> 0
            },
            transitionSpec = { (fadeIn(tween(300)) + scaleIn(initialScale = 0.92f)) togetherWith (fadeOut(tween(200)) + scaleOut(targetScale = 1.04f)) },
            label = "src",
        ) { s ->
            when (s) {
                1 -> Column(Modifier.fillMaxWidth().padding(top = 30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    ScanningDocument()
                    Spacer(Modifier.height(22.dp))
                    Text("Розбираю уроки, вчителів і дзвінки", style = MaterialTheme.typography.titleMedium)
                }
                2 -> {
                    val tt = (state as? ImportState.Done)?.timetable
                    if (tt != null) Column {
                        ImportPreview(tt)
                        Spacer(Modifier.height(14.dp))
                        Text(
                            "Обрати інший файл",
                            style = MaterialTheme.typography.labelLarge, color = Ink.soft,
                            modifier = Modifier.bouncyClick { onPickPdf() }.padding(vertical = 10.dp, horizontal = 4.dp),
                        )
                    }
                }
                else -> SourceOptions(state as? ImportState.Failed, onPickPdf, onManual)
            }
        }
    }
}

@Composable
private fun SourceOptions(failed: ImportState.Failed?, onPickPdf: () -> Unit, onManual: () -> Unit) {
    val context = LocalContext.current
    var howTo by rememberSaveable { mutableStateOf(false) }
    val shake = remember { Animatable(0f) }
    LaunchedEffect(failed) {
        if (failed != null) {
            for (x in listOf(14f, -12f, 9f, -6f, 3f, 0f)) shake.animateTo(x, tween(55))
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AnimatedVisibility(failed != null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .graphicsLayer { translationX = shake.value * density }
                    .clip(RoundedCornerShape(18.dp))
                    .background(Ink.danger.copy(alpha = 0.09f))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.ErrorOutline, null, tint = Ink.danger)
                Spacer(Modifier.width(10.dp))
                Text(failed?.message.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = Ink.danger)
            }
        }

        // nz.ua import
        Column(
            Modifier
                .staggerIn(2)
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(Brush.verticalGradient(listOf(Palette.sun.top.copy(alpha = 0.35f), Ink.card)))
                .border(1.dp, Ink.line, RoundedCornerShape(28.dp))
                .padding(20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(46.dp).clip(CircleShape).background(Palette.sun.top), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Download, null, tint = Ink.ink)
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text("Скачати з Нових знань", style = MaterialTheme.typography.titleLarge)
                    Text("nz.ua · один PDF на весь рік", style = MaterialTheme.typography.labelMedium, color = Ink.soft)
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "Уроки, вчителі, кабінети й час дзвінків заповняться самі — і повторюватимуться щотижня.",
                style = MaterialTheme.typography.bodyMedium, color = Ink.soft,
            )
            Spacer(Modifier.height(16.dp))
            PrimaryButton("Обрати PDF", onClick = onPickPdf, modifier = Modifier.fillMaxWidth())
            Row(
                Modifier.fillMaxWidth().bouncyClick { howTo = !howTo }.padding(top = 14.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Як отримати PDF?", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                val rot by androidx.compose.animation.core.animateFloatAsState(if (howTo) 180f else 0f, label = "rot")
                Icon(Icons.Rounded.KeyboardArrowDown, null, Modifier.graphicsLayer { rotationZ = rot })
            }
            AnimatedVisibility(howTo, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    HowToLine(1, "Зайди на nz.ua під своїм акаунтом учня чи батьків.")
                    HowToLine(2, "Відкрий розклад і натисни «Для друку» на сайті.")
                    HowToLine(3, "Збережи сторінку як PDF — підійде будь-який тиждень, розклад однаковий увесь рік.")
                    HowToLine(4, "Повернись сюди й натисни «Обрати PDF». Або просто «Поділитися» файлом у «Перерву».")
                    SecondaryButton(
                        "Відкрити nz.ua", icon = Icons.AutoMirrored.Rounded.OpenInNew,
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://nz.ua")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        // Manual
        Row(
            Modifier
                .staggerIn(3)
                .fillMaxWidth()
                .bouncyClick(pressedScale = 0.97f, onClick = onManual)
                .clip(RoundedCornerShape(28.dp))
                .background(Ink.card)
                .border(1.dp, Ink.line, RoundedCornerShape(28.dp))
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(46.dp).clip(CircleShape).background(Palette.mint.top.copy(alpha = 0.5f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.EditNote, null, tint = Ink.ink)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("Заповнити вручну", style = MaterialTheme.typography.titleLarge)
                Text("Уроки на кожен день, потім дзвінки", style = MaterialTheme.typography.labelMedium, color = Ink.soft)
            }
        }
    }
}

@Composable
private fun HowToLine(n: Int, text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Box(Modifier.size(22.dp).clip(CircleShape).background(Ink.ink), contentAlignment = Alignment.Center) {
            Text("$n", style = MaterialTheme.typography.labelSmall, color = Color.White)
        }
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

// ---------------------------------------------------------------- Widget

@Composable
internal fun WidgetStep(tt: Timetable, onDone: () -> Unit) {
    val context = LocalContext.current
    var widgets by remember { mutableIntStateOf(SchoolWidgetProvider.widgetCount(context)) }
    LifecycleResumeEffect(Unit) {
        widgets = SchoolWidgetProvider.widgetCount(context)
        onPauseOrDispose { }
    }
    // Poll briefly after the pin dialog: launchers add the widget without pausing us.
    var polling by remember { mutableIntStateOf(0) }
    LaunchedEffect(polling) {
        if (polling == 0) return@LaunchedEffect
        repeat(20) {
            delay(500)
            widgets = SchoolWidgetProvider.widgetCount(context)
            if (widgets > 0) return@LaunchedEffect
        }
    }

    val preview = remember(tt) {
        val now = LocalDateTime.now()
        val s = WidgetStateCalculator.compute(tt, now)
        // Outside school hours show what a lesson looks like — it's the more interesting state.
        if (s is WidgetState.Countdown) s to SchoolWidgetProvider.formatMinutes(java.time.Duration.between(now, s.endsAt))
        else {
            val first = tt.days.values.firstNotNullOfOrNull { l -> l.firstOrNull { it != null } }
            sampleLesson(
                WidgetTheme.LESSON_25, first?.name ?: "Урок", "наступний: …", first?.teacherShort ?: "",
            ).copy(
                schedule = tt.bells.take(5).mapIndexed { i, b ->
                    ScheduleLine(ScheduleEngine.hm(b.start) + " - " + ScheduleEngine.hm(b.end), i == 0)
                },
            ) to "25хв"
        }
    }
    val inf = rememberInfiniteTransition(label = "w")
    val bob by inf.animateFloat(-1f, 1f, infiniteRepeatable(tween(2200), RepeatMode.Reverse), label = "bob")
    val pinned = widgets > 0

    StepPage(
        title = "Постав віджет на головний екран",
        subtitle = "Він сам перемикається між уроком і перервою, змінює колір, коли до дзвінка лишається мало, і рахує секунди.",
        bottom = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!pinned && SchoolWidgetProvider.isPinSupported(context)) {
                    PrimaryButton(
                        "Додати віджет", icon = Icons.Rounded.Widgets,
                        onClick = { if (SchoolWidgetProvider.requestPin(context)) polling++ },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    SecondaryButton("Пізніше", onClick = onDone, modifier = Modifier.fillMaxWidth())
                } else {
                    PrimaryButton("Готово", onClick = onDone, modifier = Modifier.fillMaxWidth())
                }
            }
        },
    ) {
        val density = LocalDensity.current
        WidgetPreview(
            preview.first, preview.second,
            Modifier
                .staggerIn(2)
                .graphicsLayer {
                    translationY = bob * with(density) { 6.dp.toPx() }
                    rotationZ = bob * 0.8f
                    shadowElevation = with(density) { 20.dp.toPx() }
                    shape = RoundedCornerShape(28.dp)
                    clip = true
                },
        )
        Spacer(Modifier.height(22.dp))
        AnimatedContent(pinned, label = "pinned") { ok ->
            if (ok) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Palette.duoGreen.copy(alpha = 0.14f)).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.CheckCircle, null, tint = Palette.duoGreen)
                    Spacer(Modifier.width(10.dp))
                    Text("Віджет уже на головному екрані", style = MaterialTheme.typography.titleSmall)
                }
            } else {
                Text(
                    "Або вручну: утримуй палець на порожньому місці головного екрана → «Віджети» → «Перерва».",
                    style = MaterialTheme.typography.bodyMedium, color = Ink.soft, modifier = Modifier.staggerIn(3),
                )
            }
        }
    }
}
