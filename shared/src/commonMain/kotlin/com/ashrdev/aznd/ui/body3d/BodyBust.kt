package com.ashrdev.aznd.ui.body3d

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The bust of a woman in a sports bra: what fills the garment, a smooth form without features of its own. It is something soft and heavy in a skin under tension
 * that has come to rest under the part of its weight that the bra does not carry.
 */
internal class BodyBust(private val asset: SkinAsset) {
    private val n = asset.count
    private val rest = asset.rest
    private val quads = asset.quads
    private val onArm = BooleanArray(n) { asset.kind[it].toInt() == 1 || asset.armed[it] > 0.4f }

    /** The triangles of the trunk that the outline is read from. */
    private val trunk: IntArray = ArrayList<Int>().also { out ->
        for (q in 0 until quads.size / 4) for (o in 0..1) {
            val t = intArrayOf(quads[q * 4], quads[q * 4 + 1 + o], quads[q * 4 + 2 + o])
            if (t.none { onArm[it] || asset.eye[it] } && t.minOf { rest[it * 3 + 2] } > 0.90f && t.maxOf { rest[it * 3 + 2] } < 1.50f) t.forEach { out += it }
        }
    }.toIntArray()
    private val lower: IntArray = (0 until n).filter { abs(asset.bra[it]) < 0.002f && rest[it * 3 + 2] < 1.25f && !onArm[it] }.toIntArray()
    private fun ease(t: Float): Float = t.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }

    private fun level(skin: FloatArray, of: IntArray): Float = (of.sumOf { skin[it * 3 + 2].toDouble() } / of.size).toFloat()

    /**
     * Puts [litres] on each side of [skin], for a body [size] times the average man's height. The hem goes down where a large form has to be held, and the skin
     * goes along with it.
     */
    fun dress(skin: FloatArray, litres: Float, size: Float, forms: Map<FatForm, Float>) {
        val down = BAND * (1f - exp(min(0f, DEEPER - litres) / 2.2f)) * size / WOMAN
        if (down > 5e-4f) lengthen(skin, level(skin, lower), down, size).copyInto(skin)
        swell(skin, litres, size, forms)
    }

    /** 0 for the lightest garment, 1 for the firmest. */
    private fun held(forms: Map<FatForm, Float>): Float = 0.5f + 0.5f * (forms[FatForm.BUST_SUPPORT] ?: 0f).coerceIn(-1f, 1f)

    private fun curve(k: Int, f: Float): Float = when (k) {
        0 -> (1f - f) * (1f - f) * (1f - f)
        1 -> 3f * f * f * f - 6f * f * f + 4f
        2 -> -3f * f * f * f + 3f * f * f + 3f * f + 1f
        else -> f * f * f
    } / 6f

    /** The vertices of the cage under the front of the garment, those of the left side and those of the right; the middle line belongs to both. */
    private val fronts: Array<IntArray> = Array(2) { side ->
        val sign = if (side == 0) 1f else -1f
        (0 until asset.cageCount).filter { v ->
            asset.bra[v] > 0.004f && !onArm[v] && rest[v * 3] * sign > -1e-4f && abs(atan2(rest[v * 3], -rest[v * 3 + 1])) < 1.45f && rest[v * 3 + 2] < 1.34f
        }.toIntArray()
    }

    /**
     * Both sides of a large bust. The garment is a skin under tension that is fast to the chest along its edge and has something soft and heavy in it: the pressure
     * grows downwards, every side keeps its litres, straps and band carry a part, and it lies on what is under it. Only the shape it comes to rest in is used.
     */
    private fun swell(skin: FloatArray, litres: Float, size: Float, forms: Map<FatForm, Float>) {
        val hem = level(skin, lower)
        val ground = Net(145, -PI.toFloat(), 2f * PI.toFloat() / 144f, hem - 0.28f)
        ground.cover(skin, false)
        ground.close()
        ground.soften(6)
        val sides = SIDES * (forms[FatForm.BUST_SIDES] ?: 0f)
        val count = asset.cageCount
        val moved = FloatArray(count * 3)
        for (side in 0..1) {
            val sign = if (side == 0) 1f else -1f
            val own = rest(skin, fronts[side], sign, (litres * (1f + if (side == 0) sides else -sides)).coerceAtLeast(0.02f), size / WOMAN, hem, ground, forms)
            for ((i, v) in fronts[side].withIndex()) {
                val share = if (abs(rest[v * 3]) < 1e-4f) 0.5f else 1f
                for (k in 0 until 3) moved[v * 3 + k] += own[i * 3 + k] * share
            }
        }
        val all = asset.subdivision.apply(asset.coarse.links.even(moved, 3, 5, 0.5f))
        for (i in all.indices) skin[i] += all[i]
        // what lies under the fabric has no relief of its own any more
        val even = asset.fine.links.even(skin, 3, 14, 0.6f)
        for (v in 0 until n) {
            val f = if (rest[v * 3 + 1] < 0.03f && !onArm[v]) ease((asset.bra[v] - 0.004f) / 0.020f) else 0f
            if (f > 0f) for (k in v * 3 until v * 3 + 3) skin[k] += (even[k] - skin[k]) * f
        }
    }

    /** How far the places [of] the garment on the side [sign] go until it is at rest. */
    private fun rest(skin: FloatArray, of: IntArray, sign: Float, litres: Float, s: Float, hem: Float, ground: Net, forms: Map<FatForm, Float>): FloatArray {
        fun of(f: FatForm) = (forms[f] ?: 0f).coerceIn(-1.6f, 1.6f)
        val held = held(forms)
        val sag = of(FatForm.BUST_DROP)
        val gap = of(FatForm.BUST_DISTANCE)
        val full = of(FatForm.BUST_FULLNESS)
        val wide = of(FatForm.BUST_WIDTH)
        val taper = of(FatForm.BUST_TAPER)
        val high = of(FatForm.BUST_HEIGHT)
        // how much the pressure grows over a tenth of a metre, and what holds against going out, down and aside
        val small = exp(-litres / 1.4f)
        val heavy = (1f + 1.1f * small) * 0.60f * exp(1.5f * (0.5f - held)) * exp((if (sag > 0f) 0.75f else 0.28f) * sag - (if (full > 0f) 0.30f else 0.55f) * full) / s
        val press = 0.035f * exp(0.75f * wide - 0.35f * taper + 0.8f * (held - 0.5f))
        val strap = 0.015f * exp(3f * (held - 0.5f)) * exp(-(if (sag > 0f) 0.9f else 0.6f) * sag)
        val hug = 0.004f + 0.022f * small + 0.012f * max(-gap, 0f)
        val seam = (0.10f + 0.16f * small) * exp(0.8f * gap)
        // a small one is moved by less, and one that is very heavy too
        val light = min((litres / 2.5f).pow(1f / 3f), sqrt(2.5f / litres))
        val pushX = (0.0004f * gap + 0.0005f * of(FatForm.BUST_TURN)) * s * light
        val pushZ = 0.0001f * full * s * light
        val m = of.size
        val links = asset.coarse.links
        val place = HashMap<Int, Int>(m * 2)
        for (i in 0 until m) place[of[i]] = i
        val middle = BooleanArray(m) { abs(rest[of[it] * 3]) < 1e-4f }
        val start = FloatArray(m * 3) { skin[of[it / 3] * 3 + it % 3] }
        for (i in 0 until m) if (middle[i]) start[i * 3] = 0f
        // the neighbours; on the middle line those on the other side are the mirror image of these
        val near = Array(m) { i ->
            val v = of[i]
            (links.start[v] until links.start[v + 1]).map { links.next[it] }.filter { rest[it * 3] * sign > -1e-4f }.map { place[it] ?: -1 }.toIntArray()
        }
        val share = Array(m) { i ->
            val v = of[i]
            (links.start[v] until links.start[v + 1]).map { links.next[it] }.filter { rest[it * 3] * sign > -1e-4f }.map { if (middle[i] && abs(rest[it * 3]) > 1e-4f) 2f else 1f }.let { w -> FloatArray(w.size) { w[it] / w.sum() } }
        }
        val faces = asset.cageQuads.let { q ->
            (0 until q.size / 4).filter { f -> (0..3).any { q[f * 4 + it] in place } && (0..3).sumOf { rest[q[f * 4 + it] * 3].toDouble() } * sign > 0 }.flatMap { f -> (0..3).map { q[f * 4 + it] } }.toIntArray()
        }
        val corner = IntArray(faces.size) { place[faces[it]] ?: -1 }
        // it lies on the front of the chest and not under the arm
        val beside = FloatArray(m) { i -> 
            val side = 1f - 0.9f * ease((abs(atan2(start[i * 3], -start[i * 3 + 1])) - 0.80f - 0.06f * gap - 0.10f * wide) / 0.45f)
            val x = (abs(start[i * 3]) / s - 0.085f) / 0.050f
            val z = ((start[i * 3 + 2] - hem) / s - 0.080f) / 0.050f
            // a narrow or tapered one has more of it in the middle of its base, a high one in the upper half
            side * exp((0.55f * taper - 0.45f * wide) * (1f - 0.5f * (x * x + z * z)).coerceIn(-1.5f, 1f) + 0.40f * high * z.coerceIn(-1.5f, 1.5f))
        }
        val back = FloatArray(m) { exp(-(start[it * 3] / (0.010f * s)).pow(2)) * seam }
        val u = FloatArray(m * 3)
        val speed = FloatArray(m * 3)
        val normal = FloatArray(m * 3)
        val under = FloatArray(m)
        val p = FloatArray(12)

        /** The normals at the places, as long as the areas they stand for, and litres. */
        fun measure(): Double {
            normal.fill(0f)
            var sum = 0.0
            for (f in 0 until faces.size / 4) {
                for (c in 0..3) {
                    val i = corner[f * 4 + c]
                    val v = faces[f * 4 + c] * 3
                    for (k in 0..2) p[c * 3 + k] = if (i < 0) skin[v + k] else start[i * 3 + k] + u[i * 3 + k]
                }
                val ax = p[6] - p[0]
                val ay = p[7] - p[1]
                val az = p[8] - p[2]
                val bx = p[9] - p[3]
                val by = p[10] - p[4]
                val bz = p[11] - p[5]
                val nx = (ay * bz - az * by) / 8f
                val ny = (az * bx - ax * bz) / 8f
                val nz = (ax * by - ay * bx) / 8f
                for (c in 0..3) corner[f * 4 + c].let { i ->
                    if (i >= 0) {
                        normal[i * 3] += nx
                        normal[i * 3 + 1] += ny
                        normal[i * 3 + 2] += nz
                    }
                }
                sum += nx.toDouble() * (p[0] + p[3] + p[6] + p[9]) + ny.toDouble() * (p[1] + p[4] + p[7] + p[10]) + nz.toDouble() * (p[2] + p[5] + p[8] + p[11] - 4f * hem)
            }
            return sum / 3.0 * 1000.0
        }
        val empty = measure()
        for (round in 0 until ROUNDS) {
            val wanted = litres * min(1f, (round + 1) / (ROUNDS * 0.5f))
            val next = u.copyOf()
            for (i in 0 until m) for (k in 0..2) {
                val o = i * 3 + k
                var mean = 0f
                for ((e, j) in near[i].withIndex()) if (j >= 0) mean += share[i][e] * u[j * 3 + k]
                var force = mean - u[o] - back[i] * u[o] * if (k == 2) 0.4f else 1f
                when (k) {
                    0 -> force += pushX * sign - hug * u[o]
                    1 -> force -= press * u[o]
                    else -> force += pushZ - strap * min(u[o], 0f)
                }
                next[o] = u[o] + speed[o] * 0.88f + force * 0.6f
            }
            val old = u.copyOf()
            next.copyInto(u)
            for (i in 0 until m) if (middle[i]) u[i * 3] = 0f
            val lack = (wanted - (measure() - empty)).toFloat() / 1000f
            var give = 0f
            var most = 0f
            for (i in 0 until m) {
                if (middle[i]) normal[i * 3] = 0f
                val q = normal[i * 3] * normal[i * 3] + normal[i * 3 + 1] * normal[i * 3 + 1] + normal[i * 3 + 2] * normal[i * 3 + 2]
                under[i] = (1f + heavy * (hem + 0.10f * s - start[i * 3 + 2] - u[i * 3 + 2]) / 0.1f).coerceAtLeast(0.1f) * beside[i]
                give += q * under[i]
                most = max(most, sqrt(q) * under[i])
            }
            var by = lack / give.coerceAtLeast(1e-12f)
            by *= min(1f, 0.03f * s / max(abs(by) * most, 1e-9f))
            for (i in 0 until m) {
                val o = i * 3
                for (k in o until o + 3) u[k] += normal[k] * under[i] * by
                if (middle[i]) u[o] = 0f
                else if ((start[o] + u[o]) * sign < 0.0008f) u[o] = 0.0008f * sign - start[o]
                val z = start[o + 2] + u[o + 2]
                if (z < hem + 0.01f) {
                    val x = start[o] + u[o]
                    val y = start[o + 1] + u[o + 1]
                    val r = hypot(x, y)
                    val least = ground.read(atan2(x, -y), z) + 0.004f
                    if (r < least && r > 0.01f) {
                        u[o] = x * least / r - start[o]
                        u[o + 1] = y * least / r - start[o + 1]
                    }
                }
                var l = 0f
                for (k in o until o + 3) {
                    speed[k] = u[k] - old[k]
                    l += speed[k] * speed[k]
                }
                val slow = min(1f, 0.006f * s / sqrt(l).coerceAtLeast(1e-9f))
                for (k in o until o + 3) speed[k] *= slow
            }
        }
        return u
    }

    /** How far the trunk reaches out from its axis at [turns] angles and [HIGH] heights from [foot] on; 0 is the front and the left of the figure is more. */
    private inner class Net(val turns: Int, val first: Float, val step: Float, val foot: Float) {
        var r = FloatArray(turns * HIGH)

        fun cover(p: FloatArray, seam: Boolean) {
            fun turnOf(v: Int): Float = atan2(p[v * 3], -p[v * 3 + 1]).let { if (seam && it < 0f) it + 2f * PI.toFloat() else it }
            for (t in 0 until trunk.size / 3) {
                val a = trunk[t * 3]
                val b = trunk[t * 3 + 1]
                val c = trunk[t * 3 + 2]
                val az = p[a * 3 + 2]
                val bz = p[b * 3 + 2]
                val cz = p[c * 3 + 2]
                val j0 = ceil((min(az, min(bz, cz)) - foot) / TALL).toInt().coerceAtLeast(0)
                val j1 = floor((max(az, max(bz, cz)) - foot) / TALL).toInt().coerceAtMost(HIGH - 1)
                if (j0 > j1) continue
                val at = turnOf(a)
                val bt = turnOf(b)
                val ct = turnOf(c)
                val bx = (bt - at).toDouble()
                val cx = (ct - at).toDouble()
                if (abs(bx) > 1.5 || abs(cx) > 1.5) continue
                val by = (bz - az).toDouble()
                val cy = (cz - az).toDouble()
                val det = bx * cy - by * cx
                if (abs(det) < 1e-13) continue
                val i0 = ceil((min(at, min(bt, ct)) - first) / step).toInt().coerceAtLeast(0)
                val i1 = floor((max(at, max(bt, ct)) - first) / step).toInt().coerceAtMost(turns - 1)
                if (i0 > i1) continue
                val ar = hypot(p[a * 3], p[a * 3 + 1])
                val br = hypot(p[b * 3], p[b * 3 + 1])
                val cr = hypot(p[c * 3], p[c * 3 + 1])
                for (i in i0..i1) for (j in j0..j1) {
                    val x = (first + i * step - at).toDouble()
                    val y = (foot + j * TALL - az).toDouble()
                    val g = (x * cy - y * cx) / det
                    val h = (bx * y - by * x) / det
                    if (g < -1e-5 || h < -1e-5 || g + h > 1.00001) continue
                    val far = (ar * (1.0 - g - h) + br * g + cr * h).toFloat()
                    if (far > r[i * HIGH + j]) r[i * HIGH + j] = far
                }
            }
        }

        /** Places that nothing covers take what is beside them. */
        fun close() {
            for (round in 0 until 40) {
                if (r.none { it == 0f }) return
                r = FloatArray(r.size) { o ->
                    if (r[o] > 0f) return@FloatArray r[o]
                    val i = o / HIGH
                    val j = o % HIGH
                    var sum = 0f
                    var count = 0
                    fun add(i: Int, j: Int) {
                        if (i !in 0 until turns || j !in 0 until HIGH || r[i * HIGH + j] <= 0f) return
                        sum += r[i * HIGH + j]
                        count++
                    }
                    add(i - 1, j)
                    add(i + 1, j)
                    add(i, j - 1)
                    add(i, j + 1)
                    if (count == 0) 0f else sum / count
                }
            }
        }

        fun soften(times: Int) = repeat(times) { r = softer(r) }

        fun softer(m: FloatArray): FloatArray = m.copyOf().also { out ->
            for (i in 1 until turns - 1) for (j in 1 until HIGH - 1) {
                val o = i * HIGH + j
                out[o] = (m[o] * 4f + m[o + HIGH] + m[o - HIGH] + m[o + 1] + m[o - 1]) / 8f
            }
        }

        fun read(turn: Float, z: Float): Float {
            val u = ((turn - first) / step).coerceIn(0f, turns - 1.001f)
            val v = ((z - foot) / TALL).coerceIn(0f, HIGH - 1.001f)
            val i = u.toInt()
            val j = v.toInt()
            var sum = 0f
            for (a in 0..3) {
                val w = curve(a, u - i)
                for (b in 0..3) sum += w * curve(b, v - j) * r[(i + a - 1).coerceIn(0, turns - 1) * HIGH + (j + b - 1).coerceIn(0, HIGH - 1)]
            }
            return sum
        }
    }

    /** The hem goes [down]: the skin of the trunk slides along itself, what is above it follows and what is under the shorts stays. */
    private fun lengthen(skin: FloatArray, hem: Float, down: Float, size: Float): FloatArray {
        val net = Net(145, -PI.toFloat(), 2f * PI.toFloat() / 144f, hem - 0.20f)
        net.cover(skin, false)
        net.cover(skin, true)
        for (j in 0 until HIGH) max(net.r[j], net.r[144 * HIGH + j]).let { net.r[j] = it; net.r[144 * HIGH + j] = it }
        net.close()
        net.soften(3)
        val low = hem - 0.162f * size / WOMAN
        val out = skin.copyOf()
        val squeezed = ease((down / (hem - low) - 0.35f) / 0.35f)
        for (v in 0 until n) {
            val o = v * 3
            if (rest[o + 2] <= 0.9f || rest[o + 2] >= 1.45f) continue
            val part = 1f - asset.armed[v]
            val z = skin[o + 2]
            val t = ((z - low) / (hem - low)).coerceIn(0f, 1f)
            val turn = atan2(skin[o], -skin[o + 1])
            // the band stays up at the back
            val front = 0.12f + 0.88f * ease((2.9f - abs(turn)) / 2.0f)
            // the armholes stay where the arms are
            val high = 0.20f - 0.11f * ease((abs(rest[o]) - 0.085f) / 0.045f)
            val by = (if (z < hem) t else 1f - ease((z - hem) / high)) * down * part * front
            if (by <= 1e-6f) continue
            // what is pushed together loses its own relief
            val own = if (z < hem && z > low) 1f - squeezed * ease(t / 0.05f) * part * front else 1f
            val r = net.read(turn, z - by) + (hypot(skin[o], skin[o + 1]) - net.read(turn, z)) * own
            out[o] = sin(turn) * r
            out[o + 1] = -cos(turn) * r
            out[o + 2] = z - by
        }
        return out
    }

    private companion object {
        /** The height of the average woman against the average man. */
        const val WOMAN = 0.9288f

        /** How much each side differs from the mean of both at the end of what is usual. */
        const val SIDES = 0.30f

        /** The rounds until the form rests. */
        const val ROUNDS = 280

        /** How much deeper the garment of a very large one is, and from how many litres on it is. */
        const val BAND = 0.070f
        const val DEEPER = 1.2f

        /** The net of [Net]: how many heights, and how far apart. */
        const val HIGH = 88
        const val TALL = 0.005f
    }
}
