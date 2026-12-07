package com.makoallc.slinkarena.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Stage 1 rules (plan §12): steering cap, finger-lift straight,
 * countdown, border death, pellet growth at a steady count, and the
 * §11 caps at the world level. The world is stepped the way the game
 * steps it — many small frames — with fixed seeds, so every assertion
 * here is deterministic.
 */
class GameWorldTest {

    /**
     * Steps [world] in 60 fps frames for [seconds] of game time. The
     * frame count is computed, never accumulated: summing float 1/60 s
     * undershoots, so an accumulating loop runs an extra frame (found
     * by CI — a "2 s" run simulated 2.03 s and travelled 605 units
     * instead of 600 at the current 300 u/s). All durations used here
     * are exact multiples of a frame.
     */
    private fun runFrames(world: GameWorld, seconds: Float, target: Float?) {
        val frames = (seconds * 60f).roundToInt()
        repeat(frames) { world.update(FRAME_DT, target) }
    }

    /** A fresh world past its countdown, playing, still heading east. */
    private fun playingWorld(
        seed: Long = 42L,
        start: Pt = Pt(0f, 0f),
        heading: Float = 0f,
        initialPellets: List<Pt>? = null,
        pelletCount: Int = GameConfig.STEADY_PELLET_COUNT
    ): GameWorld {
        val world = GameWorld(
            seed = seed, playerStart = start, playerStartHeadingDeg = heading,
            initialPellets = initialPellets, pelletCount = pelletCount
        )
        runFrames(world, GameConfig.COUNTDOWN_SECONDS + 0.5f, null)
        assertEquals(RunState.PLAYING, world.state)
        return world
    }

    // --- Countdown (Q73/Q74) ---

    @Test
    fun countdownBlocksMovementThenGoes() {
        val world = GameWorld(seed = 7L)
        assertEquals(RunState.COUNTDOWN, world.state)
        assertEquals(3, world.countdownDisplay)

        // Steering input during the countdown must not move or turn it.
        runFrames(world, 2.5f, 90f)
        assertEquals(RunState.COUNTDOWN, world.state)
        assertEquals(Pt(0f, 0f), world.player.head)
        assertEquals(0f, world.player.headingDeg, 0.001f)
        assertTrue(world.countdownDisplay in 1..3)

        runFrames(world, 1.0f, null)
        assertEquals(RunState.PLAYING, world.state)
        assertEquals(0, world.countdownDisplay)
    }

    // --- Steering (Q31/Q32 + Q22 turn cap) ---

    @Test
    fun steeringNeverExceedsTurnRateForLength() {
        val world = playingWorld()
        val rate = GameConfig.turnRateForLength(world.player.lengthPoints)
        var previous = world.player.headingDeg
        var maxDeltaPerSecond = 0f
        // Steer at a target 180° away (the hardest possible turn) for 0.5 s.
        repeat(30) {
            world.update(FRAME_DT, 180f)
            val delta = abs(Snake.shortestArcDeg(world.player.headingDeg - previous))
            maxDeltaPerSecond = maxOf(maxDeltaPerSecond, delta / FRAME_DT)
            previous = world.player.headingDeg
        }
        // One frame of slack: an update may run one extra fixed substep.
        val slack = GameConfig.turnRateForLength(world.player.lengthPoints) *
            GameWorld.SIM_DT / FRAME_DT
        assertTrue(
            "turned at $maxDeltaPerSecond deg/s, cap is $rate",
            maxDeltaPerSecond <= rate + slack + 0.01f
        )
        // And it really turned most of the way in that time.
        assertTrue(world.player.headingDeg > rate * 0.4f)
    }

    @Test
    fun steeringReachesTheTargetDirection() {
        val world = playingWorld()
        runFrames(world, 2f, 90f)
        assertEquals(90f, world.player.headingDeg, 1f)
        // Shortest arc: asking for -90 (== 270) from east goes clockwise.
        val world2 = playingWorld()
        runFrames(world2, 2f, 270f)
        assertEquals(270f, world2.player.headingDeg, 1f)
    }

    @Test
    fun fingerLiftKeepsGoingStraight() {
        val world = playingWorld()
        // Steer north first so "straight" isn't trivially the spawn axis.
        runFrames(world, 1f, 90f)
        assertEquals(90f, world.player.headingDeg, 1f)

        val headingBefore = world.player.headingDeg
        val headBefore = world.player.head
        runFrames(world, 2f, null) // finger lifted: no target at all

        assertEquals(headingBefore, world.player.headingDeg, 0.0001f)
        val headAfter = world.player.head
        val dx = headAfter.x - headBefore.x
        val dy = headAfter.y - headBefore.y
        // Travelled the full 2 s at the shared speed, exactly along the
        // heading: displacement parallel to it, no sideways drift.
        val travelled = hypot(dx.toDouble(), dy.toDouble()).toFloat()
        assertEquals(GameConfig.SNAKE_SPEED * 2f, travelled, 1.5f)
        val rad = Math.toRadians(headingBefore.toDouble())
        val cross = dx * sin(rad).toFloat() - dy * cos(rad).toFloat()
        assertEquals(0f, cross, 0.01f)
    }

    // --- Border (Q6) ---

    @Test
    fun borderKillsWhenTheHeadReachesIt() {
        // Spawn 200 units inside the wall, heading straight at it.
        // playingWorld's post-countdown half-second closes 150 of those
        // units (300 u/s), leaving the head's edge ~36 units short of
        // the wall (head radius at spawn ≈14 after the round-2
        // thickness calibration).
        val world = playingWorld(start = Pt(GameConfig.ARENA_RADIUS - 200f, 0f), heading = 0f)
        assertEquals(RunState.PLAYING, world.state)
        runFrames(world, 0.25f, null) // 75 more units: the edge reaches the wall
        assertEquals(RunState.DEAD, world.state)
        assertEquals(DeathCause.BORDER, world.deathCause)
        // Death is final: the world stops moving.
        val headAtDeath = world.player.head
        runFrames(world, 1f, null)
        assertEquals(headAtDeath, world.player.head)
    }

    @Test
    fun justInsideTheBorderStaysAlive() {
        // Head edge 20 units short of the wall, heading AWAY from it
        // (toward the centre): close to the border but never touching.
        val startDist = GameConfig.ARENA_RADIUS -
            GameConfig.thicknessForLength(GameConfig.START_LENGTH_POINTS) / 2f - 20f
        val world = playingWorld(start = Pt(startDist, 0f), heading = 180f)
        runFrames(world, 2f, null)
        assertEquals(RunState.PLAYING, world.state)
        assertNull(world.deathCause)
    }

    @Test
    fun spawnIsTheArenaCentre() {
        val world = GameWorld(seed = 1L)
        assertEquals(Pt(0f, 0f), world.player.head)
        assertEquals(GameConfig.START_LENGTH_POINTS, world.player.lengthPoints)
        assertFalse(world.touchesBorderForTest())
    }

    // --- Pellets (Q7/Q23/Q47) ---

    @Test
    fun eatingAPelletAddsExactlyOnePoint() {
        // A one-pellet field, the pellet 30 units straight ahead: fully
        // deterministic, no reliance on the random scatter.
        val world = playingWorld(
            initialPellets = listOf(Pt(30f, 0f)), pelletCount = 1
        )
        assertEquals(1, world.pellets.size)
        // 0.2 s at 300 u/s = 60 units of travel: comfortably past the
        // pellet (eaten once the head closes to within 22 units — head
        // radius ≈14 at spawn plus the 8-unit pellet radius), and
        // the same order of travel this test had at the old speed.
        runFrames(world, 0.2f, null)
        assertEquals(
            GameConfig.START_LENGTH_POINTS + GameConfig.NORMAL_PELLET_POINTS,
            world.player.lengthPoints
        )
        assertEquals(1, world.pelletsEaten)
        // The eaten pellet respawned somewhere else; the count is steady.
        assertEquals(1, world.pellets.size)
        assertNotEquals(Pt(30f, 0f), world.pellets[0].position)
    }

    @Test
    fun pelletFieldStartsAtTheSteadyCount() {
        val world = GameWorld(seed = 3L)
        assertEquals(GameConfig.STEADY_PELLET_COUNT, world.pellets.size)
        // All pellets inside the arena.
        for (p in world.pellets) {
            val d = hypot(p.position.x.toDouble(), p.position.y.toDouble())
            assertTrue("pellet at $d", d <= GameConfig.ARENA_RADIUS)
        }
    }

    @Test
    fun noPelletInReachMeansNoGrowth() {
        val world = playingWorld(
            initialPellets = listOf(Pt(0f, 2000f)), pelletCount = 1
        )
        runFrames(world, 1f, null)
        assertEquals(GameConfig.START_LENGTH_POINTS, world.player.lengthPoints)
        assertEquals(0, world.pelletsEaten)
    }

    // --- Pause (Q33/Q80 mechanics at the model level) ---

    @Test
    fun pauseFreezesTheRunAndResumeContinuesIt() {
        val world = playingWorld()
        val headAtPause = world.player.head
        world.pause()
        assertEquals(RunState.PAUSED, world.state)
        runFrames(world, 1f, 180f) // steering + time must do nothing
        assertEquals(headAtPause, world.player.head)
        assertEquals(0f, world.player.headingDeg, 0.001f)
        world.resume()
        assertEquals(RunState.PLAYING, world.state)
        runFrames(world, 0.5f, null)
        assertNotEquals(headAtPause, world.player.head)
    }

    @Test
    fun pauseDuringCountdownResumesIntoCountdown() {
        val world = GameWorld(seed = 5L)
        world.pause()
        assertEquals(RunState.PAUSED, world.state)
        world.resume()
        assertEquals(RunState.COUNTDOWN, world.state)
    }

    // --- §11 caps at the world level ---

    @Test
    fun capsHoldAtExtremeLength() {
        val world = playingWorld()
        world.player.lengthPoints = 1_000_000
        assertEquals(GameConfig.MAX_THICKNESS, world.player.thickness, 0.001f)
        assertEquals(
            GameConfig.MAX_VIEW_WIDTH,
            GameConfig.viewWidthForLength(world.player.lengthPoints), 0.001f
        )
        // Turn rate sits at the floor and never below it (Q22).
        val before = world.player.headingDeg
        runFrames(world, 0.5f, 180f)
        val turned = abs(Snake.shortestArcDeg(world.player.headingDeg - before))
        assertTrue(
            "turned $turned deg in 0.5 s at the floor",
            turned <= GameConfig.MIN_TURN_DEG_PER_SEC * 0.5f + 1f
        )
        assertTrue(turned > 20f) // it does still turn at the floor rate
    }

    private companion object {
        const val FRAME_DT: Float = 1f / 60f
    }
}

/** Test-only reach into the border check via observable state. */
private fun GameWorld.touchesBorderForTest(): Boolean {
    val h = player.head
    return hypot(h.x.toDouble(), h.y.toDouble()) +
        player.thickness / 2.0 >= GameConfig.ARENA_RADIUS
}
