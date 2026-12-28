package com.ashrdev.aznd.ui.body3d

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Skin as the elastic sheet it is. Every small patch of it wants to keep its size and form and may only turn; what lies under it holds it, firmly where it would lift off
 * or sink in and loosely along the surface, where skin slides. The rest follows for every movement of any joint: no patch is drawn out while the one beside it lies in
 * folds, and what the bones or a muscle do to one place is shared by all around it.
 */
internal class SkinSheet(private val start: IntArray, private val next: IntArray, private val count: Int) {
    /**
     * Brings [now] to rest. [still] is the sheet as it was made, [turns] how each point has turned so far, [to] where each is held, [up] which way is out there, [firm]
     * and [loose] how strongly it is held out of and along the surface next to the pull of one neighbour. [wish] is how each point would like to lie from each of its neighbours, where that is not as in [still].
     */
    fun settle(still: FloatArray, now: FloatArray, turns: FloatArray, to: FloatArray, up: FloatArray, firm: FloatArray, loose: FloatArray, rounds: Int = TURNS, wish: FloatArray? = null) {
        val x = now
        val q = FloatArray(count * 4) { turns[it] }
        val b = FloatArray(count * 3)
        val r = FloatArray(count * 3)
        val d = FloatArray(count * 3)
        val ad = FloatArray(count * 3)
        val scale = FloatArray(count) { v -> 1f / ((start[v + 1] - start[v]) + loose[v] + (firm[v] - loose[v]) / 3f + 1e-3f) }
        repeat(rounds) {
            turn(still, x, q, wish)
            BodyWork.ranges(count) { from, end ->
                val e = FloatArray(3)
                val g = FloatArray(3)
                for (v in from until end) {
                    var bx = 0f
                    var by = 0f
                    var bz = 0f
                    for (i in start[v] until start[v + 1]) {
                        val u = next[i]
                        for (k in 0..2) {
                            e[k] = (if (wish != null) wish[i * 3 + k] else still[v * 3 + k] - still[u * 3 + k]) * 0.5f
                            g[k] = e[k]
                        }
                        PoseBlend.turned(q, v * 4, e, 0)
                        PoseBlend.turned(q, u * 4, g, 0)
                        bx += e[0] + g[0]
                        by += e[1] + g[1]
                        bz += e[2] + g[2]
                    }
                    val o = v * 3
                    val n = (to[o] * up[o] + to[o + 1] * up[o + 1] + to[o + 2] * up[o + 2]) * (firm[v] - loose[v])
                    b[o] = bx + loose[v] * to[o] + n * up[o]
                    b[o + 1] = by + loose[v] * to[o + 1] + n * up[o + 1]
                    b[o + 2] = bz + loose[v] * to[o + 2] + n * up[o + 2]
                }
            }
            pull(x, ad, up, firm, loose)
            var rz = 0.0
            for (i in b.indices) {
                r[i] = b[i] - ad[i]
                d[i] = r[i] * scale[i / 3]
                rz += (r[i] * d[i]).toDouble()
            }
            for (step in 0 until STEPS) {
                if (rz < 1e-14) break
                pull(d, ad, up, firm, loose)
                var da = 0.0
                for (i in d.indices) da += (d[i] * ad[i]).toDouble()
                val a = (rz / da).toFloat()
                var left = 0.0
                for (i in d.indices) {
                    x[i] += a * d[i]
                    r[i] -= a * ad[i]
                    left += (r[i] * r[i] * scale[i / 3]).toDouble()
                }
                val c = (left / rz).toFloat()
                rz = left
                for (i in d.indices) d[i] = r[i] * scale[i / 3] + c * d[i]
            }
        }
        q.copyInto(turns)
    }

    private fun pull(x: FloatArray, out: FloatArray, up: FloatArray, firm: FloatArray, loose: FloatArray) {
        BodyWork.ranges(count) { from, end ->
            for (v in from until end) {
                val o = v * 3
                val a = start[v]
                val e = start[v + 1]
                val w = (e - a) + loose[v]
                var sx = w * x[o]
                var sy = w * x[o + 1]
                var sz = w * x[o + 2]
                for (i in a until e) {
                    val u = next[i] * 3
                    sx -= x[u]
                    sy -= x[u + 1]
                    sz -= x[u + 2]
                }
                val n = (x[o] * up[o] + x[o + 1] * up[o + 1] + x[o + 2] * up[o + 2]) * (firm[v] - loose[v])
                out[o] = sx + n * up[o]
                out[o + 1] = sy + n * up[o + 1]
                out[o + 2] = sz + n * up[o + 2]
            }
        }
    }

    /** The turn that takes the patch round each point of [still] best to the one in [x], found from the one it had. */
    private fun turn(still: FloatArray, x: FloatArray, q: FloatArray, wish: FloatArray?) {
        BodyWork.ranges(count) { from, end ->
            val m = FloatArray(9)
            val c = FloatArray(3)
            for (v in from until end) {
                m.fill(0f)
                for (i in start[v] until start[v + 1]) {
                    val u = next[i]
                    for (row in 0..2) {
                        val p = x[u * 3 + row] - x[v * 3 + row]
                        for (col in 0..2) m[row * 3 + col] += p * if (wish != null) -wish[i * 3 + col] else still[u * 3 + col] - still[v * 3 + col]
                    }
                }
                var size = 0f
                for (k in m) size += k * k
                if (size < 1e-16f) continue
                val by = 1f / sqrt(size)
                for (k in m.indices) m[k] *= by
                for (round in 0 until 6) {
                    var wx = 0f
                    var wy = 0f
                    var wz = 0f
                    var along = 0f
                    for (col in 0..2) {
                        c.fill(0f)
                        c[col] = 1f
                        PoseBlend.turned(q, v * 4, c, 0)
                        val ax = m[col]
                        val ay = m[3 + col]
                        val az = m[6 + col]
                        wx += c[1] * az - c[2] * ay
                        wy += c[2] * ax - c[0] * az
                        wz += c[0] * ay - c[1] * ax
                        along += c[0] * ax + c[1] * ay + c[2] * az
                    }
                    val f = 1f / (abs(along) + 1e-3f)
                    wx *= f
                    wy *= f
                    wz *= f
                    val l = sqrt(wx * wx + wy * wy + wz * wz)
                    if (l < 1e-5f) break
                    val h = (if (l > 1f) 1f else l) / 2f
                    val s = sin(h) / l
                    val cw = cos(h)
                    val dx = wx * s
                    val dy = wy * s
                    val dz = wz * s
                    val o = v * 4
                    val w0 = q[o]; val x0 = q[o + 1]; val y0 = q[o + 2]; val z0 = q[o + 3]
                    val w1 = cw * w0 - dx * x0 - dy * y0 - dz * z0
                    val x1 = cw * x0 + dx * w0 + dy * z0 - dz * y0
                    val y1 = cw * y0 - dx * z0 + dy * w0 + dz * x0
                    val z1 = cw * z0 + dx * y0 - dy * x0 + dz * w0
                    val n = 1f / sqrt(w1 * w1 + x1 * x1 + y1 * y1 + z1 * z1)
                    q[o] = w1 * n
                    q[o + 1] = x1 * n
                    q[o + 2] = y1 * n
                    q[o + 3] = z1 * n
                }
            }
        }
    }

    private companion object {
        const val TURNS = 10
        const val STEPS = 14
    }
}
