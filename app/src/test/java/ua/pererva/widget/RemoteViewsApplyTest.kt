package ua.pererva.widget

import android.appwidget.AppWidgetManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.FrameLayout
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDateTime

/** Inflates, applies and draws every widget design's RemoteViews, like the launcher does ("Can't load widget" guard). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RemoteViewsApplyTest {
    @Test fun everyDesignApplies() {
        val ctx = RuntimeEnvironment.getApplication()
        val manager = AppWidgetManager.getInstance(ctx)
        val now = LocalDateTime.now()
        val sched = listOf(ScheduleLine("9:10 - 9:55", false), ScheduleLine("10:25 - 11:10", true))
        val states = WidgetTheme.entries.filter { it != WidgetTheme.NO_LESSONS }.flatMap { th ->
            val titles = if (th == WidgetTheme.BREAK) listOf("Перерва", "До уроків") else listOf("Алгебра")
            titles.map { WidgetState.Countdown(th, it, "наступний: Фізика", "Галина Петрівна", now.plusMinutes(12), sched, now.plusMinutes(12), "ще 3 уроки · до 14:40") }
        } + WidgetState.NoLessons("Немає уроків", "Розклад на понеділок", listOf("1.Географія"), now.plusHours(5))
        for ((i, s) in states.withIndex()) {
            val rv = SchoolWidgetProvider.buildForTest(ctx, manager, 1, s, now)
            try {
                val parent = FrameLayout(ctx)
                val v = rv.apply(ctx, parent)
                parent.addView(v)
                val dd = ctx.resources.displayMetrics.density; val w = (316 * dd).toInt(); val h = (178 * dd).toInt()
                parent.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
                parent.layout(0, 0, w, h)
                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                parent.draw(Canvas(bmp))
                File("build/rv-$i.png").also { it.parentFile?.mkdirs() }.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            } catch (e: Throwable) {
                throw AssertionError("apply failed for $s: $e", e)
            }
        }
    }
}
