package app.lumen.desktop

import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import org.jetbrains.skia.EncodedImageFormat
import org.junit.BeforeClass
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** Renders the desktop UI offscreen (no display needed) into desktop/build/screenshots. */
class ScreenshotTest {
    companion object {
        val out = File("build/screenshots").apply { mkdirs() }
        val fixtures = File("../app/src/test/resources/fixtures")

        @BeforeClass @JvmStatic
        fun dataDir() {
            System.setProperty("lumen.data", Files.createTempDirectory("lumen-data").toString())
            // Index fonts up front so the first screenshot doesn't race PDFBox's one-off font scan.
            org.apache.pdfbox.pdmodel.font.FontMappers.instance().getFontBoxFont("Helvetica", null)
        }
    }

    private fun shoot(name: String, dark: Boolean = false, frames: Int = 40, w: Int = 1280, h: Int = 820, content: @Composable () -> Unit) {
        val scene = ImageComposeScene(w, h, Density(1f)) {
            LumenTheme(if (dark) ThemeMode.Dark else ThemeMode.Light) { content() }
        }
        var t = 0L
        repeat(frames) {
            scene.render(t)
            Thread.sleep(60)
            t += 60_000_000L
        }
        val img = scene.render(t)
        File(out, "$name.png").writeBytes(img.encodeToData(EncodedImageFormat.PNG)!!.bytes)
        scene.close()
    }

    private fun app(vararg files: String, setup: (AppState) -> Unit = {}): AppState {
        val a = AppState(Store())
        files.forEach { a.open(File(fixtures, it).absoluteFile) }
        setup(a)
        return a
    }

    @Test fun home() {
        val a = app("sample.pdf", "sample.docx", "sample.xlsx", "sample.md") { it.selected = 0 }
        Notebooks.create(app.lumen.reader.notebook.Paper.Grid)
        shoot("home") { AppContent(a) }
    }

    @Test fun pdf() {
        val a = app("sample.pdf")
        shoot("pdf") { AppContent(a) }
    }

    @Test fun pdfDarkMarkup() {
        val a = app("rotated.pdf") { a ->
            val t = a.current as PdfTab
            t.markup = true; t.thumbs = true
            t.ink.begin(0, 0.1f, 0.1f, 0.77f); listOf(0.2f to 0.15f, 0.3f to 0.1f, 0.4f to 0.16f).forEach { (x, y) -> t.ink.extend(x, y, false) }; t.ink.end()
            t.ink.tool = app.lumen.desktop.pdf.InkTool.Highlighter
            t.ink.begin(0, 0.1f, 0.25f, 0.77f); t.ink.extend(0.6f, 0.25f, true); t.ink.end()
        }
        shoot("pdf_markup_dark", dark = true) { AppContent(a) }
    }

    @Test fun word() = shoot("docx") { AppContent(app("sample.docx")) }
    @Test fun slides() = shoot("pptx") { AppContent(app("sample.pptx")) }
    @Test fun epub() = shoot("epub", dark = true) { AppContent(app("sample.epub")) }
    @Test fun odt() = shoot("odt") { AppContent(app("sample.odt")) }
    @Test fun excel() = shoot("xlsx") { AppContent(app("sample.xlsx")) }
    @Test fun csv() = shoot("csv", dark = true) { AppContent(app("sample.csv")) }
    @Test fun markdown() = shoot("markdown") { AppContent(app("sample.md")) }
    @Test fun markdownEdit() = shoot("markdown_edit", dark = true) { AppContent(app("sample.md") { (it.current as TextTab).preview = false }) }
    @Test fun image() = shoot("image", dark = true) { AppContent(app("sample.jpg")) }
    @Test fun organise() = shoot("organise") {
        AppContent(AppState(Store()).also { it.add(OrganizeTab(listOf(File(fixtures, "sample.pdf"), File(fixtures, "scan_photo.jpg")))) })
    }
    @Test fun notebook() {
        val nb = Notebooks.create(app.lumen.reader.notebook.Paper.Lined)
        val a = AppState(Store()).also { it.open(nb.file) }
        val t = a.current as PdfTab
        t.ink.begin(0, 0.15f, 0.12f, 0.707f)
        for (i in 1..40) t.ink.extend(0.15f + i * 0.012f, 0.12f + 0.02f * kotlin.math.sin(i * 0.5f), false)
        t.ink.end()
        // A wobbly hand-drawn box, held at the end: snaps to a clean rectangle.
        t.ink.begin(0, 0.2f, 0.3f, 0.707f)
        for (i in 0..20) t.ink.extend(0.2f + 0.4f * i / 20, 0.3f + 0.004f * kotlin.math.sin(i * 1f), false)
        for (i in 0..20) t.ink.extend(0.6f + 0.004f * kotlin.math.sin(i * 1f), 0.3f + 0.15f * i / 20, false)
        for (i in 0..20) t.ink.extend(0.6f - 0.4f * i / 20, 0.45f, false)
        for (i in 0..19) t.ink.extend(0.2f, 0.45f - 0.15f * i / 20, false)
        t.ink.snapLive(); t.ink.end()
        shoot("notebook") { AppContent(a) }
    }
}
