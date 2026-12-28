package com.ashrdev.aznd.ui.body3d.gpu

import com.ashrdev.aznd.domain.workout.Muscle
import com.ashrdev.aznd.ui.body3d.BodyFatLayer
import com.ashrdev.aznd.ui.body3d.BodyParts
import com.ashrdev.aznd.ui.body3d.BodyQuality
import com.ashrdev.aznd.ui.body3d.BodyShape
import com.ashrdev.aznd.ui.body3d.BodyWork
import com.ashrdev.aznd.ui.body3d.DeformedBody
import com.ashrdev.aznd.ui.body3d.FaceShape
import com.ashrdev.aznd.ui.body3d.FormShow
import com.ashrdev.aznd.ui.body3d.GearMesh
import com.ashrdev.aznd.ui.body3d.LeReader
import com.ashrdev.aznd.ui.body3d.PoseAsk
import com.ashrdev.aznd.ui.body3d.PoseStudio
import com.ashrdev.aznd.ui.body3d.SkinChoice
import io.github.erkko68.filament.toBytes
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * A movement of one body as a row of finished figures, evenly spaced over one repetition. What is between them is blended, which takes a fraction of the time a
 * figure takes, so the body moves as smoothly as the screen can show it.
 */
internal class FormReel(val show: FormShow) {
    /** Points that move: where they are and the way they face, in the space of the GPU. A row of these is all that is kept of the figures. */
    private class Points(positions: ByteArray, tangents: ByteArray, val gear: GearMesh?, val box: FloatArray, val head: Head?) {
        val at = LeReader(positions).floats(positions.size / 4)
        val up = ShortArray(at.size).also { up ->
            fun part(v: Int, k: Int): Float = ((tangents[v * 8 + k * 2].toInt() and 0xFF) or (tangents[v * 8 + k * 2 + 1].toInt() shl 8)).toShort() / 32767f
            for (v in 0 until up.size / 3) {
                val x = part(v, 0)
                val y = part(v, 1)
                val w = part(v, 3)
                up[v * 3] = (2f * w * y * 32767f).toInt().toShort()
                up[v * 3 + 1] = (-2f * w * x * 32767f).toInt().toShort()
                up[v * 3 + 2] = ((1f - 2f * (x * x + y * y)) * 32767f).toInt().toShort()
            }
        }
    }

    /** Where the head has gone with its hair: three points of it, in the space of the GPU. */
    private class Head(val points: FloatArray)

    private val points = arrayOfNulls<Points>(SAMPLES)

    /** The first figure, with what does not move about all of them. */
    private var skin: SkinGpuFrame? = null
    private var paint: SkinPaint? = null
    private var hair: Combed? = null
    private var model: BodyGpuFrame? = null
    private var stage: BodyGpuFrame? = null

    /** The hair of the head as it is on the resting body. */
    private class Combed(val of: HairGpuFrame, val on: Head) {
        val at = LeReader(of.positions).floats(of.positions.size / 4)
        val ways = LeReader(of.ways).floats(of.ways.size / 4)
        val up = Points(of.positions, of.tangents, null, of.box, null).up
    }

    /** How many of its figures are there. */
    var ready = 0
        private set
    val complete: Boolean get() = ready == SAMPLES

    /** How hard every muscle works where it works hardest. */
    private val peak = HashMap<String, Float>()

    private val muscles = HashMap<String, Muscle?>()

    private fun ask(i: Int) = PoseAsk(show.clip.at(show.clip.seconds * i / SAMPLES), show.load)

    private fun remember() {
        for ((name, much) in PoseStudio.activation) peak[name] = max(peak[name] ?: 0f, much)
        // what is worked out from bones and loads has its errors; an exercise is known for the muscles it trains, and those lead
        PoseStudio.activation = if (show.known.isEmpty()) HashMap(peak) else peak.mapValues { (name, much) ->
            val known = muscles.getOrPut(name) { BodyParts.info(name, false, BodyParts.sideOf(name)).muscle }?.let { show.known[it] }
            if (known == null) min(much * 0.5f, 0.3f) else 0.7f * known + 0.3f * much
        }
    }

    /** Works out the next figure of the skin, with what is painted on it when there is a [choice]. */
    suspend fun nextSkin(shape: BodyShape, fat: BodyFatLayer, face: FaceShape, choice: SkinChoice?) {
        val i = ready
        val still = BodyFigures.skin(shape, fat.fat, face)
        val frame = PosedFigures.skin(still, shape, ask(i))
        remember()
        val bones = frame.bones
        if (i == 0) {
            skin = frame
            // short hairs of the body do not come along; what is painted of them does
            paint = choice?.let { c -> BodyFigures.paint(still, c) }
            hair = paint?.hair?.let { h -> Combed(h, Head(HEAD)) }
        }
        val head = bones?.let { b -> Head(FloatArray(9).also { out -> for (k in 0..2) b.carry(b.rig.index("head"), HEAD[k * 3], -HEAD[k * 3 + 2], HEAD[k * 3 + 1]).let { p -> toWorld(out, k * 3, p[0], p[1], p[2]) } }) }
        points[i] = Points(frame.positionBytes, frame.tangentBytes, frame.gear, frame.box, head)
        ready++
    }

    /** Works out the next figure of the muscles and bones. */
    suspend fun nextModel(quality: BodyQuality, of: BodyGpuFrame, shape: BodyShape) {
        val i = ready
        val frame = PosedFigures.model(quality, of, shape, ask(i))
        remember()
        if (i == 0) model = frame
        points[i] = Points(frame.positionBytes, frame.tangentBytes, frame.gear, frame.body.bbox, null)
        ready++
    }

    /** What the camera goes by while the skin moves: the body [of] in a room that holds the whole movement. */
    fun stage(of: BodyGpuFrame): BodyGpuFrame {
        stage?.takeIf { complete && it.body.asset === of.body.asset }?.let { return it }
        val box = of.body.bbox.copyOf()
        for (s in points) if (s != null) {
            val b = s.box
            val wide = max(box[3], max(b[0] + b[3], b[3] - b[0]))
            box[0] = -wide
            box[3] = wide
            box[1] = min(box[1], -b[2] - b[5])
            box[4] = max(box[4], -b[2] + b[5])
            box[5] = max(box[5], b[1] + b[4])
            s.gear?.box?.let { g -> box[5] = max(box[5], g[2] + g[5]) }
        }
        val b = of.body
        return BodyGpuFrame(DeformedBody(b.asset, b.positions, b.normals, box, b.tendon), of.positionBytes, of.tangentBytes, of.tendonBytes, of.boxes).also { stage = it }
    }

    /** Four figures round a moment and how much of each: a smooth line through all of them. */
    private class Mix(time: Float, seconds: Float, count: Int, whole: Boolean) {
        private val x = if (seconds > 0f) (time / seconds).mod(1f) * SAMPLES else 0f
        private val i = floor(x).toInt().coerceIn(0, SAMPLES - 1)
        private val s = x - i
        val from = if (whole) IntArray(4) { (i - 1 + it + SAMPLES) % SAMPLES } else IntArray(4) { min(i, count - 1) }
        val share = if (!whole) floatArrayOf(0f, 1f, 0f, 0f) else floatArrayOf(
            0.5f * (-s + 2f * s * s - s * s * s), 0.5f * (2f - 5f * s * s + 3f * s * s * s), 0.5f * (s + 4f * s * s - 3f * s * s * s), 0.5f * (-s * s + s * s * s)
        )
        val nearest = if (s < 0.5f) from[1] else from[2]
        val along = if (whole) s else 0f
    }

    private fun mix(m: Mix, of: (Int) -> FloatArray): FloatArray {
        val (a, b, c, d) = m.from.map(of)
        val (p, q, r, t) = m.share.toList()
        val out = FloatArray(a.size)
        BodyWork.ranges(out.size) { from, to -> for (k in from until to) out[k] = a[k] * p + b[k] * q + c[k] * r + d[k] * t }
        return out
    }

    private fun straight(m: Mix, of: (Int) -> FloatArray): FloatArray {
        val a = of(m.from[1])
        val b = of(m.from[2])
        val s = m.along
        return FloatArray(a.size) { a[it] + (b[it] - a[it]) * s }
    }

    private fun facing(m: Mix): ByteArray {
        val a = points[m.from[1]]!!.up
        val b = points[m.from[2]]!!.up
        val s = m.along
        val out = ShortArray(a.size / 3 * 4)
        BodyWork.ranges(a.size / 3) { from, to ->
            for (v in from until to) {
                val x = a[v * 3] + (b[v * 3] - a[v * 3]) * s
                val y = a[v * 3 + 1] + (b[v * 3 + 1] - a[v * 3 + 1]) * s
                val z = a[v * 3 + 2] + (b[v * 3 + 2] - a[v * 3 + 2]) * s
                val l = 1f / sqrt(x * x + y * y + z * z).coerceAtLeast(1e-6f)
                tangentFrame(out, v, x * l, y * l, z * l)
            }
        }
        return out.toBytes()
    }

    private fun gear(m: Mix): GearMesh? {
        fun of(i: Int) = points[i]!!.gear
        val near = of(m.from[1]) ?: return null
        if (m.from.any { of(it)?.positions?.size != near.positions.size }) return near
        return GearMesh(mix(m) { of(it)!!.positions }, straight(m) { of(it)!!.normals }, near.colours, near.triangles)
    }

    /** [of] carried to where the head is now: the turn and the way that take its three points there. */
    private fun combed(of: Combed, m: Mix): HairGpuFrame {
        val to = mix(m) { points[it]!!.head!!.points }
        val from = axes(of.on.points)
        val now = axes(to)
        val t = FloatArray(9) { i -> (0..2).sumOf { (now[it * 3 + i / 3] * from[it * 3 + i % 3]).toDouble() }.toFloat() }
        fun turned(v: FloatArray, step: Int, first: Int, end: Int, move: Boolean, out: FloatArray) {
            for (i in first until end) {
                val o = i * step
                val x = v[o] - if (move) of.on.points[0] else 0f
                val y = v[o + 1] - if (move) of.on.points[1] else 0f
                val z = v[o + 2] - if (move) of.on.points[2] else 0f
                for (k in 0..2) out[o + k] = t[k * 3] * x + t[k * 3 + 1] * y + t[k * 3 + 2] * z + if (move) to[k] else 0f
            }
        }
        val n = of.of.count
        val at = FloatArray(n * 3)
        val ways = of.ways.copyOf()
        val quats = ShortArray(n * 4)
        BodyWork.ranges(n) { a, b ->
            turned(of.at, 3, a, b, true, at)
            turned(of.ways, 4, a, b, false, ways)
            for (v in a until b) {
                val x = of.up[v * 3] / 32767f
                val y = of.up[v * 3 + 1] / 32767f
                val z = of.up[v * 3 + 2] / 32767f
                tangentFrame(quats, v, t[0] * x + t[1] * y + t[2] * z, t[3] * x + t[4] * y + t[5] * z, t[6] * x + t[7] * y + t[8] * z)
            }
        }
        val low = FloatArray(3) { k -> (k until at.size step 3).minOf { at[it] } }
        val high = FloatArray(3) { k -> (k until at.size step 3).maxOf { at[it] } }
        val box = FloatArray(6) { if (it < 3) (low[it] + high[it]) / 2f else (high[it - 3] - low[it - 3]) / 2f + 0.01f }
        return HairGpuFrame(n, of.of.corners, at.toBytes(), quats.toBytes(), ways.toBytes(), of.of.spots, of.of.index, box)
    }

    /** The skin at [time] seconds, null before the first figure is there. Safe off the main thread. */
    fun skin(time: Float): Pair<SkinGpuFrame, SkinPaint?>? {
        val old = skin ?: return null
        if (ready == 0) return null
        val m = Mix(time, show.clip.seconds, ready, complete)
        val frame = SkinGpuFrame(old.figure, old.height, mix(m) { points[it]!!.at }.toBytes(), facing(m), old.coverBytes, points[m.nearest]!!.box)
        frame.gear = gear(m)
        return frame to paint?.let { p -> SkinPaint(frame, p.still, p.extra, p.defaults, hair?.let { combed(it, m) }) }
    }

    /** The muscles and bones at [time] seconds. */
    fun model(time: Float): BodyGpuFrame? {
        val old = model ?: return null
        if (ready == 0) return null
        val m = Mix(time, show.clip.seconds, ready, complete)
        val room = old.body.bbox.copyOf()
        for (o in points) if (o != null) for (k in 0..5) room[k] = if (k < 3) min(room[k], o.box[k]) else max(room[k], o.box[k])
        for (o in points) o?.gear?.box?.let { g -> room[5] = max(room[5], g[2] + g[5]) }
        val at = mix(m) { points[it]!!.at }
        val b = old.body
        return BodyGpuFrame(DeformedBody(b.asset, b.positions, b.normals, room, b.tendon), at.toBytes(), facing(m), old.tendonBytes, BodyGpuFrame.boxesOf(b.asset.parts, at)).also { it.gear = gear(m) }
    }

    companion object {
        /** Figures for one repetition. */
        const val SAMPLES = 14

        /** Three points that go with the head, in the space of the GPU. */
        private val HEAD = floatArrayOf(0f, 1.6f, 0f, 0.1f, 1.6f, 0f, 0f, 1.7f, 0f)

        /** Three directions square to each other from three points, one after the other. */
        private fun axes(p: FloatArray): FloatArray {
            fun unit(v: FloatArray) = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]).coerceAtLeast(1e-9f).let { l -> FloatArray(3) { v[it] / l } }
            val a = unit(FloatArray(3) { p[3 + it] - p[it] })
            val b = FloatArray(3) { p[6 + it] - p[it] }
            val c = unit(floatArrayOf(a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]))
            val d = floatArrayOf(c[1] * a[2] - c[2] * a[1], c[2] * a[0] - c[0] * a[2], c[0] * a[1] - c[1] * a[0])
            return a + d + c
        }
    }
}
