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
                Image(painterResource(state.theme.background), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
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
                Image(painterResource(ua.pererva.R.drawable.bg_no_lessons), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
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
