package com.makoallc.slinkarena.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min

class TubeGeometryTest {

    @Test
    fun stripHasTwoVerticesPerPoint() {
        val pts = listOf(Pt(0f, 0f), Pt(10f, 0f), Pt(20f, 0f))
        val verts = TubeGeometry.buildStrip(pts, headHalfWidth = 4f, tailHalfWidth = 2f)
        assertEquals(pts.size * 4, verts.size)
        // Straight horizontal trail: normals are vertical, head half-width 4.
        assertEquals(0f, verts[0], 0.001f)
        assertEquals(4f, verts[1], 0.001f)
        assertEquals(0f, verts[2], 0.001f)
        assertEquals(-4f, verts[3], 0.001f)
    }

    @Test
    fun tooFewPointsGivesEmpty() {
        assertEquals(0, TubeGeometry.buildStrip(listOf(Pt(0f, 0f)), 4f, 2f).size)
        assertEquals(0, TubeGeometry.buildIndices(1).size)
    }

    @Test
    fun indicesCoverAllSegments() {
        assertEquals(6, TubeGeometry.buildIndices(2).size)
        assertEquals(12, TubeGeometry.buildIndices(3).size)
    }

    // --- Catmull-Rom smoothing (beta.3: snakes must curve, not angle) ---

    /** Distance from [p] to the segment [a]-[b]. */
    private fun distToSegment(p: Pt, a: Pt, b: Pt): Float {
        val abx = b.x - a.x
        val aby = b.y - a.y
        val lenSq = abx * abx + aby * aby
        val t = if (lenSq < 1e-9f) 0f else
            (((p.x - a.x) * abx + (p.y - a.y) * aby) / lenSq).coerceIn(0f, 1f)
        return hypot(p.x - (a.x + abx * t), p.y - (a.y + aby * t))
    }

    private fun distToPolyline(p: Pt, pts: List<Pt>): Float {
        var best = Float.MAX_VALUE
        for (i in 0 until pts.size - 1) best = min(best, distToSegment(p, pts[i], pts[i + 1]))
        return best
    }

    @Test
    fun smoothedCurveLeavesThePolylineAtACorner() {
        // An L-shaped trail with a sharp 90° corner at (100, 0).
        val corner = listOf(Pt(0f, 0f), Pt(50f, 0f), Pt(100f, 0f), Pt(100f, 50f), Pt(100f, 100f))
        val smoothed = TubeGeometry.smoothPoints(corner, subdivisions = 4)
        // Endpoints preserved exactly.
        assertEquals(corner.first(), smoothed.first())
        assertEquals(corner.last(), smoothed.last())
        // The curve actually bends: some interior point sits measurably off
        // BOTH straight segments (the spline rounds the corner instead of
        // tracing the angle). Hand-computed Catmull-Rom deviation for this
        // input peaks at ~3.7 units; assert a conservative 1.0.
        val maxDeviation = smoothed.drop(1).dropLast(1)
            .maxOf { distToPolyline(it, corner).toDouble() }
        assertTrue("max deviation was $maxDeviation", maxDeviation > 1.0)
        // And nothing explodes: every output coordinate is finite.
        assertTrue(smoothed.all { it.x.isFinite() && it.y.isFinite() })
    }

    @Test
    fun smoothedPointCountMatchesFormulaAndActualOutput() {
        val pts = (0..10).map { Pt(it * 10f, 0f) }
        assertEquals(21, TubeGeometry.smoothedPointCount(11, 2))
        assertEquals(21, TubeGeometry.smoothPoints(pts, 2).size)
        assertEquals(41, TubeGeometry.smoothPoints(pts, 4).size)
        // The spike's maximum: 768 trail points at 2 subdivisions.
        assertEquals(1535, TubeGeometry.smoothedPointCount(768, 2))
        // Degenerate inputs pass through.
        assertEquals(1, TubeGeometry.smoothedPointCount(1, 2))
        assertEquals(2, TubeGeometry.smoothPoints(listOf(Pt(0f, 0f), Pt(9f, 0f)), 4).size)
    }

    @Test
    fun smoothingRespectsMaxPointsCapAndKeepsEndpoints() {
        val pts = (0..100).map { Pt(it * 10f, (it % 7).toFloat()) }
        val capped = TubeGeometry.smoothPoints(pts, subdivisions = 4, maxPoints = 50)
        assertTrue("capped size ${capped.size}", capped.size <= 50)
        assertEquals(pts.first(), capped.first())
        assertEquals(pts.last(), capped.last())
        // Cap above the natural output changes nothing.
        assertEquals(
            TubeGeometry.smoothPoints(pts, 2).size,
            TubeGeometry.smoothPoints(pts, 2, maxPoints = 10_000).size
        )
    }

    @Test
    fun collinearPointsStayOnTheLine() {
        val pts = listOf(Pt(0f, 0f), Pt(30f, 0f), Pt(60f, 0f), Pt(90f, 0f))
        val smoothed = TubeGeometry.smoothPoints(pts, subdivisions = 3)
        assertEquals(10, smoothed.size)
        assertTrue(smoothed.all { abs(it.y) < 0.001f })
    }

    @Test
    fun smoothedStripVertexAndIndexCountsAreConsistent() {
        val pts = listOf(Pt(0f, 0f), Pt(40f, 0f), Pt(40f, 40f), Pt(80f, 40f))
        val smoothed = TubeGeometry.smoothPoints(pts, subdivisions = 2)
        val strip = TubeGeometry.buildStrip(smoothed, headHalfWidth = 4f, tailHalfWidth = 2f)
        assertEquals(smoothed.size * 4, strip.size)
        assertEquals((smoothed.size - 1) * 6, TubeGeometry.buildIndices(smoothed.size).size)
        assertTrue(strip.all { it.isFinite() })
        // Width interpolation still spans the full strip after smoothing:
        // first vertex pair is headHalfWidth off the centreline.
        val firstPair = hypot(
            (strip[0] - strip[2]).toDouble(), (strip[1] - strip[3]).toDouble()
        )
        assertEquals(8.0, firstPair, 0.01)
    }
}
