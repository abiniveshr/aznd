package com.ashrdev.aznd.ui.body3d

import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.sqrt

/** What a person holds: [kilograms] in both hands together, and where that pulls (down for a weight in the hands, along the cable otherwise). */
data class PoseLoad(
    val kilograms: Float = 0f,
    /** Where the weight pulls, in the space of the model: x to the left of the body, y to the back, z up. */
    val pull: List<Float> = listOf(0f, 0f, -1f),
    /** Lies on the shoulders (1), or is held in the hands (0). */
    val onShoulders: Boolean = false,
    /** A bar that is pushed away. */
    val pressed: Boolean = false,
    /** How hard the body tenses beyond what the pose takes, 0..1. */
    val tense: Float = 0f,
    /** What it is, for drawing it. */
    val gear: PoseGear = PoseGear.NONE
) {
    companion object {
        val None = PoseLoad()
    }
}

/** The weight of the parts of a body, from the shares and centres of de Leva (1996), and where they are in a pose. */
internal class PoseMass(private val rig: PoseRig, val kilograms: Float, woman: Float = 0f) {
    /** One part: the joints it lies between, how far along its centre is, and its share of the weight for a man and a woman. */
    private class Part(val from: String, val to: String?, val centre: Float, man: Float, her: Float) {
        val shares = floatArrayOf(man, her)
    }

    private val parts = ArrayList<Pair<Int, FloatArray>>()
    val weights: FloatArray

    init {
        val all = ArrayList<Part>()
        all += Part("head", null, 0.52f, 0.0694f, 0.0668f)
        all += Part("spine_T7", "spine_T1", 0.45f, 0.1596f, 0.1545f)
        all += Part("spine_L2", "spine_T9", 0.45f, 0.1633f, 0.1465f)
        all += Part("pelvis", null, 0.35f, 0.1117f, 0.1247f)
        for (e in PoseRig.END) {
            all += Part("upper_arm$e", "forearm$e", 0.577f, 0.0271f, 0.0255f)
            all += Part("forearm$e", "hand$e", 0.457f, 0.0162f, 0.0138f)
            all += Part("hand$e", null, 0.79f, 0.0061f, 0.0056f)
            all += Part("thigh$e", "shin$e", 0.41f, 0.1416f, 0.1478f)
            all += Part("shin$e", "foot$e", 0.446f, 0.0433f, 0.0481f)
            all += Part("foot$e", null, 0.45f, 0.0137f, 0.0129f)
        }
        val sum = all.sumOf { (it.shares[0] + (it.shares[1] - it.shares[0]) * woman).toDouble() }.toFloat()
        weights = FloatArray(all.size) { all[it].let { p -> (p.shares[0] + (p.shares[1] - p.shares[0]) * woman) / sum * kilograms } }
        for (p in all) {
            val b = rig.index(p.from)
            val end = p.to?.let { rig.index(it) }
            parts += b to FloatArray(3) { k ->
                val from = rig.joint[b * 3 + k]
                from + ((if (end != null) rig.joint[end * 3 + k] else rig.tip[b * 3 + k]) - from) * p.centre
            }
        }
    }

    val count: Int get() = parts.size
    fun bone(i: Int): Int = parts[i].first
    fun centre(i: Int, bones: PosedBones): FloatArray = parts[i].let { (b, p) -> bones.carry(b, p[0], p[1], p[2]) }

    /** The centre of the body with what it holds. */
    fun centre(bones: PosedBones, load: PoseLoad): FloatArray {
        val out = FloatArray(3)
        for (i in 0 until count) centre(i, bones).let { c -> for (k in 0..2) out[k] += c[k] * weights[i] }
        val at = held(bones, load)
        val more = if (load.pull[2] < -0.7f) load.kilograms else 0f
        for (k in 0..2) out[k] = (out[k] + (at[0][k] + at[1][k]) / 2f * more) / (kilograms + more)
        return out
    }

    /** Where the load lies on the left and on the right. */
    fun held(bones: PosedBones, load: PoseLoad): List<FloatArray> = if (load.onShoulders) {
        // on the upper back, over the shoulder blades
        val b = rig.index("spine_T2")
        val at = bones.carry(b, rig.joint[b * 3], rig.joint[b * 3 + 1] + 0.075f, rig.joint[b * 3 + 2])
        listOf(at, at)
    } else PoseRig.END.map { grip(bones, it) }

    companion object {
        /** The middle of the closed hand. */
        fun grip(bones: PosedBones, end: String): FloatArray {
            val rig = bones.rig
            val a = rig.index("hand$end")
            val b = rig.index("middle_prox$end")
            fun at(k: Int) = rig.joint[a * 3 + k] + (rig.joint[b * 3 + k] - rig.joint[a * 3 + k]) * 0.95f
            return bones.carry(a, at(0), at(1), at(2))
        }
    }
}

/** Finds the angles that bring a hand or a foot to a place, and puts the body on the ground. */
internal object PoseReach {
    /** The bones of [pose] on its ground, with the angles that took. */
    fun stand(rig: PoseRig, mass: PoseMass, pose: JointPose, load: PoseLoad = PoseLoad.None, front: FloatArray? = null): PosedBones {
        if (pose.ground == PoseGround.HANDS_AND_TOES && front != null) return over(rig, mass, pose, load, front)
        var p = held(rig, pose)
        if (pose.balanced && pose.ground != PoseGround.HANDS) {
            var tip = p[PoseAxis.BODY_TIP]
            repeat(7) {
                p = level(rig, flat(rig, held(rig, p.with(PoseAxis.BODY_TIP, tip))))
                val b = rig.moved(p)
                val c = mass.centre(b, load)
                val under = feet(b)
                val high = (c[2] - under[2]).coerceAtLeast(0.2f)
                tip += (atan2(c[1] - under[1], high) / PoseRig.RAD).coerceIn(-25f, 25f)
            }
            p = level(rig, flat(rig, held(rig, p.with(PoseAxis.BODY_TIP, tip))))
        }
        if (pose.ground == PoseGround.HANDS_AND_TOES) {
            // the body is a plank between hands and toes
            repeat(8) {
                val b = rig.moved(p)
                val hands = PoseRig.END.map { b.joint("hand$it") }
                val toes = (0..1).map { b.sole(it, 3) }
                val dz = (hands[0][2] + hands[1][2]) / 2f - 0.058f - (toes[0][2] + toes[1][2]) / 2f
                val dy = abs((hands[0][1] + hands[1][1]) / 2f - (toes[0][1] + toes[1][1]) / 2f).coerceAtLeast(0.3f)
                p = held(rig, p.with(PoseAxis.BODY_TIP, p[PoseAxis.BODY_TIP] + (atan2(dz, dy) / PoseRig.RAD).coerceIn(-30f, 30f)))
            }
        }
        if (pose.balanced && pose.ground == PoseGround.HANDS) {
            // a body that hangs has its weight right under its hands
            repeat(8) {
                val b = rig.moved(p)
                val c = mass.centre(b, PoseLoad.None)
                val h = PoseRig.END.map { PoseMass.grip(b, it) }
                val by = atan2(c[1] - (h[0][1] + h[1][1]) / 2f, ((h[0][2] + h[1][2]) / 2f - c[2]).coerceAtLeast(0.2f)) / PoseRig.RAD
                p = held(rig, p.with(PoseAxis.BODY_TIP, p[PoseAxis.BODY_TIP] - by.coerceIn(-20f, 20f)))
            }
        }
        val b = rig.moved(p)
        val still = floatArrayOf(0f, (rig.soles[1] + rig.soles[10]) / 2f)
        when (pose.ground) {
            PoseGround.HANDS -> {
                val h = PoseRig.END.map { PoseMass.grip(b, it) }
                b.shift(-(h[0][0] + h[1][0]) / 2f, -(h[0][1] + h[1][1]) / 2f, BAR - (h[0][2] + h[1][2]) / 2f)
            }
            PoseGround.LEFT_FOOT, PoseGround.RIGHT_FOOT -> {
                val s = if (pose.ground == PoseGround.LEFT_FOOT) 0 else 1
                val low = (0 until PoseRig.SOLE).minOf { b.sole(s, it)[2] }
                val f = b.joint("foot" + PoseRig.END[s])
                b.shift(0f, still[1] - f[1], -low)
            }
            else -> {
                val low = (0..1).minOf { s -> (0 until PoseRig.SOLE).minOf { b.sole(s, it)[2] } }
                val f = feet(b)
                val all = mass.centre(b, PoseLoad.None)
                val upright = pose.ground == PoseGround.FEET
                b.shift(if (upright) -f[0] else -all[0], if (upright) still[1] - f[1] else -all[1], -low)
            }
        }
        return b
    }

    /** Brings the foot that hangs in the air down to the floor the other one stands on; where the leg is too short for that the other knee gives way. */
    private fun level(rig: PoseRig, pose: JointPose): JointPose {
        if (pose.ground != PoseGround.FEET) return pose
        var p = pose
        repeat(3) {
            val b = rig.moved(p)
            val low = FloatArray(2) { s -> (0 until PoseRig.SOLE).minOf { b.sole(s, it)[2] } }
            val gap = abs(low[0] - low[1])
            if (gap < 0.003f) return p
            val high = if (low[0] > low[1]) 0 else 1
            fun move(s: Int, by: Float): JointPose {
                val e = PoseRig.END[s]
                val ankle = b.joint("foot$e")
                val knee = b.joint("shin$e")
                val hip = b.joint("thigh$e")
                // the knee goes on pointing where it did, straight ahead when the leg is straight
                val ahead = Turn.on(b.turn[rig.index("thigh$e")], floatArrayOf(0f, -0.15f, 0f))
                val pole = FloatArray(3) { knee[it] * 2f - hip[it] - ankle[it] + ahead[it] }
                return leg(b, p, s == 0, floatArrayOf(ankle[0], ankle[1], ankle[2] + by), pole)
            }
            val down = move(high, -gap)
            val far = rig.moved(down).let { m -> (0 until PoseRig.SOLE).minOf { m.sole(high, it)[2] } }
            p = flat(rig, if (far - low[1 - high] < 0.6f * gap) down else move(1 - high, gap))
        }
        return p
    }

    /** The arms of a pose whose hands have a place to be. */
    private fun held(rig: PoseRig, pose: JointPose): JointPose {
        if (pose.leftHand == null && pose.rightHand == null) return pose
        var p = pose
        val b = rig.moved(pose)
        for (s in 0..1) {
            val left = s == 0
            val goal = (if (left) pose.leftHand else pose.rightHand) ?: continue
            val upper = rig.index("upper_arm" + PoseRig.END[s])
            val fore = rig.index("forearm" + PoseRig.END[s])
            val hand = rig.index("hand" + PoseRig.END[s])
            fun long(a: Int, c: Int) = sqrt((0..2).sumOf { ((rig.joint[a * 3 + it] - rig.joint[c * 3 + it]).let { d -> d * d }).toDouble() }.toFloat())
            val long = long(upper, fore) + long(fore, hand)
            // from where the shoulder would be if the blade did nothing, so that the goal does not run away from the hand
            val from = b.carry(rig.index("spine_T3"), rig.joint[upper * 3], rig.joint[upper * 3 + 1], rig.joint[upper * 3 + 2])
            val m = if (left) 1f else -1f
            val target = floatArrayOf(from[0] + goal.out * long * m, from[1] - goal.front * long, from[2] + goal.up * long)
            val q = arm(b, p, left, target, floatArrayOf(goal.poleOut * m, -goal.poleFront, goal.poleUp))
            for (a in ARM) p = p.with(a, left, pose[a, left] + (q[a, left] - pose[a, left]) * goal.share)
        }
        return p
    }

    private val ARM = listOf(PoseAxis.ARM_LIFT, PoseAxis.ARM_PLANE, PoseAxis.ARM_TURN, PoseAxis.ELBOW)

    /** The foremost points of the trunk in [points], which lie on the resting body [rest]: chest, belly and lap, three numbers each; and last the hindmost of the traps, where a bar lies. */
    fun front(rest: FloatArray, points: FloatArray, on: (Int) -> Boolean): FloatArray {
        val out = FloatArray(TRUNK.size * 3 + 3)
        var back = -1
        for (v in 0 until rest.size / 3) if (on(v) && abs(rest[v * 3]) in 0.03f..0.10f && rest[v * 3 + 2] in 1.41f..1.48f && (back < 0 || points[v * 3 + 1] > points[back * 3 + 1])) back = v
        if (back >= 0) points.copyInto(out, TRUNK.size * 3, back * 3, back * 3 + 3)
        for ((i, part) in TRUNK.withIndex()) {
            var best = -1
            for (v in 0 until rest.size / 3) {
                if (!on(v) || abs(rest[v * 3]) > 0.13f || rest[v * 3 + 2] < part.second || rest[v * 3 + 2] > part.third) continue
                if (best < 0 || points[v * 3 + 1] < points[best * 3 + 1]) best = v
            }
            if (best >= 0) points.copyInto(out, i * 3, best * 3, best * 3 + 3)
        }
        return out
    }

    private val TRUNK = listOf(Triple("spine_T7", 1.22f, 1.36f), Triple("spine_L3", 1.02f, 1.18f), Triple("pelvis", 0.88f, 1.0f))

    /** Where the chest of a body with this [front] is, and the place on its traps for a bar. */
    fun chest(b: PosedBones, front: FloatArray): FloatArray = b.carry(b.rig.index("spine_T7"), front[0], front[1], front[2])
    fun traps(b: PosedBones, front: FloatArray): FloatArray = (TRUNK.size * 3).let { o -> b.carry(b.rig.index("spine_T2"), front[o], front[o + 1], front[o + 2]) }

    /** Face down over the floor: the arms stay as straight as it takes to keep the trunk with its [front] off it. */
    private fun over(rig: PoseRig, mass: PoseMass, pose: JointPose, load: PoseLoad, front: FloatArray): PosedBones {
        var p = pose
        var b = stand(rig, mass, p, load)
        repeat(6) {
            val low = TRUNK.withIndex().minOf { (i, part) -> b.carry(rig.index(part.first), front[i * 3], front[i * 3 + 1], front[i * 3 + 2])[2] }
            if (low >= CLEAR) return b
            val by = (CLEAR + 0.004f - low) / 0.5f
            fun down(g: HandGoal?) = g?.copy(up = (g.up - by).coerceAtLeast(-1f))
            p = p.copy(leftHand = down(p.leftHand), rightHand = down(p.rightHand))
            b = stand(rig, mass, p, load)
        }
        return b
    }

    /** How far the trunk stays off the floor, m. */
    private const val CLEAR = 0.02f

    /** The middle between heels and balls of the feet that stand. */
    private fun feet(b: PosedBones): FloatArray {
        val s = when (b.pose.ground) {
            PoseGround.LEFT_FOOT -> 0..0
            PoseGround.RIGHT_FOOT -> 1..1
            else -> 0..1
        }
        val spots = s.flatMap { side -> listOf(b.sole(side, 0), b.sole(side, 1), b.sole(side, 2)) }
        val n = s.count()
        // a little before the middle of the ankle, where people stand; on the balls of the feet once the heels are up
        return FloatArray(3) { k ->
            s.withIndex().sumOf { (i, side) ->
                val heel = 0.5f * (1f - PoseRig.ease((b.pose[PoseAxis.TOES, side == 0] - 8f) / 20f))
                (heel * spots[i * 3][k] + (1f - heel) / 2f * (spots[i * 3 + 1][k] + spots[i * 3 + 2][k])).toDouble()
            }.toFloat() / n
        }
    }

    /** Turns the ankles so far that the soles lie flat, as far as they go. */
    private fun flat(rig: PoseRig, pose: JointPose): JointPose {
        var p = pose
        val b = rig.moved(pose)
        for (s in 0..1) {
            val left = s == 0
            if (pose.ground == PoseGround.LEFT_FOOT && !left || pose.ground == PoseGround.RIGHT_FOOT && left) continue
            val shin = b.turn[rig.index("shin" + PoseRig.END[s])]
            val ahead = Turn.on(shin, floatArrayOf(0f, -1f, 0f)).let { if (it[2] * it[2] > 0.8f) Turn.on(b.turn[0], floatArrayOf(0f, -1f, 0f)) else it }
            val yaw = atan2(ahead[0], -ahead[1]) / PoseRig.RAD
            val m = Turn.times(Turn.back(shin), Turn.of(0f, 0f, 1f, yaw))
            // the heel may be lifted on purpose: toes that are bent up carry the foot on its ball
            val raised = pose[PoseAxis.TOES, left]
            p = p.with(PoseAxis.ANKLE, left, -atan2(m[7], m[4]) / PoseRig.RAD - raised).with(PoseAxis.ANKLE_SIDE, left, atan2(m[2], m[0]) / PoseRig.RAD * if (left) 1f else -1f)
        }
        return p
    }

    /**
     * Brings the wrist of one arm to [target] with the elbow towards [pole]; both are in the space of [bones]. The shoulder blade comes along. Out of reach the arm
     * points there. Angles stay within their limits, so the wrist may end short of a place no arm gets to.
     */
    fun arm(bones: PosedBones, pose: JointPose, left: Boolean, target: FloatArray, pole: FloatArray): JointPose {
        val rig = bones.rig
        val s = if (left) 0 else 1
        val e = PoseRig.END[s]
        val upper = rig.index("upper_arm$e")
        val chest = bones.turn[rig.index("spine_T3")]
        var p = pose
        var now = bones
        val origin = bones.place.copyOfRange(0, 3)
        repeat(4) {
            val from = FloatArray(3) { now.place[upper * 3 + it] }
            val (bend, turn) = limb(rig, upper, rig.index("forearm$e"), rig.index("hand$e"), rig.elbowAxis[s], -1f, FloatArray(3) { target[it] - from[it] }, pole, PoseAxis.ELBOW)
            val r = Turn.times(Turn.back(chest), turn)
            val a = rig.armOf(s, PoseRig.unit(Turn.on(r, rig.armWay[s])), Turn.on(r, rig.elbowAxis[s]))
            p = p.with(PoseAxis.ELBOW, left, bend).with(PoseAxis.ARM_LIFT, left, a[0]).with(PoseAxis.ARM_PLANE, left, a[1]).with(PoseAxis.ARM_TURN, left, a[2])
            now = rig.moved(p).also { it.shift(origin[0] - it.place[0], origin[1] - it.place[1], origin[2] - it.place[2]) }
        }
        return p
    }

    /** Brings the ankle of one leg to [target] with the knee towards [pole]. */
    fun leg(bones: PosedBones, pose: JointPose, left: Boolean, target: FloatArray, pole: FloatArray): JointPose {
        val rig = bones.rig
        val s = if (left) 0 else 1
        val e = PoseRig.END[s]
        val thigh = rig.index("thigh$e")
        val from = FloatArray(3) { bones.place[thigh * 3 + it] }
        val (bend, turn) = limb(rig, thigh, rig.index("shin$e"), rig.index("foot$e"), rig.kneeAxis[s], 1f, FloatArray(3) { target[it] - from[it] }, pole, PoseAxis.KNEE)
        val m = Turn.times(Turn.back(bones.turn[0]), turn)
        val sign = if (left) 1f else -1f
        return pose.with(PoseAxis.KNEE, left, bend)
            .with(PoseAxis.HIP, left, atan2(m[5], m[8]) / PoseRig.RAD)
            .with(PoseAxis.HIP_SIDE, left, -asin(m[2].coerceIn(-1f, 1f)) / PoseRig.RAD * sign)
            .with(PoseAxis.HIP_TURN, left, atan2(-m[1], m[0]) / PoseRig.RAD * sign)
    }

    /**
     * Two bones on a hinge: how far it bends so that the end is as far off as [way] is long, and the turn of the first bone that brings the end there and the hinge
     * towards [pole].
     */
    private fun limb(rig: PoseRig, first: Int, second: Int, end: Int, axis: FloatArray, sign: Float, way: FloatArray, pole: FloatArray, joint: PoseAxis): Pair<Float, FloatArray> {
        fun between(a: Int, b: Int) = FloatArray(3) { rig.joint[b * 3 + it] - rig.joint[a * 3 + it] }
        val a = between(first, second)
        val b = between(second, end)
        val far = sqrt(PoseRig.dot(way, way))
        fun reach(angle: Float): FloatArray = Turn.on(Turn.of(axis[0], axis[1], axis[2], sign * (angle - joint.rest)), b).let { c -> FloatArray(3) { a[it] + c[it] } }
        // the further it bends the nearer the end is
        var low = 0f
        var high = joint.high
        repeat(24) {
            val mid = (low + high) / 2f
            if (reach(mid).let { sqrt(PoseRig.dot(it, it)) } > far) low = mid else high = mid
        }
        val bend = (low + high) / 2f
        val h = PoseRig.unit(reach(bend))
        val d = PoseRig.unit(way)
        fun off(v: FloatArray, u: FloatArray): FloatArray = PoseRig.dot(v, u).let { t -> PoseRig.unit(FloatArray(3) { v[it] - u[it] * t }) }
        val side = off(a, h)
        val to = off(pole, d)
        val m = PoseRig.cross(h, side)
        val n = PoseRig.cross(d, to)
        return bend to FloatArray(9) { i -> d[i / 3] * h[i % 3] + to[i / 3] * side[i % 3] + n[i / 3] * m[i % 3] }
    }

    /** The height of a bar to hang from, m. */
    private const val BAR = 2.25f
}
