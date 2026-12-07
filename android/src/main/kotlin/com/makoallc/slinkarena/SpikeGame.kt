package com.makoallc.slinkarena

import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.Mesh
import com.badlogic.gdx.graphics.OrthographicCamera
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShaderProgram
import com.badlogic.gdx.math.Matrix4
import com.makoallc.slinkarena.core.GameConfig
import com.makoallc.slinkarena.core.VertexFormat
import com.makoallc.slinkarena.core.Pt
import com.makoallc.slinkarena.core.TrailSampler
import com.makoallc.slinkarena.core.TubeGeometry
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * STAGE 0 PERFORMANCE SPIKE — not gameplay.
 *
 * Renders 41 fake full-length snakes as smooth-tube geometry (triangle
 * strips built from trails by core's [TubeGeometry], never per-segment
 * sprites) plus the game's steady pellet field (GameConfig.
 * STEADY_PELLET_COUNT — 5,000 since the round-2 calibration) as one
 * batched mesh, with the follow/zoom
 * camera centred on snake #0 and an on-screen FPS counter. Purpose: prove
 * on Brandon's phone whether this rendering approach holds ~60 fps at what
 * will be Medium settings, before Stage 1 builds gameplay on top of it.
 * Fake snakes just wander and avoid the border; there is no steering,
 * eating, or combat here.
 */
class SpikeGame : ApplicationAdapter() {

    private class FakeSnake(
        val trail: TrailSampler,
        var headingDeg: Float,
        val lengthPoints: Int,
        val colorPacked: Float,
        val phase: Float,
        val wanderStrength: Float,
        val wanderRate: Float
    )

    private lateinit var shader: ShaderProgram
    private lateinit var camera: OrthographicCamera
    private lateinit var batch: SpriteBatch
    private lateinit var font: BitmapFont

    private val snakes = ArrayList<FakeSnake>()
    private val snakeMeshes = ArrayList<Mesh>()
    private lateinit var pelletMesh: Mesh
    private lateinit var borderMesh: Mesh
    private lateinit var gridMesh: Mesh

    private val stripScratch = FloatArray(MAX_SMOOTH_POINTS * 4)
    private val vertScratch = FloatArray(MAX_SMOOTH_POINTS * 2 * 3)

    private var elapsed = 0f
    private var fpsTimer = 0f
    private var logTimer = 0f
    private var displayFps = 0
    // Current GL surface height in pixels, tracked in resize(). The HUD
    // is positioned from this — the same surface size the batch
    // projection is set from in resize() — never from a live value that
    // could disagree with the projection.
    private var surfaceHeight = 0

    /** Safe-area insets in pixels, as handed over by SpikeActivity. */
    private class SafeInsets(val left: Int, val top: Int, val right: Int, val bottom: Int)

    // Written on the UI thread (window-insets dispatch), read on the
    // render thread: an immutable holder behind a volatile reference, so
    // a draw never sees a half-updated set. The surface itself is
    // full-bleed (beta.7) — these insets offset ONLY the HUD.
    @Volatile
    private var safeInsets = SafeInsets(0, 0, 0, 0)

    /**
     * Receives the current safe-area insets from SpikeActivity (system
     * bars + display cutout, top value stabilised per orientation by
     * SystemBars.trackSafeInsets). Called on the UI thread whenever the
     * insets dispatch fires.
     */
    fun setSafeInsets(left: Int, top: Int, right: Int, bottom: Int) {
        safeInsets = SafeInsets(left, top, right, bottom)
    }
    // Beta.5 diagnostics: last HUD size state logged, so the HUD draw
    // logs once on the first frame and again only when a value changes.
    private var lastHudDiag: String? = null

    private val palette = listOf(
        Color(0.95f, 0.3f, 0.3f, 1f), Color(0.3f, 0.85f, 0.35f, 1f),
        Color(0.3f, 0.55f, 0.95f, 1f), Color(0.95f, 0.8f, 0.25f, 1f),
        Color(0.8f, 0.4f, 0.95f, 1f), Color(0.25f, 0.9f, 0.9f, 1f),
        Color(0.95f, 0.55f, 0.2f, 1f), Color(0.9f, 0.4f, 0.7f, 1f)
    )

    override fun create() {
        ShaderProgram.pedantic = false
        shader = ShaderProgram(VERT, FRAG)
        check(shader.isCompiled) { "spike shader failed: ${shader.log}" }
        camera = OrthographicCamera()
        batch = SpriteBatch()
        font = BitmapFont().apply { data.setScale(2f) }
        // Beta.5 diagnostics: what size does the graphics layer report at
        // creation time, in logical and back-buffer pixels?
        AppLogger.log(
            "Diag",
            "SpikeGame.create graphics=${Gdx.graphics.width}x${Gdx.graphics.height}" +
                " backBuffer=${Gdx.graphics.backBufferWidth}x${Gdx.graphics.backBufferHeight}"
        )

        val rng = Random(1234567)
        // 41 fake snakes with a length spread like a lived-in arena (plan §11).
        for (i in 0 until GameConfig.BOT_COUNT + 1) {
            val lengthPoints = when {
                i == 0 -> GameConfig.START_LENGTH_POINTS
                i < 8 -> rng.nextInt(20, 41)
                i < 28 -> rng.nextInt(150, 501)
                i < 38 -> rng.nextInt(600, 1201)
                else -> rng.nextInt(1500, 2201)
            }
            val angle = rng.nextFloat() * Math.PI * 2
            val radius = kotlin.math.sqrt(rng.nextFloat().toDouble()).toFloat() * GameConfig.ARENA_RADIUS * 0.6f
            val start = Pt((cos(angle) * radius).toFloat(), (sin(angle) * radius).toFloat())
            val heading = rng.nextFloat() * 360f
            val body = minOf(GameConfig.bodyUnitsForLength(lengthPoints), MAX_BODY_UNITS)
            // Start already bent in a gentle S whose shape varies per snake
            // (beta.2 started every trail perfectly straight, so the big
            // snakes showed as straight rulers for the first minute).
            val bendAmp = 35f + rng.nextFloat() * 30f // 35..65 degrees
            val bendWavelength = 1800f + rng.nextFloat() * 1400f // world units
            val bendPhase = rng.nextFloat() * (Math.PI * 2).toFloat()
            val trail = TrailSampler(TRAIL_SPACING, start, heading, body) { d ->
                bendAmp * sin(d / bendWavelength * (Math.PI * 2).toFloat() + bendPhase)
            }
            val color = palette[i % palette.size]
            snakes.add(
                FakeSnake(
                    trail, heading, lengthPoints, color.toFloatBits(),
                    phase = rng.nextFloat() * 10f,
                    wanderStrength = 0.7f + rng.nextFloat() * 0.3f,
                    wanderRate = 0.25f + rng.nextFloat() * 0.3f
                )
            )
            snakeMeshes.add(newStripMesh())
        }

        pelletMesh = buildPelletMesh(rng)
        borderMesh = buildBorderMesh()
        gridMesh = Mesh(
            true, 1024, 0,
            *VertexFormat.newAttributes()
        )
        AppLogger.log("Spike", "spike created: ${snakes.size} snakes, ${GameConfig.STEADY_PELLET_COUNT} pellets")
    }

    private fun newStripMesh(): Mesh {
        // Sized for the SMOOTHED strip: at most MAX_SMOOTH_POINTS centreline
        // points (see drawSnake), 2 vertices each. TubeGeometry's count
        // formula bounds the smoothed output to exactly this, and
        // VertexFormatTest asserts the resulting buffer capacity in CI —
        // the beta.1 crash class (data larger than the mesh buffer) must
        // not come back through the smoothing's extra vertices.
        val mesh = Mesh(
            true, MAX_SMOOTH_POINTS * 2, (MAX_SMOOTH_POINTS - 1) * 6,
            *VertexFormat.newAttributes()
        )
        // Indices depend only on point count order, so the max set works for
        // any shorter strip as long as we cap the draw count.
        mesh.setIndices(TubeGeometry.buildIndices(MAX_SMOOTH_POINTS))
        return mesh
    }

    private fun buildPelletMesh(rng: Random): Mesh {
        val count = GameConfig.STEADY_PELLET_COUNT
        val verts = FloatArray(count * 4 * 3)
        val idx = ShortArray(count * 6)
        val half = 5f
        var v = 0
        var k = 0
        for (i in 0 until count) {
            val angle = rng.nextFloat() * Math.PI * 2
            val radius = kotlin.math.sqrt(rng.nextFloat().toDouble()).toFloat() * GameConfig.ARENA_RADIUS * 0.98f
            val cx = (cos(angle) * radius).toFloat()
            val cy = (sin(angle) * radius).toFloat()
            val c = palette[rng.nextInt(palette.size)]
            val dim = Color(c.r, c.g, c.b, 0.85f).toFloatBits()
            val base = (i * 4).toShort()
            verts[v++] = cx - half; verts[v++] = cy - half; verts[v++] = dim
            verts[v++] = cx + half; verts[v++] = cy - half; verts[v++] = dim
            verts[v++] = cx + half; verts[v++] = cy + half; verts[v++] = dim
            verts[v++] = cx - half; verts[v++] = cy + half; verts[v++] = dim
            idx[k++] = base; idx[k++] = (base + 1).toShort(); idx[k++] = (base + 2).toShort()
            idx[k++] = base; idx[k++] = (base + 2).toShort(); idx[k++] = (base + 3).toShort()
        }
        val mesh = Mesh(
            true, count * 4, count * 6,
            *VertexFormat.newAttributes()
        )
        mesh.setVertices(verts)
        mesh.setIndices(idx)
        return mesh
    }

    private fun buildBorderMesh(): Mesh {
        val segments = 160
        val verts = FloatArray((segments + 1) * 3)
        val color = Color(1f, 0.25f, 0.15f, 1f).toFloatBits()
        var v = 0
        for (i in 0..segments) {
            val a = i.toFloat() / segments * Math.PI * 2
            verts[v++] = (cos(a) * GameConfig.ARENA_RADIUS).toFloat()
            verts[v++] = (sin(a) * GameConfig.ARENA_RADIUS).toFloat()
            verts[v++] = color
        }
        val mesh = Mesh(
            true, segments + 1, 0,
            *VertexFormat.newAttributes()
        )
        mesh.setVertices(verts)
        return mesh
    }

    override fun resize(width: Int, height: Int) {
        // Beta.5 diagnostics: log EVERY resize call — rotation and the
        // system-bar margins landing both surface here, and the beta.4
        // HUD investigation needs the exact sequence of sizes.
        AppLogger.log(
            "Diag",
            "SpikeGame.resize w=$width h=$height" +
                " graphics=${Gdx.graphics.width}x${Gdx.graphics.height}"
        )
        camera.viewportWidth = GameConfig.START_VIEW_WIDTH
        camera.viewportHeight = GameConfig.START_VIEW_WIDTH * height / width
        camera.update()
        // Keep the HUD batch in the same coordinate system as the surface.
        // A SpriteBatch's projection is set ONCE, in its constructor, from
        // whatever size Gdx.graphics reported when create() ran, while the
        // HUD draw below was positioned from the LIVE surface height every
        // frame. After any surface size change — rotation (this activity
        // is fullSensor; configChanges means resize() without recreation)
        // or the surface being recreated at a new size — the two disagree
        // and the text lands off screen: Brandon's beta.3 phone finding
        // (first HUD line gone, second half-clipped).
        // Re-sync the projection from the same (width, height) the camera
        // gets, on every resize, and draw from the tracked height.
        batch.projectionMatrix.setToOrtho2D(0f, 0f, width.toFloat(), height.toFloat())
        surfaceHeight = height
    }

    override fun render() {
        val dt = minOf(Gdx.graphics.deltaTime, 0.05f)
        elapsed += dt

        updateSnakes(dt)
        updateCamera()

        Gdx.gl.glClearColor(0.05f, 0.07f, 0.12f, 1f)
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT)
        Gdx.gl.glEnable(GL20.GL_BLEND)
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA)

        shader.bind()
        shader.setUniformMatrix("u_projTrans", camera.combined)

        drawGrid()
        pelletMesh.render(shader, GL20.GL_TRIANGLES)
        for (i in snakes.indices) drawSnake(i)
        Gdx.gl.glLineWidth(3f)
        borderMesh.render(shader, GL20.GL_LINE_STRIP)
        Gdx.gl.glLineWidth(1f)

        fpsTimer += dt
        logTimer += dt
        if (fpsTimer >= 0.5f) {
            displayFps = Gdx.graphics.framesPerSecond
            fpsTimer = 0f
        }
        if (logTimer >= 5f) {
            logTimer = 0f
            AppLogger.log(
                "Spike",
                "fps=$displayFps graphics=${Gdx.graphics.width}x${Gdx.graphics.height}" +
                    " viewWidth=${camera.viewportWidth.toInt()} snakes=${snakes.size} pellets=${GameConfig.STEADY_PELLET_COUNT}"
            )
        }

        // Beta.5 diagnostics, extended in beta.7: on the first HUD draw,
        // and whenever any of these values change, log the size the HUD
        // is positioned from (tracked surfaceHeight) against the live
        // graphics size, the size implied by the batch projection
        // actually in effect (ortho2D: scale = 2/size, translation = -1),
        // and the safe insets the HUD is being offset by. The beta.7
        // device log is the verification: full-window surface size with
        // safeTop holding at the true status-bar value.
        val proj = batch.projectionMatrix.`val`
        val projScaleX = proj[Matrix4.M00]
        val projScaleY = proj[Matrix4.M11]
        val projImpliedW = if (projScaleX != 0f) (2f / projScaleX).toInt() else 0
        val projImpliedH = if (projScaleY != 0f) (2f / projScaleY).toInt() else 0
        val insets = safeInsets
        val hudDiag = "graphics=${Gdx.graphics.width}x${Gdx.graphics.height}" +
            " surfaceHeight=$surfaceHeight" +
            " safeInsets=${insets.left}/${insets.top}/${insets.right}/${insets.bottom}" +
            " projScale=$projScaleX/$projScaleY" +
            " projTrans=${proj[Matrix4.M03]}/${proj[Matrix4.M13]}" +
            " projImplied=${projImpliedW}x$projImpliedH"
        if (hudDiag != lastHudDiag) {
            lastHudDiag = hudDiag
            AppLogger.log("Diag", "HUD draw: $hudDiag")
        }

        batch.begin()
        // The surface is full-bleed (beta.7): the world renders to every
        // edge of the window, behind the transparent system bars, and
        // only this HUD is offset into the safe area. font.draw's y is
        // the TOP of the first line's line box (libGDX BitmapFont/
        // GlyphLayout semantics; the built-in lsans-15 font at scale 2
        // puts capitals 4 px below the line-box top and the second
        // line's box 36 px below the first). Placing the first line's
        // box at (safeLeft + HUD_MARGIN, safeTop + HUD_MARGIN) from the
        // surface's top-left therefore lands the text at the same
        // on-screen position beta.6's view margins produced — first-line
        // capitals safeTop + 28 px below the display top, second line
        // 36 px lower — clear of the status bar in portrait and of the
        // cutout in landscape, while the world draws underneath the bars.
        font.draw(
            batch,
            "SPIKE  FPS: $displayFps\n41 tube snakes + ${GameConfig.STEADY_PELLET_COUNT} pellets",
            insets.left + HUD_MARGIN, surfaceHeight - insets.top - HUD_MARGIN
        )
        batch.end()
    }

    private fun updateSnakes(dt: Float) {
        for ((index, snake) in snakes.withIndex()) {
            // Wander in continuous S-curves, and steer back toward the
            // centre when near the border. The wander uses most of the turn
            // rate the game's own rules allow this snake's length
            // (GameConfig.turnRateForLength, floored at 155°/s) — beta.2 used
            // a flat ±30°/s for every snake, far under the allowance, so
            // bodies barely bent. The coerceIn below guarantees the rule
            // rate is never exceeded.
            val head = snake.trail.head
            val distFromCentre = kotlin.math.hypot(head.x.toDouble(), head.y.toDouble()).toFloat()
            val maxTurnRate = GameConfig.turnRateForLength(snake.lengthPoints)
            var turn = sin(elapsed * snake.wanderRate + snake.phase) *
                maxTurnRate * snake.wanderStrength
            if (distFromCentre > GameConfig.ARENA_RADIUS * 0.72f) {
                val toCentre = Math.toDegrees(kotlin.math.atan2(-head.y.toDouble(), -head.x.toDouble())).toFloat()
                var diff = (toCentre - snake.headingDeg + 540f) % 360f - 180f
                turn = diff.coerceIn(-1f, 1f) * maxTurnRate
            }
            snake.headingDeg += turn.coerceIn(-maxTurnRate, maxTurnRate) * dt

            val rad = Math.toRadians(snake.headingDeg.toDouble())
            val newHead = Pt(
                head.x + (cos(rad) * GameConfig.SNAKE_SPEED * dt).toFloat(),
                head.y + (sin(rad) * GameConfig.SNAKE_SPEED * dt).toFloat()
            )
            snake.trail.advance(newHead)

            // Snake #0 slowly grows and resets so the camera zoom-out (Q14)
            // can be watched end to end.
            if (index == 0) {
                val grown = GameConfig.START_LENGTH_POINTS +
                    ((elapsed * 8f) % 2200).toInt()
                snake.trail.setBodyLength(
                    minOf(GameConfig.bodyUnitsForLength(grown), MAX_BODY_UNITS)
                )
            }
        }
    }

    private fun updateCamera() {
        val hero = snakes[0]
        // Hero length mirrors the growth cycle in updateSnakes.
        val heroLength = GameConfig.START_LENGTH_POINTS + ((elapsed * 8f) % 2200).toInt()
        val aspect = camera.viewportHeight / camera.viewportWidth
        camera.viewportWidth = GameConfig.viewWidthForLength(heroLength)
        camera.viewportHeight = camera.viewportWidth * aspect
        camera.position.set(hero.trail.head.x, hero.trail.head.y, 0f)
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
        var x = (kotlin.math.floor((cx - halfW) / spacing) * spacing)
        while (x <= cx + halfW && v < verts.size - 12) {
            verts[v++] = x; verts[v++] = cy - halfH; verts[v++] = color
            verts[v++] = x; verts[v++] = cy + halfH; verts[v++] = color
            x += spacing
        }
        var y = (kotlin.math.floor((cy - halfH) / spacing) * spacing)
        while (y <= cy + halfH && v < verts.size - 12) {
            verts[v++] = cx - halfW; verts[v++] = y; verts[v++] = color
            verts[v++] = cx + halfW; verts[v++] = y; verts[v++] = color
            y += spacing
        }
        gridMesh.setVertices(verts, 0, v)
        gridMesh.render(shader, GL20.GL_LINES, 0, v / 3)
    }

    private fun drawSnake(index: Int) {
        val snake = snakes[index]
        val points = snake.trail.points
        val n = minOf(points.size, MAX_TRAIL_POINTS)
        if (n < 2) return
        val halfWidth = GameConfig.thicknessForLength(snake.lengthPoints) / 2f
        // Smooth the centreline through the trail points (Catmull-Rom in
        // core) so turns render as flowing curves, not joined straight
        // segments. smoothPoints caps its output at MAX_SMOOTH_POINTS,
        // which is exactly what the mesh and scratch buffers are sized
        // for, so the uploaded vertex count can never exceed capacity.
        val smoothed = TubeGeometry.smoothPoints(
            points.subList(0, n), SMOOTH_SUBDIVISIONS, MAX_SMOOTH_POINTS
        )
        val m = smoothed.size
        if (m < 2) return
        val strip = TubeGeometry.buildStrip(smoothed, halfWidth, halfWidth * 0.55f)
        strip.copyInto(stripScratch)
        var v = 0
        for (i in 0 until m * 2) {
            vertScratch[v++] = stripScratch[i * 2]
            vertScratch[v++] = stripScratch[i * 2 + 1]
            vertScratch[v++] = snake.colorPacked
        }
        val mesh = snakeMeshes[index]
        mesh.setVertices(vertScratch, 0, v)
        mesh.render(shader, GL20.GL_TRIANGLES, 0, (m - 1) * 6)
    }

    override fun dispose() {
        snakeMeshes.forEach { it.dispose() }
        pelletMesh.dispose()
        borderMesh.dispose()
        gridMesh.dispose()
        shader.dispose()
        batch.dispose()
        font.dispose()
    }

    companion object {
        // HUD margin inside the safe area, from its top/left edges, in pixels.
        private const val HUD_MARGIN = 24f
        private const val TRAIL_SPACING = 14f
        private const val MAX_TRAIL_POINTS = 768
        private const val SMOOTH_SUBDIVISIONS = 2
        // Exact maximum smoothed centreline size, from TubeGeometry's
        // formula: (768 - 1) * 2 + 1 = 1,535 points. Snake meshes and
        // scratch buffers are sized to this — never upload more.
        private const val MAX_SMOOTH_POINTS =
            (MAX_TRAIL_POINTS - 1) * SMOOTH_SUBDIVISIONS + 1
        private const val MAX_BODY_UNITS = 9000f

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
