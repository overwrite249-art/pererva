package ua.pererva.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import ua.pererva.ui.theme.Ink
import kotlin.math.cos
import kotlin.math.sin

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
    val bg by animateColorAsState(if (enabled) container else Ink.faint.copy(alpha = 0.5f), label = "btn")
    Row(
        modifier = modifier
            .height(58.dp)
            .bouncyClick(enabled = enabled, onClick = onClick)
            .clip(RoundedCornerShape(20.dp))
            .background(bg)
            .padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = content, modifier = Modifier.size(20.dp))
            Box(Modifier.width(10.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, color = content)
    }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    Row(
        modifier = modifier
            .height(58.dp)
            .bouncyClick(onClick = onClick)
            .clip(RoundedCornerShape(20.dp))
            .background(Ink.card)
            .border(1.5.dp, Ink.line, RoundedCornerShape(20.dp))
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

@Composable
fun Pill(text: String, modifier: Modifier = Modifier, bg: Color = Ink.chip, fg: Color = Ink.ink) {
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(text, style = MaterialTheme.typography.labelSmall, color = fg, maxLines = 1)
    }
}

/**
 * Slow-drifting soft colour blobs on paper — the light, airy background of the setup screens.
 * Colours animate when the step changes.
 */
@Composable
fun DriftingBlobs(colors: List<Color>, modifier: Modifier = Modifier) {
    val c0 by animateColorAsState(colors[0], tween(900), label = "b0")
    val c1 by animateColorAsState(colors[1], tween(900), label = "b1")
    val c2 by animateColorAsState(colors[2], tween(900), label = "b2")
    val t by rememberInfiniteTransition(label = "blobs").animateFloat(
        0f, (2 * Math.PI).toFloat(),
        infiniteRepeatable(tween(26_000, easing = LinearEasing), RepeatMode.Restart), label = "t",
    )
    Canvas(modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        fun blob(c: Color, cx: Float, cy: Float, r: Float) = drawCircle(
            Brush.radialGradient(listOf(c.copy(alpha = 0.16f), c.copy(alpha = 0f)), Offset(cx, cy), r),
            radius = r, center = Offset(cx, cy),
        )
        blob(c0, w * (0.15f + 0.10f * cos(t)), h * (0.12f + 0.05f * sin(t * 2)), w * 0.75f)
        blob(c1, w * (0.95f + 0.08f * sin(t)), h * (0.42f + 0.07f * cos(t)), w * 0.70f)
        blob(c2, w * (0.25f + 0.12f * sin(t + 1f)), h * (0.92f + 0.04f * cos(t * 2)), w * 0.80f)
    }
}

/** Segmented progress for the setup flow. */
@Composable
fun StepDots(count: Int, current: Int, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(count) { i ->
            val w by animateFloatAsState(if (i == current) 28f else 8f, spring(dampingRatio = 0.6f, stiffness = 300f), label = "dot")
            val c by animateColorAsState(if (i <= current) Ink.ink else Ink.ink.copy(alpha = 0.15f), label = "dotc")
            Box(Modifier.height(8.dp).width(w.dp).clip(RoundedCornerShape(50)).background(c))
        }
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(text.uppercase(), style = MaterialTheme.typography.labelSmall, color = Ink.soft, modifier = modifier.fillMaxWidth())
}
