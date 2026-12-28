package com.ashrdev.aznd.ui.body3d.gpu

import com.ashrdev.aznd.ui.body3d.FatReport
import com.ashrdev.aznd.ui.body3d.GearMesh
import com.ashrdev.aznd.ui.body3d.PosedBones
import com.ashrdev.aznd.ui.body3d.Finish
import com.ashrdev.aznd.ui.body3d.RenderStyle
import com.ashrdev.aznd.ui.body3d.SkinChoice
import com.ashrdev.aznd.ui.body3d.SkinDefaults
import com.ashrdev.aznd.ui.body3d.SkinTone
import com.ashrdev.aznd.ui.body3d.SkinAsset
import com.ashrdev.aznd.ui.body3d.SkinFigure
import com.ashrdev.aznd.ui.body3d.SkinMesh
import com.ashrdev.aznd.ui.body3d.SkinVeins
import io.github.erkko68.filament.Box
import io.github.erkko68.filament.Engine
import io.github.erkko68.filament.Entity
import io.github.erkko68.filament.IndexBuffer
import io.github.erkko68.filament.MaterialInstance
import io.github.erkko68.filament.RenderableManager
import io.github.erkko68.filament.Scene
import io.github.erkko68.filament.TextureSampler
import io.github.erkko68.filament.VertexBuffer
import io.github.erkko68.filament.toBytes

/** How the layer of fat is drawn. Colours are linear. [alpha] 1 hides what is under it. */
internal data class SkinLook(
    val base: Triple<Float, Float, Float>, val under: Triple<Float, Float, Float>, val cloth: Triple<Float, Float, Float>, val alpha: Float, val lobed: Boolean,
    /** Set when the layer is drawn as skin. */
    val skin: SkinChoice? = null
) {
    val solid: Boolean get() = alpha >= 1f
}

/** The buffers of the outer surface that follow the shape, in Filament world space. */
internal class SkinGpuFrame(val figure: SkinFigure, val height: Float, val positionBytes: ByteArray, val tangentBytes: ByteArray, val coverBytes: ByteArray, val box: FloatArray) {
    val mesh: SkinMesh get() = figure.mesh
    val report: FatReport get() = figure.report

    /** For a figure in a pose: the one it was before, and what its bones do. */
    var still: SkinGpuFrame? = null
    var bones: PosedBones? = null
    var gear: GearMesh? = null

    companion object {
        /** Safe off the main thread. [lines] is what [SkinLines.of] says about the figure. */
        fun build(asset: SkinAsset, figure: SkinFigure, height: Float, lines: FloatArray): SkinGpuFrame {
            val skin = asset.count
            val mesh = figure.mesh
            val n = mesh.count
            val pos = FloatArray(n * 3)
            val quats = ShortArray(n * 4)
            val cover = FloatArray(n * 4)
            val low = floatArrayOf(Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE)
            val high = floatArrayOf(-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE)
            for (v in 0 until n) {
                toWorld(pos, v * 3, figure.positions[v * 3], figure.positions[v * 3 + 1], figure.positions[v * 3 + 2])
                tangentFrame(quats, v, figure.normals[v * 3], figure.normals[v * 3 + 2], -figure.normals[v * 3 + 1])
                if (v >= mesh.outfit.count) continue
                cover[v * 4] = mesh.edge[v]
                cover[v * 4 + 1] = if (v < skin) 0f else 1f
                cover[v * 4 + 2] = if (v < skin && asset.eye[v]) 1f else 0f
                cover[v * 4 + 3] = if (v < skin) figure.thickness[v] else 0.02f
            }
            mesh.fill(cover, 4)
            for (i in pos.indices) {
                low[i % 3] = minOf(low[i % 3], pos[i])
                high[i % 3] = maxOf(high[i % 3], pos[i])
            }
            val box = FloatArray(6) { if (it < 3) (low[it] + high[it]) / 2f else (high[it - 3] - low[it - 3]) / 2f + 0.01f }
            return SkinGpuFrame(figure, height, pos.toBytes(), quats.toBytes(), FloatArray(cover.size * 2) { if (it and 4 == 0) cover[it / 8 * 4 + it % 4] else lines[it / 8 * 4 + it % 4] }.toBytes(), box)
        }
    }
}

/** The buffers of the skin that stay while the shape changes. */
internal class SkinStill(
    val mesh: SkinMesh, private val choice: SkinChoice, val place: ByteArray, val thin: ByteArray, val tint: ByteArray,
    val veins: SkinVeins, val along: ByteArray
) {
    /** Whether the colours of the places and the veins are the same for [other]. */
    fun matches(other: SkinChoice): Boolean = other.veins == choice.veins && other.tone == choice.tone && other.tanLine == choice.tanLine && (other.finish == Finish.STAGE_TAN) == (choice.finish == Finish.STAGE_TAN)
}

/** [frame] as skin: [extra] follows its shape. */
internal class SkinPaint(
    val frame: SkinGpuFrame, val still: SkinStill, val extra: ByteArray, val defaults: SkinDefaults, val hair: HairGpuFrame? = null,
    /** The hair of the body and the cubes, each only when the look has it. */
    val fuzz: HairGpuFrame? = null, val blocks: BlocksGpuFrame? = null
)

/** The layer over the muscles as a renderable of its own. Main thread only. */
internal class BodySkinLayer(private val bytes: BodyMaterialBytes) : BodyStageLayer {
    private var engine: Engine? = null
    private var scene: Scene? = null
    private var vb: VertexBuffer? = null
    private var ib: IndexBuffer? = null
    private var solid: MaterialInstance? = null
    private var clear: MaterialInstance? = null
    private var entity: Entity = 0
    private var shown = false
    private var frame: SkinGpuFrame? = null
    private var applied: SkinGpuFrame? = null
    private var asset: SkinAsset? = null
    private var look: SkinLook? = null
    private var dirty = false
    private var paint: SkinPaint? = null
    private var skin: MaterialInstance? = null

    /** Whether the buffers were made for skin, and what of it is in them. */
    private var skinned = false
    private var painted: SkinPaint? = null

    override fun attach(engine: Engine, scene: Scene) {
        this.engine = engine
        this.scene = scene
        sync()
    }

    /** What to show, nothing while [frame] or [look] is null. Returns whether anything changed. */
    fun set(asset: SkinAsset?, frame: SkinGpuFrame?, look: SkinLook?, paint: SkinPaint? = null): Boolean {
        if (frame === this.frame && look == this.look && paint === this.paint) return false
        val old = this.paint
        // while the body only moves its colours stay
        if (look != this.look || paint?.still !== old?.still || paint?.extra !== old?.extra || paint?.blocks !== old?.blocks || paint?.defaults != old?.defaults) dirty = true
        this.paint = paint
        this.asset = asset
        this.frame = frame
        this.look = look
        sync()
        return true
    }

    private fun sync() {
        val e = engine ?: return
        val s = scene ?: return
        val f = frame
        val l = look
        val a = asset
        if (f == null || l == null || a == null) {
            show(s, false)
            drawn?.dispose()
            drawn = null
            fuzz?.dispose()
            fuzz = null
            hair?.dispose()
            hair = null
            dirty = true
            return
        }
        val p = paint?.takeIf { it.frame === f && l.skin != null && BodyGpuEngine.materials(e, bytes).skin != null }
        // a woman wears more than a man and a large body has more of them: other vertices; skin has more attributes than fat
        if (applied != null && applied?.mesh !== f.mesh || vb != null && skinned != (p != null)) clear(e, s)
        val buffer = vb ?: build(e, a, f.mesh, p != null)
        if (applied !== f) {
            buffer.setBufferAt(e, 0, f.positionBytes)
            buffer.setBufferAt(e, 1, f.tangentBytes)
            if (f.coverBytes !== applied?.coverBytes) buffer.setBufferAt(e, 2, f.coverBytes)
        }
        if (p != null && p !== painted) {
            if (p.still !== painted?.still) {
                buffer.setBufferAt(e, 3, p.still.place)
                buffer.setBufferAt(e, 4, p.still.tint)
                buffer.setBufferAt(e, 6, p.still.thin)
                buffer.setBufferAt(e, 7, p.still.along)
            }
            if (p.extra !== painted?.extra) buffer.setBufferAt(e, 5, p.extra)
            painted = p
        }
        if (entity == 0) {
            entity = e.entityManager.create()
            RenderableManager.Builder(1)
                .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, buffer, checkNotNull(ib), 0, f.mesh.triangles.size)
                .material(0, instance(e, l, p))
                .boundingBox(box(f))
                .castShadows(p != null).receiveShadows(p != null).culling(true)
                .build(e, entity)
            dirty = true
        } else if (applied !== f) {
            e.renderableManager.let { it.setAxisAlignedBoundingBox(it.getInstance(entity), box(f)) }
        }
        applied = f
        if (dirty) {
            val mi = instance(e, l, p)
            mi.setParameter("clothColor", l.cloth.first, l.cloth.second, l.cloth.third)
            if (p != null) {
                if (plain(l)) dressPlain(mi, l.skin!!, p) else dress(e, mi, l.skin!!, p)
            }
            if (p == null) {
                mi.setParameter("baseColor", l.base.first, l.base.second, l.base.third)
                mi.setParameter("underColor", l.under.first, l.under.second, l.under.third)
                mi.setParameter("lobed", if (l.lobed) 1f else 0f)
                mi.setParameter("roughness", ROUGHNESS)
                if (!l.solid) mi.setParameter("alpha", l.alpha)
            }
            e.renderableManager.let { it.setMaterialInstanceAt(it.getInstance(entity), 0, mi) }
            dirty = false
        }
        comb(e, s, p?.hair.takeIf { p?.blocks == null }, l.skin)
        brush(e, s, p?.fuzz, l.skin)
        draw(e, s, f, buffer, l, p)
        show(s, drawn == null || l.skin?.render == RenderStyle.ANIME)
    }

    private var hair: BodyHair? = null
    private var fuzz: BodyHair? = null
    private var drawn: BodyDrawn? = null
    private var toon: MaterialInstance? = null
    private var ink: MaterialInstance? = null

    /** Whether [l] is drawn with flat light, which every device can do. */
    private fun plain(l: SkinLook): Boolean = l.skin?.render?.plain == true && engine?.let { BodyGpuEngine.materials(it, bytes).toon } != null

    /** Puts up what the look needs besides the skin, or takes it away. */
    private fun draw(e: Engine, s: Scene, f: SkinGpuFrame, buffer: VertexBuffer, l: SkinLook, p: SkinPaint?) {
        val style = l.skin?.render?.takeIf { p != null && plain(l) }
        val key: Any? = when (style) {
            RenderStyle.VOXEL -> p?.blocks
            RenderStyle.ANIME -> buffer
            else -> null
        }
        if (drawn?.key === key) {
            drawn?.fit(box(f))
            return
        }
        drawn?.dispose()
        drawn = null
        if (key == null || p == null) return
        val look = instance(e, l, p)
        val made = BodyDrawn(e, s, key)
        when (style) {
            RenderStyle.VOXEL -> made.cubes(checkNotNull(p.blocks), look, box(f))
            else -> BodyGpuEngine.materials(e, bytes).ink?.let { m ->
                val line = ink ?: m.createInstance("ink").also { ink = it }
                line.setParameter("color", 0.020f, 0.010f, 0.012f)
                line.setParameter("wide", INK)
                made.outline(buffer, checkNotNull(ib), f.mesh.triangles.size, line, box(f))
            }
        }
        drawn = made
    }

    private fun brush(e: Engine, s: Scene, strips: HairGpuFrame?, c: SkinChoice?) {
        val material = if (strips != null && c != null) BodyGpuEngine.materials(e, bytes).hair else null
        if (material == null || strips == null || fuzz?.move(strips) != true) {
            fuzz?.dispose()
            fuzz = null
        }
        if (material == null || strips == null || c == null) return
        (fuzz ?: BodyHair(e, s, material, strips, fuzz = true).also { fuzz = it }).dress(c)
    }

    private fun dressPlain(mi: MaterialInstance, c: SkinChoice, p: SkinPaint) {
        fun three(name: String, v: FloatArray) = mi.setParameter(name, v[0], v[1], v[2])
        val woman = p.still.mesh.woman
        mi.setParameter("mode", BodyDrawn.mode(c.render))
        three("skinColor", SkinTone.albedo(c))
        three("areolaColor", SkinTone.region(c.tone, SkinTone.Region.AREOLA))
        mi.setParameter("areola", if (woman) 0f else c.areolaDark.coerceIn(0f, 1f))
        three("lipColor", SkinTone.region(c.tone, SkinTone.Region.LIPS))
        three("iris", c.eyeColour.rgb)
        three("hairColor", c.hairColour.rgb)
        mi.setParameter("hair", if (c.hairLength >= 0.02f) 1f else c.hair.much)
        mi.setParameter("brow", c.brows.coerceIn(0f, 1f) * if (woman) 0.75f else 1f)
        mi.setParameter("browForm", c.look.browArch, c.look.browTilt, c.look.browThickness)
        mi.setParameter("beard", if (woman) 0f else if (c.beardLength >= 0.02f) 1f else c.stubble.coerceIn(0f, 1f) * 0.8f)
        mi.setParameter("beardParts", c.look.beard.moustache, c.look.beard.chin, c.look.beard.cheeks, c.look.beard.sides)
        mi.setParameter("hairline", c.look.hairline)
        val hair = c.bodyHair.on(woman)
        mi.setParameter("fuzz", hair.chest, hair.belly, hair.arms, hair.legs)
    }

    /** Shows the locks of [locks] in the colour of [c], or none. */
    private fun comb(e: Engine, s: Scene, locks: HairGpuFrame?, c: SkinChoice?) {
        val material = if (locks != null && c != null && locks.count > 0) BodyGpuEngine.materials(e, bytes).hair else null
        if (material == null || locks == null || c == null) {
            hair?.dispose()
            hair = null
            return
        }
        if (hair?.move(locks) != true) {
            hair?.dispose()
            hair = BodyHair(e, s, material, locks)
        }
        hair?.dress(c)
    }

    private fun box(f: SkinGpuFrame) = Box(floatArrayOf(f.box[0], f.box[1], f.box[2]), floatArrayOf(f.box[3], f.box[4], f.box[5]))

    private fun dress(e: Engine, mi: MaterialInstance, c: SkinChoice, p: SkinPaint) {
        fun three(name: String, v: FloatArray) = mi.setParameter(name, v[0], v[1], v[2])
        three("skinColor", SkinTone.albedo(c))
        mi.setParameter("roughness", c.finish.roughness)
        mi.setParameter("oil", c.finish.oil)
        mi.setParameter("sweat", c.finish.sweat)
        mi.setParameter("pore", c.pore)
        val bundles = bytes.bundles != null
        // how much shows is a matter of the thickness over each place, not of the whole amount of fat
        mi.setParameter("striation", if (bundles) c.striation ?: 1f else 0f)
        mi.setParameter(
            "fibre", BodyGpuEngine.muscleBundles(e, bytes),
            TextureSampler(TextureSampler.MinFilter.LINEAR_MIPMAP_LINEAR, TextureSampler.MagFilter.LINEAR, TextureSampler.WrapMode.REPEAT)
        )
        mi.setParameter("vascular", c.vascular ?: p.defaults.vascular)
        mi.setParameter("marks", c.marks ?: p.defaults.marks)
        mi.setParameter("freckles", c.freckles)
        mi.setParameter("freckleShoulders", if (c.freckleArea.shoulders) 1f else 0f)
        mi.setParameter("freckleArms", if (c.freckleArea.arms) 1f else 0f)
        mi.setParameter("moles", c.moles.coerceIn(0, 30) / 115f)
        mi.setParameter("areolaRadius", c.areolaSize.coerceIn(8f, 22f) / 2000f)
        // never on a woman, whatever is chosen
        mi.setParameter("areolaStrength", if (p.still.mesh.woman) 0f else c.areolaDark.coerceIn(0f, 1f))
        three("areolaColor", SkinTone.region(c.tone, SkinTone.Region.AREOLA))
        three("lipColor", SkinTone.region(c.tone, SkinTone.Region.LIPS))
        three("iris", c.eyeColour.rgb)
        three("hairColor", c.hairColour.rgb)
        mi.setParameter("hair", if (c.hairLength >= 0.02f) 1.4f + 0.6f * c.hairDensity else c.hair.much)
        mi.setParameter("brow", c.brows.coerceIn(0f, 1f) * if (p.still.mesh.woman) 0.75f else 1f)
        val look = c.look
        mi.setParameter("art", c.render.art)
        mi.setParameter("browForm", look.browArch, look.browTilt, look.browThickness, look.browLength)
        mi.setParameter("browPlace", look.browGap, look.browHeight, look.hairline)
        mi.setParameter("flaws", look.acne, look.scars, look.redness, look.uneven)
        mi.setParameter("tints", look.circles, look.blush * if (p.still.mesh.woman) 1f else 0.45f, look.lips)
        mi.setParameter("beardParts", look.beard.moustache, look.beard.chin, look.beard.cheeks, look.beard.sides)
        mi.setParameter("browLift", if (p.still.mesh.woman) 0.0022f else 0f)
        mi.setParameter("beard", if (p.still.mesh.woman) 0f else c.stubble.coerceIn(0f, 1f) * if (c.beardLength >= 0.02f) 1.9f else 1f)
        val body = c.bodyHair.on(p.still.mesh.woman)
        mi.setParameter("fuzz", body.chest, body.belly, body.arms, body.legs)
        three("wrap", floatArrayOf(0.25f, 0.12f, 0.07f))
        mi.setParameter("veinCount", p.still.veins.count.toFloat())
        mi.setParameter("veinStarts", MaterialInstance.FloatElement.FLOAT4, p.still.veins.starts, 0, SkinVeins.MOST)
        mi.setParameter("veinEnds", MaterialInstance.FloatElement.FLOAT4, p.still.veins.ends, 0, SkinVeins.MOST)
        mi.setParameter(
            "detail", BodyGpuEngine.skinDetail(e, bytes),
            TextureSampler(TextureSampler.MinFilter.LINEAR_MIPMAP_LINEAR, TextureSampler.MagFilter.LINEAR, TextureSampler.WrapMode.REPEAT)
        )
    }

    private fun instance(e: Engine, l: SkinLook, p: SkinPaint?): MaterialInstance {
        val materials = BodyGpuEngine.materials(e, bytes)
        if (p != null && plain(l)) return toon ?: checkNotNull(materials.toon).createInstance("toon").also { toon = it }
        if (p != null) return skin ?: checkNotNull(materials.skin).createInstance("skin").also { skin = it }
        return if (l.solid) solid ?: materials.layer.createInstance("layer").also { solid = it }
        else clear ?: materials.layerFade.createInstance("layer.fade").also { clear = it }
    }

    private fun build(e: Engine, a: SkinAsset, mesh: SkinMesh, asSkin: Boolean): VertexBuffer {
        val n = mesh.count
        val outfit = mesh.outfit
        val builder = VertexBuffer.Builder().bufferCount(if (asSkin) 8 else 4).vertexCount(n)
            .attribute(VertexBuffer.VertexAttribute.POSITION, 0, VertexBuffer.AttributeType.FLOAT3, 0, 12)
            .attribute(VertexBuffer.VertexAttribute.TANGENTS, 1, VertexBuffer.AttributeType.SHORT4, 0, 8)
            .normalized(VertexBuffer.VertexAttribute.TANGENTS)
            .attribute(VertexBuffer.VertexAttribute.CUSTOM0, 2, VertexBuffer.AttributeType.FLOAT4, 0, 32)
            .attribute(VertexBuffer.VertexAttribute.UV0, 2, VertexBuffer.AttributeType.FLOAT2, 16, 32)
            .attribute(VertexBuffer.VertexAttribute.UV1, 2, VertexBuffer.AttributeType.FLOAT2, 24, 32)
        if (asSkin) builder
            .attribute(VertexBuffer.VertexAttribute.CUSTOM1, 3, VertexBuffer.AttributeType.FLOAT4, 0, 16)
            .attribute(VertexBuffer.VertexAttribute.CUSTOM2, 4, VertexBuffer.AttributeType.UBYTE4, 0, 4)
            .normalized(VertexBuffer.VertexAttribute.CUSTOM2)
            .attribute(VertexBuffer.VertexAttribute.CUSTOM3, 5, VertexBuffer.AttributeType.FLOAT4, 0, 16)
            .attribute(VertexBuffer.VertexAttribute.CUSTOM4, 6, VertexBuffer.AttributeType.FLOAT4, 0, 16)
            .attribute(VertexBuffer.VertexAttribute.CUSTOM5, 7, VertexBuffer.AttributeType.FLOAT, 0, 4)
        else builder.attribute(VertexBuffer.VertexAttribute.CUSTOM1, 3, VertexBuffer.AttributeType.FLOAT3, 0, 12)
        val buffer = builder.build(e)
        if (!asSkin) {
            val place = a.rest.copyOf(n * 3)
            for (c in outfit.from.indices) for (k in 0 until 3) {
                place[(a.count + c) * 3 + k] = a.rest[outfit.from[c] * 3 + k] * (1f - outfit.share[c]) + a.rest[outfit.to[c] * 3 + k] * outfit.share[c]
            }
            mesh.fill(place, 3)
            buffer.setBufferAt(e, 3, place.toBytes())
        }
        skinned = asSkin
        painted = null
        ib = IndexBuffer.Builder().indexCount(mesh.triangles.size).bufferType(IndexBuffer.IndexType.UINT).build(e).also { it.setBuffer(e, mesh.triangles.toBytes()) }
        vb = buffer
        applied = null
        return buffer
    }

    private fun show(s: Scene, on: Boolean) {
        if (on == shown || entity == 0) return
        shown = on
        if (on) s.addEntity(entity) else s.remove(entity)
    }

    override fun detach() {
        val e = engine ?: return
        scene?.let { clear(e, it) }
        solid?.let(e::destroy)
        clear?.let(e::destroy)
        skin?.let(e::destroy)
        toon?.let(e::destroy)
        ink?.let(e::destroy)
        toon = null
        ink = null
        skin = null
        solid = null
        clear = null
        engine = null
        scene = null
    }

    private fun clear(e: Engine, s: Scene) {
        show(s, false)
        drawn?.dispose()
        drawn = null
        fuzz?.dispose()
        fuzz = null
        hair?.dispose()
        hair = null
        if (entity != 0) {
            e.destroy(entity)
            e.entityManager.destroy(entity)
            entity = 0
        }
        ib?.let { e.destroy(it) }
        vb?.let { e.destroy(it) }
        ib = null
        vb = null
        applied = null
        painted = null
    }

    private companion object {
        const val ROUGHNESS = 0.5f

        /** The outline in shares of the distance to the eye. */
        const val INK = 0.00075f
    }
}
