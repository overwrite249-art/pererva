package ua.pererva.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import ua.pererva.ui.theme.Palette
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private class Piece(
    var x: Float, var y: Float, var vx: Float, var vy: Float,
    var rot: Float, val vr: Float, val w: Float, val h: Float, val color: Color, val wobble: Float,
)

/**
 * Full-screen confetti burst. Fires every time [trigger] changes (ignores the initial 0).
 * Origin is a fraction of the screen (0..1).
 */
@Composable
fun ConfettiBurst(trigger: Int, modifier: Modifier = Modifier, originX: Float = 0.5f, originY: Float = 0.32f) {
    if (trigger == 0) return
    val pieces = remember(trigger) { mutableListOf<Piece>() }
    var frame by remember(trigger) { mutableLongStateOf(0L) }
    var started by remember(trigger) { mutableLongStateOf(0L) }
    val colors = listOf(Palette.crimson.bottom, Palette.sky.top, Palette.sun.top, Palette.duoGreen, Palette.orange, Palette.pink, Color.White)

    LaunchedEffect(trigger) {
        var last = 0L
        while (true) {
            val now = withFrameMillis { it }
            if (started == 0L) started = now
            val dt = if (last == 0L) 0.016f else ((now - last) / 1000f).coerceAtMost(0.05f)
            last = now
            pieces.forEach { p ->
                p.vy += 1500f * dt
                p.vx *= 0.985f
                p.vy *= 0.985f
                p.x += (p.vx + sin((now / 140f) + p.wobble) * 40f) * dt
                p.y += p.vy * dt
                p.rot += p.vr * dt
            }
            frame = now
            if (now - started > 4200) break
        }
    }

    Canvas(modifier.fillMaxSize()) {
        if (pieces.isEmpty() && size.width > 0) {
            val rnd = Random(trigger)
            repeat(160) {
                val angle = rnd.nextFloat() * (2 * Math.PI).toFloat()
                val speed = 600f + rnd.nextFloat() * 1500f
                pieces += Piece(
                    x = size.width * originX, y = size.height * originY,
                    vx = cos(angle) * speed, vy = sin(angle) * speed - 900f,
                    rot = rnd.nextFloat() * 360f, vr = (rnd.nextFloat() - 0.5f) * 900f,
                    w = 10f + rnd.nextFloat() * 16f, h = 6f + rnd.nextFloat() * 10f,
                    color = colors[rnd.nextInt(colors.size)], wobble = rnd.nextFloat() * 6f,
                )
            }
        }
        val age = if (started == 0L) 0L else frame - started
        val fade = (1f - ((age - 3000f) / 1200f)).coerceIn(0f, 1f)
        pieces.forEach { p ->
            if (p.y > size.height + 40f) return@forEach
            rotate(p.rot, Offset(p.x, p.y)) {
                drawRect(p.color.copy(alpha = fade), Offset(p.x - p.w / 2, p.y - p.h / 2), Size(p.w, p.h * (0.4f + 0.6f * kotlin.math.abs(cos(p.rot / 40f)))))
            }
        }
    }
}
