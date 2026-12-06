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

    /**
     * Number of points [smoothPoints] produces for [pointCount] input
     * points at [subdivisions] per segment, before any maxPoints cap.
     * Callers that pre-allocate vertex buffers (the spike's snake meshes)
     * size them from this formula so capacity always covers the data.
     */
    fun smoothedPointCount(pointCount: Int, subdivisions: Int): Int {
        if (pointCount < 2) return pointCount
        return (pointCount - 1) * maxOf(1, subdivisions) + 1
    }

    /**
     * Resamples the polyline through [points] as a Catmull-Rom spline, so a
     * turning trail renders as a continuous curve instead of straight
     * segments joined at angles (Brandon's beta.2 phone finding: "it doesnt
     * turn, it just angles"). The spline passes through every input point;
     * [subdivisions] interpolated points are emitted per segment (1 = the
     * input polyline unchanged). Endpoints are preserved exactly (the
     * end segments use a duplicated endpoint as their outer control point).
     *
     * The result never exceeds [maxPoints]: subdivisions are reduced first,
     * and if the raw polyline alone is still too long it is stride-sampled
     * (endpoints still preserved). Fewer than 3 input points cannot bend, so
     * they are returned as-is (subject to the cap).
     */
    fun smoothPoints(
        points: List<Pt>,
        subdivisions: Int = 2,
        maxPoints: Int = Int.MAX_VALUE
    ): List<Pt> {
        if (points.size < 3 || subdivisions <= 1) return capPoints(points, maxPoints)
        var sub = subdivisions
        while (sub > 1 && smoothedPointCount(points.size, sub) > maxPoints) sub--
        val n = points.size
        val out = ArrayList<Pt>(smoothedPointCount(n, sub))
        for (i in 0 until n - 1) {
            val p0 = points[maxOf(0, i - 1)]
            val p1 = points[i]
            val p2 = points[i + 1]
            val p3 = points[minOf(n - 1, i + 2)]
            for (j in 0 until sub) {
                out.add(catmullRom(p0, p1, p2, p3, j.toFloat() / sub))
            }
        }
        out.add(points.last())
        return capPoints(out, maxPoints)
    }

    /** Standard Catmull-Rom interpolation between [p1] and [p2], t in [0, 1]. */
    private fun catmullRom(p0: Pt, p1: Pt, p2: Pt, p3: Pt, t: Float): Pt {
        val t2 = t * t
        val t3 = t2 * t
        fun axis(a: Float, b: Float, c: Float, d: Float): Float =
            0.5f * (2f * b + (-a + c) * t +
                (2f * a - 5f * b + 4f * c - d) * t2 +
                (-a + 3f * b - 3f * c + d) * t3)
        return Pt(axis(p0.x, p1.x, p2.x, p3.x), axis(p0.y, p1.y, p2.y, p3.y))
    }

    /** Stride-samples [points] down to at most [maxPoints], keeping both ends. */
    private fun capPoints(points: List<Pt>, maxPoints: Int): List<Pt> {
        if (maxPoints <= 0) return emptyList()
        if (points.size <= maxPoints) return points
        if (maxPoints == 1) return listOf(points.first())
        val out = ArrayList<Pt>(maxPoints)
        val lastIndex = points.size - 1
        for (k in 0 until maxPoints) {
            out.add(points[(k.toLong() * lastIndex / (maxPoints - 1)).toInt()])
        }
        return out
    }
}
