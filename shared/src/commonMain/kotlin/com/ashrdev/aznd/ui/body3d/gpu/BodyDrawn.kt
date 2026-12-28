package com.ashrdev.aznd.ui.body3d.gpu

import com.ashrdev.aznd.ui.body3d.BodyBlocks
import com.ashrdev.aznd.ui.body3d.RenderStyle
import com.ashrdev.aznd.ui.body3d.SkinAsset
import io.github.erkko68.filament.Box
import io.github.erkko68.filament.Engine
import io.github.erkko68.filament.Entity
import io.github.erkko68.filament.IndexBuffer
import io.github.erkko68.filament.MaterialInstance
import io.github.erkko68.filament.RenderableManager
import io.github.erkko68.filament.Scene
import io.github.erkko68.filament.VertexBuffer
import io.github.erkko68.filament.toBytes

/** The buffers of [BodyBlocks], in Filament world space: four corners for every side, each with what the skin has at the vertex the cube goes by. */
internal class BlocksGpuFrame(val count: Int, val positions: ByteArray, val tangents: ByteArray, val cover: ByteArray, val place: ByteArray, val tint: ByteArray, val extra: ByteArray, val index: ByteArray) {
    companion object {
        /** Safe off the main thread. */
        fun build(blocks: BodyBlocks, asset: SkinAsset, frame: SkinGpuFrame, still: SkinStill, beard: FloatArray): BlocksGpuFrame {
            val n = blocks.count
            val pos = FloatArray(n * 12)
            val quats = ShortArray(n * 16)
            val cover = FloatArray(n * 32)
            val place = ByteArray(n * 64)
            val tint = ByteArray(n * 16)
            val more = FloatArray(n * 16)
            val index = IntArray(n * 6)
            val mesh = frame.mesh
            val up = frame.figure.normals
            for (s in 0 until n) {
                val v = blocks.source[s]
                val d = blocks.facing[s].toInt()
                val way = if (d % 2 == 0) 1f else -1f
                val hair = blocks.kind[s] == BodyBlocks.HAIR
                for (k in 0..3) {
                    val c = s * 4 + k
                    toWorld(pos, c * 3, blocks.corners[c * 3], blocks.corners[c * 3 + 1], blocks.corners[c * 3 + 2])
                    // the axes of the model are x to the right, y to the back and z up
                    tangentFrame(quats, c, if (d / 2 == 0) way else 0f, if (d / 2 == 2) way else 0f, if (d / 2 == 1) -way else 0f)
                    cover[c * 8] = mesh.edge[v]
                    cover[c * 8 + 1] = if (!hair && mesh.isCloth(v)) 1f else 0f
                    cover[c * 8 + 2] = if (hair) 2f else if (v < asset.count && asset.eye[v]) 1f else 0f
                    cover[c * 8 + 4] = if (k == 1 || k == 2) 1f else 0f
                    cover[c * 8 + 5] = if (k >= 2) 1f else 0f
                    cover[c * 8 + 6] = blocks.open[c]
                    cover[c * 8 + 7] = blocks.number[s]
                    still.place.copyInto(place, c * 16, v * 16, v * 16 + 16)
                    still.tint.copyInto(tint, c * 4, v * 4, v * 4 + 4)
                    more[c * 4] = beard[v]
                    toWorld(more, c * 4 + 1, up[v * 3], up[v * 3 + 1], up[v * 3 + 2])
                }
                // cut along the darker of the two diagonals, or the shade in a corner would lie askew
                val turned = blocks.open[s * 4] + blocks.open[s * 4 + 2] < blocks.open[s * 4 + 1] + blocks.open[s * 4 + 3]
                val order = if (turned) TURNED else STRAIGHT
                for (k in 0..5) index[s * 6 + k] = s * 4 + order[k]
            }
            return BlocksGpuFrame(n * 4, pos.toBytes(), quats.toBytes(), cover.toBytes(), place, tint, more.toBytes(), index.toBytes())
        }

        private val STRAIGHT = intArrayOf(0, 1, 2, 0, 2, 3)
        private val TURNED = intArrayOf(1, 2, 3, 1, 3, 0)
    }
}

/** What a look draws besides or instead of the skin itself: its cubes or its outline. Main thread only. */
internal class BodyDrawn(private val engine: Engine, private val scene: Scene, val key: Any) {
    private val entities = ArrayList<Entity>()
    private var vertices: VertexBuffer? = null
    private var index: IndexBuffer? = null

    fun outline(buffer: VertexBuffer, of: IndexBuffer, count: Int, look: MaterialInstance, box: Box) = add(buffer, of, count, look, box)

    fun cubes(f: BlocksGpuFrame, look: MaterialInstance, box: Box) {
        val b = VertexBuffer.Builder().bufferCount(6).vertexCount(f.count)
            .attribute(VertexBuffer.VertexAttribute.POSITION, 0, VertexBuffer.AttributeType.FLOAT3, 0, 12)
            .attribute(VertexBuffer.VertexAttribute.TANGENTS, 1, VertexBuffer.AttributeType.SHORT4, 0, 8)
            .normalized(VertexBuffer.VertexAttribute.TANGENTS)
            .attribute(VertexBuffer.VertexAttribute.CUSTOM0, 2, VertexBuffer.AttributeType.FLOAT4, 0, 32)
            .attribute(VertexBuffer.VertexAttribute.UV0, 2, VertexBuffer.AttributeType.FLOAT2, 16, 32)
            .attribute(VertexBuffer.VertexAttribute.UV1, 2, VertexBuffer.AttributeType.FLOAT2, 24, 32)
            .attribute(VertexBuffer.VertexAttribute.CUSTOM1, 3, VertexBuffer.AttributeType.FLOAT4, 0, 16)
            .attribute(VertexBuffer.VertexAttribute.CUSTOM2, 4, VertexBuffer.AttributeType.UBYTE4, 0, 4)
            .normalized(VertexBuffer.VertexAttribute.CUSTOM2)
            .attribute(VertexBuffer.VertexAttribute.CUSTOM3, 5, VertexBuffer.AttributeType.FLOAT4, 0, 16)
            .build(engine)
        b.setBufferAt(engine, 0, f.positions)
        b.setBufferAt(engine, 1, f.tangents)
        b.setBufferAt(engine, 2, f.cover)
        b.setBufferAt(engine, 3, f.place)
        b.setBufferAt(engine, 4, f.tint)
        b.setBufferAt(engine, 5, f.extra)
        vertices = b
        val own = IndexBuffer.Builder().indexCount(f.count / 4 * 6).bufferType(IndexBuffer.IndexType.UINT).build(engine)
        own.setBuffer(engine, f.index)
        index = own
        add(b, own, f.count / 4 * 6, look, box)
    }

    private fun add(buffer: VertexBuffer, triangles: IndexBuffer, count: Int, look: MaterialInstance, box: Box) {
        val entity = engine.entityManager.create()
        RenderableManager.Builder(1)
            .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, buffer, triangles, 0, count)
            .material(0, look)
            .boundingBox(box)
            .castShadows(false).receiveShadows(false).culling(true)
            .build(engine, entity)
        scene.addEntity(entity)
        entities += entity
    }

    /** Moves the box round what is drawn along with it. */
    fun fit(box: Box) = engine.renderableManager.let { m -> for (e in entities) m.setAxisAlignedBoundingBox(m.getInstance(e), box) }

    fun dispose() {
        for (e in entities) {
            scene.remove(e)
            engine.destroy(e)
            engine.entityManager.destroy(e)
        }
        entities.clear()
        index?.let(engine::destroy)
        vertices?.let(engine::destroy)
        index = null
        vertices = null
    }

    companion object {
        /** What the material calls a look. */
        fun mode(style: RenderStyle): Float = when (style) {
            RenderStyle.VOXEL -> 1f
            RenderStyle.ANIME -> 2f
            else -> 0f
        }
    }
}
