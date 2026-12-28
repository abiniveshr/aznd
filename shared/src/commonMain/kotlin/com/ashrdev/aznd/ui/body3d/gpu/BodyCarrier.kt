package com.ashrdev.aznd.ui.body3d.gpu

import com.ashrdev.aznd.ui.body3d.BodyAsset
import com.ashrdev.aznd.ui.body3d.BodyDeformer
import com.ashrdev.aznd.ui.body3d.BodyPart
import com.ashrdev.aznd.ui.body3d.BodyRig
import com.ashrdev.aznd.ui.body3d.BodyShape
import com.ashrdev.aznd.ui.body3d.BodyTendons
import com.ashrdev.aznd.ui.body3d.BodyWork
import com.ashrdev.aznd.ui.body3d.DeformedBody
import com.ashrdev.aznd.ui.body3d.LeReader
import io.github.erkko68.filament.toBytes
import kotlin.math.sqrt

/**
 * Takes the full model along with the draft while a shape changes. Every vertex hangs on a triangle of [draft]. A new shape is the last finished figure plus what
 * the draft has moved since then, and its normals turn with those of the draft: nothing changes but what the slider changes, and the figure that is worked out
 * afterwards takes over without a jump. [hook] is the triangle of every vertex and [weight] the shares of its second and third corner.
 */
internal class BodyCarrier(private val draft: BodyAsset, private val hook: IntArray, private val weight: FloatArray) {
    /** Where the corners of the triangles are in [steps]. */
    private val corner = IntArray(hook.size * 3) { draft.indices[hook[it / 3] * 3 + it % 3] * STEP }

    /** For keeping it, see [read]. */
    fun toBytes(): ByteArray = hook.toBytes() + weight.toBytes()

    /** The full model in [shape], which the draft has in [to]; [base] is a finished figure and [from] the draft in its shape. [full] is the model as it was read, if it was. */
    fun carry(base: BodyGpuFrame, from: DeformedBody, to: DeformedBody, shape: BodyShape, full: BodyAsset?): BodyGpuFrame {
        val step = steps(from, to)
        val n = hook.size
        val old = base.body.positions
        val positions = FloatArray(n * 3)
        val world = FloatArray(n * 3)
        BodyWork.ranges(n) { first, last ->
            for (v in first until last) {
                val a = corner[v * 3]
                val b = corner[v * 3 + 1]
                val c = corner[v * 3 + 2]
                val wb = weight[v * 2]
                val wc = weight[v * 2 + 1]
                val wa = 1f - wb - wc
                val x = old[v * 3] + wa * step[a] + wb * step[b] + wc * step[c]
                val y = old[v * 3 + 1] + wa * step[a + 1] + wb * step[b + 1] + wc * step[c + 1]
                val z = old[v * 3 + 2] + wa * step[a + 2] + wb * step[b + 2] + wc * step[c + 2]
                positions[v * 3] = x
                positions[v * 3 + 1] = y
                positions[v * 3 + 2] = z
                toWorld(world, v * 3, x, y, z)
            }
        }
        val sameTendons = base.shape?.let { it.abs == shape.abs && it.forms == shape.forms } == true
        val tendons = if (sameTendons || full == null) base.tendonBytes else BodyTendons.of(full, shape)?.toBytes() ?: base.tendonBytes
        val parts = base.body.asset.parts
        val boxes = BodyGpuFrame.boxesOf(parts, world)
        val body = DeformedBody(base.body.asset, positions, NONE, bounds(parts, boxes))
        return BodyGpuFrame(body, world.toBytes(), turned(base.tangentBytes, step), tendons, boxes) { turned(base.plainTangentBytes, step) }.also { it.base = base }
    }

    /** How far every vertex of the draft has moved and how its normal has turned, a quaternion in the world of the GPU. */
    private fun steps(from: DeformedBody, to: DeformedBody): FloatArray {
        val out = FloatArray(draft.vertexCount * STEP)
        val p = from.positions
        val q = to.positions
        val m = from.normals
        val n = to.normals
        BodyWork.ranges(draft.vertexCount) { first, last ->
            for (v in first until last) {
                val i = v * 3
                val o = v * STEP
                for (k in 0 until 3) out[o + k] = q[i + k] - p[i + k]
                // (x, z, -y) in the world
                val ax = m[i]; val ay = m[i + 2]; val az = -m[i + 1]
                val bx = n[i]; val by = n[i + 2]; val bz = -n[i + 1]
                val w = 1f + ax * bx + ay * by + az * bz
                // hardly turned, or turned right over, which only a fold does
                if (w > 2f - 1e-6f || w < 0.1f) {
                    out[o + 6] = 1f
                    continue
                }
                val x = ay * bz - az * by
                val y = az * bx - ax * bz
                val z = ax * by - ay * bx
                val l = sqrt(x * x + y * y + z * z + w * w)
                out[o + 3] = x / l
                out[o + 4] = y / l
                out[o + 5] = z / l
                out[o + 6] = w / l
            }
        }
        return out
    }

    /** The tangent frames [bytes] of the finished figure after they have turned with the draft. */
    private fun turned(bytes: ByteArray, step: FloatArray): ByteArray {
        val n = hook.size
        val out = ByteArray(n * 8)
        BodyWork.ranges(n) { first, last ->
            for (v in first until last) {
                val o = v * 8
                val a = corner[v * 3] + 3
                val b = corner[v * 3 + 1] + 3
                val c = corner[v * 3 + 2] + 3
                if (step[a + 3] == 1f && step[b + 3] == 1f && step[c + 3] == 1f) {
                    for (k in o until o + 8) out[k] = bytes[k]
                    continue
                }
                val wb = weight[v * 2]
                val wc = weight[v * 2 + 1]
                val wa = 1f - wb - wc
                val tx = wa * step[a] + wb * step[b] + wc * step[c]
                val ty = wa * step[a + 1] + wb * step[b + 1] + wc * step[c + 1]
                val tz = wa * step[a + 2] + wb * step[b + 2] + wc * step[c + 2]
                val tw = wa * step[a + 3] + wb * step[b + 3] + wc * step[c + 3]
                val x = short(bytes, o)
                val y = short(bytes, o + 2)
                val z = short(bytes, o + 4)
                val w = short(bytes, o + 6)
                val rx = tw * x + tx * w + ty * z - tz * y
                val ry = tw * y + ty * w + tz * x - tx * z
                val rz = tw * z + tz * w + tx * y - ty * x
                val rw = tw * w - tx * x - ty * y - tz * z
                // a negative last number would mean a mirrored frame
                val s = (if (rw < 0f) -32767f else 32767f) / sqrt(rx * rx + ry * ry + rz * rz + rw * rw).coerceAtLeast(1e-6f)
                put(out, o, round(rx * s))
                put(out, o + 2, round(ry * s))
                put(out, o + 4, round(rz * s))
                put(out, o + 6, round(rw * s).coerceAtLeast(1))
            }
        }
        return out
    }

    private fun short(b: ByteArray, at: Int): Float = ((b[at].toInt() and 0xFF) or (b[at + 1].toInt() shl 8)).toFloat()

    private fun round(x: Float): Int = (x + 32768.5f).toInt() - 32768

    private fun put(b: ByteArray, at: Int, v: Int) {
        b[at] = v.toByte()
        b[at + 1] = (v shr 8).toByte()
    }

    /** The box around the whole body, back from the world of the GPU. */
    private fun bounds(parts: List<BodyPart>, boxes: FloatArray): FloatArray {
        val used = parts.indices.filter { parts[it].vertexCount > 0 }
        fun low(k: Int) = used.minOf { boxes[it * 6 + k] - boxes[it * 6 + 3 + k] } + BodyGpuFrame.BOX_PAD
        fun high(k: Int) = used.maxOf { boxes[it * 6 + k] + boxes[it * 6 + 3 + k] } - BodyGpuFrame.BOX_PAD
        return floatArrayOf(low(0), -high(2), low(1), high(0), -low(2), high(1))
    }

    companion object {
        /** numbers a vertex of the draft has in [steps]: the way it went and its turn */
        private const val STEP = 7

        /** metres from its own muscle at which a vertex looks for another one */
        private const val FAR = 0.015f
        private val NONE = FloatArray(0)

        /** What [toBytes] gave, for the same [draft]. */
        fun read(draft: BodyAsset, bytes: ByteArray): BodyCarrier {
            val n = bytes.size / 12
            val r = LeReader(bytes)
            return BodyCarrier(draft, IntArray(n) { r.i32() }, r.floats(n * 2))
        }

        /**
         * Hangs every vertex of [full] on a near triangle of [draft] in the resting body, one that moves as it does: [draftProbe] and [fullProbe] are the positions
         * of both in one and the same grown shape and tell sheets apart that lie on each other. This takes a while.
         */
        fun hang(draft: BodyAsset, full: BodyAsset, draftProbe: FloatArray, fullProbe: FloatArray): BodyCarrier {
            val hook = IntArray(full.vertexCount)
            val weight = FloatArray(full.vertexCount * 2)
            val place = BodyDeformer.weldGroups(full)
            val normals = BodyDeformer.smoothNormals(full, full.positions, place)
            // where one region of a muscle ends and the next begins is not the same on every level
            val muscle = full.parts.map { muscleOf(it.name) }
            val hooks = draft.parts.groupBy { muscleOf(it.name) }.mapValues { Triangles(draft, it.value, draftProbe) }
            val all = Triangles(draft, draft.parts, draftProbe)
            for ((i, part) in full.parts.withIndex()) {
                val triangles = checkNotNull(hooks[muscle[i]]) { "the draft has no ${part.name}" }
                BodyWork.ranges(part.vertexCount) { from, to ->
                    val found = Triangles.Found()
                    val other = Triangles.Found()
                    for (v in part.vertexStart + from until part.vertexStart + to) {
                        val far = triangles.nearest(full.positions, normals, fullProbe, v * 3, found)
                        // a coarser level lacks some thin ends: they go with whatever lies there
                        val best = if (far > FAR && all.nearest(full.positions, normals, fullProbe, v * 3, other) < far * 0.3f) other else found
                        hook[v] = best.triangle
                        weight[v * 2] = best.v
                        weight[v * 2 + 1] = best.w
                    }
                }
            }
            // the parts of one muscle meet in the same points, which have to stay together
            val first = IntArray((place.maxOrNull() ?: -1) + 1) { -1 }
            val part = IntArray(full.vertexCount)
            full.parts.forEachIndexed { i, p -> part.fill(i, p.vertexStart, p.vertexStart + p.vertexCount) }
            for (v in place.indices) {
                val f = first[place[v]]
                if (f < 0) first[place[v]] = v
                else if (muscle[part[f]] == muscle[part[v]]) {
                    hook[v] = hook[f]
                    weight[v * 2] = weight[f * 2]
                    weight[v * 2 + 1] = weight[f * 2 + 1]
                }
            }
            return BodyCarrier(draft, hook, weight)
        }

        private fun muscleOf(part: String): String = BodyRig.stem(part) + (if (part.endsWith("_left")) "_left" else if (part.endsWith("_right")) "_right" else "")
    }
}

/** The triangles of one muscle of the resting model, sorted into cubes so that the nearest one to a place is found quickly; [probe] is the model in a grown shape. */
private class Triangles(asset: BodyAsset, private val parts: List<BodyPart>, private val probe: FloatArray) {
    class Found {
        var triangle = -1
        var v = 0f
        var w = 0f
    }

    private val pos = asset.positions
    private val idx = asset.indices
    private val low = FloatArray(3) { Float.MAX_VALUE }
    private val size = IntArray(3)
    private val start: IntArray
    private val inside: IntArray

    init {
        val high = FloatArray(3) { -Float.MAX_VALUE }
        for (p in parts) for (v in p.vertexStart until p.vertexStart + p.vertexCount) for (k in 0 until 3) {
            low[k] = minOf(low[k], pos[v * 3 + k])
            high[k] = maxOf(high[k], pos[v * 3 + k])
        }
        for (k in 0 until 3) size[k] = ((high[k] - low[k]) / CELL).toInt() + 1
        val count = IntArray(size[0] * size[1] * size[2] + 1)
        for (p in parts) for (t in p.triStart until p.triStart + p.triCount) cells(t) { count[it + 1]++ }
        for (c in 1 until count.size) count[c] += count[c - 1]
        start = count
        inside = IntArray(count.last())
        val at = count.copyOf()
        for (p in parts) for (t in p.triStart until p.triStart + p.triCount) cells(t) { inside[at[it]++] = t }
    }

    private inline fun cells(t: Int, use: (Int) -> Unit) {
        val a = idx[t * 3] * 3
        val b = idx[t * 3 + 1] * 3
        val c = idx[t * 3 + 2] * 3
        for (z in cell(minOf(pos[a + 2], pos[b + 2], pos[c + 2]), 2)..cell(maxOf(pos[a + 2], pos[b + 2], pos[c + 2]), 2)) {
            for (y in cell(minOf(pos[a + 1], pos[b + 1], pos[c + 1]), 1)..cell(maxOf(pos[a + 1], pos[b + 1], pos[c + 1]), 1)) {
                for (x in cell(minOf(pos[a], pos[b], pos[c]), 0)..cell(maxOf(pos[a], pos[b], pos[c]), 0)) use((z * size[1] + y) * size[0] + x)
            }
        }
    }

    private fun cell(at: Float, k: Int): Int = ((at - low[k]) / CELL).toInt().coerceIn(0, size[k] - 1)

    /** Finds the triangle nearest to the point at [i] in [p] that faces the same way and moves like it, to [grown]: a thin muscle has two sides. */
    fun nearest(p: FloatArray, normals: FloatArray, grown: FloatArray, i: Int, found: Found): Float {
        val cx = cell(p[i], 0)
        val cy = cell(p[i + 1], 1)
        val cz = cell(p[i + 2], 2)
        var best = measure(p, normals, grown, i, if (found.triangle < 0) parts[0].triStart else found.triangle, Float.MAX_VALUE, found)
        var ring = 0
        val most = maxOf(size[0], size[1], size[2])
        // what lies further out than the rings searched so far is at least that many cubes away
        while (ring <= most && best > (ring - 1) * CELL) {
            for (z in maxOf(cz - ring, 0)..minOf(cz + ring, size[2] - 1)) for (y in maxOf(cy - ring, 0)..minOf(cy + ring, size[1] - 1)) {
                val edge = z == cz - ring || z == cz + ring || y == cy - ring || y == cy + ring
                var x = cx - ring
                while (x <= cx + ring) {
                    if (x in 0 until size[0] && away(p, i, x, y, z) < best * best) {
                        val c = (z * size[1] + y) * size[0] + x
                        for (j in start[c] until start[c + 1]) best = minOf(best, measure(p, normals, grown, i, inside[j], best, found))
                    }
                    x += if (edge || ring == 0) 1 else 2 * ring
                }
            }
            ring++
        }
        return best
    }

    /** The square of the distance of a point to a cube. */
    private fun away(p: FloatArray, i: Int, x: Int, y: Int, z: Int): Float = off(p[i] - low[0], x) + off(p[i + 1] - low[1], y) + off(p[i + 2] - low[2], z)

    private fun off(at: Float, c: Int): Float = maxOf(c * CELL - at, at - (c + 1) * CELL, 0f).let { it * it }

    /** The distance to triangle [t], more when it faces away or moves elsewhere; notes the triangle in [found] when that is less than [best]. */
    private fun measure(p: FloatArray, normals: FloatArray, grown: FloatArray, i: Int, t: Int, best: Float, found: Found): Float {
        val a = idx[t * 3] * 3
        val b = idx[t * 3 + 1] * 3
        val c = idx[t * 3 + 2] * 3
        val ux = pos[b] - pos[a]; val uy = pos[b + 1] - pos[a + 1]; val uz = pos[b + 2] - pos[a + 2]
        val vx = pos[c] - pos[a]; val vy = pos[c + 1] - pos[a + 1]; val vz = pos[c + 2] - pos[a + 2]
        val px = p[i] - pos[a]; val py = p[i + 1] - pos[a + 1]; val pz = p[i + 2] - pos[a + 2]
        val d1 = ux * px + uy * py + uz * pz
        val d2 = vx * px + vy * py + vz * pz
        val uu = ux * ux + uy * uy + uz * uz
        val uv = ux * vx + uy * vy + uz * vz
        val vv = vx * vx + vy * vy + vz * vz
        val d3 = d1 - uu
        val d4 = d2 - uv
        val d5 = d1 - uv
        val d6 = d2 - vv
        val va = d3 * d6 - d5 * d4
        val vb = d5 * d2 - d1 * d6
        val vc = d1 * d4 - d3 * d2
        var v = 0f
        var w = 0f
        if (d1 <= 0f && d2 <= 0f) Unit
        else if (d3 >= 0f && d4 <= d3) v = 1f
        else if (vc <= 0f && d1 >= 0f && d3 <= 0f) v = d1 / (d1 - d3)
        else if (d6 >= 0f && d5 <= d6) w = 1f
        else if (vb <= 0f && d2 >= 0f && d6 <= 0f) w = d2 / (d2 - d6)
        else if (va <= 0f && d4 - d3 >= 0f && d5 - d6 >= 0f) {
            w = (d4 - d3) / ((d4 - d3) + (d5 - d6))
            v = 1f - w
        } else {
            val s = 1f / (va + vb + vc)
            v = vb * s
            w = vc * s
        }
        val x = px - v * ux - w * vx
        val y = py - v * uy - w * vy
        val z = pz - v * uz - w * vz
        val d = sqrt(x * x + y * y + z * z)
        if (d >= best) return d
        val nx = uy * vz - uz * vy
        val ny = uz * vx - ux * vz
        val nz = ux * vy - uy * vx
        val facing = (nx * normals[i] + ny * normals[i + 1] + nz * normals[i + 2]) / sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-12f)
        var apart = 0f
        for (k in 0 until 3) {
            val here = (1f - v - w) * (probe[a + k] - pos[a + k]) + v * (probe[b + k] - pos[b + k]) + w * (probe[c + k] - pos[c + k])
            val e = grown[i + k] - p[i + k] - here
            apart += e * e
        }
        val far = d + AWAY * (FACING - facing).coerceAtLeast(0f) + APART * sqrt(apart)
        if (far < best) {
            found.triangle = t
            found.v = v
            found.w = w
        }
        return far
    }

    private companion object {
        /** metres */
        const val CELL = 0.008f

        /** the cosine between the normals below which a triangle counts as further away, by up to this many metres for each unit it is lower */
        const val FACING = 0.3f
        const val AWAY = 0.004f

        /** how much a metre between the moves of the two counts next to a metre between them at rest */
        const val APART = 0.5f
    }
}
