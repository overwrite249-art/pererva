package ua.pererva.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import ua.pererva.ui.theme.Inter
import ua.pererva.ui.theme.Kelly
import ua.pererva.widget.WidgetRenderer
import ua.pererva.widget.WidgetState
import ua.pererva.widget.WidgetTheme
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween

/**
 * Pixel-faithful Compose copy of the home-screen widget (Figma frame 703×395),
 * used to preview it inside the app. Positions are Figma pixels scaled to the width.
 */
@Composable
fun WidgetPreview(state: WidgetState, timer: String, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth().aspectRatio(703f / 395f)) {
        val k = maxWidth / 703f
        val density = LocalDensity.current
        fun px(v: Float): Dp = k * v
        fun sp(v: Float): TextUnit = with(density) { (k * v).toSp() }
        val black = Color.Black

        when (state) {
            is WidgetState.Countdown -> {
                Image(painterResource(state.theme.widgetBg), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                AnimatedOwl(state.theme, k)
                // Same idea as autoSizeText on the real widget: long lesson names shrink to fit.
                val titleSize = if (state.title.length <= 8) 50f else maxOf(24f, 50f * 8.5f / state.title.length)
                Text(
                    state.title, Modifier.offset(px(33f), px(26f) + px((50f - titleSize) * 0.6f)).width(px(215f)),
                    style = TextStyle(fontFamily = Kelly, fontSize = sp(titleSize), color = black),
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    state.next, Modifier.offset(px(33f), px(91f)).width(px(215f)),
                    style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Light, fontSize = sp(20f), color = black),
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Box(Modifier.fillMaxWidth().offset(y = px(37f))) {
                    Text(
                        state.teacher, Modifier.align(Alignment.TopEnd).offset(x = -px(41f)).width(px(300f)),
                        style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Light, fontSize = sp(20f), color = black, textAlign = TextAlign.End),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                // Same spot as the real widget's timer: on top of the owl's head (WidgetRenderer.timerCx/Cy).
                val timerCx = WidgetRenderer.timerCx(state.theme)
                val timerCy = WidgetRenderer.timerCy(state.theme, WidgetRenderer.TIMER_SIZE)
                Box(
                    Modifier.offset(px(timerCx - 200f), px(timerCy - 70f)).width(px(400f)).height(px(140f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        timer,
                        style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = sp(100f), color = black, textAlign = TextAlign.Center),
                        maxLines = 1, softWrap = false,
                    )
                }
                Column(Modifier.offset(px(43f), px(212f))) {
                    state.schedule.forEach { line ->
                        Text(
                            line.text,
                            style = TextStyle(
                                fontFamily = Inter,
                                fontWeight = if (line.current) FontWeight.Black else FontWeight.Normal,
                                fontSize = sp(if (line.current) 30f else 20f),
                                lineHeight = sp(if (line.current) 34f else 24f),
                                color = black,
                            ),
                        )
                    }
                }
            }
            is WidgetState.NoLessons -> {
                Image(painterResource(WidgetTheme.NO_LESSONS.widgetBg), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                AnimatedOwl(WidgetTheme.NO_LESSONS, k)
                Text(state.title, Modifier.offset(px(33f), px(26f)), style = TextStyle(fontFamily = Kelly, fontSize = sp(50f), color = black))
                Text(
                    state.subtitle, Modifier.offset(px(33f), px(91f)).width(px(330f)),
                    style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Light, fontSize = sp(25f), color = black),
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    buildAnnotatedString {
                        state.lessons.take(8).forEachIndexed { i, l ->
                            if (i > 0) append("\n")
                            withStyle(SpanStyle()) { append(l) }
                        }
                    },
                    Modifier.offset(px(33f), px(128f)).width(px(330f)),
                    style = TextStyle(fontFamily = Inter, fontSize = sp(20f), lineHeight = sp(24f), color = black),
                    maxLines = 8, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** The same levitating owl as on the home-screen widget, placed in its box ([WidgetTheme.owlBox]). */
@Composable
private fun AnimatedOwl(theme: WidgetTheme, k: Dp) {
    val img = when (theme) {
        WidgetTheme.BREAK -> ua.pererva.R.drawable.owl_break_img
        WidgetTheme.NO_LESSONS -> ua.pererva.R.drawable.owl_no_lessons_img
        WidgetTheme.LESSON_42 -> ua.pererva.R.drawable.owl_lesson_42_img
        WidgetTheme.LESSON_25 -> ua.pererva.R.drawable.owl_lesson_25_img
        WidgetTheme.LESSON_15 -> ua.pererva.R.drawable.owl_lesson_15_img
        WidgetTheme.LESSON_5 -> ua.pererva.R.drawable.owl_lesson_5_img
    }
    val lift = if (inspection()) 0f else rememberInfiniteTransition(label = "owl").animateFloat(
        0f, 12f, infiniteRepeatable(tween(1300, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "lift",
    ).value
    val b = theme.owlBox
    Image(
        painterResource(img), null,
        Modifier.offset(k * b[0], k * (b[1] - lift)).width(k * (b[2] - b[0])).height(k * (b[3] - b[1])),
        contentScale = ContentScale.FillBounds,
    )
}
