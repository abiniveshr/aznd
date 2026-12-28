package com.ashrdev.aznd.ui.body3d

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sqrt

/** Up to [MOST] bones for every vertex and how much of it goes by each; the shares of a vertex add up to 1. [straight] is how much of its way goes straight. */
internal class BoneShares(val count: Int, val bone: ShortArray, val share: FloatArray, val straight: FloatArray? = null) {
    companion object {
        const val MOST = 6

        /** The largest of [all], which has [width] numbers a vertex, one for each of [bones]. */
        fun of(count: Int, all: FloatArray, bones: IntArray): BoneShares {
            val width = bones.size
            val bone = ShortArray(count * MOST)
            val share = FloatArray(count * MOST)
            BodyWork.ranges(count) { from, to ->
                val taken = BooleanArray(width)
                for (v in from until to) {
                    taken.fill(false)
                    var sum = 0f
                    for (k in 0 until MOST) {
                        var best = -1
                        for (b in 0 until width) if (!taken[b] && (best < 0 || all[v * width + b] > all[v * width + best])) best = b
                        val w = max(0f, all[v * width + best] - 0.004f)
                        taken[best] = true
                        bone[v * MOST + k] = bones[best].toShort()
                        share[v * MOST + k] = w
                        sum += w
                    }
                    for (k in 0 until MOST) share[v * MOST + k] = if (sum > 0f) share[v * MOST + k] / sum else if (k == 0) 1f else 0f
                }
            }
            return BoneShares(count, bone, share)
        }
    }
}

/**
 * Bends a surface along with the bones. Turns are mixed as dual quaternions, which keep the round of a limb that twists, and a part of the way ([STRAIGHT]) goes
 * straight, which keeps the outside of a joint from swelling.
 */
internal class PoseBlend(private val bones: PosedBones) {
    private val real = FloatArray(bones.rig.count * 4)
    private val dual = FloatArray(bones.rig.count * 4)

    init {
        for (b in 0 until bones.rig.count) {
            val q = quaternion(bones.turn[b])
            q.copyInto(real, b * 4)
            val o = bones.carry(b, 0f, 0f, 0f)
            dual[b * 4] = -0.5f * (o[0] * q[1] + o[1] * q[2] + o[2] * q[3])
            dual[b * 4 + 1] = 0.5f * (o[0] * q[0] + o[1] * q[3] - o[2] * q[2])
            dual[b * 4 + 2] = 0.5f * (-o[0] * q[3] + o[1] * q[0] + o[2] * q[1])
            dual[b * 4 + 3] = 0.5f * (o[0] * q[2] - o[1] * q[1] + o[2] * q[0])
        }
    }

    /**
     * Takes vertices [from] until [to] of [points] to [out]; [turns] gets the quaternion each one turned by. [straight] says for a vertex how much of its way goes straight.
     */
    fun bend(points: FloatArray, shares: BoneShares, out: FloatArray, turns: FloatArray, from: Int, to: Int, straight: FloatArray? = null) {
        val most = BoneShares.MOST
        val origin = bones.rig.joint
        for (v in from until to) {
            val x = points[v * 3]
            val y = points[v * 3 + 1]
            val z = points[v * 3 + 2]
            var a0 = 0f; var a1 = 0f; var a2 = 0f; var a3 = 0f
            var b0 = 0f; var b1 = 0f; var b2 = 0f; var b3 = 0f
            var lx = 0f; var ly = 0f; var lz = 0f
            val lead = shares.bone[v * most] * 4
            for (k in 0 until most) {
                val w = shares.share[v * most + k]
                if (w <= 0f) break
                val bone = shares.bone[v * most + k].toInt()
                val q = bone * 4
                val s = if (real[q] * real[lead] + real[q + 1] * real[lead + 1] + real[q + 2] * real[lead + 2] + real[q + 3] * real[lead + 3] < 0f) -w else w
                a0 += s * real[q]; a1 += s * real[q + 1]; a2 += s * real[q + 2]; a3 += s * real[q + 3]
                b0 += s * dual[q]; b1 += s * dual[q + 1]; b2 += s * dual[q + 2]; b3 += s * dual[q + 3]
                val t = bones.turn[bone]
                val rx = x - origin[bone * 3]
                val ry = y - origin[bone * 3 + 1]
                val rz = z - origin[bone * 3 + 2]
                lx += w * (t[0] * rx + t[1] * ry + t[2] * rz + bones.place[bone * 3])
                ly += w * (t[3] * rx + t[4] * ry + t[5] * rz + bones.place[bone * 3 + 1])
                lz += w * (t[6] * rx + t[7] * ry + t[8] * rz + bones.place[bone * 3 + 2])
            }
            val l = 1f / sqrt(a0 * a0 + a1 * a1 + a2 * a2 + a3 * a3).coerceAtLeast(1e-9f)
            a0 *= l; a1 *= l; a2 *= l; a3 *= l
            b0 *= l; b1 *= l; b2 *= l; b3 *= l
            // the point turned, and the way in the dual part
            val cx = a2 * z - a3 * y + a0 * x
            val cy = a3 * x - a1 * z + a0 * y
            val cz = a1 * y - a2 * x + a0 * z
            val px = x + 2f * (a2 * cz - a3 * cy) + 2f * (a0 * b1 - b0 * a1 + a2 * b3 - a3 * b2)
            val py = y + 2f * (a3 * cx - a1 * cz) + 2f * (a0 * b2 - b0 * a2 + a3 * b1 - a1 * b3)
            val pz = z + 2f * (a1 * cy - a2 * cx) + 2f * (a0 * b3 - b0 * a3 + a1 * b2 - a2 * b1)
            val f = (straight ?: shares.straight)?.get(v) ?: STRAIGHT
            out[v * 3] = px + (lx - px) * f
            out[v * 3 + 1] = py + (ly - py) * f
            out[v * 3 + 2] = pz + (lz - pz) * f
            turns[v * 4] = a0
            turns[v * 4 + 1] = a1
            turns[v * 4 + 2] = a2
            turns[v * 4 + 3] = a3
        }
    }

    companion object {
        const val STRAIGHT = 0.35f

        fun quaternion(m: FloatArray): FloatArray {
            val t = m[0] + m[4] + m[8]
            val q = when {
                t > 0f -> floatArrayOf(1f + t, m[7] - m[5], m[2] - m[6], m[3] - m[1])
                m[0] > m[4] && m[0] > m[8] -> floatArrayOf(m[7] - m[5], 1f + m[0] - m[4] - m[8], m[1] + m[3], m[2] + m[6])
                m[4] > m[8] -> floatArrayOf(m[2] - m[6], m[1] + m[3], 1f + m[4] - m[0] - m[8], m[5] + m[7])
                else -> floatArrayOf(m[3] - m[1], m[2] + m[6], m[5] + m[7], 1f + m[8] - m[0] - m[4])
            }
            val l = sqrt(q[0] * q[0] + q[1] * q[1] + q[2] * q[2] + q[3] * q[3])
            return FloatArray(4) { q[it] / l }
        }

        /** Turns the direction at [n] + [o] by the quaternion at [q] + [i], in place. */
        fun turned(q: FloatArray, i: Int, n: FloatArray, o: Int) {
            val w = q[i]
            val a = q[i + 1]
            val b = q[i + 2]
            val c = q[i + 3]
            val x = n[o]
            val y = n[o + 1]
            val z = n[o + 2]
            val cx = b * z - c * y + w * x
            val cy = c * x - a * z + w * y
            val cz = a * y - b * x + w * z
            n[o] = x + 2f * (b * cz - c * cy)
            n[o + 1] = y + 2f * (c * cx - a * cz)
            n[o + 2] = z + 2f * (a * cy - b * cx)
        }
    }
}

/** How the parts of the model hang on the bones of [PoseRig]: as the file has it, with the twist of the long bones shared out. */
internal object ModelShares {
    fun of(asset: BodyAsset, rig: PoseRig): BoneShares {
        val n = asset.vertexCount
        val bone = ShortArray(n * BoneShares.MOST)
        val share = FloatArray(n * BoneShares.MOST)
        val split = TwistSplit(rig)
        val part = BooleanArray(n)
        val wing = BooleanArray(n)
        for (p in asset.parts) {
            if (p.isBone) part.fill(true, p.vertexStart, p.vertexStart + p.vertexCount)
            if (p.name.startsWith("latissimus")) wing.fill(true, p.vertexStart, p.vertexStart + p.vertexCount)
        }
        val all = FloatArray(rig.count)
        val order = IntArray(BoneShares.MOST)
        val spans = MuscleSpans(asset, rig)
        val straight = FloatArray(n) { PoseBlend.STRAIGHT }
        for (v in 0 until n) {
            all.fill(0f)
            for (k in 0..3) all[asset.boneIdx[v * 4 + k].toInt() and 0xFF] += (asset.boneW[v * 4 + k].toInt() and 0xFF) / 255f
            val span = spans.of(v)
            if (span != null) {
                spans.share(span, all, v)
                straight[v] = span.straight
            } else {
                if (wing[v]) split.release(all, 0, asset.positions[v * 3 + 2])
                split.apply(all, 0, asset.positions, v, part[v])
            }
            var sum = 0f
            for (k in order.indices) {
                var best = 0
                for (b in all.indices) if (all[b] > all[best]) best = b
                order[k] = best
                bone[v * BoneShares.MOST + k] = best.toShort()
                share[v * BoneShares.MOST + k] = all[best]
                sum += all[best]
                all[best] = 0f
            }
            for (k in order.indices) share[v * BoneShares.MOST + k] /= max(sum, 1e-6f)
        }
        return BoneShares(n, bone, share, straight)
    }
}

/** Shares what hangs on a long bone out between it and the ones in between that take a part of its twist, by the place along it. */
internal class TwistSplit(private val rig: PoseRig) {
    private val rest = PoseRig(rig.asset, rig.asset.positions)
    private fun along(bone: Int, p: FloatArray, v: Int): Float {
        val w = FloatArray(3) { rest.tip[bone * 3 + it] - rest.joint[bone * 3 + it] }
        val l = w[0] * w[0] + w[1] * w[1] + w[2] * w[2]
        return ((p[v * 3] - rest.joint[bone * 3]) * w[0] + (p[v * 3 + 1] - rest.joint[bone * 3 + 1]) * w[1] + (p[v * 3 + 2] - rest.joint[bone * 3 + 2]) * w[2]) / l
    }

    private val arm = PoseRig.END.map { rig.index("upper_arm$it") }
    private val high = PoseRig.END.map { rig.index("shoulder_half$it") }
    private val fore = PoseRig.END.map { rig.index("forearm$it") }
    private val low = PoseRig.END.map { rig.index("twist_low$it") }
    private val late = PoseRig.END.map { rig.index("twist_high$it") }
    private val hand = PoseRig.END.map { rig.index("hand$it") }
    private val thigh = PoseRig.END.map { rig.index("thigh$it") }
    private val hip = PoseRig.END.map { rig.index("hip_half$it") }
    private val radius = rig.asset.parts.filter { it.isBone && (it.name.startsWith("radius") || it.name.startsWith("ulna")) }

    /** The back below the armpit stays on the ribs when the arm goes up: only the top of the lat goes along with it. */
    fun release(all: FloatArray, o: Int, z: Float) {
        val keep = PoseRig.ease((z - 1.19f) / 0.13f)
        if (keep >= 1f) return
        for (s in 0..1) {
            val a = all[o + arm[s]] * (1f - keep)
            if (a <= 0f) continue
            all[o + arm[s]] -= a
            all[o + ribs] += a
        }
    }

    private val ribs = rig.index("spine_T9")

    /** [all] has the shares of the vertex [v] of [points] from [o] on. A [stiff] vertex belongs to a bone and is not bent. */
    fun apply(all: FloatArray, o: Int, points: FloatArray, v: Int, stiff: Boolean) {
        for (s in 0..1) {
            val a = all[o + arm[s]]
            if (a > 0f && !stiff) {
                val f = 1f - PoseRig.ease((along(arm[s], points, v) + 0.05f) / 0.55f)
                all[o + high[s]] += a * f
                all[o + arm[s]] -= a * f
            }
            val e = all[o + fore[s]]
            if (e > 0f) {
                val t = along(fore[s], points, v)
                if (stiff) {
                    // the spoke turns round the ulna, which stays
                    if (radius.firstOrNull { v >= it.vertexStart && v < it.vertexStart + it.vertexCount }?.name?.startsWith("ulna") == true) continue
                }
                val places = floatArrayOf(0.12f, 0.45f, 0.72f, 0.98f)
                val to = intArrayOf(fore[s], low[s], late[s], hand[s])
                all[o + fore[s]] = 0f
                // what bends with the hand is not on the forearm: beyond the last place it stays with the twist before it
                when {
                    t <= places[0] -> all[o + to[0]] += e
                    t >= places[2] -> all[o + to[2]] += e
                    else -> for (k in 0..1) if (t in places[k]..places[k + 1]) {
                        val f = (t - places[k]) / (places[k + 1] - places[k])
                        all[o + to[k]] += e * (1f - f)
                        all[o + to[k + 1]] += e * f
                        break
                    }
                }
            }
            val h = all[o + thigh[s]]
            if (h > 0f && !stiff) {
                val f = 1f - PoseRig.ease((along(thigh[s], points, v) + 0.05f) / 0.5f)
                all[o + hip[s]] += h * f
                all[o + thigh[s]] -= h * f
            }
        }
    }
}

/** The outer surface in a pose. What it goes by does not depend on the shape or the pose, so one of these serves every figure. */
internal class PoseSkin(private val asset: SkinAsset, private val body: BodyAsset, private val hitOn: IntArray, private val hitAt: FloatArray) {
    private val rig = PoseRig(body, body.positions)
    val shares: BoneShares

    init {
        val corners = asset.cageCount
        val width = rig.count
        var all = FloatArray(corners * width)
        val known = FloatArray(corners)
        val split = TwistSplit(rig)
        val head = rig.index("head")
        val fingers = rig.names.indices.filter { i -> rig.names[i].let { "_prox" in it || "_mid" in it || "_dist" in it || "thumb" in it } }.toSet()
        for (v in 0 until corners) {
            val o = v * width
            val limb = asset.limb[v].toInt()
            val x = asset.rest[v * 3]
            val z = asset.rest[v * 3 + 2]
            val solid = asset.solid[v]
            if (limb == 1 && solid > 0.5f || asset.eye[v]) {
                all[o + head] = 1f
                known[v] = 1f
            } else if (limb in 2..5 && solid > 0.55f) {
                if (limb <= 3) finger(all, o, v, PoseRig.END[limb - 2]) else {
                    // the toes bend across the ball of the foot
                    val (foot, toes) = FEET[limb - 4].map { rig.index(it) }
                    val way = PoseRig.unit(floatArrayOf(rig.tip[toes * 3] - rig.joint[toes * 3], rig.tip[toes * 3 + 1] - rig.joint[toes * 3 + 1], 0f))
                    val past = (x - rig.joint[toes * 3]) * way[0] + (asset.rest[v * 3 + 1] - rig.joint[toes * 3 + 1]) * way[1]
                    val f = PoseRig.ease((past + 0.014f) / 0.028f)
                    all[o + toes] = f
                    all[o + foot] = 1f - f
                }
                known[v] = 1f
            } else if (hitOn[v * 3] >= 0) {
                val f = hitAt[v * 2]
                val g = hitAt[v * 2 + 1]
                for (c in 0..2) {
                    val w = if (c == 0) 1f - f - g else if (c == 1) f else g
                    val u = hitOn[v * 3 + c]
                    for (k in 0..3) all[o + (body.boneIdx[u * 4 + k].toInt() and 0xFF)] += w * (body.boneW[u * 4 + k].toInt() and 0xFF) / 255f
                }
                // no part of one limb goes by the bones of another
                val armed = asset.armed[v]
                for (b in 0 until width) {
                    val name = rig.names[b]
                    val side = if (name.endsWith("_l")) 1 else if (name.endsWith("_r")) -1 else 0
                    if (side != 0 && side * x < -0.004f) all[o + b] = 0f
                    if (b in fingers) all[o + b] = 0f
                }
                known[v] = 1f
                if (armed > 0.02f && armed < 0.98f) known[v] = 0.35f
            }
        }
        // where nothing lies under the skin it goes by what is beside it, and everywhere the bones hand over little by little
        val wide = FloatArray(corners) { v ->
            val x = abs(asset.rest[v * 3])
            val z = asset.rest[v * 3 + 2]
            val shoulder = exp(-(((x - 0.17f) / 0.075f).let { it * it } + ((z - 1.35f) / 0.10f).let { it * it }))
            val hip = exp(-((z - 0.87f) / 0.09f).let { it * it }) * if (x < 0.24f) 1f else 0f
            max(shoulder, hip) * if (asset.solid[v] > 0.5f) 0f else 1f
        }
        // elbow and knee hand over within a few centimetres
        val hinge = FloatArray(corners) { v ->
            val z = asset.rest[v * 3 + 2]
            exp(-((z - if (asset.armed[v] > 0.5f) 1.095f else 0.435f) / 0.07f).let { it * it })
        }
        for (v in 0 until corners) for (b in 0 until width) all[v * width + b] *= known[v]
        val links = asset.coarse.links
        fun even(rounds: Int, share: (Int) -> Float) {
            val s = FloatArray(corners) { share(it) }
            repeat(rounds) {
                val old = all
                val new = FloatArray(old.size)
                BodyWork.ranges(corners) { from, to ->
                    for (v in from until to) {
                        val a = links.start[v]
                        val e = links.start[v + 1]
                        val f = if (e > a) s[v] else 0f
                        for (b in 0 until width) new[v * width + b] = old[v * width + b] * (1f - f)
                        for (i in a until e) {
                            val u = links.next[i] * width
                            for (b in 0 until width) new[v * width + b] += old[u + b] * f / (e - a)
                        }
                    }
                }
                all = new
            }
        }
        fun whole() {
            for (v in 0 until corners) {
                var sum = 0f
                for (b in 0 until width) sum += all[v * width + b]
                if (sum > 1e-6f) for (b in 0 until width) all[v * width + b] /= sum
            }
        }
        even(6) { if (known[it] >= 1f) 0.25f else 0.8f }
        whole()
        even(14) { if (asset.solid[it] > 0.6f) if (asset.limb[it].toInt() in 2..3) 0.05f else 0f else 0.5f - 0.38f * hinge[it] }
        even(46) { 0.62f * wide[it] }
        whole()
        for (v in 0 until corners) if (asset.armed[v] < 0.5f) split.release(all, v * width, asset.rest[v * 3 + 2])
        for (v in 0 until corners) if (asset.solid[v] < 0.9f) split.apply(all, v * width, asset.rest, v, false)
        // on to the vertices between the corners, three bones at a time
        val used = (0 until width).filter { b -> (0 until corners).any { all[it * width + b] > 0.01f } }.toIntArray()
        val n = asset.count
        val fine = FloatArray(n * used.size)
        for (first in used.indices step 3) {
            val some = asset.subdivision.apply(FloatArray(corners * 3) { i -> used.getOrNull(first + i % 3)?.let { all[i / 3 * width + it] } ?: 0f })
            for (v in 0 until n) for (k in 0..2) if (first + k < used.size) fine[v * used.size + first + k] = some[v * 3 + k]
        }
        shares = BoneShares.of(n, fine, used)
    }

    /** Gives the vertex [v] of a hand to the finger it is on, joint by joint, and to the palm before the knuckles. */
    private fun finger(all: FloatArray, o: Int, v: Int, end: String) {
        val p = FloatArray(3) { asset.rest[v * 3 + it] }
        var best = 0
        var least = Float.MAX_VALUE
        for ((f, chain) in FINGERS.withIndex()) for (part in chain) {
            val b = rig.index(part + end)
            val w = FloatArray(3) { rig.tip[b * 3 + it] - rig.joint[b * 3 + it] }
            val r = FloatArray(3) { p[it] - rig.joint[b * 3 + it] }
            val t = (PoseRig.dot(w, r) / PoseRig.dot(w, w)).coerceIn(0f, 1f)
            var d = 0f
            for (k in 0..2) d += (r[k] - w[k] * t).let { it * it }
            // the thumb is thicker than the others
            d = (sqrt(d) - if (f == 0) 0.004f else 0f).coerceAtLeast(0f).let { it * it }
            if (d < least) {
                least = d
                best = f
            }
        }
        val chain = FINGERS[best].map { rig.index(it + end) }
        // how far beyond each joint, along the bone that begins there
        fun past(b: Int): Float = rig.way(b).let { w -> (0..2).sumOf { ((p[it] - rig.joint[b * 3 + it]) * w[it]).toDouble() }.toFloat() }
        val thumb = best == 0
        val soft = if (thumb) 0.012f else 0.006f
        var left: Float
        val first = PoseRig.ease((past(chain[0]) + soft * 0.6f) / (2f * soft)) * PoseRig.ease(((if (thumb) 0.026f else 0.022f) - sqrt(least)) / 0.008f)
        all[o + rig.index("hand$end")] = 1f - first
        left = first
        for (i in chain.indices) {
            val on = if (i + 1 < chain.size) PoseRig.ease((past(chain[i + 1]) + 0.0045f) / 0.009f) else 0f
            all[o + chain[i]] = left * (1f - on)
            left *= on
        }
    }

    /** [figure] in the pose of [bones], which are those of the body it was made for. */
    fun posed(figure: SkinFigure, bones: PosedBones, before: FloatArray? = null, after: FloatArray? = null, bellies: PoseBellies? = null, rises: Array<FloatArray>? = null, left: Float = 0f, right: Float = 0f, flesh: FloatArray? = null, fleshTurns: FloatArray? = null): SkinFigure {
        val from = if (before == null || after == null) figure.positions else risen(figure, before, after, bones.pose[PoseAxis.BELLY_IN]).also { if (bellies != null && rises != null) lifted(figure, it, bellies, rises, left, right) }
        val mesh = figure.mesh
        val outfit = mesh.outfit
        val n = asset.count
        val count = outfit.count
        val blend = PoseBlend(bones)
        val out = FloatArray(count * 3)
        val turns = FloatArray(count * 4)
        BodyWork.ranges(n) { a, b -> blend.bend(from, shares, out, turns, a, b) }
        if (before != null && flesh != null && fleshTurns != null) {
            lay(figure, from, before, flesh, fleshTurns, out, turns)
            open(bones, out)
            repeat(2) { iron(figure, out) }
        }
        fold(bones, out)
        val away = facing(out)
        BodyWork.ranges(count - n) { a, b -> clothe(figure.positions, outfit, out, turns, a, b, bones.pose, away) }
        sink(figure, out, away)
        close(outfit, out, away)
        val facing = facing(figure, out, turns)
        val (drawn, up) = mesh.bend(out, facing)
        return SkinFigure(mesh, drawn, up, figure.thickness, figure.report)
    }

    /** How near a corner of the net lies to the elbow or the knee, 0..1. */
    private fun hinge(v: Int): Float = exp(-((asset.rest[v * 3 + 2] - if (asset.armed[v] > 0.5f) 1.095f else 0.435f) / 0.065f).let { it * it })

    private val sheet by lazy { SkinSheet(asset.coarse.links.start, asset.coarse.links.next, asset.cageCount) }

    /**
     * Lays the skin over the muscles as they are now. Each corner of its net is held where the muscle under it has gone, at the distance it had from it: the bones alone
     * would span it like a tent from the arm to the ribs. Between that and its own form the sheet comes to rest.
     */
    private fun lay(figure: SkinFigure, from: FloatArray, before: FloatArray, flesh: FloatArray, turns: FloatArray, out: FloatArray, turned: FloatArray) {
        val corners = asset.cageCount
        val now = out.copyOf(corners * 3)
        val q = turned.copyOf(corners * 4)
        val to = now.copyOf()
        val up = FloatArray(corners * 3)
        val firm = FloatArray(corners)
        val loose = FloatArray(corners)
        BodyWork.ranges(corners) { a, b ->
            val off = FloatArray(3)
            val at = FloatArray(3)
            val r = FloatArray(4)
            for (v in a until b) {
                val o = v * 3
                for (k in 0..2) up[o + k] = figure.normals[o + k]
                // over the kneecap and the point of the elbow the skin rolls: there the bones say where it goes, not the tendon under it
                val hinge = hinge(v)
                val solid = max(PoseRig.ease((asset.solid[v] - 0.35f) / 0.4f), 0.92f * hinge)
                var held = false
                if (hitOn[o] >= 0 && solid < 1f && !asset.eye[v]) {
                    val f = hitAt[v * 2]
                    val g = hitAt[v * 2 + 1]
                    r.fill(0f)
                    at.fill(0f)
                    for (k in 0..2) off[k] = figure.positions[o + k]
                    for (c in 0..2) {
                        val w = if (c == 0) 1f - f - g else if (c == 1) f else g
                        val u = hitOn[o + c]
                        var same = 0f
                        for (k in 0..3) same += turns[u * 4 + k] * turns[hitOn[o] * 4 + k]
                        for (k in 0..3) r[k] += turns[u * 4 + k] * if (same < 0f) -w else w
                        for (k in 0..2) {
                            off[k] -= before[u * 3 + k] * w
                            at[k] += flesh[u * 3 + k] * w
                        }
                    }
                    val l = sqrt(r[0] * r[0] + r[1] * r[1] + r[2] * r[2] + r[3] * r[3])
                    if (l > 0.2f) {
                        for (k in 0..3) r[k] /= l
                        PoseBlend.turned(r, 0, off, 0)
                        PoseBlend.turned(r, 0, up, o)
                        // a corner that is far from its muscle knows less about it
                        val far = sqrt(off[0] * off[0] + off[1] * off[1] + off[2] * off[2])
                        val sure = 1f / (1f + (far / 0.03f) * (far / 0.03f))
                        for (k in 0..2) to[o + k] += (at[k] + off[k] - to[o + k]) * (1f - solid)
                        firm[v] = FIRM * sure + (0.6f - FIRM * sure) * hinge
                        loose[v] = LOOSE * sure + (0.12f - LOOSE * sure) * hinge
                        held = true
                    }
                }
                if (!held) {
                    PoseBlend.turned(q, v * 4, up, o)
                    firm[v] = BONES + 0.5f * hinge
                    loose[v] = BONES + 0.1f * hinge
                }
                PoseRig.ease((asset.solid[v] - 0.35f) / 0.4f).let {
                    firm[v] += it * SOLID
                    loose[v] += it * SOLID
                }
                if (asset.eye[v]) {
                    firm[v] = SOLID
                    loose[v] = SOLID
                }
            }
        }
        trust(from, to, firm, loose)
        sheet.settle(from, now, q, to, up, firm, loose)
        pad(from, now, q, figure)
        for (i in now.indices) now[i] -= out[i]
        // how much further each corner has turned, as the axis of a small turn, goes to the vertices between the corners too
        val more = FloatArray(corners * 3)
        for (v in 0 until corners) {
            val i = v * 4
            val w = turned[i]; val x = -turned[i + 1]; val y = -turned[i + 2]; val z = -turned[i + 3]
            val sign = if (q[i] * w - q[i + 1] * x - q[i + 2] * y - q[i + 3] * z < 0f) -1f else 1f
            more[v * 3] = sign * (q[i] * x + q[i + 1] * w + q[i + 2] * z - q[i + 3] * y)
            more[v * 3 + 1] = sign * (q[i] * y - q[i + 1] * z + q[i + 2] * w + q[i + 3] * x)
            more[v * 3 + 2] = sign * (q[i] * z + q[i + 1] * y - q[i + 2] * x + q[i + 3] * w)
        }
        val turn = asset.subdivision.apply(more)
        for (v in 0 until asset.count) {
            val x = turn[v * 3]
            val y = turn[v * 3 + 1]
            val z = turn[v * 3 + 2]
            val w = sqrt((1f - x * x - y * y - z * z).coerceAtLeast(0f))
            val i = v * 4
            val a = turned[i]; val b = turned[i + 1]; val c = turned[i + 2]; val d = turned[i + 3]
            turned[i] = w * a - x * b - y * c - z * d
            turned[i + 1] = w * b + x * a + y * d - z * c
            turned[i + 2] = w * c - x * d + y * a + z * b
            turned[i + 3] = w * d + x * c - y * b + z * a
            val l = sqrt(turned[i] * turned[i] + turned[i + 1] * turned[i + 1] + turned[i + 2] * turned[i + 2] + turned[i + 3] * turned[i + 3]).coerceAtLeast(1e-6f)
            for (k in i until i + 4) turned[k] /= l
        }
        val fine = asset.subdivision.apply(now)
        for (i in 0 until asset.count * 3) out[i] += fine[i]
    }

    /**
     * Fat and the loose tissue under the skin are pushed into every hollow that opens between the muscles, so the skin goes over it in a soft bow. What was hollow in the
     * resting body stays as it was.
     */
    private fun pad(still: FloatArray, now: FloatArray, turns: FloatArray, figure: SkinFigure) {
        val links = asset.coarse.links
        val before = links.even(still.copyOf(asset.cageCount * 3), 3, WIDE, 0.7f)
        val after = links.even(now, 3, WIDE, 0.7f)
        val by = FloatArray(asset.cageCount)
        val n = FloatArray(asset.cageCount * 3)
        BodyWork.ranges(asset.cageCount) { a, b ->
            for (v in a until b) {
                val o = v * 3
                for (k in 0..2) n[o + k] = figure.normals[o + k]
                var was = 0f
                for (k in 0..2) was += (before[o + k] - still[o + k]) * n[o + k]
                PoseBlend.turned(turns, v * 4, n, o)
                var deep = 0f
                for (k in 0..2) deep += (after[o + k] - now[o + k]) * n[o + k]
                by[v] = (deep - max(was, 0f)).coerceIn(0f, 0.03f) * FILLS * (1f - PoseRig.ease((asset.solid[v] - 0.2f) / 0.4f)) * (1f - hinge(v))
            }
        }
        val soft = links.even(by, 1, 3, 0.6f)
        for (v in 0 until asset.cageCount) if (!asset.eye[v]) for (k in 0..2) now[v * 3 + k] += n[v * 3 + k] * soft[v]
    }

    /** Where muscles beside each other part or run into each other there is no skin that follows both: it lets go of them there and spans the place. */
    private fun trust(still: FloatArray, to: FloatArray, firm: FloatArray, loose: FloatArray) {
        val links = asset.coarse.links
        val much = FloatArray(asset.cageCount)
        BodyWork.ranges(asset.cageCount) { a, b ->
            for (v in a until b) {
                var worst = 0f
                for (i in links.start[v] until links.start[v + 1]) {
                    val u = links.next[i] * 3
                    var was = 0f
                    var now = 0f
                    for (k in 0..2) {
                        was += (still[u + k] - still[v * 3 + k]).let { it * it }
                        now += (to[u + k] - to[v * 3 + k]).let { it * it }
                    }
                    val r = sqrt(now / was.coerceAtLeast(1e-9f))
                    worst = max(worst, if (r > 1f) r - 1f else 1f / r.coerceAtLeast(0.05f) - 1f)
                }
                much[v] = 1f / (1f + (worst / 0.30f) * (worst / 0.30f))
            }
        }
        val calm = links.even(much, 1, 2, 0.6f)
        for (v in firm.indices) if (asset.solid[v] < 0.35f && !asset.eye[v] && hinge(v) < 0.3f) {
            val f = kotlin.math.min(calm[v], much[v])
            firm[v] *= f
            loose[v] *= f
        }
    }

    /** The skin of the resting [figure] over muscles that have gone from [before] to [after]: it rises with what lies under it, and fat spreads that out. */
    internal fun risen(figure: SkinFigure, before: FloatArray, after: FloatArray, bellyIn: Float): FloatArray {
        val corners = asset.cageCount
        val n = asset.count
        val rise = FloatArray(corners * 3)
        BodyWork.ranges(corners) { a, b ->
            for (v in a until b) {
                if (hitOn[v * 3] < 0 || asset.solid[v] > 0.9f) continue
                val f = hitAt[v * 2]
                val g = hitAt[v * 2 + 1]
                var d = 0f
                val o = v * 3
                for (c in 0..2) {
                    val w = if (c == 0) 1f - f - g else if (c == 1) f else g
                    val u = hitOn[o + c] * 3
                    for (k in 0..2) {
                        val by = (after[u + k] - before[u + k]) * w
                        rise[o + k] += by * 0.15f
                        d += by * figure.normals[o + k]
                    }
                }
                // out of the surface in full, along it less: skin does not stick to a muscle
                for (k in 0..2) rise[o + k] = (rise[o + k] + figure.normals[o + k] * d * 0.85f) * (1f - asset.solid[v])
            }
        }
        val near = asset.coarse.links.even(rise, 3, 7, 0.5f)
        val far = asset.coarse.links.even(near, 3, 14, 0.6f)
        for (v in 0 until corners) {
            val deep = PoseRig.ease((figure.thickness[v] - 0.004f) / 0.022f)
            for (k in v * 3 until v * 3 + 3) near[k] += (far[k] - near[k]) * deep
        }
        val fine = asset.subdivision.apply(near)
        val out = figure.positions.copyOf()
        BodyWork.ranges(n) { a, b ->
            for (v in a until b) {
                for (k in v * 3 until v * 3 + 3) out[k] += fine[k]
                if (bellyIn > 0f && asset.armed[v] < 0.5f) {
                    // the muscles have gone in already as far as their skin follows them; what is left are the clothes and the edges
                    val d = PoseFlesh.drawIn(asset.rest[v * 3], asset.rest[v * 3 + 1], asset.rest[v * 3 + 2], bellyIn)
                    val to = figure.positions[v * 3 + 1] + (0.045f - figure.positions[v * 3 + 1]).coerceAtLeast(0f) * d
                    out[v * 3 + 1] = to
                    out[v * 3] = figure.positions[v * 3] * (1f - 0.35f * d)
                }
            }
        }
        return out
    }

    /** The large bellies, as the muscles have them, on the finished surface: nothing evens them out any more but the fat over them. */
    internal fun lifted(figure: SkinFigure, out: FloatArray, bellies: PoseBellies, rises: Array<FloatArray>, left: Float, right: Float) {
        BodyWork.ranges(asset.count) { a, b ->
            for (v in a until b) {
                if (asset.eye[v] || asset.solid[v] > 0.98f) continue
                val x = asset.rest[v * 3]
                val z = asset.rest[v * 3 + 2]
                val side = if (x >= 0f) 0 else 1
                val lean = (1f - asset.solid[v]) * (1f - 0.45f * PoseRig.ease((figure.thickness[v] - 0.005f) / 0.025f))
                val arm = PoseRig.ease((asset.armed[v] - 0.35f) / 0.5f)
                if (arm > 0f) bellies.lift(figure.positions, out, v, PoseBellies.ARM, side, rises, lean * arm, false)
                if (arm < 1f && z < 0.86f) {
                    // between the thighs there is no room for more
                    val room = PoseRig.ease((abs(x) - 0.012f) / 0.03f)
                    bellies.lift(figure.positions, out, v, PoseBellies.THIGH, side, rises, lean * room * PoseRig.ease((0.86f - z) / 0.08f), false)
                    if (z < 0.48f) bellies.lift(figure.positions, out, v, PoseBellies.SHIN, side, rises, lean, false)
                }
                if (arm < 1f && z > 1.05f) PoseBellies.wing(x, asset.rest[v * 3 + 1], z, if (side == 0) left else right).let { out[v * 3] += (if (side == 0) it else -it) * (1f - arm) * lean }
            }
        }
    }

    /** The clothes lie where they lay between their two vertices of the skin, at the same distance: they can neither open nor sink in. */
    private fun clothe(rest: FloatArray, outfit: SkinOutfit, out: FloatArray, turns: FloatArray, from: Int, to: Int, pose: JointPose, up: FloatArray) {
        val n = asset.count
        val lifted = FloatArray(2) { PoseRig.ease((pose[PoseAxis.ARM_LIFT, it == 0] - 35f) / 65f) }
        val off = FloatArray(3)
        for (c in from until to) {
            val a = outfit.from[c]
            val b = outfit.to[c]
            val f = outfit.share[c]
            val v = n + c
            var same = 0f
            for (k in 0..3) same += turns[a * 4 + k] * turns[b * 4 + k]
            val g = if (same < 0f) -f else f
            var l = 0f
            for (k in 0..3) {
                val q = turns[a * 4 + k] * (1f - f) + turns[b * 4 + k] * g
                turns[v * 4 + k] = q
                l += q * q
            }
            l = sqrt(l).coerceAtLeast(1e-9f)
            for (k in 0..3) turns[v * 4 + k] /= l
            for (k in 0..2) off[k] = rest[v * 3 + k] - rest[a * 3 + k] * (1f - f) - rest[b * 3 + k] * f
            PoseBlend.turned(turns, v * 4, off, 0)
            // over an armpit that has opened there is no fold left to span
            val flat = 0f
            for (k in 0..2) {
                val lies = (up[a * 3 + k] * (1f - f) + up[b * 3 + k] * f) * LIES
                out[v * 3 + k] = out[a * 3 + k] * (1f - f) + out[b * 3 + k] * f + off[k] + (lies - off[k]) * flat
            }
        }
    }

    /** The lower side of every hem goes into the skin, so that nobody looks in between them. */
    private fun close(outfit: SkinOutfit, out: FloatArray, up: FloatArray) {
        for (c in outfit.rim + outfit.cut.size until outfit.count - asset.count) {
            val a = outfit.from[c]
            val b = outfit.to[c]
            val f = outfit.share[c]
            for (k in 0..2) out[(asset.count + c) * 3 + k] = out[a * 3 + k] * (1f - f) + out[b * 3 + k] * f - (up[a * 3 + k] * (1f - f) + up[b * 3 + k] * f) * 0.0045f
        }
    }

    /** The skin that is still drawn under the edge of the clothes keeps off the fabric. */
    private fun sink(figure: SkinFigure, out: FloatArray, up: FloatArray) {
        val outfit = figure.mesh.outfit
        for (v in 0 until asset.count) {
            val under = if (outfit.woman) max(outfit.shorts[v], asset.bra[v]) else outfit.shorts[v]
            if (under <= -0.004f || asset.eye[v]) continue
            val by = 0.003f * PoseRig.ease((under + 0.004f) / 0.012f)
            for (k in 0..2) out[v * 3 + k] -= up[v * 3 + k] * by
        }
    }

    /** The skin round the armpits, left and right, and how much of it each vertex is. */
    private val pits = Array(2) { s ->
        val v = ArrayList<Int>()
        val w = ArrayList<Float>()
        for (i in 0 until asset.count) {
            val x = asset.rest[i * 3] * (if (s == 0) 1f else -1f)
            if (x < 0.05f) continue
            val d = ((x - 0.165f) / 0.060f).let { it * it } + ((asset.rest[i * 3 + 1] - 0.035f) / 0.085f).let { it * it } + ((asset.rest[i * 3 + 2] - 1.255f) / 0.085f).let { it * it }
            val m = PoseRig.ease(1.5f * exp(-d) - 0.15f)
            if (m > 0f) {
                v += i
                w += m
            }
        }
        v.toIntArray() to w.toFloatArray()
    }

    private val inPit = FloatArray(asset.count).also { w -> for ((v, much) in pits) for (i in v.indices) w[v[i]] = PoseRig.ease(much[i] * 2f) }

    /** An arm that goes up draws the folds of its armpit flat. */
    private fun open(bones: PosedBones, out: FloatArray) {
        for (s in 0..1) round(out, pits[s], PoseRig.ease((bones.pose[PoseAxis.ARM_LIFT, s == 0] - 35f) / 65f), 12)
    }

    /** The front of the upper arm, left and right. */
    private val peaks = Array(2) { s ->
        val v = ArrayList<Int>()
        val w = ArrayList<Float>()
        for (i in 0 until asset.count) {
            val x = asset.rest[i * 3] * (if (s == 0) 1f else -1f)
            if (x < 0f || asset.armed[i] < 0.6f) continue
            val m = PoseRig.ease((0.034f - asset.rest[i * 3 + 1]) / 0.03f) * PoseRig.ease(1.5f * exp(-((asset.rest[i * 3 + 2] - 1.250f) / 0.062f).let { it * it }) - 0.2f)
            if (m > 0f) {
                v += i
                w += m
            }
        }
        v.toIntArray() to w.toFloatArray()
    }

    /** The top of a biceps is round, also where the forearm presses on one side of it. */
    private fun crest(bones: PosedBones, out: FloatArray) {
        for (s in 0..1) round(out, peaks[s], PoseRig.ease((bones.pose[PoseAxis.ELBOW, s == 0] - 60f) / 50f), 60)
    }

    /** Skin does not break into sharp folds where it is pushed together, but gives way in a soft one: whatever is much sharper than at rest is evened out. Elbow and knee have folds of their own. */
    private fun iron(figure: SkinFigure, out: FloatArray) {
        val n = asset.count
        val links = asset.fine.links
        val up = facing(out)
        val sharp = FloatArray(n)
        BodyWork.ranges(n) { a, b ->
            for (v in a until b) {
                if (asset.eye[v] || asset.solid[v] > 0.4f || bends[v]) continue
                var was = 1f
                var now = 1f
                for (i in links.start[v] until links.start[v + 1]) {
                    val u = links.next[i] * 3
                    var c = 0f
                    var d = 0f
                    for (k in 0..2) {
                        c += figure.normals[v * 3 + k] * figure.normals[u + k]
                        d += up[v * 3 + k] * up[u + k]
                    }
                    was = kotlin.math.min(was, c)
                    now = kotlin.math.min(now, d)
                }
                sharp[v] = PoseRig.ease((kotlin.math.min(was, 0.97f) - now - 0.06f) / 0.25f)
            }
        }
        val much = links.even(sharp, 1, 7, 0.7f)
        val at = (0 until n).filter { much[it] > 0.03f && !asset.eye[it] && asset.solid[it] < 0.4f }.toIntArray()
        if (at.isEmpty()) return
        round(out, at to FloatArray(at.size) { PoseRig.ease(much[at[it]] * 2.5f) }, 1f, 28)
    }

    private val bends by lazy { BooleanArray(asset.count).also { b -> for (h in hinges) for (v in h.vertices) b[v] = true } }

    /** Evens [much] of the surface out at the vertices of [spot], [times] over. */
    private fun round(out: FloatArray, spot: Pair<IntArray, FloatArray>, much: Float, times: Int) {
        if (much <= 0f) return
        val links = asset.fine.links
        val (v, w) = spot
        val to = FloatArray(v.size * 3)
        repeat(times) {
            for (i in v.indices) {
                val a = links.start[v[i]]
                val e = links.start[v[i] + 1]
                val f = 0.6f * much * w[i]
                for (k in 0..2) {
                    var sum = 0f
                    for (j in a until e) sum += out[links.next[j] * 3 + k]
                    to[i * 3 + k] = out[v[i] * 3 + k] * (1f - f) + sum / (e - a) * f
                }
            }
            for (i in v.indices) for (k in 0..2) out[v[i] * 3 + k] = to[i * 3 + k]
        }
    }

    /** The two sides of every hinge and how sure a vertex is on one of them: more than 0 before the joint, less than 0 after it. */
    private class Hinge(val first: Int, val second: Int, val vertices: IntArray, val side: FloatArray)

    private val hinges: List<Hinge> = listOf("upper_arm" to "forearm", "thigh" to "shin").flatMap { (a, b) ->
        PoseRig.END.map { e ->
            val first = rig.index(a + e)
            val second = rig.index(b + e)
            val before = setOf(first, rig.index((if (a == "thigh") "hip_half" else "shoulder_half") + e))
            val after = if (a == "thigh") setOf(second) else setOf(second, rig.index("twist_low$e"), rig.index("twist_high$e"))
            val v = ArrayList<Int>()
            val w = ArrayList<Float>()
            for (i in 0 until asset.count) {
                var x = 0f
                var y = 0f
                for (k in 0 until BoneShares.MOST) {
                    val bone = shares.bone[i * BoneShares.MOST + k].toInt()
                    if (bone in before) x += shares.share[i * BoneShares.MOST + k]
                    if (bone in after) y += shares.share[i * BoneShares.MOST + k]
                }
                if (x + y < 0.5f) continue
                v += i
                w += (x - y) / (x + y)
            }
            Hinge(first, second, v.toIntArray(), w.toFloatArray())
        }
    }

    /** In the crook of a bent elbow or knee the two sides meet in the plane between them and press each other flat there. */
    private fun fold(bones: PosedBones, out: FloatArray) {
        for (h in hinges) {
            val j = FloatArray(3) { bones.place[h.second * 3 + it] }
            val up = PoseRig.unit(FloatArray(3) { bones.place[h.first * 3 + it] - j[it] })
            val down = PoseRig.unit(Turn.on(bones.turn[h.second], rig.way(h.second)))
            val open = PoseRig.dot(up, down)
            // straight limbs have nothing that meets
            if (open < -0.6f) continue
            val n = PoseRig.unit(FloatArray(3) { up[it] - down[it] })
            val into = PoseRig.unit(FloatArray(3) { up[it] + down[it] })
            val much = PoseRig.ease((open + 0.6f) / 0.4f)
            for (i in h.vertices.indices) {
                val v = h.vertices[i] * 3
                val s = h.side[i]
                val x = out[v] - j[0]
                val y = out[v + 1] - j[1]
                val z = out[v + 2] - j[2]
                val inside = x * into[0] + y * into[1] + z * into[2]
                if (inside <= 0f) continue
                val d = (x * n[0] + y * n[1] + z * n[2]) * if (s > 0f) 1f else -1f
                val near = PoseRig.ease(abs(s) / 0.7f)
                if (d >= SOFT && near >= 1f) continue
                // comes to rest on the plane, sooner or later
                val rests = if (d < -SOFT) 0f else if (d > SOFT) d else (d + SOFT).let { it * it / (4f * SOFT) }
                // what belongs to neither side is the bottom of the crease and lies in the plane itself
                val to = 0.0004f + rests * near
                val by = (to - d) * much * PoseRig.ease(inside / 0.012f) * if (s > 0f) 1f else -1f
                out[v] += n[0] * by
                out[v + 1] += n[1] * by
                out[v + 2] += n[2] * by
            }
        }
    }

    /** The vertex of the skin next to every vertex of [locks], which lie on [figure]. */
    fun roots(figure: SkinFigure, locks: HairLocks): IntArray {
        val cells = HashMap<Long, ArrayList<Int>>()
        fun cell(a: Float): Long = ((a + 4f) / CELL).toLong()
        fun key(x: Long, y: Long, z: Long): Long = (x shl 40) or (y shl 20) or z
        val p = figure.positions
        for (v in 0 until asset.count) cells.getOrPut(key(cell(p[v * 3]), cell(p[v * 3 + 1]), cell(p[v * 3 + 2]))) { ArrayList() }.add(v)
        val out = IntArray(locks.count)
        val h = locks.positions
        BodyWork.ranges(locks.count) { from, to ->
            for (i in from until to) {
                var best = -1
                var least = Float.MAX_VALUE
                val a = cell(h[i * 3])
                val b = cell(h[i * 3 + 1])
                val c = cell(h[i * 3 + 2])
                for (x in a - 1..a + 1) for (y in b - 1..b + 1) for (z in c - 1..c + 1) for (v in cells[key(x, y, z)] ?: continue) {
                    val d = (p[v * 3] - h[i * 3]).let { it * it } + (p[v * 3 + 1] - h[i * 3 + 1]).let { it * it } + (p[v * 3 + 2] - h[i * 3 + 2]).let { it * it }
                    if (d < least) {
                        least = d
                        best = v
                    }
                }
                // a tip beyond the skin goes with the vertex before it
                out[i] = if (best >= 0) best else if (i > from) out[i - 1] else 0
            }
        }
        return out
    }

    /** [locks] of the resting [figure] on the [posed] one: each vertex keeps its place against the one of [roots], or all of them go with the head. */
    fun carried(locks: HairLocks, roots: IntArray?, bones: PosedBones, figure: SkinFigure, posed: SkinFigure): HairLocks {
        val n = locks.count
        val p = FloatArray(n * 3)
        val up = locks.normals.copyOf()
        val way = locks.along.copyOf()
        val head = PoseBlend.quaternion(bones.turn[rig.index("head")])
        val top = rig.index("head")
        BodyWork.ranges(n) { from, to ->
            val at = FloatArray(3)
            val off = FloatArray(3)
            val turn = FloatArray(4)
            for (i in from until to) {
                if (roots == null) {
                    bones.carry(top, locks.positions[i * 3], locks.positions[i * 3 + 1], locks.positions[i * 3 + 2], at)
                    PoseBlend.turned(head, 0, up, i * 3)
                    PoseBlend.turned(head, 0, way, i * 4)
                } else {
                    val v = roots[i]
                    val m = BoneShares.MOST
                    turn.fill(0f)
                    val lead = quaternions(bones, shares.bone[v * m].toInt())
                    for (k in 0 until m) {
                        val w = shares.share[v * m + k]
                        if (w <= 0f) break
                        val q = quaternions(bones, shares.bone[v * m + k].toInt())
                        val s = if (q[0] * lead[0] + q[1] * lead[1] + q[2] * lead[2] + q[3] * lead[3] < 0f) -w else w
                        for (j in 0..3) turn[j] += q[j] * s
                    }
                    val l = sqrt(turn[0] * turn[0] + turn[1] * turn[1] + turn[2] * turn[2] + turn[3] * turn[3]).coerceAtLeast(1e-9f)
                    for (j in 0..3) turn[j] /= l
                    for (k in 0..2) off[k] = locks.positions[i * 3 + k] - figure.positions[v * 3 + k]
                    PoseBlend.turned(turn, 0, off, 0)
                    PoseBlend.turned(turn, 0, up, i * 3)
                    PoseBlend.turned(turn, 0, way, i * 4)
                    for (k in 0..2) at[k] = posed.positions[v * 3 + k] + off[k]
                }
                for (k in 0..2) p[i * 3 + k] = at[k]
            }
        }
        return HairLocks(p, up, way, locks.across, locks.depth, locks.triangles)
    }

    private fun quaternions(bones: PosedBones, bone: Int): FloatArray = bones.quaternions[bone]

    private var still: Triple<SkinFigure, FloatArray, Int>? = null

    /**
     * The light of the posed surface: the normals of the figure, which know more than its net, are turned along with the bones and then by what the net itself has
     * turned beyond that.
     */
    private fun facing(figure: SkinFigure, points: FloatArray, turns: FloatArray): FloatArray {
        val outfit = figure.mesh.outfit
        val before = still?.takeIf { it.first === figure }?.second ?: flat(figure.positions, outfit).also { still = Triple(figure, it, 0) }
        val after = flat(points, outfit)
        val out = figure.normals.copyOf(outfit.count * 3)
        BodyWork.ranges(outfit.count) { a, b ->
            val was = FloatArray(3)
            for (v in a until b) {
                for (k in 0..2) was[k] = before[v * 3 + k]
                PoseBlend.turned(turns, v * 4, was, 0)
                PoseBlend.turned(turns, v * 4, out, v * 3)
                swing(was, after, out, v * 3)
            }
        }
        return out
    }

    /** Turns [n] by the shortest turn that takes [a] to [b]. */
    private fun swing(a: FloatArray, b: FloatArray, n: FloatArray, o: Int) {
        val x = a[1] * b[o + 2] - a[2] * b[o + 1]
        val y = a[2] * b[o] - a[0] * b[o + 2]
        val z = a[0] * b[o + 1] - a[1] * b[o]
        val c = a[0] * b[o] + a[1] * b[o + 1] + a[2] * b[o + 2]
        if (c < -0.9f) {
            for (k in 0..2) n[o + k] = b[o + k]
            return
        }
        val d = (x * n[o] + y * n[o + 1] + z * n[o + 2]) / (1f + c)
        val p = y * n[o + 2] - z * n[o + 1]
        val q = z * n[o] - x * n[o + 2]
        val r = x * n[o + 1] - y * n[o]
        n[o] = n[o] * c + p + x * d
        n[o + 1] = n[o + 1] * c + q + y * d
        n[o + 2] = n[o + 2] * c + r + z * d
    }

    /** The normals of the posed skin alone. */
    private fun facing(p: FloatArray): FloatArray {
        val out = FloatArray(asset.count * 3)
        val q = asset.quads
        for (i in 0 until q.size / 4) {
            val a = q[i * 4] * 3
            val b = q[i * 4 + 1] * 3
            val c = q[i * 4 + 2] * 3
            val d = q[i * 4 + 3] * 3
            val ux = p[c] - p[a]
            val uy = p[c + 1] - p[a + 1]
            val uz = p[c + 2] - p[a + 2]
            val vx = p[d] - p[b]
            val vy = p[d + 1] - p[b + 1]
            val vz = p[d + 2] - p[b + 2]
            for (k in 0..3) {
                val o = q[i * 4 + k] * 3
                out[o] += uy * vz - uz * vy
                out[o + 1] += uz * vx - ux * vz
                out[o + 2] += ux * vy - uy * vx
            }
        }
        for (v in 0 until asset.count) {
            val l = sqrt(out[v * 3] * out[v * 3] + out[v * 3 + 1] * out[v * 3 + 1] + out[v * 3 + 2] * out[v * 3 + 2]).coerceAtLeast(1e-12f)
            for (k in v * 3 until v * 3 + 3) out[k] /= l
        }
        return out
    }

    /** The normals of the net of the skin and the clothes over it. */
    private fun flat(p: FloatArray, outfit: SkinOutfit): FloatArray {
        val out = FloatArray(outfit.count * 3)
        val q = asset.quads
        fun add(a: Int, b: Int, c: Int, d: Int) {
            val ux = p[c * 3] - p[a * 3]
            val uy = p[c * 3 + 1] - p[a * 3 + 1]
            val uz = p[c * 3 + 2] - p[a * 3 + 2]
            val vx = p[d * 3] - p[b * 3]
            val vy = p[d * 3 + 1] - p[b * 3 + 1]
            val vz = p[d * 3 + 2] - p[b * 3 + 2]
            val x = uy * vz - uz * vy
            val y = uz * vx - ux * vz
            val z = ux * vy - uy * vx
            for (i in 0..3) {
                val o = (if (i == 0) a else if (i == 1) b else if (i == 2) c else d) * 3
                out[o] += x
                out[o + 1] += y
                out[o + 2] += z
            }
        }
        for (i in 0 until q.size / 4) add(q[i * 4], q[i * 4 + 1], q[i * 4 + 2], q[i * 4 + 3])
        val n = asset.count
        val t = outfit.triangles
        for (i in 0 until t.size / 3) if (t[i * 3] >= n) {
            val a = t[i * 3]
            val b = t[i * 3 + 1]
            val c = t[i * 3 + 2]
            val ux = p[b * 3] - p[a * 3]
            val uy = p[b * 3 + 1] - p[a * 3 + 1]
            val uz = p[b * 3 + 2] - p[a * 3 + 2]
            val vx = p[c * 3] - p[a * 3]
            val vy = p[c * 3 + 1] - p[a * 3 + 1]
            val vz = p[c * 3 + 2] - p[a * 3 + 2]
            val x = uy * vz - uz * vy
            val y = uz * vx - ux * vz
            val z = ux * vy - uy * vx
            for (k in 0..2) {
                val o = t[i * 3 + k] * 3
                out[o] += x
                out[o + 1] += y
                out[o + 2] += z
            }
        }
        for (v in 0 until outfit.count) {
            val l = sqrt(out[v * 3] * out[v * 3] + out[v * 3 + 1] * out[v * 3 + 1] + out[v * 3 + 2] * out[v * 3 + 2]).coerceAtLeast(1e-12f)
            for (k in v * 3 until v * 3 + 3) out[k] /= l
        }
        return out
    }

    private companion object {
        /** How the muscle under it holds a corner of the skin, out of the surface and along it, and how the bones do where there is none and where it cannot bend. */
        private const val FIRM = 0.40f
        private const val LOOSE = 0.012f
        private const val BONES = 0.012f

        /** Rounds that say how wide the soft layer under the skin spans, and how much of a hollow that a pose opens it fills. */
        private const val WIDE = 14
        private const val FILLS = 0.65f
        private const val SOLID = 40f

        /** How far from the plane of a fold the flesh begins to flatten, m. */
        const val SOFT = 0.015f
        const val CELL = 0.02f

        /** How far fabric stands off the skin it lies on, m. */
        const val LIES = 0.0025f
        val FINGERS = listOf(listOf("thumb_mc", "thumb_prox", "thumb_dist")) + listOf("index", "middle", "ring", "little").map { f -> listOf("prox", "mid", "dist").map { "${f}_$it" } }
        val FEET = PoseRig.END.map { e -> listOf("foot$e", "toes$e") }
    }
}
