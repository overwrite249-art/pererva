package ua.pererva.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import ua.pererva.data.HomeworkStore
import ua.pererva.data.TimetableStore
import ua.pererva.reminders.BellReminders
import ua.pererva.ui.components.PrimaryButton
import ua.pererva.ui.components.SecondaryButton
import ua.pererva.ui.home.HomeScreen
import ua.pererva.ui.importer.ImportController
import ua.pererva.ui.importer.ImportPreview
import ua.pererva.ui.importer.ImportState
import ua.pererva.ui.importer.ScanningDocument
import ua.pererva.ui.setup.SetupFlow
import ua.pererva.ui.theme.Ink

/** Root: first-run setup, then the home screen. [incomingPdf] is a PDF shared/opened into the app. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PerervaApp(incomingPdf: Uri?, onIncomingHandled: () -> Unit, incomingTab: String? = null, onTabHandled: () -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val importer = remember { ImportController(context.applicationContext, scope) }
    var onboarded by remember { mutableStateOf(TimetableStore.isOnboarded(context)) }
    var celebrate by remember { mutableIntStateOf(0) }
    val stored by TimetableStore.timetable.collectAsState()
    val tt = stored ?: remember { TimetableStore.load(context) }
    val tasks by HomeworkStore.items.collectAsState()
    val homework = tasks ?: remember { HomeworkStore.load(context) }
    val savedReminders by BellReminders.settings.collectAsState()
    val reminders = savedReminders ?: remember { BellReminders.load(context) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importer.start(uri)
    }
    val pickPdf = { runCatching { picker.launch(arrayOf("application/pdf")) } }

    LaunchedEffect(incomingPdf) {
        if (incomingPdf != null) {
            importer.start(incomingPdf)
            onIncomingHandled()
        }
    }

    AnimatedContent(
        targetState = onboarded,
        transitionSpec = {
            (fadeIn(tween(450)) + scaleIn(spring(dampingRatio = 0.8f, stiffness = 200f), initialScale = 0.9f)) togetherWith
                (fadeOut(tween(250)) + scaleOut(targetScale = 1.08f))
        },
        label = "root",
    ) { done ->
        if (!done) {
            SetupFlow(
                importer = importer,
                onPickPdf = { pickPdf() },
                onDone = {
                    importer.reset()
                    TimetableStore.setOnboarded(context, true)
                    onboarded = true
                    celebrate++
                },
            )
        } else {
            HomeScreen(
                tt = tt,
                onChange = { TimetableStore.save(context, it) },
                onImportPdf = { pickPdf() },
                onRestartSetup = {
                    TimetableStore.setOnboarded(context, false)
                    onboarded = false
                },
                confettiTrigger = celebrate,
                homework = homework,
                onHomework = { HomeworkStore.save(context, it) },
                reminders = reminders,
                onReminders = { BellReminders.save(context, it) },
                onRestore = {
                    TimetableStore.save(context, it.timetable)
                    HomeworkStore.save(context, it.homework)
                    BellReminders.save(context, it.reminders)
                },
                incomingTab = incomingTab,
                onTabHandled = onTabHandled,
            )
        }
    }

    // Re-import from the home screen: show progress and ask before replacing.
    if (onboarded && importer.state != ImportState.Idle) {
        val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(onDismissRequest = { importer.reset() }, sheetState = sheet, containerColor = Ink.paper) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                when (val s = importer.state) {
                    ImportState.Working -> {
                        ScanningDocument()
                        Text("Читаю розклад з nz.ua…", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(10.dp))
                    }
                    is ImportState.Done -> {
                        Text("Знайшов новий розклад", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.fillMaxWidth())
                        ImportPreview(s.timetable)
                        PrimaryButton(
                            "Замінити мій розклад",
                            onClick = {
                                TimetableStore.save(context, s.timetable.keepingSpecialDaysOf(tt))
                                importer.reset()
                                celebrate++
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        SecondaryButton("Скасувати", onClick = { importer.reset() }, modifier = Modifier.fillMaxWidth())
                    }
                    is ImportState.Failed -> {
                        Text("Не вийшло", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.fillMaxWidth())
                        Text(s.message, style = MaterialTheme.typography.bodyMedium, color = Ink.soft, modifier = Modifier.fillMaxWidth())
                        PrimaryButton("Обрати інший файл", onClick = { importer.reset(); pickPdf() }, modifier = Modifier.fillMaxWidth())
                    }
                    ImportState.Idle -> {}
                }
            }
        }
    }
}

