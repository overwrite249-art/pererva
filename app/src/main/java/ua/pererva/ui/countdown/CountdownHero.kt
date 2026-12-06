package ua.pererva.ui.countdown

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ua.pererva.ui.components.AnimatedDigits
import ua.pererva.ui.components.Pill
import ua.pererva.ui.theme.Duo
import ua.pererva.ui.theme.Inter
import ua.pererva.ui.theme.Kelly
import ua.pererva.ui.theme.Palette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

enum class HeroKind { LESSON, BREAK, BEFORE }

@Stable
data class HeroModel(
    val kind: HeroKind,
    val title: String,
    val tag: String,
    val teacher: String,
    val room: String,
    val note: String,
    val startMs: Long,
    val endMs: Long,
    val nextLabel: String,
    val nextTime: String,
    val demo: Boolean = false,
)

/**
 * How "excited" the countdown is, 0..1. Quiet for most of the lesson, then it ramps up:
 * a slow build over the last 20 minutes and a second, steeper surge in the last 2 minutes.
 */
fun intensityFor(remainingMs: Long, kind: HeroKind): Float {
    val r = remainingMs / 1000f
    val slow = (1f - r / 1200f).coerceIn(0f, 1f).pow(2) * 0.65f
    val surge = (1f - r / 120f).coerceIn(0f, 1f).pow(1.5f) * 0.35f
    val i = (slow + surge).coerceIn(0f, 1f)
    return if (kind == HeroKind.LESSON) i else i * 0.75f
}

fun heroColors(kind: HeroKind, remainingMs: Long): Duo = when (kind) {
    HeroKind.BREAK, HeroKind.BEFORE -> Palette.sun
    HeroKind.LESSON -> when {
        remainingMs > 30 * 60_000L -> Palette.crimson
        remainingMs > 20 * 60_000L -> Palette.sky
        remainingMs > 10 * 60_000L -> Palette.mint
        else -> Palette.lemon
    }
}

fun formatRemaining(ms: Long): String {
    val s = ((ms + 999) / 1000).coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec)
}

/** Per-frame animation state, mutated from the frame loop and read only while drawing. */
private class HeroClock {
    var frame by mutableLongStateOf(0L)
    var now = 0L
    var intensity by mutableFloatStateOf(0f)
    var phase = 0f      // breathing; speeds up with intensity
    var spin = 0f       // sparks orbit
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CountdownHero(model: HeroModel, modifier: Modifier = Modifier, onLongPress: () -> Unit = {}, onClick: () -> Unit = {}) {
    val current by rememberUpdatedState(model)
    val clock = remember {
        HeroClock().apply {
            now = System.currentTimeMillis()
            intensity = intensityFor(model.endMs - now, model.kind)
        }
    }
    var nowSec by remember { mutableLongStateOf(System.currentTimeMillis() / 1000) }

    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            withFrameMillis { fm ->
                val dt = if (last == 0L) 0f else ((fm - last) / 1000f).coerceAtMost(0.1f)
                last = fm
                val now = System.currentTimeMillis()
                val rem = current.endMs - now
                val i = intensityFor(rem, current.kind)
                clock.now = now
                clock.intensity = i
                clock.phase += dt * lerp(0.18f, 2.8f, i.pow(1.3f)) * 2f * PI.toFloat()
                clock.spin += dt * lerp(0.12f, 3.4f, i)
                clock.frame = fm
                if (now / 1000 != nowSec) nowSec = now / 1000
            }
        }
    }

    val remainingMs = (model.endMs - nowSec * 1000).coerceAtLeast(0)
    val remainingSec = (remainingMs + 999) / 1000
    val duo = heroColors(model.kind, remainingMs)
    val top by animateColorAsState(duo.top, tween(1200), label = "top")
    val bottom by animateColorAsState(duo.bottom, tween(1200), label = "bottom")
    val on by animateColorAsState(duo.onColor, tween(1200), label = "on")
    val haptics = LocalHapticFeedback.current
    val intense by remember { derivedStateOf { clock.intensity > 0.85f } }

    LaunchedEffect(remainingSec) {
        if (model.kind == HeroKind.LESSON && remainingSec in 1..5) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    Box(
        modifier
            .fillMaxWidth()
            .graphicsLayer {
                clock.frame
                val i = clock.intensity
                // Card shake: only in the final stretch, growing quadratically.
                val amp = ((i - 0.78f) / 0.22f).coerceIn(0f, 1f).pow(2) * 7.dp.toPx()
                val t = clock.now.toFloat()
                translationX = (sin(t * 0.071f) * 0.6f + sin(t * 0.137f) * 0.4f) * amp
                translationY = (cos(t * 0.083f) * 0.6f + sin(t * 0.119f) * 0.4f) * amp * 0.6f
                rotationZ = sin(t * 0.05f) * amp / 7.dp.toPx() * 1.2f
            }
            .clip(RoundedCornerShape(36.dp))
            .background(Brush.verticalGradient(listOf(top, bottom)))
            .drawBehind { drawHeat(clock) }
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
                onLongClick = onLongPress,
            )
            .padding(horizontal = 22.dp, vertical = 20.dp),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Pill(model.tag, bg = on.copy(alpha = 0.14f), fg = on)
                if (model.note.isNotBlank()) {
                    Spacer(Modifier.size(6.dp))
                    Pill(model.note, bg = Palette.orange, fg = Color.White)
                }
                Spacer(Modifier.weight(1f))
                Text(
                    model.teacher, color = on.copy(alpha = 0.8f), style = MaterialTheme.typography.bodySmall,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 12.dp),
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                model.title,
                style = TextStyle(fontFamily = Kelly, fontSize = 34.sp, lineHeight = 36.sp, color = on),
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            if (model.room.isNotBlank()) {
                Text(model.room, color = on.copy(alpha = 0.7f), style = MaterialTheme.typography.bodyMedium)
            }

            Box(
                Modifier
                    .fillMaxWidth()
                    .height(286.dp),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    clock.frame
                    drawRing(clock, model, on)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    AnimatedDigits(
                        formatRemaining(remainingMs),
                        style = TextStyle(
                            fontFamily = Inter, fontWeight = FontWeight.Black, fontSize = if (remainingMs >= 3_600_000) 46.sp else 60.sp,
                            color = on, fontFeatureSettings = "tnum", letterSpacing = (-1.5).sp,
                        ),
                        modifier = Modifier.graphicsLayer {
                            clock.frame
                            val i = clock.intensity
                            val intoSecond = (1000 - (current.endMs - clock.now).mod(1000L)).toFloat()
                            val kick = exp(-intoSecond / 170f) * lerp(0f, 0.24f, i.pow(1.4f))
                            val breath = sin(clock.phase) * lerp(0.008f, 0.04f, i)
                            val s = 1f + kick + breath
                            scaleX = s
                            scaleY = s
                            rotationZ = if (i > 0.7f) sin(clock.now * 0.045f) * lerp(0f, 6f, (i - 0.7f) / 0.3f) else 0f
                        },
                    )
                    Text(
                        when {
                            model.kind == HeroKind.LESSON && intense -> "ну ж бо, дзвонику!"
                            model.kind == HeroKind.LESSON -> "до дзвінка з уроку"
                            model.kind == HeroKind.BEFORE -> "до першого уроку"
                            else -> "до початку уроку"
                        },
                        color = on.copy(alpha = 0.75f), style = MaterialTheme.typography.labelMedium,
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text(
                    model.nextLabel, color = on, style = MaterialTheme.typography.titleSmall,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                Text(model.nextTime, color = on.copy(alpha = 0.75f), style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}

private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t.coerceIn(0f, 1f)

/** Soft light in the middle of the card that pulses harder as the bell gets closer, plus a flash every second at the end. */
private fun DrawScope.drawHeat(clock: HeroClock) {
    clock.frame
    val i = clock.intensity
    val c = Offset(size.width / 2, size.height * 0.55f)
    val glow = lerp(0.10f, 0.42f, i) * (0.7f + 0.3f * sin(clock.phase))
    drawCircle(
        Brush.radialGradient(listOf(Color.White.copy(alpha = glow), Color.Transparent), c, size.width * lerp(0.45f, 0.8f, i)),
        radius = size.width, center = c,
    )
    if (i > 0.9f) {
        val ms = (clock.now % 1000).toFloat()
        val flash = (1f - ms / 280f).coerceIn(0f, 1f) * (i - 0.9f) / 0.1f * 0.28f
        if (flash > 0f) drawRect(Color.White.copy(alpha = flash))
    }
}

private fun DrawScope.drawRing(clock: HeroClock, model: HeroModel, on: Color) {
    val i = clock.intensity
    val now = clock.now
    val total = (model.endMs - model.startMs).coerceAtLeast(1)
    val rem = (model.endMs - now).coerceIn(0, total)
    val frac = rem.toFloat() / total
    val c = Offset(size.width / 2, size.height / 2)
    val base = minOf(size.width, size.height) / 2f - 34.dp.toPx()
    val breath = 1f + sin(clock.phase) * lerp(0.006f, 0.035f, i)
    val r = base * breath

    // Shockwaves — one per second once things get intense.
    if (i > 0.55f) {
        val p = 1f - (rem % 1000) / 1000f
        val k = (i - 0.55f) / 0.45f
        val waveR = r + p * lerp(30.dp.toPx(), 110.dp.toPx(), k)
        drawCircle(on.copy(alpha = (1f - p) * 0.5f * k), waveR, c, style = Stroke(lerp(2.dp.toPx(), 5.dp.toPx(), k) * (1f - p)))
    }

    // Minute-style tick marks; they light up one by one as seconds pass.
    val ticks = 60
    val sec = ((rem / 1000) % 60).toInt()
    for (t in 0 until ticks) {
        val a = (t / ticks.toFloat()) * 2f * PI.toFloat() - PI.toFloat() / 2f
        val lit = t == (60 - sec) % 60
        val inner = r + 18.dp.toPx()
        val len = if (t % 5 == 0) 7.dp.toPx() else 3.5.dp.toPx()
        drawLine(
            on.copy(alpha = if (lit) 0.9f else if (t % 5 == 0) 0.32f else 0.16f),
            Offset(c.x + cos(a) * inner, c.y + sin(a) * inner),
            Offset(c.x + cos(a) * (inner + len), c.y + sin(a) * (inner + len)),
            strokeWidth = if (lit) 3.dp.toPx() else 1.5.dp.toPx(), cap = StrokeCap.Round,
        )
    }

    // Track
    val stroke = 14.dp.toPx() * (1f + 0.22f * i * sin(clock.phase * 1.7f))
    drawCircle(on.copy(alpha = 0.14f), r, c, style = Stroke(14.dp.toPx()))

    // Remaining-time arc. It gets wobbly, then properly unhinged, near the bell.
    val sweep = 360f * frac
    val wob = lerp(0f, 7.dp.toPx(), i.pow(2))
    val endAngle = -90f + sweep
    if (sweep > 0.5f) {
        if (wob < 0.3f) {
            drawArc(on, -90f, sweep, false, Offset(c.x - r, c.y - r), Size(2 * r, 2 * r), style = Stroke(stroke, cap = StrokeCap.Round))
        } else {
            val path = Path()
            var a = -90f
            var first = true
            while (a <= endAngle) {
                val rad = Math.toRadians(a.toDouble()).toFloat()
                val rr = r + wob * (sin(rad * 7f + clock.phase * 1.3f) * 0.6f + sin(rad * 13f - clock.spin * 2f) * 0.4f)
                val x = c.x + cos(rad) * rr
                val y = c.y + sin(rad) * rr
                if (first) { path.moveTo(x, y); first = false } else path.lineTo(x, y)
                a += 2f
            }
            drawPath(path, on, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }

    // Comet head at the end of the arc
    val headRad = Math.toRadians(endAngle.toDouble()).toFloat()
    val head = Offset(c.x + cos(headRad) * r, c.y + sin(headRad) * r)
    val headR = 9.dp.toPx() * (1f + 0.5f * i + 0.15f * sin(clock.phase * 2f))
    drawCircle(Brush.radialGradient(listOf(on.copy(alpha = 0.35f + 0.4f * i), Color.Transparent), head, headR * 3.2f), headR * 3.2f, head)
    drawCircle(on, headR, head)
    drawCircle(if (on == Color.White) Palette.crimson.top else Color.White, headR * 0.45f, head)

    // Sparks orbiting the ring: more of them, faster and wilder, as intensity grows.
    val n = (i * 64).toInt()
    val burst = if (rem < 10_000) (1f - rem / 10_000f) else 0f
    for (k in 0 until n) {
        val dir = if (k % 2 == 0) 1f else -1f
        val a = k * 2.39996f + clock.spin * dir * (0.45f + (k % 5) * 0.18f)
        val orbit = r + 26.dp.toPx() + (k % 7) * 4.dp.toPx() +
            sin(clock.phase + k) * lerp(0f, 16.dp.toPx(), i) + burst * (k % 9) * 9.dp.toPx()
        val p = Offset(c.x + cos(a) * orbit, c.y + sin(a) * orbit)
        val s = (1.4f + (k % 3)) * (0.7f + i) * 1.dp.toPx()
        val twinkle = 0.55f + 0.45f * sin(clock.phase * 2f + k * 1.7f)
        drawCircle(on.copy(alpha = (0.25f + 0.55f * i) * twinkle), s, p)
        if (k % 4 == 0 && i > 0.6f) {
            drawCircle(Color.White.copy(alpha = 0.5f * twinkle * i), s * 0.5f, p)
        }
    }
}
