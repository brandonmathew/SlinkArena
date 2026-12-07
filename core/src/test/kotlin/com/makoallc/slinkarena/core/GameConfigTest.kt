package com.makoallc.slinkarena.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Smoke + cap tests for the plan §11 tuning rules. */
class GameConfigTest {

    @Test
    fun thicknessFollowsTheMeasuredShape() {
        // Round-2 Snake.io measurement (2026-12-06, Brandon: "Apply all
        // of it"): body diameter is a fraction of the current view
        // width — 0.023 flat until length 1,478 (their score ~1,400 plus
        // our 78-point spawn body), rising linearly to 0.069 at length
        // 10,578 (their cap zone ~9,000–12,000, midpoint), flat beyond.
        // Pinned literally so an accidental change is caught.
        assertEquals(0.023f, GameConfig.THICKNESS_SPAWN_FRACTION, 0.0001f)
        assertEquals(0.069f, GameConfig.THICKNESS_CAP_FRACTION, 0.0001f)
        assertEquals(1478, GameConfig.THICKNESS_GROWTH_START_LENGTH)
        assertEquals(10578, GameConfig.THICKNESS_CAP_LENGTH)
        assertEquals(138f, GameConfig.MAX_THICKNESS, 0.001f)

        // Spawn diameter: 0.023 × the 1,200-unit spawn view = 27.6 at
        // length 0; at the 78-point spawn length the view has barely
        // widened (1,215.6), giving ≈28.0.
        assertEquals(27.6f, GameConfig.thicknessForLength(0), 0.01f)
        assertEquals(
            27.96f, GameConfig.thicknessForLength(GameConfig.START_LENGTH_POINTS), 0.01f
        )
        // Through the flat zone the fraction stays at the spawn value —
        // the diameter grows there only because the view zooms out.
        for (len in listOf(0, 500, GameConfig.THICKNESS_GROWTH_START_LENGTH)) {
            val fraction = GameConfig.thicknessForLength(len) /
                GameConfig.viewWidthForLength(len)
            assertEquals("fraction at length $len", 0.023f, fraction, 0.0001f)
        }
        // The cap (0.069 × the 2,000-unit max view = 138) is reached at
        // the cap length and held beyond it.
        assertEquals(
            GameConfig.MAX_THICKNESS,
            GameConfig.thicknessForLength(GameConfig.THICKNESS_CAP_LENGTH), 0.01f
        )
        assertEquals(GameConfig.MAX_THICKNESS, GameConfig.thicknessForLength(1_000_000), 0.01f)
        // Never decreasing, never above the cap.
        var previous = 0f
        for (len in 0..20000 step 250) {
            val t = GameConfig.thicknessForLength(len)
            assertTrue(
                "thickness at $len was $t (previous $previous)",
                t >= previous && t <= GameConfig.MAX_THICKNESS
            )
            previous = t
        }
    }

    @Test
    fun turnRateNeverBelowFloor() {
        // Floor set to 155 °/s (Brandon's decision, 2026-12-06) from the
        // Snake.io video measurement: the tightest turn a very large
        // mobile snake (score ~9,500) was measured sustaining, so our
        // biggest snakes never turn slower than theirs demonstrably do.
        // Pinned literally so an accidental change is caught.
        assertEquals(155f, GameConfig.MIN_TURN_DEG_PER_SEC, 0.001f)
        assertEquals(GameConfig.START_TURN_DEG_PER_SEC, GameConfig.turnRateForLength(0), 0.001f)
        // The floor is reached at TURN_FLOOR_LENGTH and held beyond it.
        assertEquals(
            GameConfig.MIN_TURN_DEG_PER_SEC,
            GameConfig.turnRateForLength(GameConfig.TURN_FLOOR_LENGTH), 0.001f
        )
        assertEquals(GameConfig.MIN_TURN_DEG_PER_SEC, GameConfig.turnRateForLength(1_000_000), 0.001f)
        for (len in 0..5000 step 250) {
            assertTrue(GameConfig.turnRateForLength(len) >= GameConfig.MIN_TURN_DEG_PER_SEC)
        }
    }

    @Test
    fun viewWidthCappedAndCentreToBorderMatchesChosenSpeed() {
        // View cap calibrated to 2,000 from the Snake.io video measurement
        // (2026-12-06): zoom-out 2,000/1,200 = 1.67× vs their measured
        // ≈1.65×, and 300/2,000 = 0.150 view-widths/s at max size matches
        // their measured large-snake cruise. Pinned literally.
        assertEquals(2000f, GameConfig.MAX_VIEW_WIDTH, 0.001f)
        // Their zoom saturates by ~score 4,000 (score = length): the cap
        // is reached at length 4,000 and not before. Pinned literally.
        assertEquals(4000, GameConfig.VIEW_CAP_LENGTH)
        assertEquals(GameConfig.MAX_VIEW_WIDTH, GameConfig.viewWidthForLength(4000), 0.001f)
        assertTrue(GameConfig.viewWidthForLength(2000) < GameConfig.MAX_VIEW_WIDTH)
        assertEquals(GameConfig.MAX_VIEW_WIDTH, GameConfig.viewWidthForLength(1_000_000), 0.001f)
        // Brandon chose 300 u/s after his Stage 1 phone test (2026-12-06),
        // superseding the plan's ~1-minute centre→border guideline (Q39):
        // 8000 / 300 ≈ 27 s. This pins the speed/arena pairing so an
        // accidental change to either constant is caught.
        val seconds = GameConfig.ARENA_RADIUS / GameConfig.SNAKE_SPEED
        assertTrue("centre-to-border was $seconds s", seconds in 26f..28f)
    }

    @Test
    fun cruiseSpeedMatchesMeasuredSnakeIoInViewWidths() {
        // Snake.io video measurement (2026-12-06, WALK mobile recording —
        // the closest reference build): cruise is 0.245 view-widths/s at
        // spawn size and 0.150 at large size. Our locked 300 u/s expresses
        // the same speeds in our units at both ends of the zoom range:
        // 300/1200 = 0.250 at spawn, 300/2000 = 0.150 at the view cap —
        // both inside the measurements' error bands. This pins the
        // speed/view pairing so a change to either side is caught.
        val atSpawn = GameConfig.SNAKE_SPEED / GameConfig.viewWidthForLength(0)
        val atCap = GameConfig.SNAKE_SPEED /
            GameConfig.viewWidthForLength(GameConfig.VIEW_CAP_LENGTH)
        assertTrue("cruise at spawn was $atSpawn view-widths/s", atSpawn in 0.215f..0.275f)
        assertTrue("cruise at cap was $atCap view-widths/s", atCap in 0.130f..0.170f)
    }

    @Test
    fun growthConstants() {
        // Start length and growth from the round-2 measurement (see
        // GameConfig): 78 points × 2.3 units = a ≈180-unit spawn body,
        // matching their measured 1.5–2.1-cell spawn body at our scale.
        assertEquals(78, GameConfig.START_LENGTH_POINTS)
        assertEquals(2.3f, GameConfig.BODY_UNITS_PER_POINT, 0.001f)
        assertEquals(1, GameConfig.NORMAL_PELLET_POINTS)
        assertEquals(5, GameConfig.DEATH_PELLET_POINTS)
        assertEquals(179.4f, GameConfig.bodyUnitsForLength(78), 0.01f)
        // Death pellets are normal-pellet sized (round-2 measurement —
        // overrides Q26's bigger pellets on Brandon's instruction).
        assertEquals(GameConfig.PELLET_RADIUS, GameConfig.DEATH_PELLET_RADIUS, 0.001f)
        assertEquals(0, GameConfig.deathPelletCount(0))
        assertEquals(4, GameConfig.deathPelletCount(100))
        assertEquals(40, GameConfig.BOT_COUNT)
        assertEquals(5000, GameConfig.STEADY_PELLET_COUNT)
    }
}
