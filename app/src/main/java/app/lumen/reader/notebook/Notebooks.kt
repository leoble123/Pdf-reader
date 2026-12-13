package app.lumen.reader.notebook

import android.content.Context
import android.graphics.Paint
import android.net.Uri
import app.lumen.reader.core.DocRef
import app.lumen.reader.core.FileKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.Locale

/**
 * Notebooks are plain PDFs of empty paper kept in app storage. Opening one drops straight into
 * markup, so every pen feature (pressure, palm rejection, lasso, shapes…) works on them, and the
 * ink is stored separately, which lets pages be added by regenerating the paper underneath.
 */
object Notebooks {
    /** A4 in points. */
    const val PAGE_W = PaperPdf.PAGE_W
    const val PAGE_H = PaperPdf.PAGE_H

    class Info(val file: File, val name: String, val paper: Paper, val pages: Int, val modified: Long) {
        fun ref() = DocRef(Uri.fromFile(file), file.name, "application/pdf", file.length(), FileKind.Pdf)
    }

    fun dir(context: Context) = File(context.filesDir, "notebooks").apply { mkdirs() }

    fun isNotebook(context: Context, ref: DocRef): Boolean =
        ref.uri.scheme == "file" && ref.uri.path?.startsWith(dir(context).path + "/") == true

    private fun metaFile(pdf: File) = File(pdf.parentFile, pdf.nameWithoutExtension + ".json")

    fun list(context: Context): List<Info> =
        dir(context).listFiles { f -> f.extension == "pdf" }.orEmpty()
            .mapNotNull { info(it) }
            .sortedByDescending { it.modified }

    fun info(pdf: File): Info? = runCatching {
        val meta = JSONObject(metaFile(pdf).readText())
        Info(pdf, meta.optString("name", pdf.nameWithoutExtension), Paper.valueOf(meta.getString("paper")), meta.getInt("pages"), pdf.lastModified())
    }.getOrNull()

    fun info(context: Context, ref: DocRef): Info? = ref.uri.path?.let { File(it) }?.takeIf { isNotebook(context, ref) }?.let { info(it) }

    suspend fun create(context: Context, paper: Paper, pages: Int = 3): Info = withContext(Dispatchers.IO) {
        val taken = list(context).map { it.name }.toSet()
        val name = generateSequence(1) { it + 1 }.map { "Notebook $it" }.first { it !in taken }
        val file = File(dir(context), "notebook-" + System.currentTimeMillis() + ".pdf")
        write(file, paper, pages, name)
        info(file)!!
    }

    /** Appends a blank page. Ink is keyed by page index, so existing pages keep theirs. */
    suspend fun addPage(context: Context, ref: DocRef): Info? = withContext(Dispatchers.IO) {
        val current = info(context, ref) ?: return@withContext null
        write(current.file, current.paper, current.pages + 1, current.name)
        info(current.file)
    }

    suspend fun rename(info: Info, name: String) = withContext(Dispatchers.IO) {
        if (name.isBlank()) return@withContext
        metaFile(info.file).writeText(meta(info.paper, info.pages, name.trim()).toString())
    }

    fun delete(context: Context, info: Info) {
        info.file.delete()
        metaFile(info.file).delete()
        app.lumen.reader.pdf.InkController.fileFor(context, info.ref()).delete()
    }

    private fun meta(paper: Paper, pages: Int, name: String) =
        JSONObject().put("paper", paper.name).put("pages", pages).put("name", name)

    /** Writes [pages] pages of [paper] (see [PaperPdf]) and the notebook's metadata. */
    fun write(file: File, paper: Paper, pages: Int, name: String) {
        val bytes = PaperPdf.bytes(paper, pages)
        // Write beside the old file and swap, so an open renderer never sees a half-written PDF.
        val tmp = File(file.parentFile, file.name + ".part")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(file)) {
            tmp.copyTo(file, overwrite = true); tmp.delete()
        }
        metaFile(file).writeText(meta(paper, pages, name).toString())
    }

    /** Draws one sheet of paper in page points; also used for previews. */
    fun drawPaper(c: android.graphics.Canvas, paper: Paper, w: Float, h: Float) {
        c.drawColor(android.graphics.Color.WHITE)
        val k = w / PAGE_W
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFB9CBE6.toInt(); strokeWidth = 0.6f * k }
        when (paper) {
            Paper.Blank -> {}
            Paper.Lined -> {
                val step = 24f * k
                var y = 96f * k
                while (y < h - 36f * k) {
                    c.drawLine(36f * k, y, w - 36f * k, y, line); y += step
                }
                val margin = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF0A8A8.toInt(); strokeWidth = 0.8f * k }
                c.drawLine(72f * k, 36f * k, 72f * k, h - 36f * k, margin)
            }
            Paper.Grid -> {
                line.color = 0xFFD3DBE6.toInt()
                val step = 18f * k
                var x = 18f * k
                while (x < w) { c.drawLine(x, 0f, x, h, line); x += step }
                var y = 18f * k
                while (y < h) { c.drawLine(0f, y, w, y, line); y += step }
            }
            Paper.Dots -> {
                val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFAEB8C6.toInt() }
                val step = 18f * k
                var y = 18f * k
                while (y < h) {
                    var x = 18f * k
                    while (x < w) { c.drawCircle(x, y, 0.9f * k, dot); x += step }
                    y += step
                }
            }
        }
    }
}
