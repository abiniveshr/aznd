package com.ashrdev.aznd.ui.body3d.gpu

import com.ashrdev.aznd.ui.body3d.BodyBlocks
import com.ashrdev.aznd.ui.body3d.BodyHair
import com.ashrdev.aznd.ui.body3d.RenderStyle
import com.ashrdev.aznd.ui.body3d.SkinMesh
import com.ashrdev.aznd.platform.Fs
import com.ashrdev.aznd.platform.LruMap
import com.ashrdev.aznd.platform.joinPath
import com.ashrdev.aznd.platform.sha1Hex
import com.ashrdev.aznd.ui.body3d.BodyAsset
import com.ashrdev.aznd.ui.body3d.BodyAssets
import com.ashrdev.aznd.ui.body3d.BodyDeformer
import com.ashrdev.aznd.ui.body3d.BodyPart
import com.ashrdev.aznd.ui.body3d.BodyParts
import com.ashrdev.aznd.ui.body3d.BodyQuality
import com.ashrdev.aznd.ui.body3d.BodyShape
import com.ashrdev.aznd.ui.body3d.BodySkinner
import com.ashrdev.aznd.ui.body3d.DeformedBody
import com.ashrdev.aznd.ui.body3d.FaceAsset
import com.ashrdev.aznd.ui.body3d.FaceShape
import com.ashrdev.aznd.ui.body3d.FatShape
import com.ashrdev.aznd.ui.body3d.HairCut
import com.ashrdev.aznd.ui.body3d.HairLocks
import com.ashrdev.aznd.ui.body3d.LeReader
import com.ashrdev.aznd.ui.body3d.Side
import com.ashrdev.aznd.ui.body3d.SkinAsset
import com.ashrdev.aznd.ui.body3d.SkinChoice
import com.ashrdev.aznd.ui.body3d.SkinDefaults
import com.ashrdev.aznd.ui.body3d.SkinDetail
import com.ashrdev.aznd.ui.body3d.SkinFigure
import com.ashrdev.aznd.ui.body3d.SkinLines
import com.ashrdev.aznd.ui.body3d.SkinThickness
import com.ashrdev.aznd.ui.body3d.SkinStudio
import io.github.erkko68.filament.toBytes
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The finished figures all body views share. Working one out takes the whole model file and a while, so the last ones stay in memory, and the one shown last is
 * kept in the cache folder in the form the GPU takes: the next start shows it from there without reading the model at all. That is read when a new shape is
 * asked for, or ahead of it with [prepare].
 *
 * Every shape is solved on the draft, the same body with far fewer triangles: what it comes to ([onDraft]) is the same whatever quality is shown. While a shape
 * changes only the draft is worked out and the full model is carried along with it ([moving]).
 */
internal object BodyFigures {
    /** Counts up with every change to how a figure is worked out, so that kept ones are not used any more. */
    private const val METHOD = 21
    private const val MAGIC = 0x315A4642
    private const val KEEP_AFTER_MS = 1500L

    /** A shape in which every muscle and all bones have moved, see [BodyCarrier]. */
    val PROBE = BodyShape(
        sex = 1f, chestGirth = 1.4f, waistGirth = 1.15f, hipGirth = 1.15f, neckGirth = 1.3f, upperArmGirthL = 1.7f, upperArmGirthR = 1.7f, forearmGirthL = 1.4f, forearmGirthR = 1.4f,
        thighGirthL = 1.4f, thighGirthR = 1.4f, calfGirthL = 1.35f, calfGirthR = 1.35f, muscleGrowth = mapOf("deltoid" to 1.8f, "trapezius" to 1.8f, "latissimus_dorsi" to 1.8f)
    )

    private class Level {
        /** One figure at a time on each level, since its callers share the solver; the levels do not wait for each other. */
        val lock = Mutex()
        var deformer: BodyDeformer? = null
        var geometry: BodyGpuGeometry? = null

        /** The model as it was read, null while only its kept figure is there. */
        var asset: BodyAsset? = null

        /** Hangs the level on the draft; worked out in [prepare] and kept from then on. */
        var carrier: BodyCarrier? = null
    }

    /** The draft in one shape, and the solution both have in common. */
    private class Drafted(val shape: BodyShape, val solved: BodyDeformer.Solution?, val body: DeformedBody)

    private val levels = BodyQuality.entries.associateWith { Level() }
    private val drafts = Level()
    private val recent = LruMap<Pair<BodyQuality, BodyShape>, BodyGpuFrame>(3)
    private var lastDraft: Drafted? = null
    private var lastSkin: Triple<Pair<BodyShape, FaceShape>, FatShape, SkinGpuFrame>? = null
    private var skinner: BodySkinner? = null
    private var detail: SkinDetail? = null
    private var lines: SkinLines? = null
    private var still: SkinStill? = null
    private var hair: Triple<SkinFigure, HairCut, HairGpuFrame>? = null
    private var marks: Pair<SkinFigure, ByteArray>? = null
    private var fuzz: Triple<SkinFigure, BodyHair, HairGpuFrame>? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var keeping: Job? = null

    /** Where figures are kept between starts; nothing is kept while it is null. */
    var folder: String? = null

    /** The figure if it is in memory. */
    fun ready(quality: BodyQuality, shape: BodyShape): BodyGpuFrame? = synchronized(recent) { recent[quality to shape] }

    private fun remember(quality: BodyQuality, shape: BodyShape, frame: BodyGpuFrame) = synchronized(recent) { recent[quality to shape] = frame }

    /** The figure [quality] was shown with last, from the cache folder, and whether it has the shape asked for; null when there is none. */
    suspend fun kept(quality: BodyQuality, shape: BodyShape): Pair<BodyGpuFrame, Boolean>? = withContext(Dispatchers.Default) {
        val level = levels.getValue(quality)
        level.lock.withLock {
            val dir = place(quality) ?: return@withLock null
            runCatching {
                val still = Fs.readBytes(joinPath(dir, STILL)) ?: return@runCatching null
                val moving = Fs.readBytes(joinPath(dir, MOVING)) ?: return@runCatching null
                val (frame, name) = read(quality, still, moving)
                if (level.geometry == null) level.geometry = frame.body.asset.gpuGeometry
                val same = name == nameOf(shape)
                if (same) {
                    frame.shape = shape
                    remember(quality, shape, frame)
                }
                frame to same
            }.getOrNull()
        }
    }

    /** Works out the figure. Every caller waits for the one before, since they share the solver. */
    suspend fun make(quality: BodyQuality, shape: BodyShape): BodyGpuFrame = ready(quality, shape) ?: run {
        val asset = BodyAssets.load(quality)
        val level = levels.getValue(quality)
        val draft = drafted(shape)
        withContext(Dispatchers.Default) {
            level.lock.withLock {
                ready(quality, shape) ?: run {
                    if (asset.knownGeometry == null) asset.knownGeometry = level.geometry
                    val deformer = level.deformer ?: BodyDeformer(asset).also { level.deformer = it }
                    val frame = BodyGpuFrame.build(deformer.deform(shape, draft.solved))
                    frame.shape = shape
                    frame.draft = draft.body
                    level.geometry = asset.gpuGeometry
                    remember(quality, shape, frame)
                    frame
                }
            }
        }.also { keepLater(quality, shape, it) }
    }

    private suspend fun drafted(shape: BodyShape): Drafted = onDraft { deformer ->
        lastDraft?.takeIf { it.shape == shape } ?: Drafted(shape, deformer.solved(shape), deformer.deform(shape)).also { lastDraft = it }
    }

    /**
     * The body in [shape] at once, for as long as the finished one takes: the full model carried on from [shown], the figure on the screen, or the draft itself
     * while the full one is not read yet.
     */
    suspend fun moving(quality: BodyQuality, shape: BodyShape, shown: BodyGpuFrame?): BodyGpuFrame {
        val now = drafted(shape)
        val level = levels.getValue(quality)
        val carrier = level.carrier ?: keptCarrier(quality)
        val base = (shown?.base ?: shown)?.takeIf { !isDraft(it) }
        val then = base?.let { b -> b.draft ?: b.shape?.let { drafted(it).body }?.also { b.draft = it } }
        return withContext(Dispatchers.Default) {
            if (carrier == null || base == null || then == null) BodyGpuFrame.build(now.body) else carrier.carry(base, then, now.body, shape, level.asset)
        }
    }

    /** Runs [block] with the deformer of the draft, off the main thread and alone. */
    suspend fun <T> onDraft(block: (BodyDeformer) -> T): T {
        val asset = BodyAssets.load(BodyQuality.DRAFT)
        return withContext(Dispatchers.Default) {
            drafts.lock.withLock { block(drafts.deformer ?: BodyDeformer(asset).also { drafts.deformer = it }) }
        }
    }

    /** The skin over the body in [shape] with [fat] under it. It goes by the draft at every quality: the layer is far coarser than what the draft leaves out. */
    suspend fun skin(shape: BodyShape, fat: FatShape, face: FaceShape = SkinStudio.face): SkinGpuFrame {
        val asset = withContext(Dispatchers.Default) { SkinAsset.load() }
        val faces = withContext(Dispatchers.Default) { FaceAsset.load() }
        val draft = drafted(shape)
        return onDraft {
            lastSkin?.takeIf { it.first == shape to face && it.second == fat }?.third ?: run {
                val on = skinner ?: BodySkinner(asset, draft.body.asset, faces).also {
                    skinner = it
                    detail = SkinDetail(asset, draft.body.asset, it.hitOn, it.hitAt)
                    lines = SkinLines(asset, draft.body.asset, it.hitOn, it.hitAt)
                }
                val figure = on.figure(draft.body, shape, it.tapes(draft.solved), fat, face)
                val lines = checkNotNull(lines).of(figure.mesh, figure.positions, figure.thickness, draft.body.tendon)
                SkinGpuFrame.build(asset, figure, shape.height, lines).also { lastSkin = Triple(shape to face, fat, it) }
            }
        }
    }

    /** The draft in [shape], and where the skin lies on it, for a pose; the second is null until a skin has been made. */
    suspend fun under(shape: BodyShape): DeformedBody = drafted(shape).body

    /** What hangs [quality] on the draft, null until that has been worked out. */
    suspend fun carrier(quality: BodyQuality): BodyCarrier? = levels.getValue(quality).carrier ?: keptCarrier(quality)

    fun hits(): Pair<IntArray, FloatArray>? = skinner?.let { it.hitOn to it.hitAt }

    /** What the skin needs besides [frame] to be drawn as [choice] says. */
    suspend fun paint(frame: SkinGpuFrame, choice: SkinChoice): SkinPaint = onDraft {
        val of = checkNotNull(detail)
        val mesh = frame.figure.mesh
        val kept = still?.takeIf { it.mesh === mesh && it.matches(choice) }
            ?: SkinStill(
                mesh, choice, of.place(mesh, choice.veins).toBytes(), of.thin(mesh).toBytes(), of.regions(mesh, choice),
                of.veins(choice.veins), of.along(mesh).toBytes()
            ).also { still = it }
        val figure = frame.figure
        // hair is combed on the body as it stands
        val still = frame.still?.figure ?: figure
        val skin = SkinAsset.load()
        val sites = SkinThickness.sites(if (mesh.woman) 1f else 0f, figure.report.shape)
        val thick = FloatArray(skin.count) { SkinThickness.point(sites, skin.site, skin.share, it * SkinAsset.PLACES) }
        val beard = FaceAsset.load().masks(skin).beard
        val extra = marks?.takeIf { it.first === still }?.second ?: of.frame(mesh, still.positions, still.normals, still.thickness, thick, beard).toBytes().also { marks = still to it }
        val defaults = SkinDefaults.of(figure.report, frame.height, mesh.woman, choice.age)
        val locks = HairCut.of(choice, mesh.woman)?.let { cut ->
            (hair?.takeIf { it.first === still && it.second == cut }?.third ?: HairGpuFrame.build(HairLocks.grow(skin, still, cut, beard)).also { hair = Triple(still, cut, it) }).posed(frame, true)
        }
        val hairs = choice.bodyHair.on(mesh.woman).takeIf { !choice.render.plain }?.let { h ->
            (fuzz?.takeIf { it.first === still && it.second == h }?.third ?: HairLocks.fuzz(skin, still, h)?.let(HairGpuFrame::build)?.also { fuzz = Triple(still, h, it) })?.posed(frame, false)
        }
        val cubes = if (choice.render == RenderStyle.VOXEL) {
            val grown = HairCut.of(choice, mesh.woman)?.let { HairLocks.grow(skin, still, it, beard) }?.let { PosedFigures.hair(it, frame, true) }
            BlocksGpuFrame.build(BodyBlocks.of(figure.positions, mesh.triangles, grown, CUBE, mesh::isCloth), skin, frame, kept, FloatArray(mesh.count) { if (it < skin.count) beard[it] else 0f })
        } else null
        SkinPaint(frame, kept, extra, defaults, locks, hairs, cubes)
    }

    /** The side of a cube, m. */
    private const val CUBE = 0.0125f

    /** Whether [frame] is a draft. */
    fun isDraft(frame: BodyGpuFrame): Boolean = frame.body.asset.lod == BodyQuality.DRAFT

    private suspend fun keptCarrier(quality: BodyQuality): BodyCarrier? {
        val few = BodyAssets.load(BodyQuality.DRAFT)
        return withContext(Dispatchers.Default) {
            runCatching { place(quality)?.let { Fs.readBytes(joinPath(it, HOOKS)) }?.let { BodyCarrier.read(few, it) } }.getOrNull()?.also { levels.getValue(quality).carrier = it }
        }
    }

    /** Reads what changing the figure takes, so that the first move of a slider does not wait for that. */
    suspend fun prepare(quality: BodyQuality, shape: BodyShape) {
        ready(quality, shape)?.let { if (it.draft == null) it.draft = drafted(shape).body }
        val level = levels.getValue(quality)
        if (level.carrier == null) keptCarrier(quality)
        val few = BodyAssets.load(BodyQuality.DRAFT)
        val asset = BodyAssets.load(quality)
        level.asset = asset
        withContext(Dispatchers.Default) {
            level.lock.withLock {
                if (asset.knownGeometry == null) asset.knownGeometry = level.geometry
                val deformer = level.deformer ?: BodyDeformer(asset).also { level.deformer = it }
                if (level.carrier == null) {
                    val probe = onDraft { Drafted(PROBE, it.solved(PROBE), it.deform(PROBE)) }
                    val carrier = BodyCarrier.hang(few, asset, probe.body.positions, deformer.deform(PROBE, probe.solved).positions)
                    level.carrier = carrier
                    runCatching { place(quality)?.let { Fs.mkdirs(it); put(joinPath(it, HOOKS), carrier.toBytes()) } }
                } else deformer.deform(shape, drafted(shape).solved)
            }
        }
    }

    // ---- the cache folder

    private const val STILL = "model"
    private const val MOVING = "shape"
    private const val HOOKS = "hooks"

    /** The folder of [quality] for the bundled model; older versions of it are deleted on the way. */
    private fun place(quality: BodyQuality): String? {
        val root = folder ?: return null
        if (quality.subdivided) return null
        val version = "${BodyAssets.version()}-$METHOD"
        Fs.list(root)?.forEach { if (it != version) Fs.deleteRecursively(joinPath(root, it)) }
        return joinPath(joinPath(root, version), quality.lod.toString())
    }

    private fun nameOf(shape: BodyShape): String = sha1Hex(shape.toString())

    private fun keepLater(quality: BodyQuality, shape: BodyShape, frame: BodyGpuFrame) {
        if (folder == null || quality.subdivided) return
        keeping?.cancel()
        keeping = scope.launch {
            delay(KEEP_AFTER_MS)
            runCatching {
                val dir = place(quality) ?: return@launch
                Fs.mkdirs(dir)
                val still = joinPath(dir, STILL)
                if (!Fs.isFile(still)) put(still, stillBytes(frame.body.asset))
                put(joinPath(dir, MOVING), movingBytes(frame, nameOf(shape)))
            }
        }
    }

    /** Writes a file whole or not at all. */
    private fun put(path: String, bytes: ByteArray) {
        val part = "$path.part"
        if (Fs.writeBytes(part, bytes)) {
            Fs.delete(path)
            Fs.rename(part, path)
        }
    }

    private class Pack(size: Int) {
        val out = ByteArray(size)
        var at = 0

        fun int(v: Int) {
            for (k in 0..3) out[at++] = (v ushr (8 * k)).toByte()
        }

        fun block(b: ByteArray) {
            int(b.size)
            b.copyInto(out, at)
            at += b.size
        }
    }

    private fun pack(vararg blocks: ByteArray): ByteArray = Pack(4 + blocks.sumOf { it.size + 4 }).also { p -> p.int(MAGIC); blocks.forEach(p::block) }.out

    private fun unpack(bytes: ByteArray): List<ByteArray> {
        val r = LeReader(bytes)
        require(r.i32() == MAGIC) { "not a kept figure" }
        val out = ArrayList<ByteArray>()
        while (r.pos < bytes.size) {
            val n = r.i32()
            out += bytes.copyOfRange(r.pos, r.pos + n)
            r.pos += n
        }
        return out
    }

    private fun stillBytes(asset: BodyAsset): ByteArray {
        val g = asset.gpuGeometry
        val parts = asset.parts.joinToString("\n") { p ->
            listOf(p.name, if (p.isBone) 1 else 0, p.info.side.name, p.vertexStart, p.vertexCount, p.triStart, p.triCount).joinToString(" ")
        }
        return pack(
            (asset.source ?: "").encodeToByteArray(), parts.encodeToByteArray(), g.triangleBytes, g.uvBytes, g.fibreBytes, g.restNormalBytes, g.strandBytes,
            g.stripes.toBytes(), ByteArray(g.ribbon.size) { if (g.ribbon[it]) 1 else 0 }
        )
    }

    private fun movingBytes(f: BodyGpuFrame, name: String): ByteArray =
        pack(name.encodeToByteArray(), f.positionBytes, f.tangentBytes, f.tendonBytes, f.boxes.toBytes(), f.body.bbox.toBytes())

    private fun floats(b: ByteArray): FloatArray = LeReader(b).floats(b.size / 4)

    private fun ints(b: ByteArray): IntArray = LeReader(b).let { r -> IntArray(b.size / 4) { r.i32() } }

    /** The figure as it was, on a model that has what drawing and tapping need and nothing for changing it; and the name of its shape. */
    private fun read(quality: BodyQuality, still: ByteArray, moving: ByteArray): Pair<BodyGpuFrame, String> {
        val s = unpack(still)
        val m = unpack(moving)
        val parts = s[1].decodeToString().split("\n").map { line ->
            val w = line.split(" ")
            BodyPart(BodyParts.info(w[0], w[1] == "1", Side.valueOf(w[2])), w[3].toInt(), w[4].toInt(), w[5].toInt(), w[6].toInt())
        }
        // back from the world of the GPU, where Y is up
        val world = floats(m[1])
        val pos = FloatArray(world.size)
        for (v in 0 until pos.size / 3) {
            pos[v * 3] = world[v * 3]
            pos[v * 3 + 1] = -world[v * 3 + 2]
            pos[v * 3 + 2] = world[v * 3 + 1]
        }
        val asset = BodyAsset(quality.lod, emptyList(), parts, pos, ByteArray(0), ByteArray(0), FloatArray(0), ints(s[2]))
        asset.source = s[0].decodeToString()
        asset.knownGeometry = BodyGpuGeometry(
            s[2], s[3], s[4], s[5], s[6], ints(s[7]), BooleanArray(s[8].size) { s[8][it].toInt() == 1 }
        ) { BodyGpuGeometry.linesOf(asset) }
        val body = DeformedBody(asset, pos, FloatArray(0), floats(m[5]))
        return BodyGpuFrame(body, m[1], m[2], m[3], floats(m[4])) to m[0].decodeToString()
    }
}
