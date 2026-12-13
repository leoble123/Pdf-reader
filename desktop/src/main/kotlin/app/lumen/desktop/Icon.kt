package app.lumen.desktop

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Path
import app.lumen.reader.notebook.Paper

/** The app icon, drawn in code: an indigo tile with a page and a pen stroke. */
object LumenIcon : Painter() {
    override val intrinsicSize = Size(256f, 256f)

    override fun DrawScope.onDraw() {
        val s = size.minDimension
        drawRoundRect(
            Brush.linearGradient(listOf(Color(0xFF6C7BE6), Color(0xFF3141A6)), Offset.Zero, Offset(s, s)),
            cornerRadius = CornerRadius(s * 0.22f)
        )
        val l = s * 0.27f; val t = s * 0.2f
        drawRoundRect(Color.White, Offset(l, t), Size(s * 0.46f, s * 0.6f), CornerRadius(s * 0.05f))
        for (i in 0 until 3) {
            drawLine(Color(0xFFB9CBE6), Offset(l + s * 0.07f, t + s * (0.17f + i * 0.1f)), Offset(l + s * 0.39f, t + s * (0.17f + i * 0.1f)), s * 0.025f, StrokeCap.Round)
        }
        val pen = Path().apply {
            moveTo(l + s * 0.06f, t + s * 0.5f)
            cubicTo(l + s * 0.16f, t + s * 0.38f, l + s * 0.26f, t + s * 0.58f, l + s * 0.4f, t + s * 0.44f)
        }
        drawPath(pen, Color(0xFFE5484D), style = Stroke(s * 0.04f, cap = StrokeCap.Round))
    }
}

/** Notebook paper in Compose, matching the PDF the paper generator writes. */
fun DrawScope.drawPaper(paper: Paper) {
    drawRect(Color.White)
    val k = size.width / app.lumen.reader.notebook.PaperPdf.PAGE_W
    val w = size.width; val h = size.height
    when (paper) {
        Paper.Blank -> {}
        Paper.Lined -> {
            var y = 96f * k
            while (y < h - 36f * k) { drawLine(Color(0xFFB9CBE6), Offset(36f * k, y), Offset(w - 36f * k, y), 0.6f * k.coerceAtLeast(1f)); y += 24f * k }
            drawLine(Color(0xFFF0A8A8), Offset(72f * k, 36f * k), Offset(72f * k, h - 36f * k), 0.8f * k.coerceAtLeast(1f))
        }
        Paper.Grid -> {
            val c = Color(0xFFD3DBE6)
            var x = 18f * k
            while (x < w) { drawLine(c, Offset(x, 0f), Offset(x, h), 1f); x += 18f * k }
            var y = 18f * k
            while (y < h) { drawLine(c, Offset(0f, y), Offset(w, y), 1f); y += 18f * k }
        }
        Paper.Dots -> {
            var y = 18f * k
            while (y < h) {
                var x = 18f * k
                while (x < w) { drawCircle(Color(0xFFAEB8C6), (0.9f * k).coerceAtLeast(0.8f), Offset(x, y)); x += 18f * k }
                y += 18f * k
            }
        }
    }
}
