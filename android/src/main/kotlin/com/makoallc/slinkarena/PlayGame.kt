package com.makoallc.slinkarena

import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.Mesh
import com.badlogic.gdx.graphics.OrthographicCamera
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShaderProgram
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.math.Matrix4
import com.makoallc.slinkarena.core.DeathCause
import com.makoallc.slinkarena.core.GameConfig
import com.makoallc.slinkarena.core.GameWorld
import com.makoallc.slinkarena.core.RunState
import com.makoallc.slinkarena.core.TubeGeometry
import com.makoallc.slinkarena.core.VertexFormat
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * STAGE 1 — the playable core (plan §12). Renders the [GameWorld]
 * simulation from `core`: one player snake steered by touch, glowing
 * pellet orbs, the circular arena with its glowing border, follow/zoom
 * camera, countdown, pause + auto-pause. No bots yet (Stage 2/3).
 *
 * Rendering reuses the Stage 0 spike's proven approach: snakes as
 * smooth tube strips from core's [TubeGeometry], pellets and border as
 * single batched meshes through the same tiny colour shader, and a
 * full-bleed surface whose HUD is offset by the tracked safe insets
 * (beta.7 pattern) so nothing interactive sits under the system bars.
 */
class PlayGame(private val onExitToHome: () -> Unit) : ApplicationAdapter() {

    private lateinit var world: GameWorld
    private lateinit var shader: ShaderProgram
    private lateinit var camera: OrthographicCamera
    private lateinit var batch: SpriteBatch
    private lateinit var shapes: ShapeRenderer
    private lateinit var font: BitmapFont
    private lateinit var bigFont: BitmapFont

    private lateinit var snakeMesh: Mesh
    private lateinit var pelletMesh: Mesh
    private lateinit var borderMesh: Mesh
    private lateinit var gridMesh: Mesh

    private val stripScratch = FloatArray(MAX_SMOOTH_POINTS * 4)
    private val vertScratch = FloatArray(MAX_SMOOTH_POINTS * 2 * 3)
    private val pelletVerts = FloatArray(GameConfig.STEADY_PELLET_COUNT * PELLET_VERTS * 3)
    private var pelletMeshRevision = -1

    private var surfaceWidth = 0
    private var surfaceHeight = 0

    /** Safe-area insets in pixels, as handed over by GameActivity. */
    private class SafeInsets(val left: Int, val top: Int, val right: Int, val bottom: Int)

    // Written on the UI thread (window-insets dispatch), read on the
    // render thread: an immutable holder behind a volatile reference,
    // same pattern as the spike (beta.7).
    @Volatile
    private var safeInsets = SafeInsets(0, 0, 0, 0)

    fun setSafeInsets(left: Int, top: Int, right: Int, bottom: Int) {
        safeInsets = SafeInsets(left, top, right, bottom)
    }

    private var prevState: RunState = RunState.COUNTDOWN
    private var runSeconds = 0f
    private var deathSeconds = 0f
    private var goSeconds = 0f
    private var exited = false
    private var uiTouch = false
    private var fpsTimer = 0f
    private var logTimer = 0f
    private var displayFps = 0
    private var lastHudDiag: String? = null

    private val layout = GlyphLayout()

    private val palette = listOf(
        Color(0.95f, 0.3f, 0.3f, 1f), Color(0.3f, 0.85f, 0.35f, 1f),
        Color(0.3f, 0.55f, 0.95f, 1f), Color(0.95f, 0.8f, 0.25f, 1f),
        Color(0.8f, 0.4f, 0.95f, 1f), Color(0.25f, 0.9f, 0.9f, 1f),
        Color(0.95f, 0.55f, 0.2f, 1f), Color(0.9f, 0.4f, 0.7f, 1f)
    )
    private val playerColor = palette[0] // fixed red until Stage 4 skins

    override fun create() {
        ShaderProgram.pedantic = false
        shader = ShaderProgram(VERT, FRAG)
        check(shader.isCompiled) { "game shader failed: ${shader.log}" }
        camera = OrthographicCamera()
        batch = SpriteBatch()
        shapes = ShapeRenderer()
        font = BitmapFont().apply { data.setScale(2f) }
        bigFont = BitmapFont().apply { data.setScale(6f) }

        world = GameWorld(seed = System.currentTimeMillis())
        snakeMesh = newStripMesh()
        pelletMesh = buildPelletMesh()
        borderMesh = buildBorderMesh()
        gridMesh = Mesh(true, 1024, 0, *VertexFormat.newAttributes())

        AppLogger.log(
            "Game",
            "run started: player at centre, length ${world.player.lengthPoints}," +
                " ${GameConfig.STEADY_PELLET_COUNT} pellets, countdown ${GameConfig.COUNTDOWN_SECONDS.toInt()}s"
        )
    }

    private fun newStripMesh(): Mesh {
        // Sized exactly like the spike's proven meshes: the smoothed
        // strip can never exceed MAX_SMOOTH_POINTS centreline points,
        // and VertexFormatTest covers the capacity in CI.
        val mesh = Mesh(
            true, MAX_SMOOTH_POINTS * 2, (MAX_SMOOTH_POINTS - 1) * 6,
            *VertexFormat.newAttributes()
        )
        mesh.setIndices(TubeGeometry.buildIndices(MAX_SMOOTH_POINTS))
        return mesh
    }

    /**
     * Pellets as glowing orbs in ONE dynamic mesh: per pellet a wide,
     * faint outer quad (the glow) plus a small bright core quad. No
     * textures, no per-pellet draw calls. Rebuilt only when the world's
     * pellet revision changes (a pellet was eaten and respawned).
     */
    private fun buildPelletMesh(): Mesh {
        val count = GameConfig.STEADY_PELLET_COUNT
        val idx = ShortArray(count * PELLET_VERTS / 4 * 6)
        var k = 0
        for (i in 0 until count) {
            for (q in 0 until 2) {
                val base = (i * PELLET_VERTS + q * 4).toShort()
                idx[k++] = base; idx[k++] = (base + 1).toShort(); idx[k++] = (base + 2).toShort()
                idx[k++] = base; idx[k++] = (base + 2).toShort(); idx[k++] = (base + 3).toShort()
            }
        }
        val mesh = Mesh(
            false, count * PELLET_VERTS, count * PELLET_VERTS / 4 * 6,
            *VertexFormat.newAttributes()
        )
        mesh.setIndices(idx)
        return mesh
    }

    private fun refreshPelletVerts() {
        var v = 0
        for (pellet in world.pellets) {
            val c = palette[pellet.colorIndex % palette.size]
            val glow = Color(c.r, c.g, c.b, 0.20f).toFloatBits()
            val core = Color(c.r, c.g, c.b, 1f).toFloatBits()
            val cx = pellet.position.x
            val cy = pellet.position.y
            v = putQuad(v, cx, cy, PELLET_GLOW_RADIUS, glow)
            v = putQuad(v, cx, cy, GameConfig.PELLET_RADIUS, core)
        }
        pelletMesh.setVertices(pelletVerts, 0, v)
        pelletMeshRevision = world.pelletRevision
    }

    private fun putQuad(v0: Int, cx: Float, cy: Float, half: Float, color: Float): Int {
        var v = v0
        pelletVerts[v++] = cx - half; pelletVerts[v++] = cy - half; pelletVerts[v++] = color
        pelletVerts[v++] = cx + half; pelletVerts[v++] = cy - half; pelletVerts[v++] = color
        pelletVerts[v++] = cx + half; pelletVerts[v++] = cy + half; pelletVerts[v++] = color
        pelletVerts[v++] = cx - half; pelletVerts[v++] = cy + half; pelletVerts[v++] = color
        return v
    }

    /**
     * The border as a glowing ring (Q40): an annulus around the arena
     * radius whose alpha peaks at the wall itself and fades both ways,
     * so the wall reads as a band of light you can see coming, drawn in
     * one mesh with the plain colour shader.
     */
    private fun buildBorderMesh(): Mesh {
        val segments = 180
        val rings = listOf(
            -48f to 0f, -18f to 0.5f, 0f to 1f, 18f to 0.5f, 48f to 0f
        )
        val verts = FloatArray(rings.size * (segments + 1) * 3)
        var v = 0
        for ((offset, alpha) in rings) {
            val color = Color(1f, 0.28f, 0.18f, alpha).toFloatBits()
            val r = GameConfig.ARENA_RADIUS + offset
            for (i in 0..segments) {
                val a = i.toFloat() / segments * Math.PI * 2
                verts[v++] = (cos(a) * r).toFloat()
                verts[v++] = (sin(a) * r).toFloat()
                verts[v++] = color
            }
        }
        val idx = ShortArray((rings.size - 1) * segments * 6)
        var k = 0
        for (band in 0 until rings.size - 1) {
            val rowA = band * (segments + 1)
            val rowB = (band + 1) * (segments + 1)
            for (i in 0 until segments) {
                val a = (rowA + i).toShort(); val b = (rowA + i + 1).toShort()
                val c = (rowB + i).toShort(); val d = (rowB + i + 1).toShort()
                idx[k++] = a; idx[k++] = c; idx[k++] = b
                idx[k++] = b; idx[k++] = c; idx[k++] = d
            }
        }
        val mesh = Mesh(
            true, rings.size * (segments + 1), (rings.size - 1) * segments * 6,
            *VertexFormat.newAttributes()
        )
        mesh.setVertices(verts)
        mesh.setIndices(idx)
        return mesh
    }

    override fun resize(width: Int, height: Int) {
        AppLogger.log("Diag", "PlayGame.resize w=$width h=$height")
        surfaceWidth = width
        surfaceHeight = height
        camera.viewportWidth = GameConfig.START_VIEW_WIDTH
        camera.viewportHeight = GameConfig.START_VIEW_WIDTH * height / width
        camera.update()
        // Same lesson as the spike (beta.4): the batch/shape projections
        // are set once at construction, so re-sync them from the surface
        // size on every resize or HUD elements land off screen.
        batch.projectionMatrix.setToOrtho2D(0f, 0f, width.toFloat(), height.toFloat())
        shapes.projectionMatrix.setToOrtho2D(0f, 0f, width.toFloat(), height.toFloat())
    }

    /** App backgrounded / interrupted (Q80): auto-pause immediately. */
    override fun pause() {
        if (world.state == RunState.PLAYING || world.state == RunState.COUNTDOWN) {
            world.pause()
            AppLogger.log("Game", "auto-paused (app backgrounded)")
        }
    }

    override fun render() {
        val dt = minOf(Gdx.graphics.deltaTime, 0.05f)

        handleTouches()
        val target = steeringTargetDeg()
        world.update(dt, target)

        // State transitions the log (and the death/GO flows) care about.
        val state = world.state
        if (prevState == RunState.COUNTDOWN && state == RunState.PLAYING) {
            goSeconds = GO_TEXT_SECONDS
            AppLogger.log("Game", "countdown finished — go")
        }
        if (prevState != RunState.DEAD && state == RunState.DEAD) {
            deathSeconds = 0f
            AppLogger.log(
                "Game",
                "player died: ${world.deathCause} at length ${world.player.lengthPoints}" +
                    " after ${runSeconds.toInt()}s, ${world.pelletsEaten} pellets eaten — run over"
            )
        }
        prevState = state
        if (state == RunState.PLAYING || state == RunState.COUNTDOWN) runSeconds += dt
        if (state == RunState.DEAD) {
            deathSeconds += dt
            if (deathSeconds >= DEATH_EXIT_SECONDS) exitToHome()
        }
        if (goSeconds > 0f) goSeconds -= dt

        updateCamera()
        if (pelletMeshRevision != world.pelletRevision) refreshPelletVerts()

        Gdx.gl.glClearColor(0.05f, 0.07f, 0.12f, 1f)
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT)
        Gdx.gl.glEnable(GL20.GL_BLEND)
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA)

        shader.bind()
        shader.setUniformMatrix("u_projTrans", camera.combined)
        drawGrid()
        pelletMesh.render(shader, GL20.GL_TRIANGLES)
        drawSnake()
        borderMesh.render(shader, GL20.GL_TRIANGLES)

        drawHudShapes()
        drawHudText()

        fpsTimer += dt
        logTimer += dt
        if (fpsTimer >= 0.5f) {
            displayFps = Gdx.graphics.framesPerSecond
            fpsTimer = 0f
        }
        if (logTimer >= 5f) {
            logTimer = 0f
            AppLogger.log(
                "Game",
                "fps=$displayFps graphics=${Gdx.graphics.width}x${Gdx.graphics.height}" +
                    " state=$state length=${world.player.lengthPoints}" +
                    " pellets=${world.pellets.size}"
            )
        }
        logHudDiag()
    }

    // --- Input ---

    /** A rectangle in touch coordinates (x from left, y from top). */
    private class RectF(val x: Float, val y: Float, val w: Float, val h: Float) {
        fun contains(px: Float, py: Float): Boolean =
            px >= x && px <= x + w && py >= y && py <= y + h
    }

    private fun pauseButtonRect(): RectF {
        val insets = safeInsets
        return RectF(
            surfaceWidth - insets.right - HUD_MARGIN - PAUSE_BUTTON_SIZE,
            insets.top + HUD_MARGIN,
            PAUSE_BUTTON_SIZE, PAUSE_BUTTON_SIZE
        )
    }

    private fun resumeButtonRect(): RectF = RectF(
        (surfaceWidth - MENU_BUTTON_W) / 2f, surfaceHeight * 0.46f,
        MENU_BUTTON_W, MENU_BUTTON_H
    )

    private fun quitButtonRect(): RectF = RectF(
        (surfaceWidth - MENU_BUTTON_W) / 2f,
        surfaceHeight * 0.46f + MENU_BUTTON_H + 28f,
        MENU_BUTTON_W, MENU_BUTTON_H
    )

    private fun handleTouches() {
        if (!Gdx.input.justTouched()) {
            if (!Gdx.input.isTouched) uiTouch = false
            return
        }
        val tx = Gdx.input.x.toFloat()
        val ty = Gdx.input.y.toFloat()
        when (world.state) {
            RunState.PAUSED -> {
                if (resumeButtonRect().contains(tx, ty)) {
                    world.resume()
                    AppLogger.log("Game", "resumed from pause menu")
                } else if (quitButtonRect().contains(tx, ty)) {
                    AppLogger.log(
                        "Game",
                        "quit to home from pause at length ${world.player.lengthPoints}" +
                            " (run ended — pause-quit saving arrives in Stage 5)"
                    )
                    exitToHome()
                }
                uiTouch = true
            }
            RunState.DEAD -> {
                if (deathSeconds > 0.4f) exitToHome() // tap to skip the wait
            }
            else -> {
                if (pauseButtonRect().contains(tx, ty)) {
                    world.pause()
                    AppLogger.log("Game", "paused (pause button)")
                    uiTouch = true
                } else {
                    uiTouch = false
                }
            }
        }
    }

    /**
     * The steering target for this frame (Q32): while the finger is
     * down, the snake steers toward the finger's position on screen.
     * The camera centres the head on screen, so the finger's offset
     * from the screen centre IS its direction from the head. Finger up
     * (or a UI touch, or the finger dead on the head) returns null —
     * keep going straight (Q31).
     */
    private fun steeringTargetDeg(): Float? {
        if (world.state != RunState.PLAYING) return null
        if (!Gdx.input.isTouched || uiTouch) return null
        val dx = Gdx.input.x.toFloat() - surfaceWidth / 2f
        val dy = surfaceHeight / 2f - Gdx.input.y.toFloat() // screen y is down, world y is up
        if (dx * dx + dy * dy < TOUCH_DEAD_ZONE_PX * TOUCH_DEAD_ZONE_PX) return null
        return Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
    }

    private fun exitToHome() {
        if (exited) return
        exited = true
        onExitToHome()
    }

    // --- World rendering (the spike's proven approach) ---

    private fun updateCamera() {
        val aspect = camera.viewportHeight / camera.viewportWidth
        camera.viewportWidth = GameConfig.viewWidthForLength(world.player.lengthPoints)
        camera.viewportHeight = camera.viewportWidth * aspect
        val head = world.player.head
        camera.position.set(head.x, head.y, 0f)
        camera.update()
    }

    private fun drawGrid() {
        val spacing = 200f
        val halfW = camera.viewportWidth / 2
        val halfH = camera.viewportHeight / 2
        val cx = camera.position.x
        val cy = camera.position.y
        val color = Color(1f, 1f, 1f, 0.05f).toFloatBits()
        val verts = FloatArray(1024 * 3)
        var v = 0
        var x = kotlin.math.floor((cx - halfW) / spacing) * spacing
        while (x <= cx + halfW && v < verts.size - 12) {
            verts[v++] = x; verts[v++] = cy - halfH; verts[v++] = color
            verts[v++] = x; verts[v++] = cy + halfH; verts[v++] = color
            x += spacing
        }
        var y = kotlin.math.floor((cy - halfH) / spacing) * spacing
        while (y <= cy + halfH && v < verts.size - 12) {
            verts[v++] = cx - halfW; verts[v++] = y; verts[v++] = color
            verts[v++] = cx + halfW; verts[v++] = y; verts[v++] = color
            y += spacing
        }
        gridMesh.setVertices(verts, 0, v)
        gridMesh.render(shader, GL20.GL_LINES, 0, v / 3)
    }

    private fun drawSnake() {
        val points = world.player.trail.points
        val n = minOf(points.size, MAX_TRAIL_POINTS)
        if (n < 2) return
        val halfWidth = world.player.thickness / 2f
        val smoothed = TubeGeometry.smoothPoints(
            points.subList(0, n), SMOOTH_SUBDIVISIONS, MAX_SMOOTH_POINTS
        )
        val m = smoothed.size
        if (m < 2) return
        val strip = TubeGeometry.buildStrip(smoothed, halfWidth, halfWidth * 0.55f)
        strip.copyInto(stripScratch)
        val color = playerColor.toFloatBits()
        var v = 0
        for (i in 0 until m * 2) {
            vertScratch[v++] = stripScratch[i * 2]
            vertScratch[v++] = stripScratch[i * 2 + 1]
            vertScratch[v++] = color
        }
        snakeMesh.setVertices(vertScratch, 0, v)
        snakeMesh.render(shader, GL20.GL_TRIANGLES, 0, (m - 1) * 6)
    }

    // --- HUD ---

    /** Shape-drawn HUD: pause button, pause-menu and death dimming. */
    private fun drawHudShapes() {
        val state = world.state
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        if (state == RunState.PLAYING || state == RunState.COUNTDOWN) {
            // Pause button: translucent dark square, two white bars.
            val r = pauseButtonRect()
            val yUp = surfaceHeight - r.y - r.h
            shapes.setColor(0f, 0f, 0f, 0.45f)
            shapes.rect(r.x, yUp, r.w, r.h)
            shapes.setColor(1f, 1f, 1f, 0.9f)
            val barW = r.w * 0.16f
            val barH = r.h * 0.52f
            val barY = yUp + (r.h - barH) / 2f
            shapes.rect(r.x + r.w * 0.26f, barY, barW, barH)
            shapes.rect(r.x + r.w * 0.58f, barY, barW, barH)
        }
        if (state == RunState.PAUSED || state == RunState.DEAD) {
            shapes.setColor(0f, 0f, 0f, 0.55f)
            shapes.rect(0f, 0f, surfaceWidth.toFloat(), surfaceHeight.toFloat())
        }
        if (state == RunState.PAUSED) {
            shapes.setColor(0.12f, 0.16f, 0.24f, 0.95f)
            for (r in listOf(resumeButtonRect(), quitButtonRect())) {
                shapes.rect(r.x, surfaceHeight - r.y - r.h, r.w, r.h)
            }
        }
        shapes.end()
    }

    private fun drawHudText() {
        batch.begin()
        when (world.state) {
            RunState.COUNTDOWN -> {
                drawCentred(bigFont, world.countdownDisplay.toString(), surfaceHeight * 0.30f)
            }
            RunState.PLAYING -> {
                if (goSeconds > 0f) drawCentred(bigFont, "GO!", surfaceHeight * 0.30f)
            }
            RunState.PAUSED -> {
                drawCentred(bigFont, "PAUSED", surfaceHeight * 0.30f)
                drawCentredInRect(font, "Resume", resumeButtonRect())
                drawCentredInRect(font, "Quit to Home", quitButtonRect())
            }
            RunState.DEAD -> {
                val cause = when (world.deathCause) {
                    DeathCause.BORDER -> "You hit the border — the border kills."
                    null -> "You died."
                }
                drawCentred(bigFont, "You died", surfaceHeight * 0.30f)
                drawCentred(font, cause, surfaceHeight * 0.44f)
                drawCentred(
                    font,
                    "Length ${world.player.lengthPoints} — returning home...",
                    surfaceHeight * 0.50f
                )
            }
        }
        batch.end()
    }

    /**
     * Draws [text] horizontally centred, with the top of its line box
     * [topFromTopPx] below the surface top (font.draw's y is the top of
     * the first line's box in y-up coordinates — the spike's semantics).
     */
    private fun drawCentred(f: BitmapFont, text: String, topFromTopPx: Float) {
        layout.setText(f, text)
        f.draw(batch, text, (surfaceWidth - layout.width) / 2f, surfaceHeight - topFromTopPx)
    }

    private fun drawCentredInRect(f: BitmapFont, text: String, r: RectF) {
        layout.setText(f, text)
        val x = r.x + (r.w - layout.width) / 2f
        // Centre the line box vertically in the rect: its top sits
        // (rect height - line height)/2 below the rect's top.
        val topFromTop = r.y + (r.h - layout.height) / 2f
        f.draw(batch, text, x, surfaceHeight - topFromTop)
    }

    /** Spike-style HUD diagnostics: log once, then only on change. */
    private fun logHudDiag() {
        val proj = batch.projectionMatrix.`val`
        val insets = safeInsets
        val diag = "graphics=${Gdx.graphics.width}x${Gdx.graphics.height}" +
            " surfaceHeight=$surfaceHeight" +
            " safeInsets=${insets.left}/${insets.top}/${insets.right}/${insets.bottom}" +
            " projImpliedW=${if (proj[Matrix4.M00] != 0f) (2f / proj[Matrix4.M00]).toInt() else 0}"
        if (diag != lastHudDiag) {
            lastHudDiag = diag
            AppLogger.log("Diag", "Game HUD draw: $diag")
        }
    }

    override fun dispose() {
        snakeMesh.dispose()
        pelletMesh.dispose()
        borderMesh.dispose()
        gridMesh.dispose()
        shader.dispose()
        batch.dispose()
        shapes.dispose()
        font.dispose()
        bigFont.dispose()
    }

    companion object {
        private const val HUD_MARGIN = 24f
        private const val PAUSE_BUTTON_SIZE = 92f
        private const val MENU_BUTTON_W = 420f
        private const val MENU_BUTTON_H = 104f
        private const val TOUCH_DEAD_ZONE_PX = 12f
        private const val DEATH_EXIT_SECONDS = 1.6f
        private const val GO_TEXT_SECONDS = 0.7f

        private const val PELLET_GLOW_RADIUS = 15f
        private const val PELLET_VERTS = 8 // two quads (glow + core) per pellet

        private const val MAX_TRAIL_POINTS = 768
        private const val SMOOTH_SUBDIVISIONS = 2
        private const val MAX_SMOOTH_POINTS =
            (MAX_TRAIL_POINTS - 1) * SMOOTH_SUBDIVISIONS + 1

        private const val VERT = """
            attribute vec4 a_position;
            attribute vec4 a_color;
            uniform mat4 u_projTrans;
            varying vec4 v_color;
            void main() {
                v_color = a_color;
                gl_Position = u_projTrans * a_position;
            }
        """
        private const val FRAG = """
            precision mediump float;
            varying vec4 v_color;
            void main() {
                gl_FragColor = v_color;
            }
        """
    }
}
