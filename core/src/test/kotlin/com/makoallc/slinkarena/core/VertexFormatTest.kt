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
        // snake strip MAX_TRAIL_POINTS(768)*2, pellets STEADY_PELLET_COUNT*4.
        for (maxVertices in listOf(161, 1024, 768 * 2, GameConfig.STEADY_PELLET_COUNT * 4)) {
            assertTrue(
                "capacity ${VertexFormat.bufferCapacityBytes(maxVertices)} < " +
                    "data ${VertexFormat.dataBytes(maxVertices)} for $maxVertices verts",
                VertexFormat.bufferCapacityBytes(maxVertices) >=
                    VertexFormat.dataBytes(maxVertices)
            )
        }
        // The exact beta.1 crash numbers, for the pellet mesh: the data
        // tried to set a limit of 168,000 bytes on a 126,000-byte buffer.
        // With a correct format the capacity is exactly the data size.
        assertEquals(168_000, VertexFormat.dataBytes(GameConfig.STEADY_PELLET_COUNT * 4))
        assertEquals(168_000, VertexFormat.bufferCapacityBytes(GameConfig.STEADY_PELLET_COUNT * 4))
    }
}
