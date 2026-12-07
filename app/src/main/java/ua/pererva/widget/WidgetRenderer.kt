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
     * Centre of the timer in the Figma frame. The timer is anchored by its centre (not its left
     * edge), so "9:59", "24:59" and "1:05:30" all stay centred on the card instead of drifting right.
     */
    const val TIMER_CX = FRAME_W / 2f
    const val TIMER_CY = 112f
    const val TIMER_SIZE = 100f

    /** The timer must not run into the lesson-title column (x 33…248) on the left. */
    const val TIMER_MAX_W = 2f * (TIMER_CX - 250f)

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
    fun render(context: Context, state: WidgetState, widthPx: Int, timerText: String?): Bitmap {
        fonts(context)
        val w = widthPx.coerceIn(200, 1100)
        val h = (w * FRAME_H / FRAME_W).roundToInt()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ALPHA_8)
        val c = Canvas(bmp)
        val k = w / FRAME_W
        c.scale(k, k)

        when (state) {
            is WidgetState.Countdown -> {
                title(c, state.title, 33f, 26f, 215f)
                text(c, state.next, inter!!, 20f, 33f, 91f, 215f)
                text(c, state.teacher, inter!!, 20f, FRAME_W - 41f, 37f, 300f, alignRight = true)
                var y = 212f
                state.schedule.forEach { line ->
                    val size = if (line.current) 30f else 20f
                    text(c, line.text, if (line.current) interBlack!! else inter!!, size, 43f, y, 200f)
                    y += if (line.current) 34f else 24f
                }
                if (timerText != null) centeredText(c, timerText, interBlack!!, TIMER_SIZE, 40f, TIMER_CX, TIMER_CY, TIMER_MAX_W)
            }
            is WidgetState.NoLessons -> {
                fitText(c, state.title, kelly!!, 50f, 30f, 33f, 26f, 380f)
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

    /** One line centred on ([cx], [cy]) — glyph bounds, not font metrics, so digits look truly centred. */
    private fun centeredText(c: Canvas, s: String, tf: Typeface, size: Float, minSize: Float, cx: Float, cy: Float, maxW: Float) {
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
        c.drawText(t, cx - p.measureText(t) / 2f, cy - (b.top + b.bottom) / 2f, p)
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
