package ua.pererva.ui.importer

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ua.pererva.data.Timetable
import ua.pererva.parser.NzTimetableParser
import ua.pererva.parser.PdfImporter

sealed interface ImportState {
    data object Idle : ImportState
    data object Working : ImportState
    data class Done(val timetable: Timetable) : ImportState
    data class Failed(val message: String) : ImportState
}

/** Runs the PDF import off the main thread and exposes its progress to Compose. */
@Stable
class ImportController(private val context: Context, private val scope: CoroutineScope) {
    var state by mutableStateOf<ImportState>(ImportState.Idle)
        private set

    fun start(uri: Uri) {
        if (state == ImportState.Working) return
        state = ImportState.Working
        scope.launch {
            val started = SystemClock.uptimeMillis()
            val result = withContext(Dispatchers.IO) { runCatching { PdfImporter.import(context, uri) } }
            // Let the scanning animation play for a moment even on fast phones.
            val elapsed = SystemClock.uptimeMillis() - started
            if (elapsed < 1500) delay(1500 - elapsed)
            state = result.fold(
                onSuccess = { ImportState.Done(it.timetable) },
                onFailure = {
                    ImportState.Failed(
                        (it as? NzTimetableParser.ParseException)?.message
                            ?: "Не вдалося прочитати PDF. Спробуй ще раз або заповни вручну.",
                    )
                },
            )
        }
    }

    fun reset() {
        state = ImportState.Idle
    }
}
