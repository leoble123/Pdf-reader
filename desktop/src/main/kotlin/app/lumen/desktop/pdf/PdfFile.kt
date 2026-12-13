package app.lumen.desktop.pdf

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import org.apache.pdfbox.Loader
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.printing.PDFPageable
import org.apache.pdfbox.rendering.ImageType
import org.apache.pdfbox.rendering.PDFRenderer
import org.apache.pdfbox.text.PDFTextStripper
import org.apache.pdfbox.text.TextPosition
import java.awt.print.PrinterJob
import java.io.Closeable
import java.io.File
import java.util.concurrent.Executors

class PasswordRequired : Exception("This PDF is password protected")

/**
 * A PDF opened with PDFBox. PDFBox isn't thread-safe, so every call runs on one worker thread.
 * The file is read into memory first, so Windows never keeps it locked and saving over it works.
 */
class PdfFile private constructor(val file: File, private val doc: PDDocument) : Closeable {
    private val thread = Executors.newSingleThreadExecutor { r -> Thread(r, "pdf-" + file.name).apply { isDaemon = true } }
    private val worker = thread.asCoroutineDispatcher()
    private val renderer = PDFRenderer(doc).apply { isSubsamplingAllowed = true }

    val pageCount = doc.numberOfPages

    /** Display size of each page in points (rotation applied). */
    val sizes: List<Pair<Float, Float>> = List(pageCount) { i ->
        val p = doc.getPage(i)
        val box = p.cropBox
        if (p.rotation % 180 != 0) box.height to box.width else box.width to box.height
    }

    fun aspect(i: Int) = sizes[i].first / sizes[i].second

    // Least-recently-used pages, bounded by pixels rather than count.
    private val cache = object : LinkedHashMap<Pair<Int, Int>, ImageBitmap>(32, 0.75f, true) {
        var pixels = 0L
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Pair<Int, Int>, ImageBitmap>): Boolean {
            if (pixels <= MaxCachedPixels) return false
            pixels -= eldest.value.width.toLong() * eldest.value.height
            return true
        }
    }

    fun cached(page: Int, widthPx: Int): ImageBitmap? = synchronized(cache) { cache[page to widthPx] }

    /** Any already-rendered version of the page, to show (scaled) while a sharper one renders. */
    fun anyCached(page: Int): ImageBitmap? = synchronized(cache) {
        cache.entries.filter { it.key.first == page }.maxByOrNull { it.key.second }?.value
    }

    suspend fun render(page: Int, widthPx: Int): ImageBitmap {
        cached(page, widthPx)?.let { return it }
        return withContext(worker) {
            cached(page, widthPx) ?: run {
                val scale = widthPx / sizes[page].first
                val img = renderer.renderImage(page, scale, ImageType.RGB).toComposeImageBitmap()
                synchronized(cache) {
                    cache[page to widthPx] = img
                    cache.pixels += img.width.toLong() * img.height
                    // Trim now rather than waiting for the next insert.
                    val it = cache.entries.iterator()
                    while (cache.pixels > MaxCachedPixels && it.hasNext()) {
                        val e = it.next()
                        if (e.key == page to widthPx) continue
                        cache.pixels -= e.value.width.toLong() * e.value.height
                        it.remove()
                    }
                }
                img
            }
        }
    }

    /** Case-insensitive search; reports each page's hits as page-normalized boxes as it goes. */
    suspend fun search(query: String, onPage: (Int, List<Rect>) -> Unit) = withContext(worker) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return@withContext
        for (i in 0 until pageCount) {
            val (w, h) = sizes[i]
            val chars = ArrayList<TextPosition>()
            val stripper = object : PDFTextStripper() {
                override fun writeString(text: String, positions: MutableList<TextPosition>) {
                    chars += positions
                    // Repeating the last glyph marks a word break (turned into a space below).
                    positions.lastOrNull()?.let { chars += it }
                }
            }
            stripper.startPage = i + 1
            stripper.endPage = i + 1
            stripper.getText(doc)
            // Rebuild a searchable string with one entry per glyph so matches map back to boxes.
            val sb = StringBuilder()
            val owners = ArrayList<TextPosition?>()
            var prev: TextPosition? = null
            for (tp in chars) {
                if (tp === prev) {
                    sb.append(' '); owners += null
                } else {
                    val u = tp.unicode.orEmpty()
                    for (ch in u.lowercase()) { sb.append(ch); owners += tp }
                }
                prev = tp
            }
            val text = sb.toString()
            val hits = ArrayList<Rect>()
            var from = text.indexOf(q)
            while (from >= 0) {
                val glyphs = (from until from + q.length).mapNotNull { owners[it] }
                if (glyphs.isNotEmpty()) {
                    val l = glyphs.minOf { it.xDirAdj }; val r = glyphs.maxOf { it.xDirAdj + it.widthDirAdj }
                    val t = glyphs.minOf { it.yDirAdj - it.heightDir }; val b = glyphs.maxOf { it.yDirAdj }
                    hits += Rect(l / w, t / h, r / w, (b + 1.5f) / h)
                }
                from = text.indexOf(q, from + q.length)
            }
            if (hits.isNotEmpty()) withContext(kotlinx.coroutines.Dispatchers.Main) { onPage(i, hits) }
        }
    }

    /** System print dialog; "Microsoft Print to PDF" and friends work too. */
    suspend fun print(jobName: String): Boolean = withContext(worker) {
        val job = PrinterJob.getPrinterJob()
        job.jobName = jobName
        job.setPageable(PDFPageable(doc))
        if (job.printDialog()) {
            job.print(); true
        } else false
    }

    override fun close() {
        thread.submit { doc.close() }
        thread.shutdown()
    }

    companion object {
        /**
         * PDFBox indexes the system fonts the first time a page needs one, which can take seconds.
         * Doing it in the background at startup keeps the first PDF from opening slowly.
         */
        fun warmUp() {
            Thread({ runCatching { org.apache.pdfbox.pdmodel.font.FontMappers.instance().getFontBoxFont("Helvetica", null) } }, "font-index")
                .apply { isDaemon = true; priority = Thread.MIN_PRIORITY }.start()
        }

        private const val MaxCachedPixels = 60_000_000L // ~240 MB of pages

        suspend fun open(file: File, password: String? = null): PdfFile = withContext(kotlinx.coroutines.Dispatchers.IO) {
            val bytes = file.readBytes()
            val doc = try {
                if (password != null) Loader.loadPDF(bytes, password) else Loader.loadPDF(bytes)
            } catch (e: org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException) {
                throw PasswordRequired()
            }
            PdfFile(file, doc)
        }
    }
}
