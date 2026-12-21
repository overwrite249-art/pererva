package ua.pererva.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import ua.pererva.R
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Draws all widget text into an alpha-only bitmap in Figma coordinates (703×395 px frame).
 *
 * Why a bitmap: launchers ignore custom fonts in RemoteViews (Kelly Slab fell back to Roboto),
 * and fixed-dp layouts got clipped when the launcher gave the widget a different size.
 * A 703:395 bitmap shown with fitCenter over the 703:395 art always lines up, at any size.
 * ALPHA_8 keeps it small enough for the Binder limit (≈1 byte per pixel).
 */
object WidgetRenderer {
    const val FRAME_W = 703f
    const val FRAME_H = 395f

    /**
     * The timer sits on top of the owl: horizontally centred on the owl's head and with the
     * bottom of the digits [TIMER_GAP] px above the head ([WidgetTheme.owlCx] / [WidgetTheme.owlTop]).
     * It's anchored by its centre (not its left edge), so "9:59", "24:59" and "1:05:30" all stay
     * centred over the owl instead of drifting right.
     */
    const val TIMER_SIZE = 100f
    const val TIMER_GAP = 8f

    /** Height of the digits as a fraction of the font size (Inter / Roboto ≈ 0.71–0.73). */
    const val TIMER_CAP = 0.72f

    /** Left edge of the free area: the lesson-title column is x 33…248. */
    private const val TIMER_MIN_X = 250f
    private const val TIMER_RIGHT_MARGIN = 20f

    /** Horizontal centre of the timer for [theme]. */
    fun timerCx(theme: WidgetTheme): Float = theme.owlCx

    /** Baseline (bottom of the digits) of the timer for [theme]: just above the owl's head. */
    fun timerBottom(theme: WidgetTheme): Float = theme.owlTop - TIMER_GAP

    /** Vertical centre of a timer drawn at [sizePx] for [theme], so its bottom touches [timerBottom]. */
    fun timerCy(theme: WidgetTheme, sizePx: Float = TIMER_SIZE): Float = timerBottom(theme) - TIMER_CAP * sizePx / 2f

    /** Widest the timer may get, centred on [cx], without running into the title or the card edge. */
    fun timerMaxW(cx: Float): Float = 2f * minOf(cx - TIMER_MIN_X, FRAME_W - TIMER_RIGHT_MARGIN - cx)

    private var kelly: Typeface? = null
    private var inter: Typeface? = null
    private var interBlack: Typeface? = null

    private fun fonts(context: Context) {
        if (kelly != null) return
        kelly = runCatching { ResourcesCompat.getFont(context, R.font.kelly_slab) }.getOrNull() ?: Typeface.SERIF
        inter = runCatching { ResourcesCompat.getFont(context, R.font.inter_regular) }.getOrNull() ?: Typeface.SANS_SERIF
        interBlack = runCatching { ResourcesCompat.getFont(context, R.font.inter_black) }.getOrNull() ?: Typeface.DEFAULT_BOLD
    }

    /** Card scale (px per Figma px) for a widget of [wPx]×[hPx]. */
    fun scaleFor(wPx: Int, hPx: Int): Float = min(wPx / FRAME_W, hPx / FRAME_H)

    /**
     * @param widthPx bitmap width; height follows the 703:395 ratio
     * @param timerText drawn in the timer spot when the live Chronometer can't be used (API < 24)
     */
    /** Slot of the "наступний" line (left, top, right, bottom), Figma px. */
    val NEXT_BOX = floatArrayOf(33f, 89f, 248f, 121f)

    /** One line for the widget's flipping "наступний" slot ([NEXT_BOX]), alpha-only. */
    fun renderLine(context: Context, s: String, cardWidthPx: Int): Bitmap {
        fonts(context)
        val k = cardWidthPx.coerceIn(200, 1100) / FRAME_W
        val bw = ((NEXT_BOX[2] - NEXT_BOX[0]) * k).roundToInt().coerceAtLeast(1)
        val bh = ((NEXT_BOX[3] - NEXT_BOX[1]) * k).roundToInt().coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ALPHA_8)
        val c = Canvas(bmp)
        c.scale(k, k)
        text(c, s, inter!!, 20f, 0f, 91f - NEXT_BOX[1], NEXT_BOX[2] - NEXT_BOX[0])
        return bmp
    }

    /**
     * @param animatedTitle the title is drawn by the layout's wavy-title animation instead
     * @param flippedNext the "наступний" line is drawn by the layout's ViewFlipper instead
     */
    fun render(
        context: Context, state: WidgetState, widthPx: Int, timerText: String?,
        animatedTitle: Boolean = false, flippedNext: Boolean = false,
    ): Bitmap {
        fonts(context)
        val w = widthPx.coerceIn(200, 1100)
        val h = (w * FRAME_H / FRAME_W).roundToInt()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ALPHA_8)
        val c = Canvas(bmp)
        val k = w / FRAME_W
        c.scale(k, k)

        when (state) {
            is WidgetState.Countdown -> {
                if (!animatedTitle) title(c, state.title, 33f, 26f, 215f)
                if (!flippedNext) text(c, state.next, inter!!, 20f, 33f, 91f, 215f)
                text(c, state.teacher, inter!!, 20f, FRAME_W - 41f, 37f, 300f, alignRight = true)
                var y = 212f
                state.schedule.forEach { line ->
                    val size = if (line.current) 30f else 20f
                    text(c, line.text, if (line.current) interBlack!! else inter!!, size, 43f, y, 200f)
                    y += if (line.current) 34f else 24f
                }
                if (timerText != null) {
                    val cx = timerCx(state.theme)
                    owlTopText(c, timerText, interBlack!!, TIMER_SIZE, 40f, cx, timerBottom(state.theme), timerMaxW(cx))
                }
            }
            is WidgetState.NoLessons -> {
                if (!animatedTitle) fitText(c, state.title, kelly!!, 50f, 30f, 33f, 26f, 380f)
                text(c, state.subtitle, inter!!, 25f, 33f, 91f, 340f)
                var y = 128f
                state.lessons.take(9).forEach {
                    text(c, it, inter!!, 20f, 33f, y, 330f)
                    y += 24f
                }
            }
        }
        return bmp
    }

    private fun paint(tf: Typeface, size: Float) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = tf
        textSize = size
        color = 0xFF000000.toInt()
    }

    /** One line, ellipsized to [maxW]; (x, top) in Figma px. */
    private fun text(c: Canvas, s: String, tf: Typeface, size: Float, x: Float, top: Float, maxW: Float, alignRight: Boolean = false) {
        if (s.isBlank()) return
        val p = paint(tf, size)
        val t = ellipsize(s, p, maxW)
        val baseline = top - p.fontMetrics.ascent * 0.92f
        val left = if (alignRight) x - p.measureText(t) else x
        c.drawText(t, left, baseline, p)
    }

    private fun ellipsize(s: String, p: Paint, maxW: Float): String {
        if (p.measureText(s) <= maxW) return s
        var end = s.length
        while (end > 1 && p.measureText(s, 0, end) + p.measureText("…") > maxW) end--
        return s.substring(0, end).trimEnd() + "…"
    }

    /**
     * Lesson title in the 215-px slot left of the timer: one line if it still reads at ≥ 34 px,
     * otherwise two balanced lines (there's room above the "наступний" line), ellipsis as last resort.
     */
    private fun title(c: Canvas, s: String, x: Float, top: Float, maxW: Float) {
        val tf = kelly!!
        val p = paint(tf, 50f)
        var sz = 50f
        while (sz > 34f && p.measureText(s) > maxW) { sz -= 1f; p.textSize = sz }
        val words = s.split(' ').filter { it.isNotBlank() }
        if (p.measureText(s) <= maxW || words.size < 2) {
            fitText(c, s, tf, 50f, 30f, x, top, maxW)
            return
        }
        // best split point = the one with the narrower longest line
        val split = (1 until words.size).minByOrNull { i ->
            maxOf(p.measureText(words.take(i).joinToString(" ")), p.measureText(words.drop(i).joinToString(" ")))
        }!!
        val l1 = words.take(split).joinToString(" ")
        val l2 = words.drop(split).joinToString(" ")
        var two = 30f
        p.textSize = two
        while (two > 20f && maxOf(p.measureText(l1), p.measureText(l2)) > maxW) { two -= 1f; p.textSize = two }
        text(c, l1, tf, two, x, top - 2f, maxW)
        text(c, l2, tf, two, x, top - 2f + two * 1.08f, maxW)
    }

    /**
     * One line centred horizontally on [cx] whose glyph bottom sits on [bottom] (the top of the owl).
     * Uses glyph bounds, not font metrics, so a shrunk timer still rests right on the owl's head.
     */
    private fun owlTopText(c: Canvas, s: String, tf: Typeface, size: Float, minSize: Float, cx: Float, bottom: Float, maxW: Float) {
        if (s.isBlank()) return
        var sz = size
        val p = paint(tf, sz)
        while (sz > minSize && p.measureText(s) > maxW) {
            sz -= 1f
            p.textSize = sz
        }
        val t = ellipsize(s, p, maxW)
        val b = Rect()
        p.getTextBounds(t, 0, t.length, b)
        c.drawText(t, cx - p.measureText(t) / 2f, bottom - b.bottom, p)
    }

    /** Like [text] but shrinks the font (down to [minSize]) before ellipsizing — autoSize for long lesson names. */
    private fun fitText(c: Canvas, s: String, tf: Typeface, size: Float, minSize: Float, x: Float, top: Float, maxW: Float) {
        var sz = size
        val p = paint(tf, sz)
        while (sz > minSize && p.measureText(s) > maxW) {
            sz -= 1f
            p.textSize = sz
        }
        // keep the visual top where the full-size title would start
        text(c, s, tf, sz, x, top + (size - sz) * 0.55f, maxW)
    }
}
