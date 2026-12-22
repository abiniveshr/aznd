package com.ashrdev.aznd.ui.body3d

import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Fibre hatching of the muscles: for every muscle, the lines where evenly spaced planes along its length cut its surface
 * (iso-lines of the coordinate across the principal axis), so they run the way the fibres do. A segment joins a point
 * on the edge (a, b) at fraction [sa] with a point on the edge (c, d) at fraction [sc]; [tri] is the triangle it lies in.
 * Computed once from the rest pose; segments of one part are contiguous (see [partStart]).
 */
class BodyFibres(
    val a: IntArray,
    val b: IntArray,
    val sa: FloatArray,
    val c: IntArray,
    val d: IntArray,
    val sc: FloatArray,
    val tri: IntArray,
    val partStart: IntArray
) {
    val count: Int get() = a.size

    companion object {
        private const val SPACING = 0.012f
        private const val MAX_LINES = 10

        fun build(asset: BodyAsset): BodyFibres {
            val pa = ArrayList<Int>()
            val pb = ArrayList<Int>()
            val ps = ArrayList<Float>()
            val pc = ArrayList<Int>()
            val pd = ArrayList<Int>()
            val pt = ArrayList<Float>()
            val tr = ArrayList<Int>()
            val partStart = IntArray(asset.parts.size + 1)
            val pos = asset.positions
            val idx = asset.indices
            val field = FloatArray(asset.vertexCount)
            for ((pi, part) in asset.parts.withIndex()) {
                partStart[pi] = tr.size
                if (part.isBone) continue
                val axes = PartPca.of(asset, part)
                var lo = Float.MAX_VALUE
                var hi = -Float.MAX_VALUE
                for (v in part.vertexStart until part.vertexStart + part.vertexCount) {
                    val f = (pos[v * 3] - axes.centre[0]) * axes.minor[0] + (pos[v * 3 + 1] - axes.centre[1]) * axes.minor[1] +
                        (pos[v * 3 + 2] - axes.centre[2]) * axes.minor[2]
                    field[v] = f
                    if (f < lo) lo = f
                    if (f > hi) hi = f
                }
                val lines = ((hi - lo) / SPACING).roundToInt().coerceIn(1, MAX_LINES)
                val scale = (lines + 1) / (hi - lo).coerceAtLeast(1e-6f)
                for (v in part.vertexStart until part.vertexStart + part.vertexCount) field[v] = (field[v] - lo) * scale
                for (t in part.triStart until part.triStart + part.triCount) {
                    val v0 = idx[t * 3]
                    val v1 = idx[t * 3 + 1]
                    val v2 = idx[t * 3 + 2]
                    val g0 = field[v0]
                    val g1 = field[v1]
                    val g2 = field[v2]
                    val first = maxOf(1, floor(minOf(g0, g1, g2)).toInt() + 1)
                    val last = minOf(lines, floor(maxOf(g0, g1, g2)).toInt())
                    for (level in first..last) {
                        val l = level.toFloat()
                        var n = 0
                        var ea = 0
                        var eb = 0
                        var es = 0f
                        for (e in 0 until 3) {
                            val u = when (e) { 0 -> v0; 1 -> v1; else -> v2 }
                            val w = when (e) { 0 -> v1; 1 -> v2; else -> v0 }
                            val gu = field[u]
                            val gw = field[w]
                            if ((gu >= l) == (gw >= l)) continue
                            val s = (l - gu) / (gw - gu)
                            if (n == 0) {
                                ea = u
                                eb = w
                                es = s
                            } else {
                                pa.add(ea); pb.add(eb); ps.add(es)
                                pc.add(u); pd.add(w); pt.add(s)
                                tr.add(t)
                            }
                            n++
                        }
                    }
                }
            }
            partStart[asset.parts.size] = tr.size
            return BodyFibres(
                pa.toIntArray(), pb.toIntArray(), ps.toFloatArray(), pc.toIntArray(), pd.toIntArray(), pt.toFloatArray(),
                tr.toIntArray(), partStart
            )
        }
    }
}
