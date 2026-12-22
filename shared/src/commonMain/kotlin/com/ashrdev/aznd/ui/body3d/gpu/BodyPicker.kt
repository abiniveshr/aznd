package com.ashrdev.aznd.ui.body3d.gpu

import com.ashrdev.aznd.ui.body3d.BodyAsset
import com.ashrdev.aznd.ui.body3d.BodyPartInfo
import com.ashrdev.aznd.ui.body3d.DeformedBody
import kotlin.math.abs

/**
 * Finds the parts under a point of the view by casting a ray through the deformed mesh (Moller-Trumbore), skipping every part
 * whose box the ray misses. Works in the body's object space; the same camera frame the renderer was given tells where the ray starts.
 */
internal class BodyPicker(private val asset: BodyAsset) {
    private var boxesOf: DeformedBody? = null
    private val boxes = FloatArray(asset.parts.size * 6)
    private val hitT = FloatArray(asset.parts.size)

    private fun prepare(body: DeformedBody) {
        if (boxesOf === body) return
        val pos = body.positions
        for ((i, part) in asset.parts.withIndex()) {
            var x0 = Float.MAX_VALUE
            var y0 = Float.MAX_VALUE
            var z0 = Float.MAX_VALUE
            var x1 = -Float.MAX_VALUE
            var y1 = -Float.MAX_VALUE
            var z1 = -Float.MAX_VALUE
            for (v in part.vertexStart until part.vertexStart + part.vertexCount) {
                val x = pos[v * 3]
                val y = pos[v * 3 + 1]
                val z = pos[v * 3 + 2]
                if (x < x0) x0 = x
                if (y < y0) y0 = y
                if (z < z0) z0 = z
                if (x > x1) x1 = x
                if (y > y1) y1 = y
                if (z > z1) z1 = z
            }
            boxes[i * 6] = x0
            boxes[i * 6 + 1] = y0
            boxes[i * 6 + 2] = z0
            boxes[i * 6 + 3] = x1
            boxes[i * 6 + 4] = y1
            boxes[i * 6 + 5] = z1
        }
        boxesOf = body
    }

    /**
     * The parts the ray through pixel ([x], [y]) of a [width] x [height] view meets, front-most first: at most [PICK_MAX], all
     * within [PICK_DEPTH] metres of the first. Two parts of one muscle count once. [pickable] says which parts can be hit.
     */
    fun pickAll(
        body: DeformedBody,
        frame: BodyViewFrame,
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        pickable: (Int) -> Boolean
    ): List<BodyPartInfo> {
        if (body.asset !== asset || width < 1f || height < 1f) return emptyList()
        prepare(body)
        val ndx = (x / width * 2f - 1f) * frame.tanHalfFov * (width / height)
        val ndy = (1f - y / height * 2f) * frame.tanHalfFov
        var dx = frame.forward[0] + frame.right[0] * ndx + frame.up[0] * ndy
        var dy = frame.forward[1] + frame.right[1] * ndx + frame.up[1] * ndy
        var dz = frame.forward[2] + frame.right[2] * ndx + frame.up[2] * ndy
        val len = kotlin.math.sqrt(dx * dx + dy * dy + dz * dz)
        dx /= len
        dy /= len
        dz /= len
        val ox = frame.eye[0]
        val oy = frame.eye[1]
        val oz = frame.eye[2]
        val pos = body.positions
        val idx = asset.indices
        val found = ArrayList<Int>()
        for ((p, part) in asset.parts.withIndex()) {
            hitT[p] = Float.MAX_VALUE
            if (!pickable(p) || part.triCount == 0 || !hitsBox(p, ox, oy, oz, dx, dy, dz)) continue
            var best = Float.MAX_VALUE
            for (t in part.triStart until part.triStart + part.triCount) {
                val a = idx[t * 3] * 3
                val b = idx[t * 3 + 1] * 3
                val c = idx[t * 3 + 2] * 3
                val e1x = pos[b] - pos[a]
                val e1y = pos[b + 1] - pos[a + 1]
                val e1z = pos[b + 2] - pos[a + 2]
                val e2x = pos[c] - pos[a]
                val e2y = pos[c + 1] - pos[a + 1]
                val e2z = pos[c + 2] - pos[a + 2]
                val px = dy * e2z - dz * e2y
                val py = dz * e2x - dx * e2z
                val pz = dx * e2y - dy * e2x
                val det = e1x * px + e1y * py + e1z * pz
                if (abs(det) < 1e-12f) continue
                val inv = 1f / det
                val sx = ox - pos[a]
                val sy = oy - pos[a + 1]
                val sz = oz - pos[a + 2]
                val u = (sx * px + sy * py + sz * pz) * inv
                if (u < 0f || u > 1f) continue
                val qx = sy * e1z - sz * e1y
                val qy = sz * e1x - sx * e1z
                val qz = sx * e1y - sy * e1x
                val v = (dx * qx + dy * qy + dz * qz) * inv
                if (v < 0f || u + v > 1f) continue
                val tt = (e2x * qx + e2y * qy + e2z * qz) * inv
                if (tt > 0f && tt < best) best = tt
            }
            if (best < Float.MAX_VALUE) {
                hitT[p] = best
                found += p
            }
        }
        found.sortBy { hitT[it] }
        val out = ArrayList<BodyPartInfo>()
        val seen = HashSet<Any>()
        val first = if (found.isEmpty()) 0f else hitT[found[0]]
        for (p in found) {
            if (hitT[p] - first > PICK_DEPTH) break
            val info = asset.parts[p].info
            if (!seen.add(info.muscle?.let { it to info.side } ?: info.name)) continue
            out += info
            if (out.size >= PICK_MAX) break
        }
        return out
    }

    private fun hitsBox(p: Int, ox: Float, oy: Float, oz: Float, dx: Float, dy: Float, dz: Float): Boolean {
        var t0 = 0f
        var t1 = Float.MAX_VALUE
        val o = floatArrayOf(ox, oy, oz)
        val d = floatArrayOf(dx, dy, dz)
        for (k in 0..2) {
            val lo = boxes[p * 6 + k] - BOX_PAD
            val hi = boxes[p * 6 + 3 + k] + BOX_PAD
            if (abs(d[k]) < 1e-9f) {
                if (o[k] < lo || o[k] > hi) return false
            } else {
                var a = (lo - o[k]) / d[k]
                var b = (hi - o[k]) / d[k]
                if (a > b) { val s = a; a = b; b = s }
                if (a > t0) t0 = a
                if (b < t1) t1 = b
                if (t0 > t1) return false
            }
        }
        return true
    }

    private companion object {
        const val PICK_DEPTH = 0.06f
        const val PICK_MAX = 8
        const val BOX_PAD = 0.005f
    }
}
