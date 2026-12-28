package com.ashrdev.aznd.ui.body3d

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Where a tape goes round the body: places on lines between two corners, and the direction it is square to. */
internal class TapeRing(val site: String, val square: FloatArray, val from: IntArray, val to: IntArray, val share: FloatArray)

/**
 * The outer forms of adults on the cage of the skin, in the stance of the resting model: for either sex three amounts of muscle by three amounts of weight. They are
 * known at the first [count] corners; the corners that were added for the soft parts lie between those.
 */
internal class SculptAsset(
    val count: Int,
    /** The first corners of the resting skin of a man, and what makes the head of a woman. */
    val base: FloatArray,
    val woman: FloatArray,
    /** The corners that differ from one form to another, and what of each goes by the neck, chest, waist, hips, upper arm, forearm, thigh and calf. */
    val at: IntArray,
    val parts: FloatArray,
    /** Offsets from the resting skin, sex by muscle by weight. */
    val forms: Array<FloatArray>,
    /** The two ends of every bone the skin goes by, and four of the bones for every corner. */
    val joints: FloatArray,
    val bone: ByteArray,
    val pull: ByteArray,
    val rings: List<TapeRing>,
    /** How the corners that are not old ones as they were come from the old ones. */
    private val rows: IntArray,
    private val ends: IntArray,
    private val from: IntArray,
    private val share: FloatArray
) {
    /** The whole cage of [size] corners from what the first have. */
    fun refine(x: FloatArray, size: Int): FloatArray {
        val out = FloatArray(size * 3)
        x.copyInto(out, 0, 0, count * 3)
        var e = 0
        for (r in rows.indices) {
            val v = rows[r] * 3
            for (k in v until v + 3) out[k] = 0f
            while (e < ends[r]) {
                for (k in 0 until 3) out[v + k] += x[from[e] * 3 + k] * share[e]
                e++
            }
        }
        return out
    }

    companion object {
        const val PARTS = 8

        fun read(r: LeReader, bytes: ByteArray, base: FloatArray, woman: FloatArray, bone: ByteArray, pull: ByteArray): SculptAsset {
            fun next(size: Int) = bytes.copyOfRange(r.pos, r.pos + size).also { r.pos += size }
            val n = r.i32()
            val entries = r.i32()
            val rows = IntArray(n) { r.u16() }
            val ends = next(n).let { b -> var sum = 0; IntArray(n) { sum += b[it].toInt() and 0xFF; sum } }
            val from = IntArray(entries) { r.u16() }
            val share = FloatArray(entries) { r.i16() / 16000f }
            val half = r.i32()
            val left = IntArray(half) { r.u16() }
            val right = IntArray(half) { r.u16() }
            val parts = next(half * PARTS)
            val two = (0 until half).filter { right[it] != left[it] }.toIntArray()
            val at = left + IntArray(two.size) { right[two[it]] }
            fun source(i: Int) = if (i < half) i else two[i - half]
            val raw = Array(18) { FloatArray(half * 3) { r.i16() / 100000f } }
            // the right side is the mirror image; every form but the middle one is given by how it differs from that
            val forms = Array(18) { f ->
                val middle = raw[f / 9 * 9 + 4]
                FloatArray(at.size * 3) { i ->
                    val o = source(i / 3) * 3 + i % 3
                    (raw[f][o] + if (f % 9 == 4) 0f else middle[o]) * if (i / 3 >= half && i % 3 == 0) -1f else 1f
                }
            }
            val bones = r.u8()
            val joints = r.floats(bones * 6)
            val rings = List(r.u8()) {
                val site = r.string(r.u8())
                val square = r.floats(3)
                val m = r.u16()
                val a = IntArray(m)
                val b = IntArray(m)
                val f = FloatArray(m)
                for (i in 0 until m) {
                    a[i] = r.u16()
                    b[i] = r.u16()
                    f[i] = r.f32()
                }
                TapeRing(site, square, a, b, f)
            }
            return SculptAsset(base.size / 3, base, woman, at, FloatArray(at.size * PARTS) { (parts[source(it / PARTS) * PARTS + it % PARTS].toInt() and 0xFF) / 255f }, forms, joints, bone, pull, rings, rows, ends, from, share)
        }
    }
}

/** What the outer surface has to come to at every tape, in centimetres: [whole] with the fat, [fat] of it the fat, [usual] and [usualFat] the same for the average. */
internal class TapeAim(val whole: Float, val fat: Float, val usual: Float, val usualFat: Float)

/** A part of the model that keeps its form: how its bones went, as one turn, stretch and shift. */
internal class BonePiece(private val rows: IntArray, rest: FloatArray) {
    private val middle = FloatArray(3)
    private val from: DoubleArray

    /** Turns the sums of a step into the three columns of the stretch. */
    private val solve: DoubleArray

    init {
        for (v in rows) for (k in 0..2) middle[k] += rest[v * 3 + k] / rows.size
        from = DoubleArray(rows.size * 3) { (rest[rows[it / 3] * 3 + it % 3] - middle[it % 3]).toDouble() }
        val m = DoubleArray(9)
        for (i in rows.indices) for (a in 0..2) for (b in 0..2) m[a * 3 + b] += from[i * 3 + a] * from[i * 3 + b]
        val c = { a: Int, b: Int, d: Int, e: Int -> m[a] * m[b] - m[d] * m[e] }
        val det = m[0] * c(4, 8, 5, 7) - m[1] * c(3, 8, 5, 6) + m[2] * c(3, 7, 4, 6)
        solve = doubleArrayOf(
            c(4, 8, 5, 7), c(2, 7, 1, 8), c(1, 5, 2, 4), c(5, 6, 3, 8), c(0, 8, 2, 6), c(2, 3, 0, 5), c(3, 7, 4, 6), c(1, 6, 0, 7), c(0, 4, 1, 3)
        ).also { for (i in it.indices) it[i] /= det }
    }

    /** For the vertices [now]: the middle it had, nine numbers of the stretch and the middle it has. */
    fun step(now: FloatArray): FloatArray {
        val to = DoubleArray(3)
        for (v in rows) for (k in 0..2) to[k] += now[v * 3 + k].toDouble() / rows.size
        val s = DoubleArray(9)
        for (i in rows.indices) for (a in 0..2) for (b in 0..2) s[a * 3 + b] += (now[rows[i] * 3 + a] - to[a]) * from[i * 3 + b]
        val out = FloatArray(15)
        for (k in 0..2) {
            out[k] = middle[k]
            out[12 + k] = to[k].toFloat()
        }
        for (a in 0..2) for (b in 0..2) out[3 + a * 3 + b] = (s[a * 3] * solve[b] + s[a * 3 + 1] * solve[3 + b] + s[a * 3 + 2] * solve[6 + b]).toFloat()
        return out
    }
}

/**
 * The outer form of a body. Every part of it is a mixture of the sculpted forms, chosen by its tape and by how much of that is fat; what a tape asks for beyond them
 * the part grows round its bone, with everything on it, so it stays one limb. The bones of the deformed model carry it.
 */
internal class OuterBody(private val asset: SkinAsset, body: BodyAsset) {
    private val sculpt = asset.sculpt
    private val count = sculpt.count
    private val rest = sculpt.base
    private val pieces: List<BonePiece>
    private val bones = sculpt.joints.size / 6

    /** The place of a corner among those that change, -1 for the others. */
    private val slot = IntArray(count) { -1 }.also { s -> for (i in sculpt.at.indices) s[sculpt.at[i]] = i }

    /** How high every corner is, for whether the pelvis, the loins or the ribs carry it, and what the joints of the arms and legs have of it. */
    private val upper = FloatArray(count) { rest[it * 3 + 2] }
    private val beside = FloatArray(count * 4) { i ->
        val v = i / 4 * 3
        val j = LIMBS[i % 4] * 6
        val wide = if (i % 4 < 2) 0.12f else 0.10f
        val x = rest[v] - sculpt.joints[j]
        val y = rest[v + 1] - sculpt.joints[j + 1]
        val z = rest[v + 2] - sculpt.joints[j + 2]
        exp(-(x * x + y * y + z * z) / (wide * wide))
    }

    /** The ring of an upper arm, laid again where a tape goes: round the thickest of it, a little below the middle of the arm. */
    private fun raised(ring: TapeRing, arm: BodyUpperArm): TapeRing {
        val side = if (ring.site.endsWith("_l")) 0 else 1
        val top = arm.on(side, 0f)
        val middle = arm.on(side, ARM_TAPE)
        val along = FloatArray(3) { middle[it] - top[it] }
        val long = length(along)
        for (k in 0..2) along[k] /= long
        val square = ring.square
        fun on(v: Int) = (0..2).sumOf { ((rest[v * 3 + it] - middle[it]) * along[it]).toDouble() }.toFloat()
        fun off(v: Int) = sqrt((0..2).sumOf { (rest[v * 3 + it] - middle[it] - along[it] * on(v)).let { d -> (d * d).toDouble() } }.toFloat())
        fun over(v: Int) = (0..2).sumOf { ((rest[v * 3 + it] - middle[it]) * square[it]).toDouble() }.toFloat()
        // as far from the bone as the ring of the file reaches, and a little more, so that nothing of the trunk is in it
        val reach = ring.from.maxOf { off(it) } * 1.15f
        val near = (0 until count).filter { abs(on(it)) < 0.05f && off(it) < reach && asset.armed[it] > 0.5f }
        val a1 = unit(FloatArray(3) { (if (it == 1) 1f else 0f) - square[1] * square[it] })
        val a2 = floatArrayOf(square[1] * a1[2] - square[2] * a1[1], square[2] * a1[0] - square[0] * a1[2], square[0] * a1[1] - square[1] * a1[0])
        // round the arm, in every direction the outermost place on a short line between two corners
        val far = FloatArray(AROUND)
        val from = IntArray(AROUND) { -1 }
        val to = IntArray(AROUND)
        val share = FloatArray(AROUND)
        for (a in near) {
            val u = over(a)
            if (u >= 0f) continue
            for (b in near) {
                val w = over(b)
                if (w < 0f || (0..2).sumOf { (rest[a * 3 + it] - rest[b * 3 + it]).let { d -> (d * d).toDouble() } } > 0.045 * 0.045) continue
                val f = u / (u - w)
                var x = 0f
                var y = 0f
                for (k in 0..2) {
                    val d = rest[a * 3 + k] * (1f - f) + rest[b * 3 + k] * f - middle[k]
                    x += d * a1[k]
                    y += d * a2[k]
                }
                val sector = (((atan2(y, x) / (2f * PI.toFloat()) + 1f) % 1f) * AROUND).toInt().coerceIn(0, AROUND - 1)
                val out = x * x + y * y
                if (out > far[sector]) {
                    far[sector] = out
                    from[sector] = a
                    to[sector] = b
                    share[sector] = f
                }
            }
        }
        val found = (0 until AROUND).filter { from[it] >= 0 }
        if (found.size < AROUND / 2) return ring
        return TapeRing(ring.site, square, IntArray(found.size) { from[found[it]] }, IntArray(found.size) { to[found[it]] }, FloatArray(found.size) { share[found[it]] })
    }

    /** The line the trunk widens about: its depth at the rings of neck, chest, waist and hips. */
    private val axisZ: FloatArray
    private val axisY: FloatArray
    private val rings = SITES.map { s -> sculpt.rings.first { it.site == s }.let { if (s.startsWith("upper_arm")) raised(it, body.upperArm) else it } }
    private val ringCorners: IntArray

    init {
        val under = body.positions
        pieces = PIECES.map { names ->
            val rows = ArrayList<Int>()
            for (p in body.parts) if (p.name in names) for (v in p.vertexStart until p.vertexStart + p.vertexCount) rows += v
            check(rows.size > 20) { "no ${names.first()} in the model" }
            BonePiece(rows.toIntArray(), under)
        }
        val trunk = listOf(3, 2, 1, 0).map { rings[it] }
        fun mean(r: TapeRing, k: Int) = r.from.indices.sumOf { (rest[r.from[it] * 3 + k] * (1f - r.share[it]) + rest[r.to[it] * 3 + k] * r.share[it]).toDouble() }.toFloat() / r.from.size
        axisZ = FloatArray(4) { mean(trunk[it], 2) }
        axisY = FloatArray(4) { i -> trunk[i].let { r -> r.from.indices.let { all -> (all.minOf { rest[r.from[it] * 3 + 1] } + all.maxOf { rest[r.from[it] * 3 + 1] }) / 2f } } }
        ringCorners = rings.flatMap { it.from.toList() + it.to.toList() }.distinct().toIntArray()
    }

    /** How the bones lie: for the pelvis, the ribs and every other bone where a point of it was, the turn with its stretch, and where that point is. */
    private class Frame(val moves: Array<FloatArray>, val away: Array<FloatArray>)

    private fun frame(points: FloatArray, size: Float): Frame {
        val steps = pieces.map { it.step(points) }
        val moves = Array(bones + 2) { FloatArray(15) }
        fun trunk(to: FloatArray, m: FloatArray) {
            val r = turn(m)
            val along = sqrt(m[5] * m[5] + m[8] * m[8] + m[11] * m[11])
            m.copyInto(to)
            for (a in 0..2) for (b in 0..2) to[3 + a * 3 + b] = r[a * 3 + b] * if (b == 2) along else size
        }
        trunk(moves[0], steps[0])
        trunk(moves[bones], steps[1])
        trunk(moves[bones + 1], steps[bones + 1])
        for (b in 1 until bones) {
            val m = steps[b + 1]
            val to = moves[b]
            // the head, the hands and the feet go with their bones as those are
            if (b % 6 == 1 || b % 6 == 4) {
                m.copyInto(to)
                continue
            }
            val a = b * 6
            val u = FloatArray(3) { sculpt.joints[a + 3 + it] - sculpt.joints[a + it] }
            val long = length(u)
            val start = moved(m, sculpt.joints[a], sculpt.joints[a + 1], sculpt.joints[a + 2])
            val w = moved(m, sculpt.joints[a + 3], sculpt.joints[a + 4], sculpt.joints[a + 5]).also { for (k in 0..2) it[k] -= start[k] }
            val now = length(w)
            for (k in 0..2) {
                u[k] /= long
                w[k] /= now
            }
            val r = turn(m)
            val on = FloatArray(3) { r[it * 3] * u[0] + r[it * 3 + 1] * u[1] + r[it * 3 + 2] * u[2] }
            straighten(r, on, w)
            for (k in 0..2) {
                to[k] = sculpt.joints[a + k]
                to[12 + k] = start[k]
            }
            for (i in 0..2) for (k in 0..2) to[3 + i * 3 + k] = size * r[i * 3 + k] + (now / long - size) * w[i] * u[k]
        }
        val away = Array(4) { i ->
            val a = LIMBS[i] * 6
            val z = ease((sculpt.joints[a + 2] - 0.97f) / 0.20f)
            val low = moved(moves[0], sculpt.joints[a], sculpt.joints[a + 1], sculpt.joints[a + 2])
            val high = moved(moves[bones], sculpt.joints[a], sculpt.joints[a + 1], sculpt.joints[a + 2])
            val there = moved(moves[LIMBS[i]], sculpt.joints[a], sculpt.joints[a + 1], sculpt.joints[a + 2])
            FloatArray(3) { there[it] - low[it] * (1f - z) - high[it] * z }
        }
        return Frame(moves, away)
    }

    /** What every part is: its share of muscle and of weight, and how much it grows beyond that, by its place in [SITES]. */
    class Mixture {
        val muscle = FloatArray(13) { 0.3f }
        val weight = FloatArray(13) { 0.5f }
        val grown = FloatArray(13)
    }

    /** Finds the mixture that has the tapes [aims] of [SITES] on the bones of [points] for a body [size] times the resting one. */
    fun solve(points: FloatArray, sex: Float, size: Float, aims: Array<TapeAim>): Mixture {
        val mix = Mixture()
        val f = frame(points, size)
        val normals = rings.mapIndexed { i, r -> f.moves[RING_BONES[i].let { if (it < 0) bones else it }].let { m -> FloatArray(3) { k -> m[3 + k * 3] * r.square[0] + m[4 + k * 3] * r.square[1] + m[5 + k * 3] * r.square[2] }.also { val l = length(it); for (k in 0..2) it[k] /= l } } }
        for (i in aims.indices) {
            val a = aims[i]
            val muscle = ln((a.whole - a.fat).coerceAtLeast(1f) / (a.usual - a.usualFat))
            val fat = ln(a.fat.coerceAtLeast(0.05f) / a.usualFat)
            mix.muscle[i] = (0.32f + muscle - 0.36f * fat).coerceIn(0f, if (i == 0) 0.6f else 1f)
        }
        val at = FloatArray(count * 3)
        fun ratio(i: Int) = aims[i].whole / (hull(rings[i], normals[i], at) * 100f)
        for (round in 0 until ROUNDS * 2) {
            for (v in ringCorners) place(v, sex, mix, f, at)
            for (i in aims.indices) {
                val off = ln(ratio(i))
                if (round < ROUNDS) mix.weight[i] = (mix.weight[i] + off * 1.7f).coerceIn(0f, if (i == 0) 0.8f else 1f + 0.35f * (1f - 2f * mix.muscle[i]).coerceAtLeast(0f))
                else if (i < 12) mix.grown[i] = (1f + mix.grown[i]) * exp(off * 0.9f) - 1f
                else mix.grown[i] = (mix.grown[i] + off * 1.2f).coerceIn(-0.12f, 0.6f)
            }
        }
        return mix
    }

    /** The cage of the skin for [mix]. [head] moves its first corners at rest. */
    fun cage(points: FloatArray, sex: Float, size: Float, mix: Mixture, head: FloatArray?): FloatArray {
        val f = frame(points, size)
        fun of(mix: Mixture) = FloatArray(count * 3).let { at ->
            BodyWork.ranges(count) { a, b -> for (v in a until b) place(v, sex, mix, f, at, head) }
            sculpt.refine(at, asset.cageCount)
        }
        val whole = of(mix)
        val most = mix.grown.maxOf { abs(it) }
        if (most < CALM) return whole
        // what is grown far beyond the sculpts goes over from part to part without a step
        val plain = of(Mixture().also { mix.muscle.copyInto(it.muscle); mix.weight.copyInto(it.weight) })
        val more = FloatArray(whole.size) { whole[it] - plain[it] }
        val even = asset.coarse.links.even(more, 3, (8f + 50f * (most - CALM)).toInt().coerceAtMost(40), 0.6f)
        return FloatArray(whole.size) { plain[it] + even[it] }
    }

    /** What the tapes say on [skin], whose first vertices are the corners of the cage, in centimetres. */
    fun tapes(skin: FloatArray, points: FloatArray, size: Float): FloatArray {
        val f = frame(points, size)
        return FloatArray(rings.size) { i ->
            val m = f.moves[RING_BONES[i].let { if (it < 0) bones else it }]
            val r = rings[i].square
            val n = FloatArray(3) { k -> m[3 + k * 3] * r[0] + m[4 + k * 3] * r[1] + m[5 + k * 3] * r[2] }
            val l = length(n)
            for (k in 0..2) n[k] /= l
            hull(rings[i], n, skin) * 100f
        }
    }

    /** Takes [skin] out or in along [up] by what its tapes [got] are short of [aims], alike all round each part. */
    fun close(skin: FloatArray, up: FloatArray, aims: Array<TapeAim>, got: FloatArray) {
        val by = FloatArray(asset.cageCount * 3)
        val first = FloatArray(count * 3)
        for (i in sculpt.at.indices) {
            val left = rest[sculpt.at[i] * 3] >= 0f
            var sum = 0f
            for (p in 0 until SculptAsset.PARTS) {
                val s = if (p < 4) p else 4 + (p - 4) * 2 + if (left) 0 else 1
                sum += sculpt.parts[i * SculptAsset.PARTS + p] * (aims[s].whole - got[s]) / 200f / PI.toFloat()
            }
            first[sculpt.at[i] * 3] = sum.coerceIn(-CLOSES, CLOSES)
        }
        sculpt.refine(first, asset.cageCount).copyInto(by)
        val all = asset.subdivision.apply(asset.coarse.links.even(by, 3, 8, 0.6f))
        for (v in 0 until skin.size / 3) for (k in v * 3 until v * 3 + 3) skin[k] += up[k] * all[v * 3]
    }

    private fun place(v: Int, sex: Float, mix: Mixture, f: Frame, out: FloatArray, head: FloatArray? = null) {
        val o = v * 3
        val left = rest[o] >= 0f
        var x = rest[o]
        var y = rest[o + 1]
        var z = rest[o + 2]
        val s = slot[v]
        if (s < 0) {
            x += sculpt.woman[o] * sex
            y += sculpt.woman[o + 1] * sex
            z += sculpt.woman[o + 2] * sex
        } else {
            var muscle = 0f
            var weight = 0f
            for (p in 0 until SculptAsset.PARTS) {
                val w = sculpt.parts[s * SculptAsset.PARTS + p]
                if (w == 0f) continue
                val i = if (p < 4) p else 4 + (p - 4) * 2 + if (left) 0 else 1
                muscle += mix.muscle[i] * w
                weight += mix.weight[i] * w
            }
            for (a in 0..2) {
                val m = share(a, muscle)
                if (m == 0f) continue
                for (b in 0..2) {
                    val w = m * share(b, weight)
                    if (w == 0f) continue
                    for (g in 0..1) {
                        val c = w * if (g == 0) 1f - sex else sex
                        if (c == 0f) continue
                        val form = sculpt.forms[g * 9 + a * 3 + b]
                        x += form[s * 3] * c
                        y += form[s * 3 + 1] * c
                        z += form[s * 3 + 2] * c
                    }
                }
            }
        }
        if (head != null) {
            x += head[o]
            y += head[o + 1]
            z += head[o + 2]
        }
        // growth round the bones, in the stance of the resting model
        var gx = 0f
        var gy = 0f
        var gz = 0f
        for (k in 0..3) {
            val w = (sculpt.pull[v * 4 + k].toInt() and 0xFF) / 255f
            if (w == 0f) continue
            val b = sculpt.bone[v * 4 + k].toInt()
            if (b == 0) {
                val g = w * trunkGrowth(z, mix)
                gx += x * g
                gy += (y - curve(axisZ, axisY, z)) * g
                continue
            }
            if (b == 1) {
                val g = w * mix.grown[0] * (1f - ease((z - 0.40f * y - 1.475f) / 0.05f))
                gx += x * g
                gy += (y - curve(axisZ, axisY, z)) * g
                continue
            }
            val a = b * 6
            val ux = sculpt.joints[a + 3] - sculpt.joints[a]
            val uy = sculpt.joints[a + 4] - sculpt.joints[a + 1]
            val uz = sculpt.joints[a + 5] - sculpt.joints[a + 2]
            val rx = x - sculpt.joints[a]
            val ry = y - sculpt.joints[a + 1]
            val rz = z - sculpt.joints[a + 2]
            val t = ((rx * ux + ry * uy + rz * uz) / (ux * ux + uy * uy + uz * uz))
            val c = t.coerceIn(0f, 1f)
            val g = w * limbGrowth(b, t, mix)
            gx += (rx - ux * c) * g
            gy += (ry - uy * c) * g
            gz += (rz - uz * c) * g
        }
        x += gx
        y += gy
        z += gz
        var px = 0f
        var py = 0f
        var pz = 0f
        for (k in 0..3) {
            val w = (sculpt.pull[v * 4 + k].toInt() and 0xFF) / 255f
            if (w == 0f) continue
            val b = sculpt.bone[v * 4 + k].toInt()
            fun add(m: FloatArray, w: Float) {
                val dx = x - m[0]
                val dy = y - m[1]
                val dz = z - m[2]
                px += w * (m[12] + m[3] * dx + m[4] * dy + m[5] * dz)
                py += w * (m[13] + m[6] * dx + m[7] * dy + m[8] * dz)
                pz += w * (m[14] + m[9] * dx + m[10] * dy + m[11] * dz)
            }
            if (b != 0) add(f.moves[b], w)
            else {
                val u = upper[v]
                val low = 1f - ease((u - 0.94f) / 0.11f)
                val high = ease((u - 1.07f) / 0.12f)
                if (low > 0f) add(f.moves[0], w * low)
                if (low + high < 1f) add(f.moves[bones + 1], w * (1f - low - high))
                if (high > 0f) add(f.moves[bones], w * high)
                for (i in 0..3) {
                    val g = beside[v * 4 + i] * w
                    px += f.away[i][0] * g
                    py += f.away[i][1] * g
                    pz += f.away[i][2] * g
                }
            }
        }
        out[o] = px
        out[o + 1] = py
        out[o + 2] = pz
    }

    private fun share(which: Int, v: Float): Float = when (which) {
        0 -> max(0f, 1f - 2f * v)
        1 -> if (v <= 0.5f) 2f * v else 2f - 2f * v
        else -> max(0f, 2f * v - 1f)
    }

    private fun trunkGrowth(z: Float, mix: Mixture): Float {
        val g = mix.grown
        val thigh = (g[8] + g[9]) / 2f
        return curve(HEIGHTS, floatArrayOf(0.4f * g[3] + 0.4f * thigh, g[3], 0.5f * (g[3] + g[2]), g[2], 0.45f * g[2] + 0.55f * g[1], g[1], 0.75f * g[1] + 0.5f * g[12], 0.35f * g[1] + 0.25f * g[0] + 0.5f * g[12], g[0]), z)
    }

    private fun limbGrowth(bone: Int, t: Float, mix: Mixture): Float {
        val g = mix.grown
        val side = if (bone < 8) 0 else 1
        fun joint(a: Float, b: Float) = JOINT * (a + b) / 2f
        return when ((bone - 2) % 6) {
            0 -> curve(UPPER_ARM, floatArrayOf(0.60f * g[4 + side] + 0.15f * g[1] + g[12], g[4 + side], 0.84f * g[4 + side], joint(g[4 + side], g[6 + side])), t)
            1 -> curve(FOREARM, floatArrayOf(joint(g[4 + side], g[6 + side]), g[6 + side], 0.62f * g[6 + side], 0.12f * g[6 + side]), t)
            2 -> 0.10f * g[6 + side].coerceIn(-0.5f, 1.8f)
            3 -> curve(THIGH, floatArrayOf(0.70f * g[8 + side] + 0.25f * g[3], g[8 + side], 0.92f * g[8 + side] - 0.13f * mix.muscle[8 + side] * mix.weight[8 + side].coerceAtMost(1f), joint(g[8 + side], g[10 + side])), t)
            4 -> curve(CALF, floatArrayOf(joint(g[8 + side], g[10 + side]), g[10 + side], 0.45f * g[10 + side], 0.10f * g[10 + side]), t)
            else -> 0.10f * g[10 + side].coerceIn(-0.5f, 1.2f)
        }
    }

    /** The length of the outer line round a ring on [skin], seen along [n], in metres. */
    private fun hull(ring: TapeRing, n: FloatArray, skin: FloatArray): Float {
        val a = if (abs(n[2]) < 0.9f) floatArrayOf(-n[1], n[0], 0f) else floatArrayOf(0f, n[2], -n[1])
        val l = length(a)
        for (k in 0..2) a[k] /= l
        val b = floatArrayOf(n[1] * a[2] - n[2] * a[1], n[2] * a[0] - n[0] * a[2], n[0] * a[1] - n[1] * a[0])
        val m = ring.from.size
        val x = FloatArray(m)
        val y = FloatArray(m)
        for (i in 0 until m) {
            val p = ring.from[i] * 3
            val q = ring.to[i] * 3
            val f = ring.share[i]
            for (k in 0..2) {
                val c = skin[p + k] * (1f - f) + skin[q + k] * f
                x[i] += c * a[k]
                y[i] += c * b[k]
            }
        }
        val order = (0 until m).sortedWith { i, j -> if (x[i] != x[j]) x[i].compareTo(x[j]) else y[i].compareTo(y[j]) }
        var sum = 0f
        val line = IntArray(m + 1)
        for (way in 0..1) {
            var size = 0
            for (e in 0 until m) {
                val i = if (way == 0) order[e] else order[m - 1 - e]
                while (size > 1) {
                    val p = line[size - 2]
                    val q = line[size - 1]
                    if ((x[q] - x[p]) * (y[i] - y[p]) - (y[q] - y[p]) * (x[i] - x[p]) > 0f) break
                    size--
                }
                line[size++] = i
            }
            for (e in 1 until size) sum += hypot(x[line[e]] - x[line[e - 1]], y[line[e]] - y[line[e - 1]])
        }
        return sum
    }

    private fun moved(m: FloatArray, x: Float, y: Float, z: Float): FloatArray =
        FloatArray(3) { m[12 + it] + m[3 + it * 3] * (x - m[0]) + m[4 + it * 3] * (y - m[1]) + m[5 + it * 3] * (z - m[2]) }

    private fun unit(a: FloatArray): FloatArray = length(a).let { l -> FloatArray(3) { a[it] / l } }

    private fun length(a: FloatArray): Float = sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2]).coerceAtLeast(1e-9f)

    /** The turn in the stretch of the step [m]. */
    private fun turn(m: FloatArray): FloatArray {
        var r = FloatArray(9) { m[3 + it] }
        repeat(12) {
            val c = floatArrayOf(
                r[4] * r[8] - r[5] * r[7], r[5] * r[6] - r[3] * r[8], r[3] * r[7] - r[4] * r[6],
                r[2] * r[7] - r[1] * r[8], r[0] * r[8] - r[2] * r[6], r[1] * r[6] - r[0] * r[7],
                r[1] * r[5] - r[2] * r[4], r[2] * r[3] - r[0] * r[5], r[0] * r[4] - r[1] * r[3]
            )
            val det = r[0] * c[0] + r[1] * c[1] + r[2] * c[2]
            r = FloatArray(9) { (r[it] + c[it] / det) / 2f }
        }
        return r
    }

    /** Turns [r] further by the shortest way that brings [from] to [to]. */
    private fun straighten(r: FloatArray, from: FloatArray, to: FloatArray) {
        val v = floatArrayOf(from[1] * to[2] - from[2] * to[1], from[2] * to[0] - from[0] * to[2], from[0] * to[1] - from[1] * to[0])
        val c = 1f + from[0] * to[0] + from[1] * to[1] + from[2] * to[2]
        val k = floatArrayOf(0f, -v[2], v[1], v[2], 0f, -v[0], -v[1], v[0], 0f)
        val q = FloatArray(9) { i -> (if (i % 4 == 0) 1f else 0f) + k[i] + (0..2).sumOf { (k[i / 3 * 3 + it] * k[it * 3 + i % 3]).toDouble() }.toFloat() / c }
        val old = r.copyOf()
        for (i in 0..2) for (j in 0..2) r[i * 3 + j] = q[i * 3] * old[j] + q[i * 3 + 1] * old[3 + j] + q[i * 3 + 2] * old[6 + j]
    }

    companion object {
        /** The tapes in the order of the parts, the left before the right, and then the one round the shoulders, which only the root of the arms answers. */
        val SITES = listOf("neck", "chest", "waist", "hips", "upper_arm_l", "upper_arm_r", "forearm_l", "forearm_r", "thigh_l", "thigh_r", "calf_l", "calf_r", "shoulders")

        /** The bone each ring turns with, -1 the ribs. */
        private val RING_BONES = intArrayOf(-1, -1, -1, 0, 2, 8, 3, 9, 5, 11, 6, 12, -1)
        private const val ROUNDS = 7

        /** What the joint between two stretches has of their growth. */
        private const val JOINT = 0.62f

        /** The directions a tape that is laid again is looked for in. */
        private const val AROUND = 32

        /** The share of the upper arm, from the shoulder, where its tape goes round. */
        private const val ARM_TAPE = 0.54f

        /** The height of the resting model, metres. */
        const val REST_HEIGHT = 1.7137f

        /** The most the skin is moved for a tape, metres. */
        private const val CLOSES = 0.022f

        /** From this growth on it is evened out. */
        private const val CALM = 0.10f

        /** The bones that hang on the trunk: both upper arms, then both thighs. */
        private val LIMBS = intArrayOf(2, 8, 5, 11)

        private val HEIGHTS = floatArrayOf(0.76f, 0.87f, 0.95f, 1.06f, 1.15f, 1.262f, 1.36f, 1.43f, 1.475f)
        private val UPPER_ARM = floatArrayOf(0f, 0.52f, 0.76f, 1f)
        private val FOREARM = floatArrayOf(0f, 0.22f, 0.62f, 1f)
        private val THIGH = floatArrayOf(0f, 0.25f, 0.55f, 1f)
        private val CALF = floatArrayOf(0f, 0.28f, 0.70f, 1f)

        /** The bones behind the pelvis, the ribs, the head and then each limb, left first. */
        private val PIECES = listOf(listOf("pelvis"), listOf("rib_cage"), listOf("skull")) + listOf("left", "right").flatMap { s ->
            listOf(
                listOf("humerus_$s"), listOf("radius_$s", "ulna_$s"), listOf("hand_skeleton_$s"), listOf("femur_$s"), listOf("tibia_$s", "fibula_$s"),
                listOf("foot_skeleton_$s", "toe_bones_$s")
            )
        } + listOf(listOf("lumbar_spine"))

        fun ease(t: Float): Float = t.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }

        /** A smooth line through [y] at the rising [x] that never goes beyond them; level outside. */
        fun curve(x: FloatArray, y: FloatArray, at: Float): Float {
            if (at <= x[0]) return y[0]
            val last = x.size - 1
            if (at >= x[last]) return y[last]
            var i = 0
            while (at > x[i + 1]) i++
            fun slope(k: Int) = (y[k + 1] - y[k]) / (x[k + 1] - x[k])
            fun bend(k: Int): Float {
                if (k == 0 || k == last) return 0f
                val a = slope(k - 1)
                val b = slope(k)
                return if (a * b <= 0f) 0f else 2f * a * b / (a + b)
            }
            val h = x[i + 1] - x[i]
            val t = (at - x[i]) / h
            val t2 = t * t
            val t3 = t2 * t
            return (2f * t3 - 3f * t2 + 1f) * y[i] + (t3 - 2f * t2 + t) * h * bend(i) + (3f * t2 - 2f * t3) * y[i + 1] + (t3 - t2) * h * bend(i + 1)
        }
    }
}
