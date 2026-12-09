package ua.pererva.widget

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import ua.pererva.R
import java.io.File
import java.time.LocalDateTime

/** Dev aid: composes the widget like the launcher would, at a few sizes, into build/widget-*.png. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetRenderLocalTest {
    private fun compose(state: WidgetState, wDp: Int, hDp: Int, name: String) {
        val ctx = RuntimeEnvironment.getApplication()
        val d = 2.625f
        val w = (wDp * d).toInt(); val h = (hDp * d).toInt()
        val k = WidgetRenderer.scaleFor(w, h)
        val cw = WidgetRenderer.FRAME_W * k; val ch = WidgetRenderer.FRAME_H * k
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(Color.rgb(60, 10, 20))
        val dst = RectF((w - cw) / 2, (h - ch) / 2, (w + cw) / 2, (h + ch) / 2)
        val bgRes = if (state is WidgetState.Countdown) state.theme.background else R.drawable.bg_no_lessons
        val art = BitmapFactory.decodeResource(ctx.resources, bgRes)
        c.drawBitmap(art, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
        val txt = WidgetRenderer.render(ctx, state, cw.toInt(), null)
        c.drawBitmap(txt, null, dst, Paint(Paint.FILTER_BITMAP_FLAG).apply { color = Color.BLACK })
        if (state is WidgetState.Countdown) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = WidgetRenderer.TIMER_SIZE * k * 0.92f; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD) }
            val cx = (w - cw) / 2 + WidgetRenderer.timerCx(state.theme) * k
            val cy = (h - ch) / 2 + WidgetRenderer.timerCy(state.theme, WidgetRenderer.TIMER_SIZE * 0.92f) * k
            val b = Rect().also { p.getTextBounds("24:59", 0, 5, it) }
            c.drawText("24:59", cx - p.measureText("24:59") / 2, cy - (b.top + b.bottom) / 2f, p)
        }
        File("build/widget-$name.png").also { it.parentFile?.mkdirs() }.outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun render() {
        val now = LocalDateTime.now()
        val lesson = WidgetState.Countdown(WidgetTheme.LESSON_25, "Українська література", "наступний: Історія України", "Тетяна Іванівна", now,
            listOf(ScheduleLine("9:10 - 9:55", false), ScheduleLine("10:25 - 11:10", false), ScheduleLine("11:20 - 12:05", true), ScheduleLine("12:15 - 13:00", false), ScheduleLine("13:05 - 13:50", false)), now)
        val none = WidgetState.NoLessons("Немає уроків", "Розклад на понеділок", listOf("1.Географія", "2.Зарубіжна література", "3.Українська мова", "4.Українська література", "5.Історія України", "6.Громадянська освіта", "7.Фізична культура"), now)
        compose(none, 300, 230, "none-300x230")
        compose(lesson, 300, 230, "lesson-300x230")
        compose(lesson, 380, 180, "lesson-380x180")
    }
}
