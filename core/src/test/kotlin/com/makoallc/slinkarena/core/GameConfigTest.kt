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
        assertEquals(GameConfig.START_TURN_DEG_PER_SEC, GameConfig.turnRateForLength(0), 0.001f)
        assertEquals(GameConfig.MIN_TURN_DEG_PER_SEC, GameConfig.turnRateForLength(1_000_000), 0.001f)
        for (len in 0..5000 step 250) {
            assertTrue(GameConfig.turnRateForLength(len) >= GameConfig.MIN_TURN_DEG_PER_SEC)
        }
    }

    @Test
    fun viewWidthCappedAndCentreToBorderMatchesChosenSpeed() {
        assertEquals(GameConfig.MAX_VIEW_WIDTH, GameConfig.viewWidthForLength(1_000_000), 0.001f)
        // Brandon chose 300 u/s after his Stage 1 phone test (2026-12-06),
        // superseding the plan's ~1-minute centre→border guideline (Q39):
        // 8000 / 300 ≈ 27 s. This pins the speed/arena pairing so an
        // accidental change to either constant is caught.
        val seconds = GameConfig.ARENA_RADIUS / GameConfig.SNAKE_SPEED
        assertTrue("centre-to-border was $seconds s", seconds in 26f..28f)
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
