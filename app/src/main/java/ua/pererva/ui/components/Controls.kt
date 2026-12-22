package ua.pererva.ui.components

import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ua.pererva.ui.theme.Corner
import ua.pererva.ui.theme.Ink

/** Accessibility → "Remove animations" is on: keep the countdown, drop the shaking and floating. */
@Composable
fun reducedMotion(): Boolean {
    val context = LocalContext.current
    return remember {
        runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false)
    }
}

/** A bottom sheet with a title. The content scrolls, so nothing is cut off on a small screen or with large text. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Ink.paper,
    ) { SheetBody(content) }
}

/** What an [AppSheet] shows; separate so the screenshot tests can draw it without a window. */
@Composable
fun SheetBody(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp)
            .navigationBarsPadding()
            .padding(bottom = 18.dp),
        content = content,
    )
}

@Composable
fun SheetTitle(title: String, subtitle: String? = null) {
    Text(title, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
    if (subtitle != null) {
        Spacer(Modifier.height(4.dp))
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Ink.soft)
    }
    Spacer(Modifier.height(16.dp))
}

private val markWidth = 24.dp

/** Two or three views of the same page. Same yellow mark as the bottom bar, so it reads as "tabs". */
@Composable
fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val item = maxWidth / options.size
        val x by animateDpAsState(item * selected + (item - markWidth) / 2, spring(dampingRatio = 0.8f, stiffness = 400f), label = "segx")
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            options.forEachIndexed { i, text ->
                val fg by animateColorAsState(if (i == selected) Ink.ink else Ink.soft, tween(200), label = "segfg")
                Box(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .bouncyClick(role = Role.Tab) { onSelect(i) }
                        .semantics { this.selected = i == selected },
                    contentAlignment = Alignment.Center,
                ) { Text(text, style = MaterialTheme.typography.titleMedium, color = fg) }
            }
        }
        Hairline(Modifier.align(Alignment.BottomStart))
        Box(Modifier.align(Alignment.BottomStart).offset(x = x).width(markWidth).height(2.dp).background(Ink.accent))
    }
}

/** One answer out of a few. The chosen one is an ink plate, the rest are outlines. */
@Composable
fun Choice(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val bg by animateColorAsState(if (selected) Ink.ink else Color.Transparent, tween(160), label = "chbg")
    val fg by animateColorAsState(if (selected) Ink.onInk else Ink.ink, tween(160), label = "chfg")
    Box(
        modifier
            .heightIn(min = 44.dp)
            .widthIn(min = 48.dp)
            .bouncyClick(role = Role.RadioButton, onClick = onClick)
            .semantics { this.selected = selected }
            .clip(Corner.control)
            .background(bg)
            .border(1.dp, if (selected) Ink.ink else Ink.line, Corner.control)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = MaterialTheme.typography.labelLarge, color = fg, textAlign = TextAlign.Center) }
}

/** «Урок  −  30 хв  +» */
@Composable
fun Stepper(label: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 52.dp).semantics { stateDescription = value },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        RoundIcon(Icons.Rounded.Remove, "$label: менше", onMinus)
        Text(value, style = MaterialTheme.typography.labelLarge, modifier = Modifier.widthIn(min = 58.dp), textAlign = TextAlign.Center)
        RoundIcon(Icons.Rounded.Add, "$label: більше", onPlus)
    }
}

@Composable
private fun RoundIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, about: String, onClick: () -> Unit) {
    Box(Modifier.size(48.dp).bouncyClick(onClick = onClick), contentAlignment = Alignment.Center) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(Ink.chip), contentAlignment = Alignment.Center) {
            Icon(icon, about, Modifier.size(18.dp), tint = Ink.ink)
        }
    }
}

/** A quiet action: accent text with room for a thumb around it. */
@Composable
fun TextAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = Ink.accent) {
    Box(
        modifier.heightIn(min = 48.dp).bouncyClick(onClick = onClick).padding(horizontal = 6.dp),
        contentAlignment = Alignment.CenterStart,
    ) { Text(text, style = MaterialTheme.typography.labelLarge, color = color) }
}

/** The ring you tick when a task is done. */
@Composable
fun DoneRing(done: Boolean, about: String, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val fill by animateColorAsState(if (done) Ink.accent else Color.Transparent, tween(180), label = "ring")
    Box(
        modifier
            .size(48.dp)
            .bouncyClick(role = Role.Checkbox, pressedScale = 0.8f, onClick = onToggle)
            .semantics { contentDescription = about; stateDescription = if (done) "зроблено" else "не зроблено" },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(24.dp).clip(CircleShape).background(fill).border(2.dp, if (done) Ink.accent else Ink.faint, CircleShape),
            contentAlignment = Alignment.Center,
        ) { if (done) Icon(Icons.Rounded.Check, null, Modifier.size(16.dp), tint = Ink.onInk) }
    }
}

/** The mascot, floating like on the widget. */
@Composable
fun Owl(image: Int, modifier: Modifier = Modifier) {
    val still = inspection() || reducedMotion()
    val lift = if (still) 0f else rememberInfiniteTransition(label = "owl").animateFloat(
        0f, 1f, infiniteRepeatable(tween(1300, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "lift",
    ).value
    Image(painterResource(image), null, modifier.graphicsLayer { translationY = -lift * 6.dp.toPx() })
}
