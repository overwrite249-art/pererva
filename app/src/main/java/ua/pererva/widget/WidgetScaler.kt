package ua.pererva.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.res.Configuration
import android.graphics.Paint
import android.graphics.Typeface
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.core.content.res.ResourcesCompat
import ua.pererva.R
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Fits the fixed Figma design (316×178dp) into whatever size the launcher actually gives the widget.
 *
 * Before 1.0.2 the design was a fixed 316×178dp box centred in the widget, so on launchers with
 * narrower cells (most 4-column grids: ~280–300dp) the left and right edges were cut off.
 * Now the whole design is scaled uniformly (keeping its aspect ratio) and letterboxed, using only
 * RemoteViews calls that exist since API 16 (setViewPadding / setTextViewTextSize), so it works on
 * every supported Android version.
 */
object WidgetScaler {
    const val DESIGN_W = 316f
    const val DESIGN_H = 178f

    /** Where a child sits in the design, in design dp. [width] = null → may run to the right edge. */
    private class Spot(val id: Int, val left: Float, val top: Float, val width: Float?, val textDp: Float?, val alignEnd: Boolean = false)

    private val lessonSpots = listOf(
        Spot(R.id.title, 14.9f, 13.5f, 97f, null),          // size is fitted in fitTitle()
        Spot(R.id.next, 14.9f, 41f, 97f, 9f),
        Spot(R.id.teacher, 162.5f, 16.7f, 135f, 9f, alignEnd = true),
        Spot(R.id.timer_live, 114.3f, 27.5f, null, 45f),
        Spot(R.id.timer_text, 114.3f, 27.5f, null, 45f),
        Spot(R.id.schedule, 19.4f, 97.7f, null, 9f),
    )

    private val noLessonsSpots = listOf(
        Spot(R.id.title, 14.9f, 13.5f, null, 22.5f),
        Spot(R.id.subtitle, 14.9f, 41f, null, 11.3f),
        Spot(R.id.list, 14.9f, 56.3f, null, 9f),
    )

    /** Real widget size in dp for this orientation, or the design size if the launcher doesn't say. */
    fun sizeDp(context: Context, manager: AppWidgetManager, id: Int): Pair<Float, Float> {
        val o = runCatching { manager.getAppWidgetOptions(id) }.getOrNull()
            ?: return DESIGN_W to DESIGN_H
        val portrait = context.resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE
        val w = o.getInt(if (portrait) AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH else AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH)
        val h = o.getInt(if (portrait) AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT else AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
        if (w <= 0 || h <= 0) return DESIGN_W to DESIGN_H
        return w.toFloat() to h.toFloat()
    }

    fun applyLesson(context: Context, views: RemoteViews, wDp: Float, hDp: Float, title: String) {
        val s = apply(context, views, wDp, hDp, lessonSpots)
        fitTitle(context, views, title, s)
    }

    fun applyNoLessons(context: Context, views: RemoteViews, wDp: Float, hDp: Float) {
        apply(context, views, wDp, hDp, noLessonsSpots)
    }

    private fun apply(context: Context, views: RemoteViews, wDp: Float, hDp: Float, spots: List<Spot>): Float {
        val d = context.resources.displayMetrics.density
        fun px(dp: Float) = (dp * d).roundToInt()

        val s = max(0.3f, min(wDp / DESIGN_W, hDp / DESIGN_H))
        val boxW = DESIGN_W * s
        val boxH = DESIGN_H * s
        val insetX = max(0f, (wDp - boxW) / 2f)
        val insetY = max(0f, (hDp - boxH) / 2f)
        views.setViewPadding(R.id.content, px(insetX), px(insetY), px(insetX), px(insetY))

        spots.forEach { sp ->
            val right = sp.width?.let { DESIGN_W - sp.left - it } ?: 0f
            views.setViewPadding(sp.id, px(sp.left * s), px(sp.top * s), px(max(0f, right) * s), 0)
            sp.textDp?.let { views.setTextViewTextSize(sp.id, TypedValue.COMPLEX_UNIT_DIP, it * s) }
        }
        return s
    }

    /** RemoteViews can't auto-size text, so shrink the lesson name ourselves until it fits its 97dp slot. */
    private fun fitTitle(context: Context, views: RemoteViews, title: String, s: Float) {
        val d = context.resources.displayMetrics.density
        val face = runCatching { ResourcesCompat.getFont(context, R.font.kelly_slab) }.getOrNull() ?: Typeface.DEFAULT
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face }
        val maxW = 97f * s * d
        var size = 22.5f
        while (size > 12f) {
            paint.textSize = size * s * d
            if (paint.measureText(title) <= maxW) break
            size -= 0.5f
        }
        views.setTextViewTextSize(R.id.title, TypedValue.COMPLEX_UNIT_DIP, size * s)
    }
}
