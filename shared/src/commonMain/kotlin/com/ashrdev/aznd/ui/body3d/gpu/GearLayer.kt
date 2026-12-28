package com.ashrdev.aznd.ui.body3d.gpu

import com.ashrdev.aznd.ui.body3d.GearMesh
import io.github.erkko68.filament.Box
import io.github.erkko68.filament.Engine
import io.github.erkko68.filament.Entity
import io.github.erkko68.filament.IndexBuffer
import io.github.erkko68.filament.MaterialInstance
import io.github.erkko68.filament.RenderableManager
import io.github.erkko68.filament.Scene
import io.github.erkko68.filament.VertexBuffer
import io.github.erkko68.filament.toBytes

/** What the body holds, lies on or hangs from. Main thread only. */
internal class GearLayer(private val bytes: BodyMaterialBytes) : BodyStageLayer {
    private var engine: Engine? = null
    private var scene: Scene? = null
    private var mesh: GearMesh? = null
    private var applied: GearMesh? = null
    private var entity: Entity = 0
    private var vertices: VertexBuffer? = null
    private var index: IndexBuffer? = null
    private var look: MaterialInstance? = null

    override fun attach(engine: Engine, scene: Scene) {
        this.engine = engine
        this.scene = scene
        sync()
    }

    /** What to show, null for nothing. Returns whether that is something else than before. */
    fun set(mesh: GearMesh?): Boolean {
        if (mesh === this.mesh) return false
        this.mesh = mesh
        sync()
        return true
    }

    private fun sync() {
        val e = engine ?: return
        val s = scene ?: return
        val m = mesh
        if (m === applied) return
        val material = BodyGpuEngine.materials(e, bytes).gear
        if (m == null || material == null) return clear(e, s)
        val n = m.positions.size / 3
        // while it only moves the buffers are the same
        if (applied == null || applied?.positions?.size != m.positions.size) {
            clear(e, s)
            vertices = VertexBuffer.Builder().bufferCount(3).vertexCount(n)
                .attribute(VertexBuffer.VertexAttribute.POSITION, 0, VertexBuffer.AttributeType.FLOAT3, 0, 12)
                .attribute(VertexBuffer.VertexAttribute.CUSTOM0, 1, VertexBuffer.AttributeType.FLOAT4, 0, 16)
                .attribute(VertexBuffer.VertexAttribute.COLOR, 2, VertexBuffer.AttributeType.UBYTE4, 0, 4)
                .normalized(VertexBuffer.VertexAttribute.COLOR)
                .build(e)
            index = IndexBuffer.Builder().indexCount(m.triangles.size).bufferType(IndexBuffer.IndexType.UINT).build(e).also { it.setBuffer(e, m.triangles.toBytes()) }
        }
        val at = FloatArray(n * 3)
        val up = FloatArray(n * 4)
        for (v in 0 until n) {
            toWorld(at, v * 3, m.positions[v * 3], m.positions[v * 3 + 1], m.positions[v * 3 + 2])
            toWorld(up, v * 4, m.normals[v * 3], m.normals[v * 3 + 1], m.normals[v * 3 + 2])
        }
        val b = checkNotNull(vertices)
        b.setBufferAt(e, 0, at.toBytes())
        b.setBufferAt(e, 1, up.toBytes())
        b.setBufferAt(e, 2, m.colours)
        val c = m.box
        val box = Box(floatArrayOf(c[0], c[2], -c[1]), floatArrayOf(c[3], c[5], c[4]))
        if (entity == 0) {
            entity = e.entityManager.create()
            RenderableManager.Builder(1)
                .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, b, checkNotNull(index), 0, m.triangles.size)
                .material(0, look ?: material.createInstance("gear").also { look = it })
                .boundingBox(box)
                .castShadows(false).receiveShadows(false).culling(true)
                .build(e, entity)
            s.addEntity(entity)
        } else e.renderableManager.let { it.setAxisAlignedBoundingBox(it.getInstance(entity), box) }
        applied = m
    }

    private fun clear(e: Engine, s: Scene) {
        if (entity != 0) {
            s.remove(entity)
            e.destroy(entity)
            e.entityManager.destroy(entity)
            entity = 0
        }
        index?.let(e::destroy)
        vertices?.let(e::destroy)
        index = null
        vertices = null
        applied = null
    }

    override fun detach() {
        val e = engine ?: return
        scene?.let { clear(e, it) }
        look?.let(e::destroy)
        look = null
        engine = null
        scene = null
    }
}
