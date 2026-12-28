package com.ashrdev.aznd.ui.body3d

import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * The deformed muscles and bones as the surface the skin lies on: looks from outside along the normal of every vertex of the skin for the first one it meets. It is
 * asked anew for every body, since a muscle that grows or moves slides along under the skin.
 */
internal class OuterMuscles(private val asset: SkinAsset, body: BodyAsset) {
    private val tri = body.indices
    private val count = tri.size / 3

    /** What a triangle belongs to: 1 an arm, 0 the rest, 2 the deltoid, which both sides of the shoulder lie on. */
    private val kind = ByteArray(count).also { k ->
        for (p in body.parts) k.fill((if (p.name.startsWith("deltoid")) 2 else if (ARM.any { p.name.startsWith(it) }) 1 else 0).toByte(), p.triStart, p.triStart + p.triCount)
    }

    /** The triangles of one body in cells. */
    private class Cells(val points: FloatArray, val low: FloatArray, val nx: Int, val ny: Int, val nz: Int, val start: IntArray, val items: IntArray)

    private var last: Cells? = null

    private fun cells(points: FloatArray): Cells {
        last?.let { if (it.points === points) return it }
        val low = FloatArray(3) { Float.MAX_VALUE }
        val high = FloatArray(3) { -Float.MAX_VALUE }
        for (i in points.indices) {
            val k = i % 3
            if (points[i] < low[k]) low[k] = points[i]
            if (points[i] > high[k]) high[k] = points[i]
        }
        val nx = ((high[0] - low[0]) / CELL).toInt() + 1
        val ny = ((high[1] - low[1]) / CELL).toInt() + 1
        val nz = ((high[2] - low[2]) / CELL).toInt() + 1
        val start = IntArray(nx * ny * nz + 1)
        val box = IntArray(6)
        fun reach(t: Int) {
            for (k in 0..2) {
                val a = points[tri[t * 3] * 3 + k]
                val b = points[tri[t * 3 + 1] * 3 + k]
                val c = points[tri[t * 3 + 2] * 3 + k]
                box[k] = ((min(a, min(b, c)) - low[k]) / CELL).toInt()
                box[3 + k] = ((max(a, max(b, c)) - low[k]) / CELL).toInt()
            }
        }
        for (t in 0 until count) {
            reach(t)
            for (z in box[2]..box[5]) for (y in box[1]..box[4]) for (x in box[0]..box[3]) start[(z * ny + y) * nx + x + 1]++
        }
        for (i in 1 until start.size) start[i] += start[i - 1]
        val items = IntArray(start.last())
        val filled = start.copyOf()
        for (t in 0 until count) {
            reach(t)
            for (z in box[2]..box[5]) for (y in box[1]..box[4]) for (x in box[0]..box[3]) items[filled[(z * ny + y) * nx + x]++] = t
        }
        return Cells(points, low, nx, ny, nz, start, items).also { last = it }
    }

    /**
     * Metres the first muscle is above each vertex of [skin], seen from [above] metres outside along [up]; NaN where there is none near. With [whole] it is the mean
     * over the place of the vertex, no further down than [deep] below the highest, so that a cut narrower than the skin's own mesh is one even line all the same.
     */
    fun height(skin: FloatArray, up: FloatArray, points: FloatArray, above: Float, whole: FloatArray? = null, deep: Float = 0f): FloatArray {
        val cells = cells(points)
        val links = asset.fine.links
        val out = FloatArray(asset.count) { Float.NaN }
        BodyWork.ranges(asset.count) { from, to ->
            val part = FloatArray(12)
            for (v in from until to) {
                val foot = asset.solid[v] >= 1f
                if (asset.eye[v] || foot && !ankle(v)) continue
                val onArm = asset.armed[v] >= 0.5f
                val side = asset.rest[v * 3]
                val o = v * 3
                var far = look(cells, skin[o], skin[o + 1], skin[o + 2], up[o], up[o + 1], up[o + 2], above, onArm, side)
                if (foot && far > 0.014f) far = Float.NaN
                if (whole != null && whole[v] > 0f && !far.isNaN()) {
                    var n = 0
                    var most = far
                    for (e in links.start[v] until links.start[v + 1]) {
                        if (n == part.size) break
                        val u = links.next[e] * 3
                        val f = 0.4f
                        val x = look(
                            cells, skin[o] + (skin[u] - skin[o]) * f, skin[o + 1] + (skin[u + 1] - skin[o + 1]) * f, skin[o + 2] + (skin[u + 2] - skin[o + 2]) * f,
                            up[o] + (up[u] - up[o]) * f, up[o + 1] + (up[u + 1] - up[o + 1]) * f, up[o + 2] + (up[u + 2] - up[o + 2]) * f, above, onArm, side
                        )
                        part[n++] = x
                        if (x > most) most = x
                    }
                    var sum = max(far, most - deep)
                    for (i in 0 until n) sum += if (part[i].isNaN()) most - deep else max(part[i], most - deep)
                    far = sum / (n + 1)
                }
                out[v] = far
            }
        }
        return out
    }

    /** How far the first muscle under the place [x], [y], [z] is above it, looking against the way [ux], [uy], [uz]. */
    private fun look(c: Cells, x: Float, y: Float, z: Float, ux: Float, uy: Float, uz: Float, above: Float, onArm: Boolean, side: Float): Float {
        val points = c.points
        val dx = -ux
        val dy = -uy
        val dz = -uz
        val ox = x + ux * above
        val oy = y + uy * above
        val oz = z + uz * above
        var best = above + BELOW
        var step = 0f
        var last = -1
        while (step < best) {
            val cx = ((ox + dx * step - c.low[0]) / CELL).toInt()
            val cy = ((oy + dy * step - c.low[1]) / CELL).toInt()
            val cz = ((oz + dz * step - c.low[2]) / CELL).toInt()
            step += CELL * 0.45f
            if (cx !in 0 until c.nx || cy !in 0 until c.ny || cz !in 0 until c.nz) continue
            val here = (cz * c.ny + cy) * c.nx + cx
            if (here == last) continue
            last = here
            for (e in c.start[here] until c.start[here + 1]) {
                val t = c.items[e]
                val whose = kind[t].toInt()
                if (whose != 2 && (whose == 1) != onArm) continue
                val a = tri[t * 3] * 3
                val b = tri[t * 3 + 1] * 3
                val d = tri[t * 3 + 2] * 3
                val ax = points[b] - points[a]
                val ay = points[b + 1] - points[a + 1]
                val az = points[b + 2] - points[a + 2]
                val bx = points[d] - points[a]
                val by = points[d + 1] - points[a + 1]
                val bz = points[d + 2] - points[a + 2]
                val px = dy * bz - dz * by
                val py = dz * bx - dx * bz
                val pz = dx * by - dy * bx
                val det = ax * px + ay * py + az * pz
                // only what faces outwards
                if (det < 1e-12f) continue
                val sx = ox - points[a]
                val sy = oy - points[a + 1]
                val sz = oz - points[a + 2]
                val g = sx * px + sy * py + sz * pz
                if (g < 0f || g > det) continue
                val qx = sy * az - sz * ay
                val qy = sz * ax - sx * az
                val qz = sx * ay - sy * ax
                val h = dx * qx + dy * qy + dz * qz
                if (h < 0f || g + h > det) continue
                val far = (bx * qx + by * qy + bz * qz) / det
                if (far <= 0f || far >= best) continue
                // the other arm or leg is not under this skin, nor is what the ray only grazes
                if ((ox + dx * far) * side < 0f && square(ox + dx * far) > MIDDLE * MIDDLE) continue
                val cross = (ay * bz - az * by).let { it * it } + (az * bx - ax * bz).let { it * it } + (ax * by - ay * bx).let { it * it }
                if (det < GRAZES * sqrt(cross)) continue
                best = far
            }
        }
        return if (best < above + BELOW) above - best else Float.NaN
    }

    /** The heel and what is round the ankle go with the foot, but the bones there have skin over them all the same. */
    fun ankle(v: Int): Boolean = asset.limb[v] >= 4 && asset.rest[v * 3 + 1] > -0.02f

    /** How near every vertex of the resting skin lies to a bone that has next to nothing over it: 1 right over it, 0 from 2 cm on. */
    fun bony(body: BodyAsset): FloatArray {
        val places = HashMap<Int, ArrayList<FloatArray>>()
        fun key(x: Int, y: Int, z: Int) = ((x + 256) * 512 + y + 256) * 512 + z
        fun cell(x: Float) = kotlin.math.floor(x / NEAR).toInt()
        val p = body.positions
        for (part in body.parts) if (BARE.any { part.name.startsWith(it) }) for (t in part.triStart until part.triStart + part.triCount) {
            val a = tri[t * 3] * 3
            val b = tri[t * 3 + 1] * 3
            val c = tri[t * 3 + 2] * 3
            for (i in 0..4) for (j in 0..4 - i) {
                val g = i / 4f
                val h = j / 4f
                val at = FloatArray(3) { p[a + it] * (1f - g - h) + p[b + it] * g + p[c + it] * h }
                places.getOrPut(key(cell(at[0]), cell(at[1]), cell(at[2]))) { ArrayList() } += at
            }
        }
        val out = FloatArray(asset.count) { v ->
            var best = NEAR * NEAR
            val x = asset.rest[v * 3]
            val y = asset.rest[v * 3 + 1]
            val z = asset.rest[v * 3 + 2]
            for (i in -1..1) for (j in -1..1) for (k in -1..1) places[key(cell(x) + i, cell(y) + j, cell(z) + k)]?.forEach {
                best = min(best, square(it[0] - x) + square(it[1] - y) + square(it[2] - z))
            }
            1f - OuterBody.ease((sqrt(best) - 0.010f) / (NEAR - 0.010f))
        }
        return asset.fine.links.even(out, 1, 6, 0.6f)
    }

    private fun square(x: Float) = x * x

    companion object {
        private const val CELL = 0.012f

        /** How far inside the skin a muscle is looked for, metres. */
        private const val BELOW = 0.045f

        /** Beyond the middle by this much it is the other leg, and flatter than this a ray only grazes. */
        private const val MIDDLE = 0.004f
        private const val GRAZES = 0.25f

        /** The bones that lie right under the skin, and up to which distance they count, metres. */
        private val BARE = listOf("ulna", "patella", "tibia_", "clavicle", "scapula", "foot_skeleton", "fibula_")
        private const val NEAR = 0.020f

        /** What the parts of an arm begin with. */
        val ARM = listOf(
            "biceps", "triceps", "brachialis", "brachioradialis", "anconeus", "pronator", "supinator", "finger_flexors", "forearm_ext", "wrist_fl", "humerus", "radius",
            "ulna", "hand_", "thenar", "hypothenar", "interossei", "lumbricals", "adductor_pollicis"
        )
    }
}
