package ua.pererva.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import ua.pererva.ui.theme.Corner
import ua.pererva.ui.theme.Ink

/** Clickable with a springy "press-in" instead of a ripple. */
fun Modifier.bouncyClick(enabled: Boolean = true, pressedScale: Float = 0.95f, onClick: () -> Unit): Modifier = composed {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) pressedScale else 1f,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = 700f),
        label = "press",
    )
    this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .clickable(interactionSource = interaction, indication = null, enabled = enabled, onClick = onClick)
}

/** Fades + slides an element in, [index] steps after the screen appears (staggered lists). */
fun Modifier.staggerIn(index: Int, step: Long = 70L, startDelay: Long = 60L, distance: Dp = 28.dp): Modifier = composed {
    // Previews / screenshot tests have no running clock: show the settled state.
    val settled = inspection()
    val progress = remember { Animatable(if (settled) 1f else 0f) }
    LaunchedEffect(Unit) {
        delay(startDelay + index * step)
        progress.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 170f))
    }
    val px = with(LocalDensity.current) { distance.toPx() }
    graphicsLayer {
        alpha = progress.value.coerceIn(0f, 1f)
        translationY = (1f - progress.value) * px
    }
}

@Composable
fun inspection(): Boolean = LocalInspectionMode.current

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    container: Color = Ink.accent,
    content: Color = Ink.onInk,
) {
    // Disabled is a quiet, opaque surface: it should read as "not yet", not as a faded yellow.
    val bg by animateColorAsState(if (enabled) container else Ink.chip, label = "btn")
    val fg by animateColorAsState(if (enabled) content else Ink.faint, label = "btnfg")
    Row(
        modifier
            .height(56.dp)
            .bouncyClick(enabled = enabled, onClick = onClick)
            .clip(Corner.control)
            .background(bg)
            .padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = fg, modifier = Modifier.size(20.dp))
            Box(Modifier.width(10.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, color = fg)
    }
}

/** The second choice next to a [PrimaryButton]: an outline only, so the yellow one stays the loudest. */
@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    Row(
        modifier
            .height(56.dp)
            .bouncyClick(onClick = onClick)
            .clip(Corner.control)
            .border(1.dp, Ink.line, Corner.control)
            .padding(horizontal = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = Ink.ink, modifier = Modifier.size(20.dp))
            Box(Modifier.width(10.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, color = Ink.ink, textAlign = TextAlign.Center)
    }
}

/**
 * A short label: "УРОК 3 З 7", "ЗАРАЗ", a lesson note. Plain small caps by default. Pass [bg] only
 * when the label sits on a busy surface or is itself the thing to press; it then gets a small
 * squared plate, never a capsule.
 */
@Composable
fun Tag(text: String, modifier: Modifier = Modifier, fg: Color = Ink.soft, bg: Color = Color.Transparent) {
    val plain = bg == Color.Transparent
    Box(
        modifier
            .clip(Corner.tag)
            .background(bg)
            .padding(horizontal = if (plain) 0.dp else 8.dp, vertical = if (plain) 0.dp else 4.dp),
    ) {
        Text(text, style = MaterialTheme.typography.labelSmall, color = fg, maxLines = 1)
    }
}

/**
 * Progress of the setup flow: one bar per step. Done steps are ink, the current one fills with the
 * accent, the ones ahead are a hairline.
 */
@Composable
fun StepBars(count: Int, current: Int, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(count) { i ->
            val fill by animateFloatAsState(if (i <= current) 1f else 0f, tween(320), label = "bar")
            val c by animateColorAsState(if (i == current) Ink.accent else Ink.ink, tween(320), label = "barc")
            Box(Modifier.width(22.dp).height(3.dp).clip(RoundedCornerShape(2.dp)).background(Ink.line)) {
                Box(Modifier.fillMaxWidth(fill).fillMaxHeight().background(c))
            }
        }
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(text.uppercase(), style = MaterialTheme.typography.labelSmall, color = Ink.soft, modifier = modifier.fillMaxWidth())
}

/** A one-pixel rule between rows of a list. */
@Composable
fun Hairline(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(Ink.line))
}
