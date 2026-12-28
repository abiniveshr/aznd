package com.ashrdev.aznd.ui.body3d.gpu

import com.ashrdev.aznd.ui.body3d.BodyAsset
import com.ashrdev.aznd.ui.body3d.BodyAssets
import com.ashrdev.aznd.ui.body3d.BodyQuality
import com.ashrdev.aznd.ui.body3d.BodyShape
import com.ashrdev.aznd.ui.body3d.BodyWork
import com.ashrdev.aznd.ui.body3d.BoneShares
import com.ashrdev.aznd.ui.body3d.DeformedBody
import com.ashrdev.aznd.ui.body3d.HairLocks
import com.ashrdev.aznd.ui.body3d.ModelShares
import com.ashrdev.aznd.ui.body3d.BodyDeformer
import com.ashrdev.aznd.ui.body3d.LeReader
import com.ashrdev.aznd.ui.body3d.MuscleFiring
import com.ashrdev.aznd.ui.body3d.MusclePaths
import com.ashrdev.aznd.ui.body3d.PoseAxis
import com.ashrdev.aznd.ui.body3d.PoseFlesh
import com.ashrdev.aznd.ui.body3d.PoseStudio
import com.ashrdev.aznd.ui.body3d.PoseAsk
import com.ashrdev.aznd.ui.body3d.PoseBellies
import com.ashrdev.aznd.ui.body3d.PoseBlend
import com.ashrdev.aznd.ui.body3d.GearMesh
import com.ashrdev.aznd.ui.body3d.PoseFit
import com.ashrdev.aznd.ui.body3d.PoseGround
import com.ashrdev.aznd.ui.body3d.PoseLoad
import com.ashrdev.aznd.ui.body3d.PoseMass
import com.ashrdev.aznd.ui.body3d.PoseReach
import com.ashrdev.aznd.ui.body3d.PoseRig
import com.ashrdev.aznd.ui.body3d.PoseSkin
import com.ashrdev.aznd.ui.body3d.MuscleSheets
import com.ashrdev.aznd.ui.body3d.PoseVolume
import com.ashrdev.aznd.ui.body3d.PosedBones
import com.ashrdev.aznd.ui.body3d.SkinAsset
import io.github.erkko68.filament.toBytes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Puts finished figures into a pose. The figure itself is not worked out again, so this keeps up with a moving body. */
internal object PosedFigures {
    /** The bones of one shape, and what they do in the pose asked for last. */
    private class Posed(val body: DeformedBody, val rig: PoseRig, val mass: PoseMass) {
        val paths = MusclePaths(body.asset, rig, body.positions)
        val firing = MuscleFiring(rig, paths, mass)
        val flesh = PoseFlesh(body.asset, paths, rig, body.positions, body.normals)
        val weld = BodyDeformer.weldGroups(body.asset)

        /** The draft as it stands, with the normals of its net alone, to compare those of [swollen] with. */
        val still: DeformedBody by lazy { DeformedBody(body.asset, body.positions, BodyDeformer.smoothNormals(body.asset, body.positions, weld), body.bbox, body.tendon) }

        /** The front of the trunk, for lying over the floor: that of the muscles until there is a skin. */
        var front = PoseReach.front(body.asset.positions, body.positions) { true }
        var ask: PoseAsk? = null
        var bones: PosedBones? = null

        /** The resting draft with its muscles as they are in the pose. */
        var swollen: FloatArray? = null
        var rises: Array<FloatArray>? = null
        var left = 0f
        var right = 0f
        var turned: DeformedBody? = null
        val hung by lazy { ModelShares.of(body.asset, rig) }
        val volume by lazy { PoseVolume(body.asset, body.positions) }
        private val sheets by lazy { MuscleSheets(body.asset, rig) }
        private var worn: Pair<FloatArray, FloatArray>? = null

        /** The muscles of the draft in the pose, and how each vertex of them has turned. */
        fun muscles(): Pair<FloatArray, FloatArray> = worn ?: run {
            val from = checkNotNull(swollen)
            val out = FloatArray(from.size)
            val turns = FloatArray(from.size / 3 * 4)
            val blend = PoseBlend(checkNotNull(bones))
            BodyWork.ranges(from.size / 3) { a, b -> blend.bend(from, hung, out, turns, a, b) }
            sheets.lay(from, checkNotNull(bones), out, turns)
            volume.restore(out)
            Pair(out, turns).also { worn = it }
        }

        fun forget() {
            turned = null
            worn = null
        }

        fun swollen(): DeformedBody = turned ?: checkNotNull(swollen).let { DeformedBody(body.asset, it, BodyDeformer.smoothNormals(body.asset, it, weld), body.bbox, body.tendon) }.also { turned = it }
    }

    private val lock = Mutex()
    private var last: Posed? = null
    private var over: PoseSkin? = null
    private val shares = HashMap<Int, BoneShares>()
    private val sheets = HashMap<Int, MuscleSheets>()
    private val volumes = HashMap<Int, Pair<DeformedBody, PoseVolume>>()
    private var stuck: Triple<HairLocks, SkinGpuFrame, IntArray>? = null

    private fun posed(body: DeformedBody, ask: PoseAsk): Posed {
        val of = last?.takeIf { it.body === body } ?: PoseRig(body.asset, body.positions).let { rig -> Posed(body, rig, PoseMass(rig, WEIGHT)) }.also { last = it }
        if (of.ask != ask) {
            val bones = PoseFit.stand(of.rig, of.mass, ask, of.front)
            val work = of.firing.solve(bones, ask.load)
            of.bones = bones
            of.rises = of.flesh.bellies.rises(work)
            of.left = PoseBellies.spread(bones.pose, true, ask.load.tense)
            of.right = PoseBellies.spread(bones.pose, false, ask.load.tense)
            of.swollen = of.flesh.swollen(work, bones.pose[PoseAxis.BELLY_IN], checkNotNull(of.rises), of.left, of.right)
            of.forget()
            of.ask = ask
            PoseStudio.activation = of.firing.byPart(work, body.asset)
        }
        return of
    }

    /** The outer surface [frame] of the body in [shape] as [ask] says. */
    suspend fun skin(frame: SkinGpuFrame, shape: BodyShape, ask: PoseAsk): SkinGpuFrame {
        val under = BodyFigures.under(shape)
        val hits = BodyFigures.hits() ?: return frame
        val asset = SkinAsset.load()
        return withContext(Dispatchers.Default) {
            lock.withLock {
                val skin = PoseReach.front(asset.rest, frame.figure.positions) { it < asset.count && asset.armed[it] < 0.4f }
                last?.takeIf { it.body === under }.let { it ?: posed(under, ask) }.let { of ->
                    if (!of.front.contentEquals(skin)) {
                        of.front = skin
                        of.ask = null
                    }
                }
                val of = posed(under, ask)
                val bones = checkNotNull(of.bones)
                val on = over ?: PoseSkin(asset, under.asset, hits.first, hits.second).also { over = it }
                val (flesh, turns) = of.muscles()
                frame.moved(on.posed(frame.figure, bones, of.body.positions, of.swollen, of.flesh.bellies, of.rises, of.left, of.right, flesh, turns)).also {
                    it.still = frame
                    it.bones = bones
                    it.gear = gear(bones, ask.load, it.figure.positions)
                }
            }
        }
    }

    /** The muscles and bones [frame] of the body in [shape] as [ask] says. */
    suspend fun model(quality: BodyQuality, frame: BodyGpuFrame, shape: BodyShape, ask: PoseAsk): BodyGpuFrame {
        val under = BodyFigures.under(shape)
        // a kept figure comes without its bones
        val draft = BodyFigures.isDraft(frame)
        val asset = frame.body.asset.takeIf { it.boneIdx.isNotEmpty() } ?: BodyAssets.load(if (draft) BodyQuality.DRAFT else quality.lod)
        val carrier = if (draft) null else BodyFigures.carrier(quality)
        return withContext(Dispatchers.Default) {
            lock.withLock {
                val of = posed(under, ask)
                val hung = shares.getOrPut(asset.lod) { ModelShares.of(asset, of.rig) }
                // the muscles of the full model swell with those of the draft
                val full = if (draft) BodyGpuFrame.build(of.swollen()) else carrier?.carry(frame, of.still, of.swollen(), shape, null) ?: frame
                val bones = checkNotNull(of.bones)
                bent(of, frame, full, asset, hung, bones).let { b -> BodyGpuFrame.build(b).also { it.gear = gear(bones, ask.load, b.positions) } }
            }
        }
    }

    private fun gear(bones: PosedBones, load: PoseLoad, positions: FloatArray): GearMesh? =
        GearMesh.of(bones, load, if (bones.pose.ground == PoseGround.BENCH) GearMesh.back(bones, positions) else null)

    private fun bent(of: Posed, still: BodyGpuFrame, frame: BodyGpuFrame, asset: BodyAsset, hung: BoneShares, bones: PosedBones): DeformedBody {
        val body = frame.body
        val n = asset.vertexCount
        val volume = volumes.getOrPut(asset.lod) { of.body to PoseVolume(asset, still.body.positions) }.takeIf { it.first === of.body } ?: (of.body to PoseVolume(asset, still.body.positions)).also { volumes[asset.lod] = it }
        val out = FloatArray(n * 3)
        val turns = FloatArray(n * 4)
        val up = FloatArray(n * 3)
        val q = frame.tangentBytes
        fun part(v: Int, k: Int): Float = ((q[v * 8 + k * 2].toInt() and 0xFF) or (q[v * 8 + k * 2 + 1].toInt() shl 8)).toShort() / 32767f
        val blend = PoseBlend(bones)
        BodyWork.ranges(n) { a, b -> blend.bend(body.positions, hung, out, turns, a, b) }
        sheets.getOrPut(asset.lod) { MuscleSheets(asset, of.rig) }.lay(body.positions, bones, out, turns)
        BodyWork.ranges(n) { a, b ->
            for (v in a until b) {
                // the normal is what the tangent frame turns +Z to, back from the world of the GPU
                val x = part(v, 0)
                val y = part(v, 1)
                val w = part(v, 3)
                up[v * 3] = 2f * w * y
                up[v * 3 + 1] = 2f * (x * x + y * y) - 1f
                up[v * 3 + 2] = -2f * w * x
                PoseBlend.turned(turns, v * 4, up, v * 3)
            }
        }
        volume.second.restore(out)
        return DeformedBody(body.asset, out, up, room(out, body.bbox), body.tendon ?: tendons(frame, n))
    }

    private fun tendons(frame: BodyGpuFrame, n: Int): FloatArray = LeReader(frame.tendonBytes).floats(n)

    /** What the camera has to see: the body from the floor up, at least as much of it as when it stands, and as far to one side as to the other. */
    private fun room(p: FloatArray, still: FloatArray): FloatArray {
        var wide = max(abs(still[0]), abs(still[3]))
        var front = still[1]
        var back = still[4]
        var top = still[5]
        for (v in 0 until p.size / 3) {
            wide = max(wide, abs(p[v * 3]))
            front = min(front, p[v * 3 + 1])
            back = max(back, p[v * 3 + 1])
            top = max(top, p[v * 3 + 2])
        }
        return floatArrayOf(-wide, front, 0f, wide, back, top)
    }

    /** Hair that was combed on the resting figure of [frame], taken along: that of the head as one piece, that of the body with the skin it grows on. One call at a time. */
    fun hair(locks: HairLocks, frame: SkinGpuFrame, onHead: Boolean): HairLocks {
        val bones = frame.bones ?: return locks
        val still = frame.still ?: return locks
        val on = over ?: return locks
        val roots = if (onHead) null else stuck?.takeIf { it.first === locks && it.second === still }?.third ?: on.roots(still.figure, locks).also { stuck = Triple(locks, still, it) }
        return on.carried(locks, roots, bones, still.figure, frame.figure)
    }

    /** What a grown person weighs, kg; only how it is shared out matters while nothing is held. */
    private const val WEIGHT = 80f
}

/** The same surface somewhere else, with everything on it that does not move. */
private fun SkinGpuFrame.moved(figure: com.ashrdev.aznd.ui.body3d.SkinFigure): SkinGpuFrame {
    val n = figure.mesh.count
    val pos = FloatArray(n * 3)
    val quats = ShortArray(n * 4)
    BodyWork.ranges(n) { a, b ->
        for (v in a until b) {
            toWorld(pos, v * 3, figure.positions[v * 3], figure.positions[v * 3 + 1], figure.positions[v * 3 + 2])
            tangentFrame(quats, v, figure.normals[v * 3], figure.normals[v * 3 + 2], -figure.normals[v * 3 + 1])
        }
    }
    val low = FloatArray(3) { Float.MAX_VALUE }
    val high = FloatArray(3) { -Float.MAX_VALUE }
    for (i in pos.indices) {
        low[i % 3] = min(low[i % 3], pos[i])
        high[i % 3] = max(high[i % 3], pos[i])
    }
    val box = FloatArray(6) { if (it < 3) (low[it] + high[it]) / 2f else (high[it - 3] - low[it - 3]) / 2f + 0.01f }
    return SkinGpuFrame(figure, height, pos.toBytes(), quats.toBytes(), coverBytes, box)
}
