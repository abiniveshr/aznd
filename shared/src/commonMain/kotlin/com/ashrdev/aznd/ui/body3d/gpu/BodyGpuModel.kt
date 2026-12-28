package com.ashrdev.aznd.ui.body3d.gpu

import com.ashrdev.aznd.ui.body3d.BodyAsset
import io.github.erkko68.filament.Box
import io.github.erkko68.filament.Engine
import io.github.erkko68.filament.Entity
import io.github.erkko68.filament.EntityInstance
import io.github.erkko68.filament.IndexBuffer
import io.github.erkko68.filament.MaterialInstance
import io.github.erkko68.filament.RenderableManager
import io.github.erkko68.filament.Scene
import io.github.erkko68.filament.Texture
import io.github.erkko68.filament.TextureSampler
import io.github.erkko68.filament.VertexBuffer

/**
 * The body as renderables of one [Scene]: one entity per part (so that blended parts sort on their own), all sharing
 * one vertex buffer that follows the body's shape. Parts that are not drawn are taken out of the scene. Main thread only.
 * Other layers (skin, clothes, hair) are separate renderables of the same scene with their own materials.
 */
internal class BodyGpuModel(
    private val engine: Engine,
    private var scene: Scene,
    private val materials: BodyMaterials,
    asset: BodyAsset,
    private val normalMap: Texture?,
    private val blank: Texture,
    private val bundles: Texture,
    frame: BodyGpuFrame
) {
    val asset = asset

    /** The figure its vertices have now. */
    var frame = frame
        private set
    private val geo = asset.gpuGeometry
    private val parts = asset.parts
    private val rm = engine.renderableManager
    private val vb: VertexBuffer
    private val ib: IndexBuffer
    private var lineIb: IndexBuffer? = null
    private val sampler = TextureSampler(TextureSampler.MinFilter.LINEAR_MIPMAP_LINEAR, TextureSampler.MagFilter.LINEAR)
        .also { it.anisotropy = 8f }
    private val bundleSampler = TextureSampler(TextureSampler.MinFilter.LINEAR_MIPMAP_LINEAR, TextureSampler.MagFilter.LINEAR, TextureSampler.WrapMode.REPEAT)
        .also { it.anisotropy = 4f }

    private val surface = IntArray(parts.size)
    private val surfaceRi = IntArray(parts.size)
    private val surfaceKind = IntArray(parts.size) { Fill.NONE }
    private val surfaceIn = BooleanArray(parts.size)
    private val surfaceMi = arrayOfNulls<MaterialInstance>(parts.size * KINDS)

    private val lines = IntArray(parts.size)
    private val linesRi = IntArray(parts.size)
    private val linesIn = BooleanArray(parts.size)
    private val lineMi = arrayOfNulls<MaterialInstance>(parts.size)

    private var disposed = false

    /** Whether its vertices have the normals of the plain look. */
    private var plain = false

    val hasNormalMap: Boolean get() = normalMap != null

    init {
        val n = asset.vertexCount
        vb = VertexBuffer.Builder().bufferCount(7).vertexCount(n)
            .attribute(VertexBuffer.VertexAttribute.POSITION, 0, VertexBuffer.AttributeType.FLOAT3, 0, 12)
            .attribute(VertexBuffer.VertexAttribute.TANGENTS, 1, VertexBuffer.AttributeType.SHORT4, 0, 8)
            .normalized(VertexBuffer.VertexAttribute.TANGENTS)
            .attribute(VertexBuffer.VertexAttribute.UV0, 2, VertexBuffer.AttributeType.FLOAT2, 0, 8)
            .attribute(VertexBuffer.VertexAttribute.CUSTOM0, 3, VertexBuffer.AttributeType.FLOAT4, 0, 16)
            .attribute(VertexBuffer.VertexAttribute.CUSTOM1, 4, VertexBuffer.AttributeType.FLOAT4, 0, 16)
            .attribute(VertexBuffer.VertexAttribute.CUSTOM2, 5, VertexBuffer.AttributeType.FLOAT3, 0, 12)
            .attribute(VertexBuffer.VertexAttribute.CUSTOM3, 6, VertexBuffer.AttributeType.FLOAT, 0, 4)
            .build(engine)
        vb.setBufferAt(engine, 0, frame.positionBytes)
        vb.setBufferAt(engine, 1, frame.tangentBytes)
        vb.setBufferAt(engine, 6, frame.tendonBytes)
        vb.setBufferAt(engine, 2, geo.uvBytes)
        vb.setBufferAt(engine, 3, geo.fibreBytes)
        vb.setBufferAt(engine, 4, geo.restNormalBytes)
        vb.setBufferAt(engine, 5, geo.strandBytes)
        ib = IndexBuffer.Builder().indexCount(asset.indices.size).bufferType(IndexBuffer.IndexType.UINT).build(engine)
        ib.setBuffer(engine, geo.triangleBytes)
        for ((i, part) in parts.withIndex()) {
            val e = engine.entityManager.create()
            RenderableManager.Builder(1)
                .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, vb, ib, part.triStart * 3, part.triCount * 3)
                .material(0, material(i, Fill.LIT))
                .boundingBox(box(frame.boxes, i))
                .castShadows(false).receiveShadows(false).culling(true)
                .build(engine, e)
            surface[i] = e
            surfaceRi[i] = rm.getInstance(e)
            surfaceKind[i] = Fill.LIT
        }
    }

    private fun box(boxes: FloatArray, i: Int) = Box(
        floatArrayOf(boxes[i * 6], boxes[i * 6 + 1], boxes[i * 6 + 2]),
        floatArrayOf(boxes[i * 6 + 3], boxes[i * 6 + 4], boxes[i * 6 + 5])
    )

    private fun material(part: Int, kind: Int): MaterialInstance {
        val slot = part * KINDS + kind
        surfaceMi[slot]?.let { return it }
        val mat = when (kind) {
            Fill.FADE -> materials.fade
            Fill.FIBRE -> materials.fibre
            Fill.DEPTH -> materials.depth
            else -> materials.lit
        }
        val mi = mat.createInstance("${parts[part].name}.$kind")
        if (kind == Fill.LIT || kind == Fill.FADE) {
            mi.setParameter("nm", normalMap ?: blank, sampler)
            mi.setParameter("bundles", bundles, bundleSampler)
            mi.setParameter("roughness", ROUGHNESS)
        }
        surfaceMi[slot] = mi
        return mi
    }

    /** Moves the vertices to the new shape. */
    fun update(frame: BodyGpuFrame) {
        if (frame === this.frame) return
        this.frame = frame
        vb.setBufferAt(engine, 0, frame.positionBytes)
        vb.setBufferAt(engine, 1, if (plain) frame.plainTangentBytes else frame.tangentBytes)
        vb.setBufferAt(engine, 6, frame.tendonBytes)
        for (i in parts.indices) {
            val b = box(frame.boxes, i)
            rm.setAxisAlignedBoundingBox(surfaceRi[i], b)
            if (lines[i] != 0) rm.setAxisAlignedBoundingBox(linesRi[i], b)
        }
    }

    /** Takes the body out of its scene but keeps it on the GPU, for [moveTo]. */
    fun park() {
        for (i in parts.indices) {
            setSurfaceVisible(i, false)
            if (lines[i] != 0) setLinesVisible(i, false)
        }
    }

    /** Puts a parked body into [scene]; [apply] then shows its parts. */
    fun moveTo(scene: Scene) {
        this.scene = scene
    }

    /** Sets what every part looks like. [maps] turns the normal map on where the asset has one. */
    fun apply(style: GpuStyle, maps: Boolean) {
        if (plain != style.plain) {
            plain = style.plain
            vb.setBufferAt(engine, 1, if (plain) frame.plainTangentBytes else frame.tangentBytes)
        }
        val fibred = if (plain) 0f else 1f
        val useNm = if (maps && normalMap != null && asset.uv != null) 1f else 0f
        for (i in parts.indices) {
            val kind = style.fill[i]
            if (kind == Fill.NONE) {
                setSurfaceVisible(i, false)
            } else {
                val mi = material(i, kind)
                if (surfaceKind[i] != kind) {
                    rm.setMaterialInstanceAt(surfaceRi[i], 0, mi)
                    surfaceKind[i] = kind
                }
                when (kind) {
                    Fill.LIT -> {
                        mi.setParameter("baseColor", style.base[i * 3], style.base[i * 3 + 1], style.base[i * 3 + 2])
                        mi.setParameter("useNm", useNm)
                        mi.setParameter("fibred", fibred)
                    }
                    Fill.FADE -> {
                        mi.setParameter("baseColor", style.base[i * 3], style.base[i * 3 + 1], style.base[i * 3 + 2])
                        mi.setParameter("alpha", style.alpha[i])
                        mi.setParameter("useNm", useNm)
                        mi.setParameter("fibred", fibred)
                        mi.setParameter("holo", style.holo[i])
                        mi.setParameter("rimColor", style.rim[i * 3], style.rim[i * 3 + 1], style.rim[i * 3 + 2])
                    }
                    Fill.FIBRE -> {
                        mi.setParameter("baseColor", style.base[i * 3], style.base[i * 3 + 1], style.base[i * 3 + 2])
                        mi.setParameter("stripeColor", style.stripe[i * 3], style.stripe[i * 3 + 1], style.stripe[i * 3 + 2])
                        mi.setParameter("stripes", geo.stripes[i].toFloat())
                        mi.setParameter("ribbon", if (geo.ribbon[i]) 1f else 0f)
                        mi.setParameter("strength", style.strength[i])
                    }
                }
                setSurfaceVisible(i, true)
            }
            if (style.line[i]) {
                val mi = lineInstance(i)
                mi.setParameter("color", style.lineColor[i * 3], style.lineColor[i * 3 + 1], style.lineColor[i * 3 + 2])
                mi.setParameter("alpha", style.lineAlpha[i])
                setLinesVisible(i, true)
            } else if (lines[i] != 0) {
                setLinesVisible(i, false)
            }
        }
    }

    private fun lineInstance(part: Int): MaterialInstance {
        lineMi[part]?.let { return it }
        val mi = materials.line.createInstance("${parts[part].name}.line")
        mi.setParameter("bias", LINE_BIAS)
        lineMi[part] = mi
        val from = geo.lines.start[part]
        val count = geo.lines.start[part + 1] - from
        var buffer = lineIb
        if (buffer == null) {
            buffer = IndexBuffer.Builder().indexCount(geo.lines.bytes.size / 4).bufferType(IndexBuffer.IndexType.UINT).build(engine)
            buffer.setBuffer(engine, geo.lines.bytes)
            lineIb = buffer
        }
        val e = engine.entityManager.create()
        val builder = RenderableManager.Builder(1)
            .material(0, mi)
            .boundingBox(Box(floatArrayOf(0f, 0.9f, 0f), floatArrayOf(1.2f, 1.0f, 0.5f)))
            .castShadows(false).receiveShadows(false).culling(false)
        builder.geometry(0, RenderableManager.PrimitiveType.LINES, vb, buffer, from, count)
        builder.build(engine, e)
        lines[part] = e
        linesRi[part] = rm.getInstance(e)
        return mi
    }

    private fun setSurfaceVisible(i: Int, visible: Boolean) {
        if (surfaceIn[i] == visible) return
        surfaceIn[i] = visible
        if (visible) scene.addEntity(surface[i]) else scene.remove(surface[i])
    }

    private fun setLinesVisible(i: Int, visible: Boolean) {
        if (linesIn[i] == visible) return
        linesIn[i] = visible
        if (visible) scene.addEntity(lines[i]) else scene.remove(lines[i])
    }

    /** Lets the lights of the stage cast shadows from the body and onto it. */
    fun setShadows(enabled: Boolean) {
        for (i in parts.indices) {
            rm.setCastShadows(surfaceRi[i], enabled)
            rm.setReceiveShadows(surfaceRi[i], enabled)
        }
    }

    fun dispose() {
        if (disposed) return
        disposed = true
        for (i in parts.indices) {
            if (surfaceIn[i]) scene.remove(surface[i])
            engine.destroy(surface[i])
            engine.entityManager.destroy(surface[i])
            if (lines[i] != 0) {
                if (linesIn[i]) scene.remove(lines[i])
                engine.destroy(lines[i])
                engine.entityManager.destroy(lines[i])
            }
        }
        surfaceMi.forEach { it?.let(engine::destroy) }
        lineMi.forEach { it?.let(engine::destroy) }
        lineIb?.let { engine.destroy(it) }
        engine.destroy(ib)
        engine.destroy(vb)
    }

    private companion object {
        const val KINDS = 5
        const val ROUGHNESS = 0.62f
        const val LINE_BIAS = 0.004f
    }
}
