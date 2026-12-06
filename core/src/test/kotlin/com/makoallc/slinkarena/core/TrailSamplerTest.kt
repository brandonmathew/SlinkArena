package com.makoallc.slinkarena.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class TrailSamplerTest {

    @Test
    fun initialTrailMatchesBodyLength() {
        val t = TrailSampler(spacing = 10f, start = Pt(0f, 0f), startHeadingDeg = 0f, bodyLength = 100f)
        assertTrue(abs(t.trailLength() - 100f) < 10f)
        assertEquals(Pt(0f, 0f), t.head)
    }

    @Test
    fun advancingKeepsTrailAtTargetLength() {
        val t = TrailSampler(spacing = 10f, start = Pt(0f, 0f), startHeadingDeg = 0f, bodyLength = 100f)
        var x = 0f
        repeat(50) {
            x += 9f
            t.advance(Pt(x, 0f))
        }
        assertEquals(x, t.head.x, 0.01f)
        assertTrue("trail was ${t.trailLength()}", abs(t.trailLength() - 100f) < 10.5f)
    }
}
