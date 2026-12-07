package com.makoallc.slinkarena.core

import kotlin.math.min

/**
 * All tuning numbers for Slink Arena in one place (plan §11, approved as
 * written). Every value here is a starting number expected to be tuned after
 * phone tests; game code must read from here, never hard-code its own copy.
 */
object GameConfig {
    // World and movement. Speed was 135 (≈59 s centre→border, the Q39
    // guideline) until Brandon's Stage 1 phone test called it too slow;
    // he chose 300 u/s on 2026-12-06 → ≈27 s centre→border. His call
    // supersedes the guideline; arena size unchanged.
    const val ARENA_RADIUS: Float = 8000f
    const val SNAKE_SPEED: Float = 300f // world units per second, same for every snake (Q22)

    // Length / score — one number is the snake's size for everything (plan §2).
    const val START_LENGTH_POINTS: Int = 30
    const val NORMAL_PELLET_POINTS: Int = 1 // every normal pellet, always the same (Q23)
    const val DEATH_PELLET_POINTS: Int = 5 // death/bite pellets are worth more (Q26)
    const val BODY_UNITS_PER_POINT: Float = 4f
    const val DEATH_PELLET_PER_POINTS: Int = 25 // one death pellet per 25 points cut off

    // Thickness — grows with length, capped (Q25).
    const val START_THICKNESS: Float = 16f
    const val MAX_THICKNESS: Float = 64f
    const val THICKNESS_CAP_LENGTH: Int = 3000

    // Turning — gets harder as a snake grows, but capped at a floor (Q22).
    // Floor raised 60 → 155 °/s on 2026-12-06 (Brandon's decision) from
    // the Snake.io video measurement: 155 °/s is the tightest turn a very
    // large mobile snake (score ~9,500) was measured sustaining, so our
    // biggest snakes never turn slower than theirs demonstrably do. The
    // decrease with length itself stays — the locked design (Q22) and
    // Kooapps' own "bigger snakes turn slower." Turn radius at the
    // floor: 300 / (155°/s in rad) ≈ 111 units.
    const val START_TURN_DEG_PER_SEC: Float = 200f
    const val MIN_TURN_DEG_PER_SEC: Float = 155f
    const val TURN_FLOOR_LENGTH: Int = 1500

    // Camera — view width grows with length up to a cap (Q14).
    // Cap lowered 3,600 → 2,000 and saturation moved from length 2,000 to
    // 4,000 on 2026-12-06 from the Snake.io video measurement: their view
    // widens only ≈1.65× from spawn to huge (2,000/1,200 = 1.67×) and the
    // zoom saturates by ~score 4,000 (score = length). At 300 u/s a
    // max-size snake then crosses 300/2,000 = 0.150 view-widths/s —
    // their measured large-snake cruise.
    const val START_VIEW_WIDTH: Float = 1200f
    const val MAX_VIEW_WIDTH: Float = 2000f
    const val VIEW_CAP_LENGTH: Int = 4000

    // Pellets / bots
    const val STEADY_PELLET_COUNT: Int = 3500
    const val BOT_COUNT: Int = 40

    // Stage 1 — run structure and simulation details.
    // Countdown before movement starts (Q73/Q74: 3 seconds, locked).
    const val COUNTDOWN_SECONDS: Float = 3f
    // Distance between sampled body-trail points (world units). Shared by
    // the simulation and the renderer; the Stage 0 spike proved 14 units
    // renders as a smooth tube at these speeds.
    const val TRAIL_SPACING: Float = 14f
    // A normal pellet's radius in world units — both its drawn size and,
    // added to the head's radius, how close the head must get to eat it.
    // Not a §11 number (the plan doesn't size pellets); a starting value
    // in the same tuning spirit.
    const val PELLET_RADIUS: Float = 8f

    // Save system (Stage 5) — snapshot cadence (Q78).
    const val AUTOSAVE_INTERVAL_SEC: Float = 5f

    /** Body diameter for a snake of [lengthPoints] points. Never exceeds the cap. */
    fun thicknessForLength(lengthPoints: Int): Float {
        val t = (lengthPoints.coerceAtLeast(0)).toFloat() / THICKNESS_CAP_LENGTH
        return START_THICKNESS + (MAX_THICKNESS - START_THICKNESS) * min(1f, t)
    }

    /** Max turn rate (deg/sec) for a snake of [lengthPoints]. Never below the floor. */
    fun turnRateForLength(lengthPoints: Int): Float {
        val t = (lengthPoints.coerceAtLeast(0)).toFloat() / TURN_FLOOR_LENGTH
        val rate = START_TURN_DEG_PER_SEC -
            (START_TURN_DEG_PER_SEC - MIN_TURN_DEG_PER_SEC) * min(1f, t)
        return maxOf(MIN_TURN_DEG_PER_SEC, rate)
    }

    /** Camera view width for a snake of [lengthPoints]. Never above the cap. */
    fun viewWidthForLength(lengthPoints: Int): Float {
        val t = (lengthPoints.coerceAtLeast(0)).toFloat() / VIEW_CAP_LENGTH
        return START_VIEW_WIDTH + (MAX_VIEW_WIDTH - START_VIEW_WIDTH) * min(1f, t)
    }

    /** Drawn body length in world units for [lengthPoints]. */
    fun bodyUnitsForLength(lengthPoints: Int): Float =
        lengthPoints * BODY_UNITS_PER_POINT

    /** Number of death pellets a cut-off / dead section of [points] length drops. */
    fun deathPelletCount(points: Int): Int =
        if (points <= 0) 0 else maxOf(1, points / DEATH_PELLET_PER_POINTS)
}
