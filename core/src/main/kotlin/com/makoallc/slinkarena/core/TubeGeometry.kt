package com.makoallc.slinkarena.core

import kotlin.math.sqrt

/** A 2D point in world space. */
data class Pt(val x: Float, val y: Float)

/**
 * Builds smooth-tube triangle-strip geometry from a snake trail (plan §9):
 * for each trail point it emits two vertices offset along the point's normal
 * by the local half-width. Pure math — no rendering dependencies — so the
 * android module turns the result straight into a GL mesh and this stays
 * unit-testable on the JVM.
 *
 * Vertex layout per point: left (x, y), right (x, y) — a triangle strip in
 * trail order. Width is interpolated linearly from [headHalfWidth] at the
 * first point (the head end) to [tailHalfWidth] at the last point.
 */
object TubeGeometry {

    fun buildStrip(
        points: List<Pt>,
        headHalfWidth: Float,
        tailHalfWidth: Float
    ): FloatArray {
        if (points.size < 2) return FloatArray(0)
        val out = FloatArray(points.size * 4)
        val n = points.size
        for (i in 0 until n) {
            // Direction along the trail at this point.
            val dx: Float
            val dy: Float
            when {
                i == 0 -> { dx = points[1].x - points[0].x; dy = points[1].y - points[0].y }
                i == n - 1 -> { dx = points[n - 1].x - points[n - 2].x; dy = points[n - 1].y - points[n - 2].y }
                else -> { dx = points[i + 1].x - points[i - 1].x; dy = points[i + 1].y - points[i - 1].y }
            }
            val len = sqrt(dx * dx + dy * dy)
            val nx: Float
            val ny: Float
            if (len < 1e-6f) { nx = 0f; ny = 1f } else { nx = -dy / len; ny = dx / len }
            val t = i.toFloat() / (n - 1)
            val hw = headHalfWidth + (tailHalfWidth - headHalfWidth) * t
            val p = points[i]
            out[i * 4 + 0] = p.x + nx * hw
            out[i * 4 + 1] = p.y + ny * hw
            out[i * 4 + 2] = p.x - nx * hw
            out[i * 4 + 3] = p.y - ny * hw
        }
        return out
    }

    /** Triangle indices for a strip built from [pointCount] trail points. */
    fun buildIndices(pointCount: Int): ShortArray {
        if (pointCount < 2) return ShortArray(0)
        val idx = ShortArray((pointCount - 1) * 6)
        var k = 0
        for (i in 0 until pointCount - 1) {
            val a = (i * 2).toShort()
            val b = (i * 2 + 1).toShort()
            val c = (i * 2 + 2).toShort()
            val d = (i * 2 + 3).toShort()
            idx[k++] = a; idx[k++] = b; idx[k++] = c
            idx[k++] = b; idx[k++] = d; idx[k++] = c
        }
        return idx
    }
}
