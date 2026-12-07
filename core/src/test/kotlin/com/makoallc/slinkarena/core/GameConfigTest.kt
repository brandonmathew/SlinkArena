package com.makoallc.slinkarena.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Smoke + cap tests for the plan §11 tuning rules. */
class GameConfigTest {

    @Test
    fun thicknessNeverExceedsCap() {
        assertEquals(GameConfig.START_THICKNESS, GameConfig.thicknessForLength(0), 0.001f)
        assertEquals(GameConfig.MAX_THICKNESS, GameConfig.thicknessForLength(GameConfig.THICKNESS_CAP_LENGTH), 0.001f)
        assertEquals(GameConfig.MAX_THICKNESS, GameConfig.thicknessForLength(1_000_000), 0.001f)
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
        assertEquals(30, GameConfig.START_LENGTH_POINTS)
        assertEquals(1, GameConfig.NORMAL_PELLET_POINTS)
        assertEquals(5, GameConfig.DEATH_PELLET_POINTS)
        assertEquals(120f, GameConfig.bodyUnitsForLength(30), 0.001f)
        assertEquals(0, GameConfig.deathPelletCount(0))
        assertEquals(4, GameConfig.deathPelletCount(100))
        assertEquals(40, GameConfig.BOT_COUNT)
        assertEquals(3500, GameConfig.STEADY_PELLET_COUNT)
    }
}
