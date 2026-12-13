package app.lumen.desktop

import app.lumen.desktop.pdf.DeskInk
import app.lumen.desktop.pdf.InkTool
import app.lumen.reader.core.ShapeKind
import app.lumen.reader.pdf.Mark
import app.lumen.reader.pdf.engine.PdfAnnotator
import app.lumen.reader.pdf.engine.PdfReader
import org.apache.pdfbox.Loader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File

class MarkupTest {
    private val fixtures = File("../app/src/test/resources/fixtures")

    @Test
    fun markupIsSavedAsRealAnnotationsThatOtherReadersSee() {
        val inkFile = File.createTempFile("ink", ".json").apply { delete() }
        val ink = DeskInk(inkFile)
        ink.begin(0, 0.1f, 0.1f, 0.77f); ink.extend(0.3f, 0.2f, false); ink.extend(0.5f, 0.1f, false); ink.end()
        ink.tool = InkTool.Highlighter
        ink.begin(1, 0.1f, 0.3f, 0.77f); ink.extend(0.7f, 0.31f, true); ink.end()
        ink.addNote(2, 0.2f, 0.5f, "Check this")

        // Same JSON as the phone app, so it survives a reload.
        val again = DeskInk(inkFile).apply { load() }
        assertEquals(1, again.pages[0]!!.size)
        assertTrue((again.pages[1]!![0] as Mark.Ink).highlighter)

        val src = File(fixtures, "rotated.pdf").readBytes()
        val out = ByteArrayOutputStream().also { PdfAnnotator.save(PdfReader(src), ink.pages.toMap(), it) }.toByteArray()
        File("build/pdf-out").mkdirs(); File("build/pdf-out/desktop-markup.pdf").writeBytes(out)
        Loader.loadPDF(out).use { doc ->
            assertEquals(12, doc.numberOfPages)
            assertEquals("Ink", doc.getPage(0).annotations.single().subtype)
            assertEquals("Ink", doc.getPage(1).annotations.single().subtype)
            assertEquals("FreeText", doc.getPage(2).annotations.single().subtype)
        }
        // The original bytes are untouched at the start of the file (incremental update).
        assertTrue(out.size > src.size && out.copyOf(src.size).contentEquals(src))
    }

    @Test
    fun holdSnapsAndErasingWorks() {
        val ink = DeskInk(File.createTempFile("ink", ".json").apply { delete() })
        // A closed box drawn freehand: points along each edge.
        ink.begin(0, 0.2f, 0.2f, 1f)
        for (i in 0..20) ink.extend(0.2f + 0.4f * i / 20, 0.2f, false)
        for (i in 0..20) ink.extend(0.6f, 0.2f + 0.4f * i / 20, false)
        for (i in 0..20) ink.extend(0.6f - 0.4f * i / 20, 0.6f, false)
        for (i in 0..19) ink.extend(0.2f, 0.6f - 0.4f * i / 20, false)
        assertTrue(ink.snapLive())
        assertEquals(ShapeKind.Rect, ink.live!!.shape)
        ink.end()

        ink.eraseWhole = false
        ink.beginBatch(); ink.eraseAlong(0, 0.4f, 0.1f, 0.4f, 0.3f, 1f); ink.endBatch()
        assertEquals(2, ink.pages[0]!!.size) // the top edge was cut through
        assertTrue(ink.undo())
        assertEquals(1, ink.pages[0]!!.size)
    }
}
