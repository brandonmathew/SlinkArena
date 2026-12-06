package com.makoallc.slinkarena.core

import org.junit.Assert.assertEquals
import org.junit.Test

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
}
