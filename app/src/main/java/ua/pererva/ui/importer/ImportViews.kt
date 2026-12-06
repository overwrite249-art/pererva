package ua.pererva.ui.importer

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import ua.pererva.data.ScheduleEngine
import ua.pererva.data.Timetable
import ua.pererva.ui.components.staggerIn
import ua.pererva.ui.theme.Ink
import ua.pererva.ui.theme.Palette
import java.time.DayOfWeek

/** A sheet of paper with table rows being "read" by a sweeping scan line. */
@Composable
fun ScanningDocument(modifier: Modifier = Modifier) {
    val inf = rememberInfiniteTransition(label = "scan")
    val scan by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(1300, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "y")
    val fill by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "fill")
    Canvas(modifier.size(150.dp, 190.dp)) {
        val r = CornerRadius(18.dp.toPx())
        drawRoundRect(Color.Black.copy(alpha = 0.06f), Offset(6.dp.toPx(), 10.dp.toPx()), size, r)
        drawRoundRect(Color.White, Offset.Zero, size, r)
        drawRoundRect(Ink.line, Offset.Zero, size, r, style = Stroke(1.5.dp.toPx()))
        val pad = 18.dp.toPx()
        val rowH = 15.dp.toPx()
        val cols = 4
        val cw = (size.width - pad * 2) / cols
        for (row in 0 until 9) {
            val y = pad + 14.dp.toPx() + row * rowH
            for (c in 0 until cols) {
                val idx = row * cols + c
                val lit = idx / 36f < fill
                val w = cw * (0.55f + ((idx * 37) % 10) / 25f)
                drawRoundRect(
                    if (lit) listOf(Palette.crimson.bottom, Palette.sky.top, Palette.mint.top, Palette.sun.top)[c].copy(alpha = 0.85f) else Ink.chip,
                    Offset(pad + c * cw, y), Size(w - 6.dp.toPx(), 7.dp.toPx()), CornerRadius(4.dp.toPx()),
                )
            }
        }
        drawRoundRect(Ink.ink, Offset(pad, pad - 4.dp.toPx()), Size(size.width * 0.45f, 8.dp.toPx()), CornerRadius(4.dp.toPx()))
        val sy = size.height * (0.08f + 0.84f * scan)
        drawRect(
            Brush.verticalGradient(listOf(Color.Transparent, Palette.duoGreen.copy(alpha = 0.35f)), sy - 30.dp.toPx(), sy),
            Offset(0f, sy - 30.dp.toPx()), Size(size.width, 30.dp.toPx()),
        )
        drawLine(Palette.duoGreen, Offset(-6.dp.toPx(), sy), Offset(size.width + 6.dp.toPx(), sy), 3.dp.toPx())
    }
}

@Composable
private fun CountUp(target: Int, label: String, delayMs: Long, modifier: Modifier = Modifier) {
    val settled = ua.pererva.ui.components.inspection()
    val v = remember { Animatable(if (settled) target.toFloat() else 0f) }
    LaunchedEffect(target) {
        delay(delayMs)
        v.animateTo(target.toFloat(), tween(900, easing = FastOutSlowInEasing))
    }
    Column(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Ink.card)
            .border(1.dp, Ink.line, RoundedCornerShape(20.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Text("${v.value.toInt()}", style = MaterialTheme.typography.headlineLarge)
        Text(label, style = MaterialTheme.typography.labelMedium, color = Ink.soft)
    }
}

private fun plural(n: Int, one: String, few: String, many: String): String {
    val m10 = n % 10
    val m100 = n % 100
    return when {
        m10 == 1 && m100 != 11 -> one
        m10 in 2..4 && m100 !in 12..14 -> few
        else -> many
    }
}

/** What we found in the PDF: counters + the whole week at a glance. */
@Composable
fun ImportPreview(tt: Timetable, modifier: Modifier = Modifier) {
    Column(modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            CountUp(tt.lessonCount, plural(tt.lessonCount, "урок", "уроки", "уроків"), 100, Modifier.weight(1f).staggerIn(0))
            CountUp(tt.schoolDays, plural(tt.schoolDays, "день", "дні", "днів"), 200, Modifier.weight(1f).staggerIn(1))
            CountUp(tt.bells.size, plural(tt.bells.size, "дзвінок", "дзвінки", "дзвінків"), 300, Modifier.weight(1f).staggerIn(2))
        }
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            DayOfWeek.entries.filter { tt.lessonsOn(it).isNotEmpty() }.forEachIndexed { i, day ->
                Column(
                    Modifier
                        .staggerIn(i + 3)
                        .width(168.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Ink.card)
                        .border(1.dp, Ink.line, RoundedCornerShape(20.dp))
                        .padding(14.dp),
                ) {
                    Text(ScheduleEngine.dayFull.getValue(day).replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(8.dp))
                    tt.lessonsOn(day).forEachIndexed { n, l ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
                            Text("${n + 1}", style = MaterialTheme.typography.labelMedium, color = Ink.faint, modifier = Modifier.width(16.dp))
                            Text(
                                l?.name ?: "—", style = MaterialTheme.typography.bodySmall,
                                color = if (l?.note?.isNotBlank() == true) Palette.orange else Ink.ink,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}
