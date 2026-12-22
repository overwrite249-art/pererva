package ua.pererva.ui.home

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import ua.pererva.ui.components.inspection
import ua.pererva.update.Updater

/** "Є нова версія" card: checks GitHub Releases once per app start, downloads + installs on tap. */
@Composable
internal fun UpdateCard() {
    if (inspection()) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var release by remember { mutableStateOf<Updater.Release?>(null) }
    var progress by remember { mutableStateOf<Float?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { release = Updater.check(context) }
    val r = release ?: return
    Spacer(Modifier.height(6.dp))
    HintCard(
        title = "Нова версія " + r.version,
        text = when {
            error != null -> "Не вийшло: " + error + ". Спробуй ще раз"
            progress != null -> "Завантажую… " + ((progress!! * 100).toInt()) + "%"
            !Updater.canInstall(context) -> "Дозволь Перерві встановлювати оновлення, і повернись сюди"
            else -> "Скачати й встановити поверх, розклад збережеться"
        },
        button = if (!Updater.canInstall(context)) "Дозволити" else "Оновити",
        onClick = {
            if (!Updater.canInstall(context)) { Updater.openInstallPermission(context); return@HintCard }
            if (progress != null) return@HintCard
            error = null
            progress = 0f
            scope.launch {
                runCatching { Updater.downloadAndInstall(context, r) { progress = it } }
                    .onFailure { error = it.message ?: it.javaClass.simpleName }
                progress = null
            }
        },
    )
    Spacer(Modifier.height(10.dp))
}
