package com.makoallc.slinkarena.core

import kotlin.math.cos
import kotlin.math.sin

/**
 * One snake: a heading, a length (the single "size" number of plan §2),
 * and a [TrailSampler] body that follows the head's path. Pure logic —
 * movement, steering and growth rules live here so they are unit-testable
 * on the JVM; rendering reads [trail] and [thickness] only.
 *
 * Used by the player in Stage 1; bots (Stage 2+) are the same class under
 * the same rules (Q71).
 */
class Snake(
    start: Pt,
    startHeadingDeg: Float,
    lengthPoints: Int
) {
    /** Current heading in degrees, always normalised to [0, 360). */
    var headingDeg: Float = normalise(startHeadingDeg)
        private set

    /** Length points — the snake's size/score for every rule (plan §2). */
    var lengthPoints: Int = lengthPoints
        set(value) {
            field = value.coerceAtLeast(0)
            trail.setBodyLength(GameConfig.bodyUnitsForLength(field))
        }

    val trail: TrailSampler = TrailSampler(
        GameConfig.TRAIL_SPACING, start, startHeadingDeg,
        GameConfig.bodyUnitsForLength(lengthPoints)
    )

    val head: Pt get() = trail.head

    /** Body diameter at the current length (grows, capped — Q25). */
    val thickness: Float get() = GameConfig.thicknessForLength(lengthPoints)

    /**
     * Turns the heading toward [targetHeadingDeg] along the shortest arc,
     * by at most the turn rate this snake's length allows (Q22:
     * [GameConfig.turnRateForLength], floored so big snakes stay
     * controllable). The cap is applied here, in the model, so no caller
     * (finger steering now, bot AI later) can exceed it.
     */
    fun steerToward(targetHeadingDeg: Float, dtSeconds: Float) {
        if (dtSeconds <= 0f) return
        val maxTurn = GameConfig.turnRateForLength(lengthPoints) * dtSeconds
        val diff = shortestArcDeg(targetHeadingDeg - headingDeg)
        headingDeg = normalise(headingDeg + diff.coerceIn(-maxTurn, maxTurn))
    }

    /**
     * Moves the head forward at the constant speed every snake shares
     * (Q22) along the current heading, laying the body trail behind it.
     * With no steering this is a perfect straight line (Q31).
     */
    fun advance(dtSeconds: Float) {
        if (dtSeconds <= 0f) return
        val rad = Math.toRadians(headingDeg.toDouble())
        val dist = GameConfig.SNAKE_SPEED * dtSeconds
        trail.advance(
            Pt(
                head.x + (cos(rad) * dist).toFloat(),
                head.y + (sin(rad) * dist).toFloat()
            )
        )
    }

    companion object {
        /** Normalises an angle in degrees to [0, 360). */
        fun normalise(deg: Float): Float {
            val r = deg % 360f
            return if (r < 0f) r + 360f else r
        }

        /** Signed shortest arc between two headings, in (-180, 180]. */
        fun shortestArcDeg(diffDeg: Float): Float {
            var d = normalise(diffDeg)
            if (d > 180f) d -= 360f
            return d
        }
    }
}
