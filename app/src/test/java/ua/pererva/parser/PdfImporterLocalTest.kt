package ua.pererva.parser

import android.net.Uri
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/**
 * End-to-end check of the real PdfBox-Android extraction on your own nz.ua export.
 * Skipped unless you point it at a file:
 *
 *     NZ_PDF=/path/to/rozklad.pdf ./gradlew testDebugUnitTest --tests '*PdfImporterLocalTest*' -i
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PdfImporterLocalTest {
    @Test fun importsPdfFromNzUa() {
        val path = System.getenv("NZ_PDF")
        assumeTrue("set NZ_PDF to run", path != null && File(path).exists())
        val r = PdfImporter.import(RuntimeEnvironment.getApplication(), Uri.fromFile(File(path!!)))
        println("TITLE=" + r.title)
        println("BELLS=" + r.timetable.bells)
        r.timetable.days.forEach { (d, l) -> println("DAY $d -> $l") }
        assertTrue(r.timetable.lessonCount > 0)
    }
}
