package com.ashrdev.aznd.ui.body3d.gpu

import com.ashrdev.aznd.ui.body3d.HairLocks
import com.ashrdev.aznd.ui.body3d.RenderStyle
import com.ashrdev.aznd.ui.body3d.SkinChoice
import io.github.erkko68.filament.Box
import io.github.erkko68.filament.Engine
import io.github.erkko68.filament.Entity
import io.github.erkko68.filament.IndexBuffer
import io.github.erkko68.filament.Material
import io.github.erkko68.filament.RenderableManager
import io.github.erkko68.filament.Scene
import io.github.erkko68.filament.VertexBuffer
import io.github.erkko68.filament.toBytes

/** The buffers of [HairLocks], in Filament world space. */
internal class HairGpuFrame(val count: Int, val corners: Int, val positions: ByteArray, val tangents: ByteArray, val ways: ByteArray, val spots: ByteArray, val index: ByteArray, val box: FloatArray, private val locks: HairLocks? = null) {
    /** The same hair on the pose of [on]; that [onHead] goes with it as one piece. */
    fun posed(on: SkinGpuFrame, onHead: Boolean): HairGpuFrame = if (on.bones == null || locks == null) this else build(PosedFigures.hair(locks, on, onHead))

    companion object {
        /** Safe off the main thread. */
        fun build(h: HairLocks): HairGpuFrame {
            val n = h.count
            val pos = FloatArray(n * 3)
            val quats = ShortArray(n * 4)
            val ways = FloatArray(n * 4)
            val spots = FloatArray(n * 4)
            val low = FloatArray(3) { Float.MAX_VALUE }
            val high = FloatArray(3) { -Float.MAX_VALUE }
            for (v in 0 until n) {
                toWorld(pos, v * 3, h.positions[v * 3], h.positions[v * 3 + 1], h.positions[v * 3 + 2])
                tangentFrame(quats, v, h.normals[v * 3], h.normals[v * 3 + 2], -h.normals[v * 3 + 1])
                ways[v * 4] = h.along[v * 4]
                ways[v * 4 + 1] = h.along[v * 4 + 2]
                ways[v * 4 + 2] = -h.along[v * 4 + 1]
                ways[v * 4 + 3] = h.along[v * 4 + 3]
                for (k in 0..1) {
                    spots[v * 4 + k] = h.across[v * 2 + k]
                    spots[v * 4 + 2 + k] = h.depth[v * 2 + k]
                }
                for (k in 0..2) {
                    low[k] = minOf(low[k], pos[v * 3 + k])
                    high[k] = maxOf(high[k], pos[v * 3 + k])
                }
            }
            val box = FloatArray(6) { if (it < 3) (low[it] + high[it]) / 2f else (high[it - 3] - low[it - 3]) / 2f + 0.01f }
            return HairGpuFrame(n, h.triangles.size, pos.toBytes(), quats.toBytes(), ways.toBytes(), spots.toBytes(), h.triangles.toBytes(), box, h)
        }
    }
}

/** The locks of hair and beard as a renderable of their own. Main thread only. */
internal class BodyHair(private val engine: Engine, private val scene: Scene, material: Material, frame: HairGpuFrame, private val fuzz: Boolean = false) {
    var frame = frame
        private set
    private val entity: Entity = engine.entityManager.create()
    private val look = material.createInstance("hair")
    private val vertices: VertexBuffer = VertexBuffer.Builder().bufferCount(4).vertexCount(frame.count)
        .attribute(VertexBuffer.VertexAttribute.POSITION, 0, VertexBuffer.AttributeType.FLOAT3, 0, 12)
        .attribute(VertexBuffer.VertexAttribute.TANGENTS, 1, VertexBuffer.AttributeType.SHORT4, 0, 8)
        .normalized(VertexBuffer.VertexAttribute.TANGENTS)
        .attribute(VertexBuffer.VertexAttribute.CUSTOM0, 2, VertexBuffer.AttributeType.FLOAT4, 0, 16)
        .attribute(VertexBuffer.VertexAttribute.CUSTOM1, 3, VertexBuffer.AttributeType.FLOAT4, 0, 16)
        .build(engine)
    private val index: IndexBuffer = IndexBuffer.Builder().indexCount(frame.corners).bufferType(IndexBuffer.IndexType.UINT).build(engine)

    init {
        vertices.setBufferAt(engine, 0, frame.positions)
        vertices.setBufferAt(engine, 1, frame.tangents)
        vertices.setBufferAt(engine, 2, frame.ways)
        vertices.setBufferAt(engine, 3, frame.spots)
        index.setBuffer(engine, frame.index)
        val b = frame.box
        RenderableManager.Builder(1)
            .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, vertices, index, 0, frame.corners)
            .material(0, look)
            .boundingBox(Box(floatArrayOf(b[0], b[1], b[2]), floatArrayOf(b[3], b[4], b[5])))
            .castShadows(false).receiveShadows(false).culling(true)
            .build(engine, entity)
        scene.addEntity(entity)
    }

    /** The same hair somewhere else. Returns false when it is other hair. */
    fun move(to: HairGpuFrame): Boolean {
        if (to === frame) return true
        if (to.index !== frame.index) return false
        frame = to
        vertices.setBufferAt(engine, 0, to.positions)
        vertices.setBufferAt(engine, 1, to.tangents)
        vertices.setBufferAt(engine, 2, to.ways)
        return true
    }

    fun dress(c: SkinChoice) {
        look.setParameter("hairColor", c.hairColour.rgb[0], c.hairColour.rgb[1], c.hairColour.rgb[2])
        look.setParameter("art", c.render.art)
        look.setParameter("fuzz", if (fuzz) 1f else 0f)
        look.setParameter("plain", if (!c.render.plain) 0f else if (c.render == RenderStyle.ANIME) 2f else 1f)
    }

    fun dispose() {
        scene.remove(entity)
        engine.destroy(entity)
        engine.entityManager.destroy(entity)
        engine.destroy(look)
        engine.destroy(vertices)
        engine.destroy(index)
    }
}
