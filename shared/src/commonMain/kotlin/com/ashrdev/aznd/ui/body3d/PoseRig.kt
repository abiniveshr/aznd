package com.ashrdev.aznd.ui.body3d

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Turns as nine numbers, row by row. */
internal object Turn {
    val NONE = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)

    fun of(x: Float, y: Float, z: Float, degrees: Float): FloatArray {
        val l = sqrt(x * x + y * y + z * z)
        if (l < 1e-9f || degrees == 0f) return NONE
        val a = degrees * PI.toFloat() / 180f
        val c = cos(a)
        val s = sin(a)
        val t = 1f - c
        val u = x / l
        val v = y / l
        val w = z / l
        return floatArrayOf(t * u * u + c, t * u * v - s * w, t * u * w + s * v, t * u * v + s * w, t * v * v + c, t * v * w - s * u, t * u * w - s * v, t * v * w + s * u, t * w * w + c)
    }

    fun times(a: FloatArray, b: FloatArray): FloatArray = FloatArray(9) { i -> a[i / 3 * 3] * b[i % 3] + a[i / 3 * 3 + 1] * b[3 + i % 3] + a[i / 3 * 3 + 2] * b[6 + i % 3] }

    fun back(a: FloatArray): FloatArray = floatArrayOf(a[0], a[3], a[6], a[1], a[4], a[7], a[2], a[5], a[8])

    fun on(a: FloatArray, v: FloatArray): FloatArray = FloatArray(3) { a[it * 3] * v[0] + a[it * 3 + 1] * v[1] + a[it * 3 + 2] * v[2] }

    /** The shortest turn that takes the direction [a] to [b]. */
    fun between(a: FloatArray, b: FloatArray): FloatArray {
        val x = a[1] * b[2] - a[2] * b[1]
        val y = a[2] * b[0] - a[0] * b[2]
        val z = a[0] * b[1] - a[1] * b[0]
        return of(x, y, z, atan2(sqrt(x * x + y * y + z * z), a[0] * b[0] + a[1] * b[1] + a[2] * b[2]) * 180f / PI.toFloat())
    }

    /** [share] of the turn [a]. */
    fun part(a: FloatArray, share: Float): FloatArray {
        val c = ((a[0] + a[4] + a[8] - 1f) / 2f).coerceIn(-1f, 1f)
        val angle = acos(c)
        if (angle < 1e-5f) return NONE
        return of(a[7] - a[5], a[2] - a[6], a[3] - a[1], angle * share * 180f / PI.toFloat())
    }
}

/**
 * The joints of one shaped body and how a pose moves its bones. A bone is a stiff piece: it is turned by [turn] and carried so that the joint at its head goes to
 * where the bone before it has taken it. After the bones of the model come a few in between that long bones hand their own twist on with ([EXTRA]).
 */
internal class PoseRig(val asset: BodyAsset, positions: FloatArray) {
    val names: List<String> = asset.bones.map { it.name } + EXTRA
    val count = names.size
    private val at = names.withIndex().associate { it.value to it.index }
    val parent = IntArray(count) { i -> if (i < asset.bones.size) asset.bones[i].parent else index(BEFORE.getValue(names[i].dropLast(2)) + names[i].takeLast(2)) }

    /** The joint every bone turns about, three numbers each, and its other end, in the resting body. */
    val joint = FloatArray(count * 3)
    val tip = FloatArray(count * 3)

    /** Where the soles touch the floor: heel, ball and tip of the big and of the little toe, left first. */
    val soles = FloatArray(2 * SOLE * 3)

    fun index(name: String): Int = at.getValue(name)

    init {
        // bones change their length with the shape: each joint goes where the bone round it has gone
        val bones = asset.parts.filter { it.isBone }
        val rest = asset.positions
        fun moved(p: FloatArray, wide: Float, out: FloatArray, o: Int) {
            var sum = 0f
            var x = 0f
            var y = 0f
            var z = 0f
            for (part in bones) for (v in part.vertexStart until part.vertexStart + part.vertexCount) {
                val a = rest[v * 3] - p[0]
                val b = rest[v * 3 + 1] - p[1]
                val c = rest[v * 3 + 2] - p[2]
                val d = (a * a + b * b + c * c) / (wide * wide)
                if (d > 9f) continue
                val w = exp(-d)
                sum += w
                x += w * (positions[v * 3] - rest[v * 3])
                y += w * (positions[v * 3 + 1] - rest[v * 3 + 1])
                z += w * (positions[v * 3 + 2] - rest[v * 3 + 2])
            }
            if (sum < 1e-6f) return moved(p, wide * 2f, out, o)
            out[o] = p[0] + x / sum
            out[o + 1] = p[1] + y / sum
            out[o + 2] = p[2] + z / sum
        }
        for ((i, b) in asset.bones.withIndex()) {
            val wide = if ("_prox" in b.name || "_mid" in b.name || "_dist" in b.name || "toes" in b.name) 0.012f else 0.024f
            moved(b.head, wide, joint, i * 3)
            moved(b.tail, wide, tip, i * 3)
        }
        for (i in asset.bones.size until count) {
            joint.copyInto(joint, i * 3, parent[i] * 3, parent[i] * 3 + 3)
            tip.copyInto(tip, i * 3, parent[i] * 3, parent[i] * 3 + 3)
        }
        for (s in 0..1) {
            val foot = asset.parts.filter { it.isBone && (it.name == "foot_skeleton_" + SIDES[s] || it.name == "toe_bones_" + SIDES[s]) }
            val all = foot.flatMap { p -> (p.vertexStart until p.vertexStart + p.vertexCount) }
            val y0 = all.minOf { positions[it * 3 + 1] }
            val y1 = all.maxOf { positions[it * 3 + 1] }
            val long = y1 - y0
            fun spot(k: Int, from: Float, to: Float, outer: Float) {
                val near = all.filter { positions[it * 3 + 1] in y0 + from * long..y0 + to * long }
                val x0 = near.minOf { abs(positions[it * 3]) }
                val x1 = near.maxOf { abs(positions[it * 3]) }
                val o = (s * SOLE + k) * 3
                soles[o] = (x0 + (x1 - x0) * outer) * if (s == 0) 1f else -1f
                soles[o + 1] = y0 + (from + to) / 2f * long
                soles[o + 2] = 0f
            }
            spot(0, 0.88f, 1f, 0.5f)
            spot(1, 0.24f, 0.34f, 0.1f)
            spot(2, 0.24f, 0.36f, 0.9f)
            spot(3, 0f, 0.1f, 0.5f)
        }
    }

    /** From the head to the tip of the bone. */
    fun way(bone: Int): FloatArray = unit(FloatArray(3) { tip[bone * 3 + it] - joint[bone * 3 + it] })

    private fun toward(a: Int, b: Int): FloatArray = unit(FloatArray(3) { joint[b * 3 + it] - joint[a * 3 + it] })

    private val upper = intArrayOf(index("upper_arm_l"), index("upper_arm_r"))
    private val fore = intArrayOf(index("forearm_l"), index("forearm_r"))
    private val hand = intArrayOf(index("hand_l"), index("hand_r"))
    private val thigh = intArrayOf(index("thigh_l"), index("thigh_r"))
    private val shin = intArrayOf(index("shin_l"), index("shin_r"))
    private val foot = intArrayOf(index("foot_l"), index("foot_r"))

    /** The resting directions of upper arm and forearm. */
    val armWay = Array(2) { toward(upper[it], fore[it]) }
    val foreWay = Array(2) { toward(fore[it], hand[it]) }

    /** The axes elbow and knee bend about: across the limb, from side to side. */
    val elbowAxis = Array(2) { across(armWay[it]) }
    val kneeAxis = Array(2) { across(toward(thigh[it], shin[it])) }

    private fun across(u: FloatArray): FloatArray = unit(floatArrayOf(1f - u[0] * u[0], -u[0] * u[1], -u[0] * u[2]))

    /** The axis the fingers of a hand curl about, from how they are curled at rest, and the one its thumb does. */
    fun curlAxis(side: Int): FloatArray = curl[side]

    private val curl = Array(2) { s ->
        val sum = FloatArray(3)
        for (f in listOf("index", "middle", "ring", "little")) {
            val c = cross(way(index("${f}_prox${END[s]}")), way(index("${f}_dist${END[s]}")))
            for (k in 0..2) sum[k] += c[k]
        }
        unit(sum)
    }
    private val thumb = Array(2) { s -> unit(cross(way(index("thumb_prox${END[s]}")), FloatArray(3) { joint[index("little_prox${END[s]}") * 3 + it] - tip[index("thumb_prox${END[s]}") * 3 + it] })) }

    /** What a pose does to every bone: twelve numbers each, a turn row by row with the way after it. */
    fun moved(pose: JointPose): PosedBones {
        val turn = Array(count) { Turn.NONE }
        val place = FloatArray(count * 3)
        fun a(axis: PoseAxis, left: Boolean = true) = pose[axis, left]
        val body = Turn.times(Turn.of(0f, 0f, 1f, a(PoseAxis.BODY_TURN)), Turn.of(1f, 0f, 0f, a(PoseAxis.BODY_TIP)))
        fun bend(forward: PoseAxis, side: PoseAxis, turning: PoseAxis, share: Float) =
            Turn.times(Turn.times(Turn.of(0f, 0f, 1f, a(turning) * share), Turn.of(0f, 1f, 0f, a(side) * share)), Turn.of(1f, 0f, 0f, a(forward) * share))
        for (i in 0 until count) {
            val p = parent[i]
            val name = names[i]
            if (p >= 0) {
                val r = FloatArray(3) { joint[i * 3 + it] - joint[p * 3 + it] }
                val c = Turn.on(turn[p], r)
                for (k in 0..2) place[i * 3 + k] = place[p * 3 + k] + c[k]
            } else joint.copyInto(place, i * 3, i * 3, i * 3 + 3)
            val from = if (p >= 0) turn[p] else body
            val s = if (name.endsWith("_r")) 1 else 0
            val left = s == 0
            val m = if (left) 1f else -1f
            turn[i] = when {
                p < 0 -> body
                name.startsWith("spine_L") -> Turn.times(from, bend(PoseAxis.WAIST_BEND, PoseAxis.WAIST_SIDE, PoseAxis.WAIST_TURN, 1f / 5f))
                name.startsWith("spine_T") -> Turn.times(from, bend(PoseAxis.CHEST_BEND, PoseAxis.CHEST_SIDE, PoseAxis.CHEST_TURN, 1f / 12f))
                name.startsWith("spine_C") || name == "head" -> Turn.times(from, bend(PoseAxis.NECK_BEND, PoseAxis.NECK_SIDE, PoseAxis.NECK_TURN, 1f / 8f))
                name.startsWith("clavicle") -> {
                    val b = blade(pose, left)
                    Turn.times(from, Turn.times(Turn.of(0f, 0f, 1f, -b[1] * 0.7f * m), Turn.of(0f, 1f, 0f, -b[0] * m)))
                }
                name.startsWith("scapula") -> {
                    val b = blade(pose, left)
                    Turn.times(turn[parent[p]], Turn.times(Turn.of(0f, 0f, 1f, -b[1] * m), Turn.of(0f, 1f, 0f, -b[2] * m)))
                }
                name.startsWith("upper_arm") -> {
                    val chest = turn[parent[parent[p]]]
                    Turn.times(chest, arm(s, a(PoseAxis.ARM_LIFT, left), a(PoseAxis.ARM_PLANE, left), a(PoseAxis.ARM_TURN, left)))
                }
                name.startsWith("shoulder_half") -> {
                    // carries the root of the arm: the way of the arm without its twist
                    val chest = turn[parent[parent[parent[p]]]]
                    Turn.times(chest, arm(s, a(PoseAxis.ARM_LIFT, left), a(PoseAxis.ARM_PLANE, left), a(PoseAxis.ARM_TURN, left) * 0.35f))
                }
                name.startsWith("forearm") -> Turn.times(from, Turn.of(elbowAxis[s][0], elbowAxis[s][1], elbowAxis[s][2], -(a(PoseAxis.ELBOW, left) - PoseAxis.ELBOW.rest)))
                name.startsWith("twist_low") -> Turn.times(from, pronation(s, palm(pose, left) * 0.4f))
                name.startsWith("twist_high") -> Turn.times(from, pronation(s, palm(pose, left) * 0.75f))
                name.startsWith("hand") -> Turn.times(
                    Turn.times(from, pronation(s, palm(pose, left))),
                    Turn.times(Turn.of(curl[s][0], curl[s][1], curl[s][2], a(PoseAxis.WRIST, left)), Turn.of(1f, 0f, 0f, a(PoseAxis.WRIST_SIDE, left)))
                )
                name.startsWith("thumb") -> {
                    val f = a(PoseAxis.FIST, left) / 100f
                    val by = if ("_mc" in name) 34f else if ("_prox" in name) 48f else 62f
                    Turn.times(from, Turn.of(thumb[s][0], thumb[s][1], thumb[s][2], by * f))
                }
                "_prox_" in name || "_mid_" in name || "_dist_" in name -> {
                    val f = a(PoseAxis.FIST, left) / 100f
                    val by = if ("_prox" in name) 90f else if ("_mid" in name) 104f else 70f
                    Turn.times(from, Turn.of(curl[s][0], curl[s][1], curl[s][2], by * f))
                }
                name.startsWith("thigh") -> Turn.times(from, leg(pose, left, 1f))
                name.startsWith("hip_half") -> Turn.times(turn[parent[p]], leg(pose, left, 0.3f))
                name.startsWith("shin") -> Turn.times(from, Turn.of(kneeAxis[s][0], kneeAxis[s][1], kneeAxis[s][2], a(PoseAxis.KNEE, left)))
                name.startsWith("foot") -> Turn.times(from, Turn.times(Turn.of(1f, 0f, 0f, -a(PoseAxis.ANKLE, left)), Turn.of(0f, 1f, 0f, a(PoseAxis.ANKLE_SIDE, left) * m)))
                name.startsWith("toes") -> Turn.times(from, Turn.of(1f, 0f, 0f, -a(PoseAxis.TOES, left)))
                else -> from
            }
        }
        for (s in 0..1) (pose[PoseAxis.FIST, s == 0] / 100f).let { if (it > 0.02f) thumb(s, it, turn, place) }
        return PosedBones(this, pose, turn, place)
    }

    /** Lays the thumb of a closing hand over the fingers: it bends until its tip reaches as far as they are away and turns towards them. */
    private fun thumb(s: Int, much: Float, turn: Array<FloatArray>, place: FloatArray) {
        val e = END[s]
        val hand = index("hand$e")
        val chain = intArrayOf(index("thumb_mc$e"), index("thumb_prox$e"), index("thumb_dist$e"))
        val middle = index("middle_mid$e")
        val near = index("index_mid$e")
        val before = Turn.on(turn[index("middle_prox$e")], way(index("middle_prox$e")))
        // on the second bones of the index and the middle finger, a thumb's thickness before them
        val to = FloatArray(3) { k ->
            val a = place[middle * 3 + k] + Turn.on(turn[middle], FloatArray(3) { tip[middle * 3 + it] - joint[middle * 3 + it] })[k] * 0.45f
            val b = place[near * 3 + k] + Turn.on(turn[near], FloatArray(3) { tip[near * 3 + it] - joint[near * 3 + it] })[k] * 0.45f
            a * 1.15f - b * 0.15f + before[k] * 0.017f - place[chain[0] * 3 + k]
        }
        val far = sqrt(dot(to, to))
        fun bent(x: Float): Array<FloatArray> {
            val a = turn[hand]
            val b = Turn.times(a, Turn.of(thumb[s][0], thumb[s][1], thumb[s][2], 48f * x))
            return arrayOf(a, b, Turn.times(b, Turn.of(thumb[s][0], thumb[s][1], thumb[s][2], 66f * x)))
        }
        fun end(t: Array<FloatArray>): FloatArray {
            val out = FloatArray(3)
            for (i in 0..2) Turn.on(t[i], FloatArray(3) { (if (i < 2) joint[chain[i + 1] * 3 + it] else tip[chain[2] * 3 + it]) - joint[chain[i] * 3 + it] }).let { for (k in 0..2) out[k] += it[k] }
            return out
        }
        var low = 0f
        var high = 1f
        repeat(12) { ((low + high) / 2f).let { x -> if (end(bent(x)).let { sqrt(dot(it, it)) } > far) low = x else high = x } }
        val t = bent(low * much)
        val aim = Turn.part(Turn.between(unit(end(t)), unit(to)), ease(much))
        for (i in 0..2) {
            turn[chain[i]] = Turn.times(aim, t[i])
            if (i > 0) Turn.on(turn[chain[i - 1]], FloatArray(3) { joint[chain[i] * 3 + it] - joint[chain[i - 1] * 3 + it] }).let { for (k in 0..2) place[chain[i] * 3 + k] = place[chain[i - 1] * 3 + k] + it[k] }
        }
    }

    private fun leg(pose: JointPose, left: Boolean, twist: Float): FloatArray {
        val m = if (left) 1f else -1f
        return Turn.times(
            Turn.times(Turn.of(1f, 0f, 0f, -pose[PoseAxis.HIP, left]), Turn.of(0f, 1f, 0f, -pose[PoseAxis.HIP_SIDE, left] * m)), Turn.of(0f, 0f, 1f, pose[PoseAxis.HIP_TURN, left] * m * twist)
        )
    }

    private fun palm(pose: JointPose, left: Boolean): Float = pose[PoseAxis.PALM_IN, left] - PoseAxis.PALM_IN.rest

    private fun pronation(s: Int, by: Float): FloatArray = foreWay[s].let { Turn.of(it[0], it[1], it[2], if (s == 0) by else -by) }

    /** Lift, protraction and upward turn of the shoulder girdle: a quarter of what the arm is lifted beyond [SETTING] is done by the blade. */
    fun blade(pose: JointPose, left: Boolean): FloatArray {
        val lift = pose[PoseAxis.ARM_LIFT, left]
        val front = sin(pose[PoseAxis.ARM_PLANE, left] * RAD) * sin(min(lift, 90f) * RAD)
        val up = max(0f, lift - SETTING) * 0.24f
        return floatArrayOf(
            pose[PoseAxis.BLADE_LIFT, left] + up * 0.55f,
            pose[PoseAxis.BLADE_FORWARD, left] + 14f * front - 10f * ease((lift - 60f) / 110f) * (1f - max(0f, front)),
            pose[PoseAxis.BLADE_SPREAD, left] + up
        )
    }

    /** The turn of an upper arm against the ribs. */
    fun arm(side: Int, lift: Float, plane: Float, about: Float): FloatArray {
        val u = armWay[side]
        val to = armTo(side, lift, plane)
        val m = if (side == 0) 1f else -1f
        return Turn.times(Turn.between(u, to), Turn.of(-u[0], -u[1], -u[2], about * m))
    }

    private fun armTo(side: Int, lift: Float, plane: Float): FloatArray {
        val out = sin(lift * RAD)
        return floatArrayOf(out * cos(plane * RAD) * if (side == 0) 1f else -1f, -out * sin(plane * RAD), -cos(lift * RAD))
    }

    /** What lift and plane an upper arm has that points along [way] as seen from the ribs, and the turn it needs so that its elbow bends about [axis]. */
    fun armOf(side: Int, way: FloatArray, axis: FloatArray): FloatArray {
        val m = if (side == 0) 1f else -1f
        val lift = acos((-way[2]).coerceIn(-1f, 1f)) / RAD
        val plane = if (lift < 0.5f) 0f else atan2(-way[1], way[0] * m) / RAD
        val still = Turn.on(Turn.between(armWay[side], way), elbowAxis[side])
        val c = cross(still, axis)
        val s = -(c[0] * way[0] + c[1] * way[1] + c[2] * way[2])
        return floatArrayOf(lift, plane, atan2(s, dot(still, axis)) / RAD * m)
    }

    companion object {
        const val RAD = (PI / 180.0).toFloat()
        const val SOLE = 4
        private const val SETTING = 28f
        val SIDES = listOf("left", "right")
        val END = listOf("_l", "_r")

        /** The bones in between, and the one each hangs on. They come after it, and turn with it but for the twist. */
        private val BEFORE = mapOf("shoulder_half" to "upper_arm", "twist_low" to "forearm", "twist_high" to "forearm", "hip_half" to "thigh")
        private val EXTRA = BEFORE.keys.flatMap { listOf(it + "_l", it + "_r") }

        fun ease(t: Float): Float = t.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
        fun dot(a: FloatArray, b: FloatArray): Float = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
        fun cross(a: FloatArray, b: FloatArray): FloatArray = floatArrayOf(a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])
        fun unit(a: FloatArray): FloatArray = sqrt(dot(a, a)).coerceAtLeast(1e-9f).let { l -> FloatArray(3) { a[it] / l } }
    }
}

/** The bones of [rig] in [pose]: the turn of each and where its joint is. */
internal class PosedBones(val rig: PoseRig, val pose: JointPose, val turn: Array<FloatArray>, val place: FloatArray) {
    val quaternions: Array<FloatArray> by lazy(LazyThreadSafetyMode.PUBLICATION) { Array(turn.size) { PoseBlend.quaternion(turn[it]) } }

    /** Where the point ([x], [y], [z]) of the resting body is when it goes along with [bone]. */
    fun carry(bone: Int, x: Float, y: Float, z: Float, out: FloatArray = FloatArray(3)): FloatArray {
        val t = turn[bone]
        val j = rig.joint
        val a = x - j[bone * 3]
        val b = y - j[bone * 3 + 1]
        val c = z - j[bone * 3 + 2]
        for (k in 0..2) out[k] = t[k * 3] * a + t[k * 3 + 1] * b + t[k * 3 + 2] * c + place[bone * 3 + k]
        return out
    }

    fun joint(name: String): FloatArray = rig.index(name).let { b -> FloatArray(3) { place[b * 3 + it] } }

    fun shift(x: Float, y: Float, z: Float) {
        for (b in 0 until rig.count) {
            place[b * 3] += x
            place[b * 3 + 1] += y
            place[b * 3 + 2] += z
        }
    }

    /** The spots of the soles, which go with foot and toes. */
    fun sole(side: Int, spot: Int): FloatArray = rig.soles.let { s ->
        val o = (side * PoseRig.SOLE + spot) * 3
        carry(rig.index((if (spot == 3) "toes" else "foot") + PoseRig.END[side]), s[o], s[o + 1], s[o + 2])
    }
}
