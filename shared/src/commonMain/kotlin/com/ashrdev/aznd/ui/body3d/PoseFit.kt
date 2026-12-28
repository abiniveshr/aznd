package com.ashrdev.aznd.ui.body3d

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/** Makes a movement that was drawn for another body fit this one: its bar lies on the floor and not in it, and passes before the legs and not through them. */
internal object PoseFit {
    fun stand(rig: PoseRig, mass: PoseMass, ask: PoseAsk, front: FloatArray): PosedBones {
        var pose = ask.pose
        var bones = PoseReach.stand(rig, mass, pose, ask.load, front)
        val bar = ask.load.gear == PoseGear.BARBELL || ask.load.gear == PoseGear.LIGHT_BARBELL
        if (pose.leftHand != null && pose.rightHand != null && (bar && ask.load.onShoulders || ask.load.gear == PoseGear.BARBELL && pose.ground == PoseGround.BENCH)) {
            repeat(5) {
                val at = GearMesh.middle(bones)
                fun moved(front: Float, up: Float) {
                    fun by(g: HandGoal) = g.copy(front = g.front + front / ARM, up = g.up + up / ARM)
                    pose = pose.copy(leftHand = pose.leftHand?.let(::by), rightHand = pose.rightHand?.let(::by))
                }
                if (ask.load.onShoulders) {
                    // on the traps, whatever their size
                    val to = PoseReach.traps(bones, front)
                    val y = to[1] + LIES - at[1]
                    val z = to[2] + 0.01f - at[2]
                    if (abs(y) < 0.004f && abs(z) < 0.02f) return bones
                    moved(-y, z * 0.7f)
                } else {
                    // no deeper than the chest
                    val z = PoseReach.chest(bones, front)[2] + LIES - at[2]
                    if (z < 0.003f) return bones
                    moved(0f, z)
                }
                bones = PoseReach.stand(rig, mass, pose, ask.load, front)
            }
            return bones
        }
        if (!bar || ask.load.onShoulders || pose.ground != PoseGround.FEET || pose.leftHand == null || pose.rightHand == null) return bones
        val low = ask.load.gear.plates
        repeat(7) {
            val at = GearMesh.middle(bones)
            val short = low - at[2]
            val into = legs(bones, at)
            if (short < 0.004f && into < 0.004f) return bones
            if (short > 0f) for (left in listOf(true, false)) {
                pose = pose.with(PoseAxis.HIP, left, max(0f, pose[PoseAxis.HIP, left] - short * 150f)).with(PoseAxis.KNEE, left, max(0f, pose[PoseAxis.KNEE, left] - short * 170f))
            }
            if (into > 0f) {
                fun ahead(g: HandGoal) = g.copy(front = g.front + into * 1.7f)
                pose = pose.copy(leftHand = pose.leftHand?.let(::ahead), rightHand = pose.rightHand?.let(::ahead))
            }
            bones = PoseReach.stand(rig, mass, pose, ask.load, front)
        }
        return bones
    }

    /** How far a bar at [at] is inside the legs, seen from the side, m; negative when it is before them. */
    private fun legs(bones: PosedBones, at: FloatArray): Float {
        var most = -1f
        for (e in PoseRig.END) {
            val hip = bones.joint("thigh$e")
            val knee = bones.joint("shin$e")
            val ankle = bones.joint("foot$e")
            for ((a, b, thick) in listOf(Triple(hip, knee, THIGH), Triple(knee, ankle, SHIN))) {
                val y = b[1] - a[1]
                val z = b[2] - a[2]
                val t = ((at[1] - a[1]) * y + (at[2] - a[2]) * z) / (y * y + z * z).coerceAtLeast(1e-6f)
                if (t < 0f || t > 1f) continue
                // before the leg is towards -y; what is behind it is held there on purpose
                val dy = at[1] - a[1] - y * t
                val dz = at[2] - a[2] - z * t
                val far = sqrt(dy * dy + dz * dz)
                if (dy < 0.05f) most = max(most, thick - if (dy < 0f) far else -far)
            }
        }
        return most
    }

    /** The length of an arm, m, and how far the middle of a bar is from what it lies on. */
    private const val ARM = 0.55f
    private const val LIES = 0.012f
    private const val THIGH = 0.095f
    private const val SHIN = 0.068f
}
