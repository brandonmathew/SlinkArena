package com.makoallc.slinkarena.core

import kotlin.math.sqrt

/**
 * Maintains a snake's body trail: a list of points sampled at a fixed
 * spacing behind the head, trimmed to the snake's current body length.
 * The head end is index 0. Pure logic — used by the simulation and by the
 * Stage 0 spike alike.
 */
class TrailSampler(
    private val spacing: Float,
    start: Pt,
    startHeadingDeg: Float,
    bodyLength: Float
) {
    private val pts = ArrayList<Pt>()
    private var targetLength: Float = bodyLength

    init {
        // Lay the initial trail out straight behind the head.
        val rad = Math.toRadians(startHeadingDeg.toDouble())
        val backX = -Math.cos(rad).toFloat()
        val backY = -Math.sin(rad).toFloat()
        var d = 0f
        while (d <= bodyLength) {
            pts.add(Pt(start.x + backX * d, start.y + backY * d))
            d += spacing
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
     */
    fun advance(newHead: Pt) {
        // Insert interpolated points between the old head and the new head so
        // spacing stays roughly constant however fast the head moves.
        var anchor = pts.first()
        var dx = newHead.x - anchor.x
        var dy = newHead.y - anchor.y
        var dist = sqrt(dx * dx + dy * dy)
        while (dist >= spacing) {
            val stepX = anchor.x + dx / dist * spacing
            val stepY = anchor.y + dy / dist * spacing
            val next = Pt(stepX, stepY)
            pts.add(0, next)
            anchor = next
            dx = newHead.x - anchor.x
            dy = newHead.y - anchor.y
            dist = sqrt(dx * dx + dy * dy)
        }
        if (dist > 1e-4f) {
            pts[0] = newHead
        }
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
