package com.makoallc.slinkarena.core

import com.badlogic.gdx.graphics.VertexAttributes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression test for the v0.1.0-beta.1 spike crash on Brandon's phone:
 * IllegalArgumentException "newLimit > capacity: (168000 > 126000)" at
 * BufferUtils.copy -> Mesh.setVertices -> SpikeGame.buildPelletMesh.
 *
 * Why these numbers: libGDX's VertexBufferObject allocates its buffer as
 * attributes.vertexSize * maxVertices, while Mesh.setVertices copies the
 * float array in at 4 bytes per float (BufferUtils.copy sets the buffer
 * limit to numFloats * 4). The vertex format's computed vertexSize must
 * therefore be exactly 3 floats = 12 bytes, or the buffer is undersized
 * and setVertices throws exactly that exception.
 */
class VertexFormatTest {

    @Test
    fun vertexSizeIsThreeFloats() {
        assertEquals(12, VertexFormat.vertexSizeBytes())
        val attrs = VertexAttributes(*VertexFormat.newAttributes())
        assertEquals(
            8,
            attrs.findByUsage(VertexAttributes.Usage.Position).getSizeInBytes()
        )
        assertEquals(
            4,
            attrs.findByUsage(VertexAttributes.Usage.ColorPacked).getSizeInBytes()
        )
    }

    @Test
    fun bufferCapacityCoversFloatDataForEverySpikeMesh() {
        // maxVertices of every mesh in SpikeGame: border 160+1, grid 1024,
        // snake strip MAX_SMOOTH_POINTS(1535)*2, pellets
        // STEADY_PELLET_COUNT*4 — plus PlayGame's pellet mesh at
        // STEADY_PELLET_COUNT*8 (two quads per pellet).
        for (maxVertices in listOf(
            161, 1024, 1535 * 2,
            GameConfig.STEADY_PELLET_COUNT * 4, GameConfig.STEADY_PELLET_COUNT * 8
        )) {
            assertTrue(
                "capacity ${VertexFormat.bufferCapacityBytes(maxVertices)} < " +
                    "data ${VertexFormat.dataBytes(maxVertices)} for $maxVertices verts",
                VertexFormat.bufferCapacityBytes(maxVertices) >=
                    VertexFormat.dataBytes(maxVertices)
            )
        }
        // The beta.1 crash numbers, for the spike's pellet mesh: at the
        // then-current 3,500-pellet field the data tried to set a limit
        // of 168,000 bytes on a 126,000-byte buffer. The field is 5,000
        // since the round-2 calibration, so the mesh now carries
        // 240,000 bytes — and with a correct format the capacity is
        // exactly the data size.
        assertEquals(240_000, VertexFormat.dataBytes(GameConfig.STEADY_PELLET_COUNT * 4))
        assertEquals(240_000, VertexFormat.bufferCapacityBytes(GameConfig.STEADY_PELLET_COUNT * 4))
    }

    @Test
    fun bufferCapacityCoversSmoothedSnakeMeshAtMaximum() {
        // Beta.3 guardrail: Catmull-Rom smoothing multiplies the snake
        // strip's vertex count. SpikeGame caps trail points at
        // MAX_TRAIL_POINTS (768), smooths at SMOOTH_SUBDIVISIONS (2), and
        // sizes each snake mesh for the resulting maximum centreline —
        // TubeGeometry.smoothedPointCount(768, 2) = 1,535 points = 3,070
        // vertices. The mesh capacity at that size must cover the float
        // data actually uploaded, or Mesh.setVertices throws the beta.1
        // crash again on the smoothed pipeline.
        val maxSmoothedPoints = TubeGeometry.smoothedPointCount(768, 2)
        assertEquals(1535, maxSmoothedPoints)
        val maxVertices = maxSmoothedPoints * 2
        assertTrue(
            "capacity ${VertexFormat.bufferCapacityBytes(maxVertices)} < " +
                "data ${VertexFormat.dataBytes(maxVertices)}",
            VertexFormat.bufferCapacityBytes(maxVertices) >=
                VertexFormat.dataBytes(maxVertices)
        )
        assertEquals(
            VertexFormat.dataBytes(maxVertices),
            VertexFormat.bufferCapacityBytes(maxVertices)
        )
        // The smoothing itself must never emit more than the mesh holds:
        // a maximum-size jagged trail smoothed with the spike's cap stays
        // within the point budget.
        val maxTrail = (0 until 768).map { Pt(it * 14f, (it % 5) * 3f) }
        val smoothed = TubeGeometry.smoothPoints(maxTrail, 2, maxSmoothedPoints)
        assertTrue(
            "smoothed ${smoothed.size} > $maxSmoothedPoints",
            smoothed.size <= maxSmoothedPoints
        )
    }
}
