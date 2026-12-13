package app.lumen.desktop

import app.lumen.desktop.pdf.DeskInk
import app.lumen.reader.notebook.Paper
import app.lumen.reader.notebook.PaperPdf
import org.json.JSONObject
import java.io.File

/** Notebooks on PC: the same blank-paper PDFs as the phone, kept in Lumen's data folder. */
object Notebooks {
    class Info(val file: File, val name: String, val paper: Paper, val pages: Int, val modified: Long)

    val dir: File get() = File(Platform.dataDir, "notebooks").apply { mkdirs() }

    private fun meta(pdf: File) = File(pdf.parentFile, pdf.nameWithoutExtension + ".json")

    fun isNotebook(file: File) = file.absoluteFile.parentFile == dir.absoluteFile && meta(file).exists()

    fun info(pdf: File): Info? = runCatching {
        val m = JSONObject(meta(pdf).readText())
        Info(pdf, m.optString("name", pdf.nameWithoutExtension), Paper.valueOf(m.getString("paper")), m.getInt("pages"), pdf.lastModified())
    }.getOrNull()

    fun list(): List<Info> = dir.listFiles { f -> f.extension == "pdf" }.orEmpty().mapNotNull { info(it) }.sortedByDescending { it.modified }

    fun create(paper: Paper, pages: Int = 3): Info {
        val taken = list().map { it.name }.toSet()
        val name = generateSequence(1) { it + 1 }.map { "Notebook $it" }.first { it !in taken }
        val file = File(dir, "notebook-" + System.currentTimeMillis() + ".pdf")
        write(file, paper, pages, name)
        return info(file)!!
    }

    /** Appends a blank page; ink is keyed by page index, so nothing drawn moves. */
    fun addPage(file: File): Info? {
        val i = info(file) ?: return null
        write(file, i.paper, i.pages + 1, i.name)
        return info(file)
    }

    fun rename(i: Info, name: String) {
        if (name.isNotBlank()) meta(i.file).writeText(JSONObject().put("paper", i.paper.name).put("pages", i.pages).put("name", name.trim()).toString())
    }

    fun delete(i: Info) {
        i.file.delete(); meta(i.file).delete(); DeskInk.fileFor(i.file).delete()
    }

    private fun write(file: File, paper: Paper, pages: Int, name: String) {
        file.writeAtomically(PaperPdf.bytes(paper, pages))
        meta(file).writeText(JSONObject().put("paper", paper.name).put("pages", pages).put("name", name).toString())
    }
}
