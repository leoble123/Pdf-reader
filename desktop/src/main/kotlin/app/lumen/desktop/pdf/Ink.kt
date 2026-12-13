package app.lumen.desktop.pdf

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import app.lumen.desktop.Platform
import app.lumen.reader.core.PenMath
import app.lumen.reader.core.ShapeKind
import app.lumen.reader.pdf.Mark
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.hypot

enum class InkTool(val label: String) { Pen("Pen"), Highlighter("Highlighter"), Eraser("Eraser"), Text("Text") }

/** The stroke being drawn. Points are page-normalized like everything else. */
class LiveStroke(val page: Int, val color: Int, val width: Float, val highlighter: Boolean, val aspect: Float) {
    val points = ArrayList<Float>(256)
    var shape: ShapeKind? = null

    fun add(x: Float, y: Float): Boolean {
        if (shape == ShapeKind.Line) {
            val l = PenMath.line(points[0], points[1], x, y, aspect)
            points[2] = l[2]; points[3] = l[3]
            return true
        }
        if (shape != null) return false
        val n = points.size
        if (n >= 2 && hypot(x - points[n - 2], (y - points[n - 1]) / aspect) < 0.0012f) return false
        points += x; points += y
        return true
    }

    /** Straight line from the start to here (Shift held). */
    fun lineTo(x: Float, y: Float) {
        val l = PenMath.line(points[0], points[1], x, y, aspect)
        points.clear(); l.forEach { points += it }
        shape = ShapeKind.Line
    }

    fun snap(): Boolean {
        if (shape != null || points.size < 4) return false
        val s = PenMath.snap(points.toFloatArray(), aspect) ?: return false
        points.clear(); s.points.forEach { points += it }
        shape = s.kind
        return true
    }
}

/**
 * Markup for one PDF on PC. Same model and same saved format as the Android app's ink, so the
 * marks are written into the PDF by the shared annotation engine.
 */
class DeskInk(private val file: File) {
    var tool by mutableStateOf(InkTool.Pen)
    var color by mutableIntStateOf(Palette[0])
    var width by mutableFloatStateOf(0.004f)
    var eraseWhole by mutableStateOf(true)
    var eraserSize by mutableFloatStateOf(0.016f)
    val pages = mutableStateMapOf<Int, List<Mark>>()
    var live by mutableStateOf<LiveStroke?>(null)
        private set
    var liveVersion by mutableIntStateOf(0)
        private set

    private val undo = mutableStateListOf<Map<Int, List<Mark>>>()
    private val redo = mutableStateListOf<Map<Int, List<Mark>>>()
    private var batch = false
    private var batchChanged = false

    val canUndo get() = undo.isNotEmpty()
    val canRedo get() = redo.isNotEmpty()
    val isEmpty get() = pages.values.all { it.isEmpty() }

    private fun snapshot() {
        if (batch) {
            if (batchChanged) return
            batchChanged = true
        }
        undo += pages.toMap()
        if (undo.size > 200) undo.removeAt(0)
        redo.clear()
    }

    fun undo(): Boolean {
        val prev = undo.removeLastOrNull() ?: return false
        redo += pages.toMap()
        pages.clear(); pages.putAll(prev); persist(); return true
    }

    fun redo(): Boolean {
        val next = redo.removeLastOrNull() ?: return false
        undo += pages.toMap()
        pages.clear(); pages.putAll(next); persist(); return true
    }

    fun begin(page: Int, x: Float, y: Float, aspect: Float) {
        val hl = tool == InkTool.Highlighter
        live = LiveStroke(page, color, if (hl) width * 4 else width, hl, aspect).also { it.add(x, y) }
        liveVersion++
    }

    fun extend(x: Float, y: Float, straight: Boolean) {
        val l = live ?: return
        val cx = x.coerceIn(0f, 1f); val cy = y.coerceIn(0f, 1f)
        if (straight) {
            l.lineTo(cx, cy); liveVersion++
        } else if (l.add(cx, cy)) liveVersion++
    }

    fun snapLive(): Boolean = live?.snap()?.also { if (it) liveVersion++ } ?: false

    fun end() {
        val l = live ?: return
        live = null; liveVersion++
        snapshot()
        pages[l.page] = pages[l.page].orEmpty() + Mark.Ink(l.points.toFloatArray(), l.color, l.width, l.highlighter)
        persist()
    }

    fun cancel() {
        live = null; liveVersion++
    }

    fun beginBatch() {
        batch = true; batchChanged = false
    }

    fun endBatch() {
        batch = false
        if (batchChanged) persist()
        batchChanged = false
    }

    fun eraseAlong(page: Int, x0: Float, y0: Float, x1: Float, y1: Float, aspect: Float) {
        val steps = (hypot(x1 - x0, (y1 - y0) / aspect) / (eraserSize * 0.5f)).toInt().coerceIn(1, 64)
        for (i in 1..steps) {
            val t = i.toFloat() / steps
            erase(page, x0 + (x1 - x0) * t, y0 + (y1 - y0) * t, aspect)
        }
    }

    fun erase(page: Int, x: Float, y: Float, aspect: Float) {
        val marks = pages[page] ?: return
        var changed = false
        val out = ArrayList<Mark>(marks.size)
        for (m in marks) when (m) {
            is Mark.Ink -> {
                val reach = eraserSize + m.width / 2
                val bb = m.bounds
                if (x < bb[0] - reach || x > bb[2] + reach || y < bb[1] - reach * aspect || y > bb[3] + reach * aspect) {
                    out += m; continue
                }
                if (eraseWhole) {
                    if (PenMath.touches(m.points, x, y, reach, aspect)) changed = true else out += m
                } else {
                    val pieces = PenMath.eraseFrom(m.points, m.widths, x, y, reach, aspect)
                    if (pieces == null) out += m else {
                        changed = true
                        pieces.forEach { out += Mark.Ink(it.points, m.color, m.width, m.highlighter, it.widths) }
                    }
                }
            }
            is Mark.Note -> if (hypot(m.x - x, (m.y - y) / aspect) < eraserSize * 3) changed = true else out += m
        }
        if (changed) {
            snapshot(); pages[page] = out
            if (!batch) persist()
        }
    }

    fun addNote(page: Int, x: Float, y: Float, text: String) {
        if (text.isBlank()) return
        snapshot()
        pages[page] = pages[page].orEmpty() + Mark.Note(x, y, text.trim(), color, 0.022f)
        persist()
    }

    fun clearAll() {
        if (isEmpty) return
        snapshot(); pages.clear(); persist()
    }

    /** The marks are now inside the PDF itself. */
    fun discard() {
        undo.clear(); redo.clear(); pages.clear(); persist()
    }

    fun load() {
        if (!file.exists()) return
        runCatching {
            val root = JSONObject(file.readText())
            root.keys().forEach { k ->
                val arr = root.getJSONArray(k)
                pages[k.toInt()] = List(arr.length()) { i ->
                    val o = arr.getJSONObject(i)
                    if (o.has("t")) Mark.Note(o.getDouble("x").toFloat(), o.getDouble("y").toFloat(), o.getString("t"), o.getInt("c"), o.getDouble("s").toFloat())
                    else {
                        val p = o.getJSONArray("p")
                        val pw = o.optJSONArray("pw")
                        Mark.Ink(
                            FloatArray(p.length()) { p.getDouble(it).toFloat() }, o.getInt("c"), o.getDouble("w").toFloat(), o.optBoolean("h"),
                            pw?.let { a -> FloatArray(a.length()) { a.getDouble(it).toFloat() } }
                        )
                    }
                }
            }
        }
    }

    private fun persist() {
        val root = JSONObject()
        pages.forEach { (page, marks) ->
            if (marks.isEmpty()) return@forEach
            root.put(page.toString(), JSONArray().apply {
                marks.forEach { m ->
                    put(JSONObject().apply {
                        when (m) {
                            is Mark.Ink -> {
                                put("p", JSONArray().apply { m.points.forEach { put(it.toDouble()) } })
                                m.widths?.let { w -> put("pw", JSONArray().apply { w.forEach { put(it.toDouble()) } }) }
                                put("w", m.width.toDouble()); put("h", m.highlighter)
                            }
                            is Mark.Note -> {
                                put("x", m.x.toDouble()); put("y", m.y.toDouble()); put("t", m.text); put("s", m.size.toDouble())
                            }
                        }
                        put("c", m.color)
                    })
                }
            })
        }
        runCatching {
            file.parentFile?.mkdirs()
            if (root.length() == 0) file.delete() else file.writeText(root.toString())
        }
    }

    companion object {
        val Palette = listOf(
            0xFF1F6FEB.toInt(), 0xFFE5484D.toInt(), 0xFF30A46C.toInt(), 0xFFFFD60A.toInt(),
            0xFFFF7A1A.toInt(), 0xFF8E4EC6.toInt(), 0xFF111111.toInt(), 0xFFFFFFFF.toInt()
        )

        fun fileFor(pdf: File) = File(Platform.dataDir, "ink/" + Platform.hash(pdf.absolutePath) + ".json")

        fun forPdf(pdf: File) = DeskInk(fileFor(pdf)).apply { load() }
    }
}

const val HighlightAlpha = 0.38f

private fun inkPath(points: FloatArray, w: Float, h: Float): Path {
    val p = Path()
    val n = points.size / 2
    p.moveTo(points[0] * w, points[1] * h)
    if (n == 1) {
        p.lineTo(points[0] * w + 0.01f, points[1] * h); return p
    }
    for (i in 1 until n - 1) {
        val cx = points[i * 2] * w; val cy = points[i * 2 + 1] * h
        p.quadraticTo(cx, cy, (cx + points[i * 2 + 2] * w) / 2, (cy + points[i * 2 + 3] * h) / 2)
    }
    p.lineTo(points[n * 2 - 2] * w, points[n * 2 - 1] * h)
    return p
}

/** Draws marks on a page of the current draw size. [highlights] picks one half (they go on a multiply layer). */
fun DrawScope.drawMarks(marks: List<Mark>, measurer: TextMeasurer?, highlights: Boolean? = null) {
    val w = size.width; val h = size.height
    for (m in marks) when (m) {
        is Mark.Ink -> {
            if (highlights != null && highlights != m.highlighter) continue
            val c = if (m.highlighter) Color(m.color).copy(alpha = HighlightAlpha) else Color(m.color)
            val cap = if (m.highlighter) StrokeCap.Square else StrokeCap.Round
            val widths = m.widths
            if (widths != null && !m.highlighter && m.points.size >= 4) {
                // Pressure strokes from the phone: one segment per sample pair.
                for (i in 1 until m.points.size / 2) {
                    drawLine(
                        c, Offset(m.points[i * 2 - 2] * w, m.points[i * 2 - 1] * h), Offset(m.points[i * 2] * w, m.points[i * 2 + 1] * h),
                        strokeWidth = m.width * w * (widths[i - 1] + widths[i]) / 2, cap = StrokeCap.Round
                    )
                }
                continue
            }
            val path = (m.path as? Path)?.takeIf { m.pathW == w && m.pathH == h }
                ?: inkPath(m.points, w, h).also { m.path = it; m.pathW = w; m.pathH = h }
            drawPath(path, c, style = Stroke(m.width * w, cap = cap, join = StrokeJoin.Round))
        }
        is Mark.Note -> if (measurer != null && highlights != true) {
            val layout = measurer.measure(m.text, TextStyle(color = Color(m.color), fontSize = (m.size * w).toSp()))
            drawText(layout, topLeft = Offset(m.x * w, m.y * h - layout.size.height / 2f))
        }
    }
}

fun DrawScope.drawLive(stroke: LiveStroke) {
    val w = size.width; val h = size.height
    val pts = stroke.points.toFloatArray()
    if (pts.isEmpty()) return
    val c = if (stroke.highlighter) Color(stroke.color).copy(alpha = HighlightAlpha) else Color(stroke.color)
    drawPath(
        inkPath(pts, w, h), c,
        style = Stroke(stroke.width * w, cap = if (stroke.highlighter) StrokeCap.Square else StrokeCap.Round, join = StrokeJoin.Round)
    )
}
