package com.makoallc.slinkarena.core

import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Where a run currently is (plan §12 Stage 1 + Q33/Q80 pause). */
enum class RunState { COUNTDOWN, PLAYING, PAUSED, DEAD }

/** Why a run ended. Stage 1 has exactly one killer: the border (Q6). */
enum class DeathCause { BORDER }

/**
 * One pellet on the map. Position is mutable so eating one respawns it
 * in place (Q47: the map stays stocked at a steady count) without
 * reallocating the field.
 */
class Pellet(var position: Pt, val colorIndex: Int)

/**
 * The Stage 1 world: one player snake in the circular arena, a steady
 * field of normal pellets, and the run state machine (countdown →
 * playing ⇄ paused → dead). Pure Kotlin, fixed-timestep simulation
 * (plan §9: render FPS never changes outcomes — [update] substeps at a
 * fixed [SIM_DT] however large the frame's dt is).
 *
 * The player spawns at the arena centre (the safest spot there is —
 * as far from the border as the map allows) heading east.
 *
 * @param seed RNG seed for pellet scatter/respawn; a fixed seed makes a
 *   run fully deterministic (used by the unit tests).
 * @param playerStart spawn position (tests place the snake near the
 *   border; the game uses the default centre).
 * @param initialPellets if given, these pellet positions are placed
 *   first (the field is then topped up to [pelletCount] at random).
 * @param pelletCount total pellets held on the map (tests shrink the
 *   field to make eating deterministic).
 */
class GameWorld(
    seed: Long = 0L,
    playerStart: Pt = Pt(0f, 0f),
    playerStartHeadingDeg: Float = 0f,
    initialPellets: List<Pt>? = null,
    pelletCount: Int = GameConfig.STEADY_PELLET_COUNT
) {
    private val rng = Random(seed)

    val player: Snake = Snake(playerStart, playerStartHeadingDeg, GameConfig.START_LENGTH_POINTS)

    private val pelletField = ArrayList<Pellet>(pelletCount)
    val pellets: List<Pellet> get() = pelletField

    var state: RunState = RunState.COUNTDOWN
        private set

    /** Set when [state] becomes [RunState.DEAD]; null while alive. */
    var deathCause: DeathCause? = null
        private set

    /** Seconds of countdown left; 0 once playing. */
    var countdownRemaining: Float = GameConfig.COUNTDOWN_SECONDS
        private set

    /** The number the HUD shows during the countdown: 3, then 2, then 1. */
    val countdownDisplay: Int
        get() = if (state == RunState.COUNTDOWN) {
            ceil(countdownRemaining.toDouble()).toInt().coerceIn(1, GameConfig.COUNTDOWN_SECONDS.toInt())
        } else {
            0
        }

    /** Total pellets eaten this run (stats/logging; score is length). */
    var pelletsEaten: Int = 0
        private set

    /**
     * Bumps every time a pellet is eaten (and so respawned). The
     * renderer watches this to know when to rebuild the pellet mesh.
     */
    var pelletRevision: Int = 0
        private set

    private var stateBeforePause: RunState? = null
    private var accumulator: Float = 0f

    init {
        require(pelletCount >= 0) { "pelletCount must be >= 0" }
        var color = 0
        if (initialPellets != null) {
            for (p in initialPellets) {
                if (pelletField.size >= pelletCount) break
                pelletField.add(Pellet(p, color++))
            }
        }
        while (pelletField.size < pelletCount) {
            pelletField.add(Pellet(randomPelletPosition(), color++))
        }
    }

    /**
     * Advances the simulation by [dtSeconds] of game time.
     * [targetHeadingDeg] is the direction the player is steering toward
     * this frame (finger down), or null to keep going straight (finger
     * lifted, Q31). Steering is ignored during the countdown (nothing
     * moves until "go") and the whole call is a no-op while paused or
     * dead.
     */
    fun update(dtSeconds: Float, targetHeadingDeg: Float?) {
        if (state == RunState.PAUSED || state == RunState.DEAD) return
        if (dtSeconds <= 0f) return
        accumulator += minOf(dtSeconds, MAX_FRAME_DT)
        while (accumulator >= SIM_DT) {
            accumulator -= SIM_DT
            step(SIM_DT, targetHeadingDeg)
            if (state == RunState.DEAD || state == RunState.PAUSED) {
                accumulator = 0f
                return
            }
        }
    }

    /** Pauses the run (pause button or app backgrounded, Q33/Q80). */
    fun pause() {
        if (state == RunState.PLAYING || state == RunState.COUNTDOWN) {
            stateBeforePause = state
            state = RunState.PAUSED
            accumulator = 0f
        }
    }

    /** Resumes from [pause], back into the state the run was in. */
    fun resume() {
        if (state == RunState.PAUSED) {
            state = stateBeforePause ?: RunState.PLAYING
            stateBeforePause = null
            accumulator = 0f
        }
    }

    private fun step(dt: Float, targetHeadingDeg: Float?) {
        when (state) {
            RunState.COUNTDOWN -> {
                countdownRemaining -= dt
                if (countdownRemaining <= 0f) {
                    countdownRemaining = 0f
                    state = RunState.PLAYING
                }
            }
            RunState.PLAYING -> {
                if (targetHeadingDeg != null) {
                    player.steerToward(targetHeadingDeg, dt)
                }
                player.advance(dt)
                eatPellets()
                if (touchesBorder()) {
                    state = RunState.DEAD
                    deathCause = DeathCause.BORDER
                }
            }
            else -> Unit
        }
    }

    /**
     * The border kills on touch (Q6): the snake dies when its head's
     * edge reaches the arena wall — head centre within one head-radius
     * of the radius.
     */
    private fun touchesBorder(): Boolean {
        val h = player.head
        return hypot(h.x.toDouble(), h.y.toDouble()) +
            player.thickness / 2.0 >= GameConfig.ARENA_RADIUS
    }

    /**
     * Eating: the head reaching a pellet (centres within head radius +
     * pellet radius) adds exactly [GameConfig.NORMAL_PELLET_POINTS]
     * length (Q23 — always the same) and respawns that pellet elsewhere
     * in the arena, so the field stays at its steady count (Q47).
     */
    private fun eatPellets() {
        val head = player.head
        val eatRadius = player.thickness / 2f + GameConfig.PELLET_RADIUS
        val r2 = eatRadius * eatRadius
        for (pellet in pelletField) {
            val dx = pellet.position.x - head.x
            val dy = pellet.position.y - head.y
            if (dx * dx + dy * dy <= r2) {
                player.lengthPoints += GameConfig.NORMAL_PELLET_POINTS
                pelletsEaten++
                pelletRevision++
                pellet.position = randomPelletPosition()
            }
        }
    }

    /** Uniform-random point inside the arena, kept just off the wall. */
    private fun randomPelletPosition(): Pt {
        val angle = rng.nextDouble() * Math.PI * 2
        val radius = sqrt(rng.nextDouble()).toFloat() * GameConfig.ARENA_RADIUS * 0.98f
        return Pt(
            (cos(angle) * radius).toFloat(),
            (sin(angle) * radius).toFloat()
        )
    }

    companion object {
        /** Fixed simulation step (plan §9): 120 steps per second. */
        const val SIM_DT: Float = 1f / 120f

        /** Frame dt beyond this is dropped, never simulated in one go. */
        const val MAX_FRAME_DT: Float = 0.1f
    }
}
