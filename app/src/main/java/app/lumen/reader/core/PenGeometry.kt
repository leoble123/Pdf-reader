package app.lumen.reader.core

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * Pen geometry shared by the Android app and Lumen for PC: no platform types here.
 *
 * All geometry is in surface-normalized coordinates (0..1 of width and height). Distances are
 * measured in "width units": y differences are divided by the surface aspect (w / h) so a
 * circle is a circle whatever the page shape.
 */

enum class ShapeKind { Line, Rect, Ellipse }

object PenMath {
    /** Maps stylus pressure (0..1) to a width multiplier with a gentle curve. */
    fun pressureWidth(pressure: Float): Float =
        (0.28f + 1.05f * pressure.coerceIn(0f, 1f).pow(0.8f)).coerceIn(0.28f, 1.35f)

    class Snapped(val kind: ShapeKind, val points: FloatArray)

    /**
     * Recognises what a held stroke was meant to be. Closed loops become a rectangle or an
     * ellipse when they fit one well; open strokes become a straight line (start → end, with
     * near-horizontal/vertical/diagonal angles snapped exactly). Returns null for messy closed
     * scribbles so they're left alone.
     */
    fun snap(points: FloatArray, aspect: Float): Snapped? {
        val n = points.size / 2
        if (n < 2) return null
        val ay = 1f / aspect
        var minX = Float.MAX_VALUE; var maxX = -Float.MAX_VALUE
        var minY = Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
        var length = 0f
        for (i in 0 until n) {
            val x = points[i * 2]; val y = points[i * 2 + 1] * ay
            minX = min(minX, x); maxX = max(maxX, x); minY = min(minY, y); maxY = max(maxY, y)
            if (i > 0) length += hypot(x - points[i * 2 - 2], y - points[i * 2 - 1] * ay)
        }
        val bw = maxX - minX; val bh = maxY - minY
        val diag = hypot(bw, bh)
        if (diag < 1e-4f) return null
        val sx = points[0]; val sy = points[1] * ay
        val ex = points[n * 2 - 2]; val ey = points[n * 2 - 1] * ay
        val closed = n >= 8 && hypot(ex - sx, ey - sy) < 0.25f * diag && length > 1.8f * diag &&
            min(bw, bh) > 0.12f * max(bw, bh)
        if (!closed) {
            // A stroke that ends near where it started isn't meant as a line; don't shrink it to a dot.
            if (hypot(ex - sx, ey - sy) < 0.35f * diag) return null
            return Snapped(ShapeKind.Line, line(points[0], points[1], points[n * 2 - 2], points[n * 2 - 1], aspect))
        }

        val cx = (minX + maxX) / 2; val cy = (minY + maxY) / 2
        val rx = bw / 2; val ry = bh / 2
        val rMin = min(rx, ry)
        var ellipseErr = 0f; var rectErr = 0f
        for (i in 0 until n) {
            val x = points[i * 2]; val y = points[i * 2 + 1] * ay
            ellipseErr += abs(hypot((x - cx) / rx, (y - cy) / ry) - 1f)
            rectErr += min(min(abs(x - minX), abs(x - maxX)), min(abs(y - minY), abs(y - maxY))) / rMin
        }
        ellipseErr /= n; rectErr /= n
        return when {
            rectErr < 0.16f && rectErr < ellipseErr * 0.9f -> Snapped(ShapeKind.Rect, rect(minX, minY / ay, maxX, maxY / ay))
            ellipseErr < 0.2f -> Snapped(ShapeKind.Ellipse, ellipse(cx, cy / ay, rx, ry / ay))
            else -> null
        }
    }

    /** A two-point line; angles within 4° of a multiple of 45° are made exact. */
    fun line(x0: Float, y0: Float, x1: Float, y1: Float, aspect: Float): FloatArray {
        val ay = 1f / aspect
        val dx = x1 - x0; val dy = (y1 - y0) * ay
        val len = hypot(dx, dy)
        val angle = atan2(dy, dx)
        val step = (Math.PI / 4).toFloat()
        val snapped = (angle / step).roundToInt() * step
        if (len > 0f && abs(angle - snapped) < Math.toRadians(4.0).toFloat()) {
            return floatArrayOf(x0, y0, x0 + cos(snapped) * len, y0 + sin(snapped) * len / ay)
        }
        return floatArrayOf(x0, y0, x1, y1)
    }

    /** Corners are doubled so midpoint smoothing keeps them sharp. */
    fun rect(l: Float, t: Float, r: Float, b: Float) = floatArrayOf(
        l, t, l, t, r, t, r, t, r, b, r, b, l, b, l, b, l, t, l, t
    )

    fun ellipse(cx: Float, cy: Float, rx: Float, ry: Float, segments: Int = 64): FloatArray {
        val out = FloatArray((segments + 1) * 2)
        for (i in 0..segments) {
            val a = (i.toDouble() / segments * 2 * Math.PI) - Math.PI / 2
            out[i * 2] = cx + (cos(a) * rx).toFloat()
            out[i * 2 + 1] = cy + (sin(a) * ry).toFloat()
        }
        return out
    }

    fun pointInPolygon(x: Float, y: Float, poly: FloatArray): Boolean {
        var inside = false
        val n = poly.size / 2
        var j = n - 1
        for (i in 0 until n) {
            val xi = poly[i * 2]; val yi = poly[i * 2 + 1]
            val xj = poly[j * 2]; val yj = poly[j * 2 + 1]
            if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) inside = !inside
            j = i
        }
        return inside
    }

    /** True if any part of the polyline passes within [radius] (width units) of (x, y). */
    fun touches(points: FloatArray, x: Float, y: Float, radius: Float, aspect: Float): Boolean {
        val ay = 1f / aspect
        val n = points.size / 2
        if (n == 1) return hypot(points[0] - x, (points[1] - y) * ay) < radius
        for (i in 1 until n) {
            if (segmentDistance(x, y * ay, points[i * 2 - 2], points[i * 2 - 1] * ay, points[i * 2], points[i * 2 + 1] * ay) < radius) return true
        }
        return false
    }

    private fun segmentDistance(px: Float, py: Float, x0: Float, y0: Float, x1: Float, y1: Float): Float {
        val dx = x1 - x0; val dy = y1 - y0
        val len2 = dx * dx + dy * dy
        val t = if (len2 == 0f) 0f else (((px - x0) * dx + (py - y0) * dy) / len2).coerceIn(0f, 1f)
        return hypot(px - (x0 + t * dx), py - (y0 + t * dy))
    }

    class Piece(val points: FloatArray, val widths: FloatArray?)

    /**
     * Cuts the part of a stroke under a round eraser out of it. Returns null when the stroke
     * isn't touched, otherwise the surviving pieces (possibly none).
     */
    fun eraseFrom(points: FloatArray, widths: FloatArray?, x: Float, y: Float, radius: Float, aspect: Float): List<Piece>? {
        if (!touches(points, x, y, radius, aspect)) return null
        // Densify first so long straight segments (snapped lines, shapes) can be cut mid-way.
        val step = radius / 2
        val ay = 1f / aspect
        val px = ArrayList<Float>(points.size); val pw = if (widths != null) ArrayList<Float>(points.size / 2) else null
        val n = points.size / 2
        for (i in 0 until n) {
            if (i > 0) {
                val x0 = points[i * 2 - 2]; val y0 = points[i * 2 - 1]
                val x1 = points[i * 2]; val y1 = points[i * 2 + 1]
                val parts = (hypot(x1 - x0, (y1 - y0) * ay) / step).toInt()
                for (k in 1 until parts) {
                    val t = k.toFloat() / parts
                    px += x0 + (x1 - x0) * t; px += y0 + (y1 - y0) * t
                    pw?.add(widths!![i - 1] + (widths[i] - widths[i - 1]) * t)
                }
            }
            px += points[i * 2]; px += points[i * 2 + 1]
            pw?.add(widths!![i])
        }
        val pieces = ArrayList<Piece>()
        var start = -1
        val m = px.size / 2
        fun flush(end: Int) {
            if (start >= 0 && end - start >= 2) {
                val pts = FloatArray((end - start) * 2) { px[start * 2 + it] }
                pieces += Piece(pts, pw?.let { w -> FloatArray(end - start) { w[start + it] } })
            }
            start = -1
        }
        for (i in 0 until m) {
            val inside = hypot(px[i * 2] - x, (px[i * 2 + 1] - y) * ay) < radius
            if (inside) flush(i) else if (start < 0) start = i
        }
        flush(m)
        return pieces
    }
}
