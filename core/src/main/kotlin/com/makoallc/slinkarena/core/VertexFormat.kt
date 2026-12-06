package com.makoallc.slinkarena.core

import com.badlogic.gdx.graphics.VertexAttribute
import com.badlogic.gdx.graphics.VertexAttributes

/**
 * The one vertex format used by every mesh in the game: 2D position +
 * packed colour, fed to libGDX meshes as a float array (3 floats per
 * vertex: x, y, colour-bits-as-float).
 *
 * Lives in core so PR CI can test the format's byte size on the JVM:
 * libGDX sizes a mesh's GL buffer from this format (see VertexFormatTest),
 * so a wrong byte size here undersizes the buffer and crashes
 * Mesh.setVertices on the phone.
 */
object VertexFormat {
    const val FLOATS_PER_VERTEX: Int = 3

    /** Fresh attribute array per call (VertexAttributes mutates offsets). */
    fun newAttributes(): Array<VertexAttribute> = arrayOf(
        VertexAttribute(VertexAttributes.Usage.Position, 2, "a_position"),
        // ColorPacked MUST declare 4 components: libGDX gives ColorPacked
        // the GL_UNSIGNED_BYTE type and sizes it as numComponents BYTES
        // (VertexAttribute.getSizeInBytes), while the colour occupies a
        // full 4-byte float in the vertex data. Declaring 1 made libGDX
        // compute a 9-byte vertex instead of 12, undersizing every mesh
        // buffer by 25% — the beta.1 spike crash (limit 168000 > capacity
        // 126000 in the pellet mesh). libGDX's own ColorPacked() factory
        // declares 4, for this reason.
        VertexAttribute(VertexAttributes.Usage.ColorPacked, 4, "a_color")
    )

    /** Bytes per vertex as computed by libGDX for [newAttributes]. */
    fun vertexSizeBytes(): Int = VertexAttributes(*newAttributes()).vertexSize

    /** Bytes of GL buffer a mesh with [maxVertices] vertices gets. */
    fun bufferCapacityBytes(maxVertices: Int): Int = vertexSizeBytes() * maxVertices

    /** Bytes the float-array data for [maxVertices] vertices occupies. */
    fun dataBytes(maxVertices: Int): Int = maxVertices * FLOATS_PER_VERTEX * 4
}
