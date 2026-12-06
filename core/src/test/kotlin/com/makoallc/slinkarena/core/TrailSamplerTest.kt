package com.makoallc.slinkarena.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sin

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

    // --- Pre-curved initial trails (beta.3 spike fix) ---

    @Test
    fun zeroBendMatchesStraightInit() {
        val straight = TrailSampler(10f, Pt(0f, 0f), 0f, 100f)
        val zeroBend = TrailSampler(10f, Pt(0f, 0f), 0f, 100f) { 0f }
        assertEquals(straight.points.size, zeroBend.points.size)
        for (i in straight.points.indices) {
            assertEquals(straight.points[i].x, zeroBend.points[i].x, 0.01f)
            assertEquals(straight.points[i].y, zeroBend.points[i].y, 0.01f)
        }
    }

    @Test
    fun constantRateBendCurlsTheTrail() {
        // Heading offset grows 0.9° per unit behind the head: 0° at the
        // head, 90° at the tail of a 100-unit body.
        val t = TrailSampler(10f, Pt(0f, 0f), 0f, 100f) { d -> d * 0.9f }
        assertEquals(Pt(0f, 0f), t.head)
        // Every step is exactly `spacing` long, so total length is exact.
        assertEquals(100f, t.trailLength(), 0.5f)
        // A straight trail would end at (-100, 0); the curled one ends well
        // off that ray (integrating the rotating heading gives roughly
        // (-64, -64)).
        val tail = t.points.last()
        assertTrue("tail was $tail", tail.y < -30f)
        assertTrue("tail was $tail", tail.x > -90f)
        // And the bend is progressive, not a single kink: the midpoint of
        // the trail is already off the straight ray.
        val mid = t.points[t.points.size / 2]
        assertTrue("mid was $mid", mid.y < -3f)
    }

    @Test
    fun sineBendProducesAnSCurve() {
        // Heading offset oscillates with distance: the trail bends one way,
        // then the other — an S, like the spike's fake snakes start with.
        val t = TrailSampler(10f, Pt(0f, 0f), 0f, 400f) { d ->
            45f * sin(d / 200f * Math.PI.toFloat())
        }
        assertEquals(Pt(0f, 0f), t.head)
        assertEquals(400f, t.trailLength(), 0.5f)
        val ys = t.points.map { it.y }
        // First half bends to negative y, the tail swings back positive:
        // the sign of the tail's y differs from the deepest first-half y.
        val firstHalfMin = ys.subList(0, ys.size / 2).minOf { it }
        assertTrue("firstHalfMin was $firstHalfMin", firstHalfMin < -10f)
        assertTrue("tail y was ${ys.last()}", ys.last() > firstHalfMin + 10f)
    }
}
