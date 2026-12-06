package com.makoallc.slinkarena.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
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

    // --- Regression (beta.4): samples must be laid along the head's path
    // when advance() is called the way the game calls it — once per frame,
    // with the head moving only ~2.25 units per call (135 u/s at 60 fps)
    // against a 14-unit spacing. The old advance() anchored its sampling
    // distance on the live head point (index 0), which the previous call
    // had just set to the previous head position, so the measured distance
    // was only one frame's movement — always below spacing — and no sample
    // was ever inserted. The head point was simply dragged forward, the
    // first segment stretched, and the interior points stayed frozen at
    // their initial world positions: the body never followed the head.

    @Test
    fun perFrameStepsLaySamplesAlongATurningPath() {
        val spacing = 14f // SpikeGame.TRAIL_SPACING
        val bodyLength = 300f
        val t = TrailSampler(spacing, Pt(0f, 0f), 0f, bodyLength)

        // Drive the head along a circular arc at the game's real speed and
        // frame rate: GameConfig.SNAKE_SPEED in 1/60 s steps, heading
        // turning at a constant 45°/s, for 3 s — 180 frames, 135° of turn,
        // 405 units of travel, more than the whole body length, so the
        // finished trail consists entirely of samples laid during the run.
        // The arc is the circle of radius R about (0, R): the head starts
        // at the origin heading +x and turns left.
        val omega = Math.toRadians(45.0) // rad/s
        val radius = GameConfig.SNAKE_SPEED / omega // ≈ 171.9 units
        var head = Pt(0f, 0f)
        for (frame in 1..180) {
            val phi = omega * frame / 60.0
            head = Pt(
                (radius * sin(phi)).toFloat(),
                (radius * (1 - cos(phi))).toFloat()
            )
            t.advance(head)
        }
        // Sanity: the head really did travel the arc (passes either way).
        assertEquals(head.x, t.head.x, 0.01f)
        assertEquals(head.y, t.head.y, 0.01f)

        val pts = t.points
        // Samples were actually laid along the path: a 300-unit body at
        // 14-unit spacing needs ~21 samples. The buggy sampler collapsed
        // to a couple of points — the dragged head plus whatever of the
        // frozen initial layout the tail trim had not yet cut.
        assertTrue("only ${pts.size} trail points", pts.size >= 18)
        // No segment is much longer than the spacing: samples follow the
        // head, instead of one segment stretching behind it.
        for (i in 1 until pts.size) {
            val a = pts[i - 1]
            val b = pts[i]
            val seg = hypot((b.x - a.x).toDouble(), (b.y - a.y).toDouble())
            assertTrue("segment $i was $seg", seg <= spacing + 1f)
        }
        // The mid-trail point sits on the path the head actually travelled
        // (the arc circle), not on the frozen initial straight layout.
        val mid = pts[pts.size / 2]
        val distFromCentre = hypot(mid.x.toDouble(), mid.y.toDouble() - radius)
        val offPath = abs(distFromCentre - radius)
        assertTrue("mid-trail point $mid was $offPath off the path", offPath < 3.0)
    }
}
