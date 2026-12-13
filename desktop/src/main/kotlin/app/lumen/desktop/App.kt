package app.lumen.desktop

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.KeyEvent
import app.lumen.desktop.pdf.DeskInk
import app.lumen.desktop.pdf.PageTheme
import app.lumen.desktop.pdf.PdfFile
import app.lumen.reader.core.FileKind
import java.io.File
import java.util.concurrent.atomic.AtomicLong

private val ids = AtomicLong()

sealed class Tab {
    val id = ids.incrementAndGet()
    abstract val title: String
    open val file: File? get() = null
    /** Unsaved changes: closing asks first. */
    open val dirty: Boolean get() = false
}

class HomeTab : Tab() {
    override val title get() = "Home"
}

class PdfTab(override val file: File, startPage: Int) : Tab() {
    val notebook get() = if (Notebooks.isNotebook(file)) Notebooks.info(file) else null
    override val title get() = notebook?.name ?: file.name
    override val dirty get() = !ink.isEmpty && notebook == null

    var doc by mutableStateOf<PdfFile?>(null)
    var error by mutableStateOf<String?>(null)
    var needsPassword by mutableStateOf(false)
    var reload by mutableIntStateOf(0)
    val list = LazyListState(startPage)
    var zoom by mutableFloatStateOf(1f)
    var theme by mutableStateOf(PageTheme.Light)
    var thumbs by mutableStateOf(false)
    var markup by mutableStateOf(Notebooks.isNotebook(file))
    val ink = DeskInk.forPdf(file)
    var searching by mutableStateOf(false)
    var query by mutableStateOf("")
    val hits = mutableStateMapOf<Int, List<Rect>>()
    var activeHit by mutableIntStateOf(0)
    var busy by mutableStateOf<String?>(null)
}

class DocTab(override val file: File, val kind: FileKind) : Tab() {
    override val title get() = file.name
}

class TextTab(override val file: File, val kind: FileKind) : Tab() {
    override val title get() = file.name
    var saved by mutableStateOf<String?>(null)
    var text by mutableStateOf<String?>(null)
    var charset = Charsets.UTF_8
    var preview by mutableStateOf(kind == FileKind.Markdown)
    override val dirty get() = text != null && text != saved
}

class TableTab(override val file: File) : Tab() {
    override val title get() = file.name
    var edited by mutableStateOf(false)
    override val dirty get() = edited
}

class ImageTab(override val file: File) : Tab() {
    override val title get() = file.name
}

class OtherTab(override val file: File, val kind: FileKind) : Tab() {
    override val title get() = file.name
}

class OrganizeTab(val sources: List<File>) : Tab() {
    override val title get() = "Organise · " + (sources.firstOrNull()?.name ?: "new PDF")
    var changed by mutableStateOf(false)
    override val dirty get() = changed
}

/** Everything the window shows: tabs, the persistent store, and the active key handler. */
class AppState(val store: Store) {
    val tabs = mutableStateListOf<Tab>(HomeTab())
    var selected by mutableIntStateOf(0)
    var window: ComposeWindow? = null
    var closing by mutableStateOf<Tab?>(null)
    var message by mutableStateOf<String?>(null)
    /** Set by the visible tab; receives key presses the window didn't handle. */
    var keyHandler: ((KeyEvent) -> Boolean)? = null

    val current get() = tabs.getOrNull(selected)

    fun open(file: File, page: Int? = null) {
        val f = file.absoluteFile
        if (!f.isFile) {
            toast("Can't find ${f.name}"); store.forget(f.path); return
        }
        tabs.indexOfFirst { it.file?.absoluteFile == f && it !is OrganizeTab }.takeIf { it >= 0 }?.let { selected = it; return }
        val kind = FileKind.detect(f.name, null)
        val tab = when (kind) {
            FileKind.Pdf -> PdfTab(f, page ?: store.pageOf(f))
            FileKind.Docx, FileKind.Pptx, FileKind.Odt, FileKind.Epub -> DocTab(f, kind)
            FileKind.Markdown, FileKind.Code, FileKind.Text -> TextTab(f, kind)
            FileKind.Csv, FileKind.Xlsx -> TableTab(f)
            FileKind.Image, FileKind.Svg -> if (f.extension.lowercase() in ImageExtensions) ImageTab(f) else OtherTab(f, kind)
            else -> OtherTab(f, kind)
        }
        if (!Notebooks.isNotebook(f)) store.record(f)
        tabs += tab
        selected = tabs.lastIndex
    }

    fun add(tab: Tab) {
        tabs += tab; selected = tabs.lastIndex
    }

    fun requestClose(tab: Tab) {
        if (tab is HomeTab) return
        if (tab.dirty) closing = tab else close(tab)
    }

    fun close(tab: Tab) {
        val i = tabs.indexOf(tab)
        if (i < 0) return
        (tab as? PdfTab)?.doc?.close()
        tabs.removeAt(i)
        if (selected >= tabs.size || selected > i) selected = (selected - 1).coerceAtLeast(0)
        closing = null
    }

    fun toast(text: String) {
        message = text
    }

    companion object {
        val ImageExtensions = setOf("png", "jpg", "jpeg", "gif", "bmp", "wbmp", "tif", "tiff", "webp", "ico", "svg")
    }
}
