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
    // Start length and growth recalibrated 2026-12-06 from the round-2
    // Snake.io video measurement (Brandon: "Apply all of it"): their body
    // grows ≈0.023 ± 0.004 hex cells per score point and their spawn body
    // is ≈1.5–2.1 cells long. At our scale (their 12.0-cell spawn view ↔
    // our 1,200 units, so 1 cell ≈ 100 units) that is 2.3 units per
    // point and a ≈180-unit spawn body = 78 points. Score stays = length
    // points (the Q8/Q12 one-number design); our score simply starts at
    // 78 — Snake.io's score-starts-at-0 display is NOT adopted.
    const val START_LENGTH_POINTS: Int = 78
    const val NORMAL_PELLET_POINTS: Int = 1 // every normal pellet, always the same (Q23)
    const val DEATH_PELLET_POINTS: Int = 5 // death/bite pellets are worth more (Q26 — value kept; size changed, see DEATH_PELLET_RADIUS)
    const val BODY_UNITS_PER_POINT: Float = 2.3f
    const val DEATH_PELLET_PER_POINTS: Int = 25 // one death pellet per 25 points cut off

    // Thickness — a fraction of the CURRENT view width, per the round-2
    // measurement (Brandon: "Apply all of it"): Snake.io's body diameter
    // is ≈0.023 of view at spawn and stays at that fraction until score
    // ~1,400 (its screen diameter is constant there — the cell rise is
    // pure camera zoom), then rises to a cap of ≈0.069 of view reached
    // around score 9,000–12,000. Our length = their score + 78 (our
    // points include the spawn body; theirs count growth from 0), so
    // the thresholds land at lengths 1,478 and 10,578 (cap-zone
    // midpoint). thicknessForLength() implements exactly that shape
    // against viewWidthForLength(): spawn 0.023 × 1,200 ≈ 28 units, cap
    // 0.069 × 2,000 = 138 units (MAX_THICKNESS). This replaces the old
    // linear 16 → 64 units (Q25's shape) on the same instruction.
    const val THICKNESS_SPAWN_FRACTION: Float = 0.023f
    const val THICKNESS_CAP_FRACTION: Float = 0.069f
    const val THICKNESS_GROWTH_START_LENGTH: Int = 1478
    const val THICKNESS_CAP_LENGTH: Int = 10578
    const val MAX_THICKNESS: Float = 138f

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
    // Steady count 3,500 → 5,000 from the round-2 measurement: Snake.io
    // shows ≈20 ± 3 pellets per screen at spawn zoom; 3,500 gave us ~14
    // per view. 5,000 restores their density. The spike shares this
    // constant for its pellet mesh, so its load matches the game's.
    const val STEADY_PELLET_COUNT: Int = 5000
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
    // in the same tuning spirit. Verified against the round-2
    // measurement (2026-12-06): their pellet diameter is ≈0.55 × spawn
    // thickness ≈ 15.4 units at our scale, so our 16-unit diameter
    // already matches once thickness is corrected — the radius stays 8.
    const val PELLET_RADIUS: Float = 8f

    // Death pellets are the SAME size as normal pellets: the round-2
    // measurement found Snake.io's death pellets at ≈1.05 ± 0.15× the
    // normal diameter — the same size, carrying the dead snake's skin /
    // colour. This overrides the plan's Q26 "bigger/brighter" decision
    // on Brandon's explicit instruction (2026-12-06, "Apply all of it").
    // Their VALUE stays +5 (DEATH_PELLET_POINTS): Snake.io's
    // death-pellet value was unmeasured, so there is nothing to match.
    // Death pellets themselves arrive in Stage 2; Stage 2 inherits both
    // decisions (same size, dead snake's colour) from here.
    const val DEATH_PELLET_RADIUS: Float = PELLET_RADIUS

    // Save system (Stage 5) — snapshot cadence (Q78).
    const val AUTOSAVE_INTERVAL_SEC: Float = 5f

    /**
     * Body diameter for a snake of [lengthPoints] points: a fraction of
     * the current view width (see the thickness constants above) — the
     * spawn fraction until [THICKNESS_GROWTH_START_LENGTH], rising
     * linearly to the cap fraction at [THICKNESS_CAP_LENGTH], flat
     * beyond. Never exceeds [MAX_THICKNESS]. Head radius, eat reach,
     * border collision and tube width all derive from this one value.
     */
    fun thicknessForLength(lengthPoints: Int): Float {
        val len = lengthPoints.coerceAtLeast(0)
        val fraction = when {
            len <= THICKNESS_GROWTH_START_LENGTH -> THICKNESS_SPAWN_FRACTION
            len >= THICKNESS_CAP_LENGTH -> THICKNESS_CAP_FRACTION
            else -> THICKNESS_SPAWN_FRACTION +
                (THICKNESS_CAP_FRACTION - THICKNESS_SPAWN_FRACTION) *
                (len - THICKNESS_GROWTH_START_LENGTH).toFloat() /
                (THICKNESS_CAP_LENGTH - THICKNESS_GROWTH_START_LENGTH)
        }
        return fraction * viewWidthForLength(len)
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
