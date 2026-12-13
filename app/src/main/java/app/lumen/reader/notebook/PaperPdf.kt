package app.lumen.reader.notebook

import java.util.Locale

enum class Paper(val label: String) { Blank("Blank"), Lined("Lined"), Grid("Grid"), Dots("Dots") }

/**
 * Blank notebook paper as a vector PDF, shared by the Android app and Lumen for PC. Every page
 * points at the same content stream, so a 100-page notebook is barely bigger than a 1-page one.
 */
object PaperPdf {
    /** A4 in points. */
    const val PAGE_W = 595
    const val PAGE_H = 842

    fun bytes(paper: Paper, pages: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val offsets = ArrayList<Int>()
        fun obj(body: String) {
            offsets += out.size()
            out.write("${offsets.size} 0 obj\n$body\nendobj\n".toByteArray(Charsets.ISO_8859_1))
        }
        out.write("%PDF-1.4\n%\u00e2\u00e3\u00cf\u00d3\n".toByteArray(Charsets.ISO_8859_1))
        val content = paperOps(paper)
        // 1 catalog, 2 pages, 3 content, 4.. page objects
        obj("<< /Type /Catalog /Pages 2 0 R >>")
        obj("<< /Type /Pages /Kids [${(0 until pages).joinToString(" ") { "${it + 4} 0 R" }}] /Count $pages >>")
        obj("<< /Length ${content.length} >>\nstream\n$content\nendstream")
        repeat(pages) { obj("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 $PAGE_W $PAGE_H] /Contents 3 0 R /Resources << >> >>") }
        val xref = out.size()
        val sb = StringBuilder("xref\n0 ${offsets.size + 1}\n0000000000 65535 f \n")
        offsets.forEach { sb.append(String.format(Locale.US, "%010d 00000 n \n", it)) }
        sb.append("trailer\n<< /Size ${offsets.size + 1} /Root 1 0 R >>\nstartxref\n$xref\n%%EOF\n")
        out.write(sb.toString().toByteArray(Charsets.ISO_8859_1))
        return out.toByteArray()
    }

    /** The paper pattern as PDF drawing operators (origin bottom-left), matching Notebooks.drawPaper. */
    private fun paperOps(paper: Paper): String {
        val w = PAGE_W.toFloat(); val h = PAGE_H.toFloat()
        fun f(v: Float) = String.format(Locale.US, "%.2f", v)
        val sb = StringBuilder("1 1 1 rg 0 0 $PAGE_W $PAGE_H re f\n")
        when (paper) {
            Paper.Blank -> {}
            Paper.Lined -> {
                sb.append("0.725 0.796 0.902 RG 0.6 w\n")
                var y = 96f
                while (y < h - 36f) { sb.append("36 ${f(h - y)} m ${f(w - 36f)} ${f(h - y)} l\n"); y += 24f }
                sb.append("S\n0.941 0.659 0.659 RG 0.8 w 72 36 m 72 ${f(h - 36f)} l S\n")
            }
            Paper.Grid -> {
                sb.append("0.827 0.859 0.902 RG 0.6 w\n")
                var x = 18f
                while (x < w) { sb.append("${f(x)} 0 m ${f(x)} $PAGE_H l\n"); x += 18f }
                var y = 18f
                while (y < h) { sb.append("0 ${f(h - y)} m $PAGE_W ${f(h - y)} l\n"); y += 18f }
                sb.append("S\n")
            }
            Paper.Dots -> {
                // Round-capped zero-length lines are the cheapest dots in PDF.
                sb.append("0.682 0.722 0.776 RG 1.8 w 1 J\n")
                var y = 18f
                while (y < h) {
                    var x = 18f
                    while (x < w) { sb.append("${f(x)} ${f(h - y)} m ${f(x)} ${f(h - y)} l\n"); x += 18f }
                    y += 18f
                }
                sb.append("S\n")
            }
        }
        return sb.toString()
    }
}
