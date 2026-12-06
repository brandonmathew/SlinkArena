package com.makoallc.slinkarena.core

import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Maintains a snake's body trail: a list of points sampled at a fixed
 * spacing behind the head, trimmed to the snake's current body length.
 * The head end is index 0. Pure logic — used by the simulation and by the
 * Stage 0 spike alike.
 *
 * The initial trail is laid out straight behind the head by default. A
 * caller that needs the snake to START already bent (the performance
 * spike's long-lived fake snakes) can pass [initialBendDeg]: a function
 * from distance-behind-head (world units) to a heading offset in degrees,
 * relative to [startHeadingDeg]. The trail is then integrated backwards
 * along that rotating heading, producing a curved starting body. Normal
 * small spawns (Stage 1) use the default and are unaffected.
 */
class TrailSampler(
    private val spacing: Float,
    start: Pt,
    startHeadingDeg: Float,
    bodyLength: Float,
    initialBendDeg: ((Float) -> Float)? = null
) {
    private val pts = ArrayList<Pt>()
    private var targetLength: Float = bodyLength

    init {
        if (initialBendDeg == null) {
            // Lay the initial trail out straight behind the head.
            val rad = Math.toRadians(startHeadingDeg.toDouble())
            val backX = -Math.cos(rad).toFloat()
            val backY = -Math.sin(rad).toFloat()
            var d = 0f
            while (d <= bodyLength) {
                pts.add(Pt(start.x + backX * d, start.y + backY * d))
                d += spacing
            }
        } else {
            // Walk backwards from the head in spacing-sized steps. Each step
            // goes along the heading the head had when it laid that part of
            // the trail: startHeadingDeg + the bend offset at the step's
            // midpoint distance. Every step is exactly `spacing` long, so
            // the trail length matches bodyLength just like the straight
            // layout, only curved.
            var current = start
            pts.add(current)
            var d = spacing
            while (d <= bodyLength) {
                val midDistance = d - spacing / 2f
                val rad = Math.toRadians(
                    (startHeadingDeg + initialBendDeg(midDistance)).toDouble()
                )
                current = Pt(
                    current.x - (cos(rad) * spacing).toFloat(),
                    current.y - (sin(rad) * spacing).toFloat()
                )
                pts.add(current)
                d += spacing
            }
        }
    }

    val points: List<Pt> get() = pts
    val head: Pt get() = pts.first()

    fun setBodyLength(bodyLength: Float) {
        targetLength = bodyLength
    }

    /**
     * Moves the head to [newHead]. Adds sampled points as the head advances
     * and trims the tail so total trail length stays at the target length.
     *
     * Sampling anchors on the most recent FIXED sample (index 1), never on
     * the head point itself: index 0 is the live head and is overwritten
     * with [newHead] at the end of every call, so anchoring there would
     * measure only the movement since the last call — at real frame rates
     * (~2.25 units per frame against a 14-unit spacing) always below
     * [spacing], so no sample would ever be laid and the body would never
     * follow the head's path.
     */
    fun advance(newHead: Pt) {
        // Insert interpolated points between the last fixed sample and the
        // new head so spacing stays roughly constant however fast the head
        // moves — a single call that jumps far lays as many samples as it
        // takes to cover the jump.
        val insertIndex = if (pts.size >= 2) 1 else 0
        var anchor = pts[insertIndex]
        var dx = newHead.x - anchor.x
        var dy = newHead.y - anchor.y
        var dist = sqrt(dx * dx + dy * dy)
        while (dist >= spacing) {
            val stepX = anchor.x + dx / dist * spacing
            val stepY = anchor.y + dy / dist * spacing
            val next = Pt(stepX, stepY)
            pts.add(insertIndex, next)
            anchor = next
            dx = newHead.x - anchor.x
            dy = newHead.y - anchor.y
            dist = sqrt(dx * dx + dy * dy)
        }
        pts[0] = newHead
        trimTail()
    }

    private fun trimTail() {
        var total = 0f
        var i = 1
        while (i < pts.size) {
            val a = pts[i - 1]
            val b = pts[i]
            val seg = sqrt((b.x - a.x) * (b.x - a.x) + (b.y - a.y) * (b.y - a.y))
            if (total + seg > targetLength) {
                // Shorten the final segment so the trail ends at targetLength.
                val remain = targetLength - total
                if (seg > 1e-6f && remain > 0f) {
                    val t = remain / seg
                    pts[i] = Pt(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
                    while (pts.size > i + 1) pts.removeAt(pts.size - 1)
                } else {
                    while (pts.size > i) pts.removeAt(pts.size - 1)
                }
                return
            }
            total += seg
            i++
        }
    }

    /** Total polyline length of the current trail. */
    fun trailLength(): Float {
        var total = 0f
        for (i in 1 until pts.size) {
            val a = pts[i - 1]
            val b = pts[i]
            total += sqrt((b.x - a.x) * (b.x - a.x) + (b.y - a.y) * (b.y - a.y))
        }
        return total
    }
}
