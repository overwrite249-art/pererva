package ua.pererva.parser

import android.content.Context
import android.graphics.PointF
import android.net.Uri
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.contentstream.PDFGraphicsStreamEngine
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImage
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import kotlin.math.abs

/** Reads an nz.ua timetable PDF and hands its words + table borders to [NzTimetableParser]. */
object PdfImporter {

    fun import(context: Context, uri: Uri): NzTimetableParser.Result {
        PDFBoxResourceLoader.init(context.applicationContext)
        val input = context.contentResolver.openInputStream(uri)
            ?: throw NzTimetableParser.ParseException("Не вдалося відкрити файл")
        return input.use { stream ->
            PDDocument.load(stream).use { doc ->
                var lastError: Exception? = null
                for (i in 0 until minOf(doc.numberOfPages, 4)) {
                    val page = doc.getPage(i)
                    val words = WordCollector().collect(doc, i + 1)
                    val rules = runCatching { RuleCollector(page).collect() }.getOrDefault(emptyList())
                    try {
                        return NzTimetableParser.parse(words, rules)
                    } catch (e: NzTimetableParser.ParseException) {
                        lastError = e
                    }
                }
                throw lastError ?: NzTimetableParser.ParseException("PDF порожній")
            }
        }
    }

    /** Collects every word with its position. PDFTextStripper calls writeString() once per word. */
    private class WordCollector : PDFTextStripper() {
        private val words = mutableListOf<NzTimetableParser.Word>()

        init {
            sortByPosition = true
        }

        fun collect(doc: PDDocument, pageNo: Int): List<NzTimetableParser.Word> {
            words.clear()
            startPage = pageNo
            endPage = pageNo
            getText(doc)
            return words.toList()
        }

        override fun writeString(text: String, textPositions: MutableList<TextPosition>) {
            var current = mutableListOf<TextPosition>()
            fun flush() {
                if (current.isEmpty()) return
                val first = current.first()
                val last = current.last()
                val size = current.maxOf { tp -> tp.fontSizeInPt.takeIf { it > 2f } ?: tp.heightDir * 1.4f }
                val str = current.joinToString("") { it.unicode ?: "" }.trim()
                if (str.isNotEmpty()) {
                    words += NzTimetableParser.Word(
                        text = str,
                        x = first.xDirAdj,
                        x2 = last.xDirAdj + last.widthDirAdj,
                        top = first.yDirAdj - size * 0.8f,
                        size = size,
                    )
                }
                current = mutableListOf()
            }
            for (tp in textPositions) {
                if ((tp.unicode ?: "").isBlank()) flush() else current.add(tp)
            }
            flush()
        }
    }

    /** Finds horizontal table borders (lines or thin rectangles). */
    private class RuleCollector(private val page: PDPage) : PDFGraphicsStreamEngine(page) {
        private val ys = mutableListOf<Float>()
        private var cur = PointF(0f, 0f)
        private val height = page.mediaBox.height + page.mediaBox.lowerLeftY

        fun collect(): List<Float> {
            processPage(page)
            return ys.map { height - it }
        }

        override fun appendRectangle(p0: PointF, p1: PointF, p2: PointF, p3: PointF) {
            val xs = listOf(p0.x, p1.x, p2.x, p3.x)
            val yv = listOf(p0.y, p1.y, p2.y, p3.y)
            if (xs.max() - xs.min() > 20f) {
                ys += yv.min()
                ys += yv.max()
            }
        }

        override fun moveTo(x: Float, y: Float) { cur = PointF(x, y) }

        override fun lineTo(x: Float, y: Float) {
            if (abs(cur.y - y) < 1f && abs(cur.x - x) > 20f) ys += y
            cur = PointF(x, y)
        }

        override fun curveTo(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) { cur = PointF(x3, y3) }
        override fun getCurrentPoint(): PointF = cur
        override fun closePath() {}
        override fun endPath() {}
        override fun strokePath() {}
        override fun fillPath(windingRule: android.graphics.Path.FillType?) {}
        override fun fillAndStrokePath(windingRule: android.graphics.Path.FillType?) {}
        override fun shadingFill(shadingName: COSName?) {}
        override fun drawImage(pdImage: PDImage?) {}
        override fun clip(windingRule: android.graphics.Path.FillType?) {}
    }
}
