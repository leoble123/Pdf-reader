package app.lumen.reader.pdf

import kotlin.math.max
import kotlin.math.min

/** Everything is stored in page-normalized coordinates (0..1 of page width/height) so it's resolution-free. */
sealed interface Mark {
    val color: Int
    fun translated(dx: Float, dy: Float): Mark
    fun recolored(color: Int): Mark

    /** [widths] holds per-point pressure multipliers of [width]; null means an even stroke. */
    class Ink(
        val points: FloatArray,
        override val color: Int,
        val width: Float,
        val highlighter: Boolean,
        val widths: FloatArray? = null
    ) : Mark {
        // The built path is cached for the size it was built at, so redraws don't rebuild it.
        // Platform path object (android.graphics.Path on phones, Compose Path on PC).
        @JvmField var path: Any? = null
        @JvmField var pathW = 0f
        @JvmField var pathH = 0f

        override fun translated(dx: Float, dy: Float) =
            Ink(FloatArray(points.size) { points[it] + if (it % 2 == 0) dx else dy }, color, width, highlighter, widths)

        override fun recolored(color: Int) = Ink(points, color, width, highlighter, widths)

        /** left, top, right, bottom of the points, so the eraser can skip far-away strokes cheaply. */
        val bounds: FloatArray by lazy {
            var l = 1f; var t = 1f; var r = 0f; var b = 0f
            for (i in 0 until points.size / 2) {
                l = min(l, points[i * 2]); r = max(r, points[i * 2])
                t = min(t, points[i * 2 + 1]); b = max(b, points[i * 2 + 1])
            }
            floatArrayOf(l, t, r, b)
        }

        /** Width used where only one is allowed (PDF /BS, flattened export of even strokes). */
        val averageWidth: Float get() = widths?.let { w -> width * w.average().toFloat() } ?: width
    }

    class Note(val x: Float, val y: Float, val text: String, override val color: Int, val size: Float) : Mark {
        override fun translated(dx: Float, dy: Float) = Note(x + dx, y + dy, text, color, size)
        override fun recolored(color: Int) = Note(x, y, text, color, size)
    }
}
