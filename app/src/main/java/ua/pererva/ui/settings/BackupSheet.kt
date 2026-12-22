package ua.pererva.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ua.pererva.data.Backup
import ua.pererva.data.daysCount
import ua.pererva.data.lessonsCount
import ua.pererva.data.tasksCount
import ua.pererva.ui.components.AppSheet
import ua.pererva.ui.components.PrimaryButton
import ua.pererva.ui.components.SecondaryButton
import ua.pererva.ui.components.SheetTitle
import ua.pererva.ui.theme.Ink
import java.io.IOException

private fun readBackup(context: Context, uri: Uri): Backup.Content {
    val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            out.write(buf, 0, n)
            if (out.size() > Backup.MAX_BYTES) throw Backup.BadFile("Файл завеликий, це не копія з «Перерви».")
        }
        out.toByteArray()
    } ?: throw IOException("no stream")
    return Backup.read(String(bytes, Charsets.UTF_8))
}

/** Save everything to a file, bring it back, or send the week as text. Nothing leaves the phone by itself. */
@Composable
fun BackupSheet(current: Backup.Content, onRestore: (Backup.Content) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    var found by remember { mutableStateOf<Backup.Content?>(null) }

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(Backup.MIME)) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    (context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("no stream"))
                        .use { it.write(Backup.write(current).toByteArray()) }
                }.isSuccess
            }
            failed = !ok
            message = if (ok) "Копію збережено." else "Не вдалося записати файл. Обери інше місце."
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            withContext(Dispatchers.IO) { runCatching { readBackup(context, uri) } }
                .onSuccess { found = it; message = null }
                .onFailure {
                    failed = true
                    message = (it as? Backup.BadFile)?.message ?: "Не вдалося відкрити файл."
                }
        }
    }

    AppSheet(onDismiss) {
        val content = found
        if (content != null) RestoreForm(content, onRestore = { onRestore(content); onDismiss() }, onCancel = { found = null })
        else BackupForm(
            message, failed,
            canShare = current.timetable.lessonCount > 0,
            onSave = { runCatching { save.launch(Backup.fileName(current.timetable)) } },
            // Some file managers don't know the type of a .json file, so any file may be picked and is checked after.
            onOpen = { runCatching { open.launch(arrayOf("*/*")) } },
            onShare = {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, Backup.asText(current.timetable))
                runCatching { context.startActivity(Intent.createChooser(send, "Надіслати розклад")) }
            },
        )
    }
}

@Composable
internal fun BackupForm(message: String?, failed: Boolean, canShare: Boolean, onSave: () -> Unit, onOpen: () -> Unit, onShare: () -> Unit) {
    Column {
        SheetTitle("Копія і обмін", "У файлі буде все: уроки, дзвінки, канікули, завдання й нагадування.")
        PrimaryButton("Зберегти копію у файл", onClick = onSave, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
        SecondaryButton("Відновити з копії", onClick = onOpen, modifier = Modifier.fillMaxWidth())
        if (message != null) Text(
            message, style = MaterialTheme.typography.bodyMedium, color = if (failed) Ink.danger else Ink.accent,
            modifier = Modifier.padding(top = 12.dp).semantics { liveRegion = LiveRegionMode.Polite },
        )
        if (canShare) {
            Spacer(Modifier.height(24.dp))
            Text(
                "Однокласникам простіше надіслати розклад текстом: предмети, кабінети й час дзвінків.",
                style = MaterialTheme.typography.bodyMedium, color = Ink.soft,
            )
            Spacer(Modifier.height(12.dp))
            SecondaryButton("Надіслати розклад", onClick = onShare, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
internal fun RestoreForm(found: Backup.Content, onRestore: () -> Unit, onCancel: () -> Unit) {
    Column {
        val tt = found.timetable
        SheetTitle(
            "Відновити копію?",
            listOfNotNull(
                tt.className.takeIf { it.isNotBlank() }, lessonsCount(tt.lessonCount), daysCount(tt.schoolDays),
                tasksCount(found.homework.size).takeIf { found.homework.isNotEmpty() },
            ).joinToString(", "),
        )
        Text("Теперішній розклад, завдання й нагадування буде замінено.", style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(20.dp))
        PrimaryButton("Відновити", onClick = onRestore, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
        SecondaryButton("Скасувати", onClick = onCancel, modifier = Modifier.fillMaxWidth())
    }
}
