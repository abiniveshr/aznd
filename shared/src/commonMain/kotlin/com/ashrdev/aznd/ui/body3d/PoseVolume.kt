package com.ashrdev.aznd.ui.body3d

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * A muscle holds as much in every pose: one that is folded up gets thick, one that is drawn out gets thin. Bending alone presses it flat, so each gets back what it
 * lost where its flesh is, and gives away what it won.
 */
internal class PoseVolume(private val asset: BodyAsset, still: FloatArray) {
    /** [first] is the vertex that stands for all at the same place of the part, counted from its own first one. */
    private class Muscle(val part: BodyPart, val first: IntArray, val much: FloatArray, val volume: Float)

    private val muscles: List<Muscle> = run {
        val weld = BodyDeformer.weldGroups(asset)
        val t = asset.along
        val tendon = asset.extra?.tendon
        if (t == null) emptyList() else asset.parts.filter { !it.isBone && it.triCount > 0 }.mapNotNull { p ->
            val v = volume(still, p)
            if (abs(v) < LEAST) return@mapNotNull null
            val seen = HashMap<Int, Int>()
            Muscle(p, IntArray(p.vertexCount) { seen.getOrPut(weld[p.vertexStart + it]) { it } }, FloatArray(p.vertexCount) { i ->
                val k = p.vertexStart + i
                val x = t[k].coerceIn(0f, 1f)
                (0.12f + 3.52f * x * (1f - x)) * (1f - 0.9f * (tendon?.get(k) ?: 0f))
            }, v)
        }
    }

    /** What [part] encloses, less than 0 if it is inside out. */
    private fun volume(p: FloatArray, part: BodyPart): Float {
        val o = part.vertexStart * 3
        var sum = 0.0
        for (t in part.triStart until part.triStart + part.triCount) {
            val a = asset.indices[t * 3] * 3
            val b = asset.indices[t * 3 + 1] * 3
            val c = asset.indices[t * 3 + 2] * 3
            val ax = p[a] - p[o]; val ay = p[a + 1] - p[o + 1]; val az = p[a + 2] - p[o + 2]
            val bx = p[b] - p[o]; val by = p[b + 1] - p[o + 1]; val bz = p[b + 2] - p[o + 2]
            val cx = p[c] - p[o]; val cy = p[c + 1] - p[o + 1]; val cz = p[c + 2] - p[o + 2]
            sum += ax * (by * cz - bz * cy) + ay * (bz * cx - bx * cz) + az * (bx * cy - by * cx)
        }
        return (sum / 6.0).toFloat()
    }

    fun restore(points: FloatArray) {
        repeat(ROUNDS) {
            BodyWork.each(muscles) { m ->
                val p = m.part
                val up = FloatArray(p.vertexCount * 3)
                for (t in p.triStart until p.triStart + p.triCount) {
                    val a = asset.indices[t * 3] * 3
                    val b = asset.indices[t * 3 + 1] * 3
                    val c = asset.indices[t * 3 + 2] * 3
                    val ux = points[b] - points[a]; val uy = points[b + 1] - points[a + 1]; val uz = points[b + 2] - points[a + 2]
                    val vx = points[c] - points[a]; val vy = points[c + 1] - points[a + 1]; val vz = points[c + 2] - points[a + 2]
                    val x = (uy * vz - uz * vy) / 6f
                    val y = (uz * vx - ux * vz) / 6f
                    val z = (ux * vy - uy * vx) / 6f
                    for (k in intArrayOf(a, b, c)) {
                        val g = m.first[k / 3 - p.vertexStart] * 3
                        up[g] += x
                        up[g + 1] += y
                        up[g + 2] += z
                    }
                }
                var skin = 0f
                for (i in 0 until p.vertexCount) {
                    val g = i * 3
                    if (m.first[i] == i) skin += sqrt(up[g] * up[g] + up[g + 1] * up[g + 1] + up[g + 2] * up[g + 2]) * m.much[i]
                }
                val by = ((m.volume - volume(points, p)) / max(skin, 1e-6f)).coerceIn(-MOST, MOST) * STEP
                for (i in 0 until p.vertexCount) {
                    val v = (p.vertexStart + i) * 3
                    val g = m.first[i] * 3
                    val l = sqrt(up[g] * up[g] + up[g + 1] * up[g + 1] + up[g + 2] * up[g + 2])
                    if (l < 1e-12f) continue
                    for (k in 0..2) points[v + k] += up[g + k] / l * by * m.much[i]
                }
            }
        }
    }

    private companion object {
        /** m3: what is smaller than that is not worth it. */
        const val LEAST = 8e-6f
        const val ROUNDS = 3
        const val STEP = 0.8f

        /** Metres a round thickens a muscle at most. */
        const val MOST = 0.006f
    }
}
