package com.ashrdev.aznd.ui.body3d

/**
 * What the app adds to a shape so that it looks like one body. The model itself connects nothing: every joint, hand and foot keeps the size it is given.
 * Here the values nobody has set get one that suits the rest; a value that was set is never touched.
 *
 * Bone answers years of load with a little breadth, about a tenth of what the muscle over it gains. On limbs larger than people get, the joints have to
 * follow much more, or they look like sticks under the muscle. The change from the one to the other is gradual.
 */
object BodyProportions {
    private const val NATURAL = 0.11f
    private const val LARGE = 0.42f
    private const val FROM = 1.25f
    private const val FULL = 1.9f

    /** What hands and feet take of the growth of the wrist and the ankle, across and along. */
    private const val END_BREADTH = 0.95f
    private const val END_LENGTH = 0.6f

    /** The elbow lies between a very big and a smaller limb and takes less than the average of the two. */
    private const val ELBOW = 0.82f

    private const val CORE_SHARE = 0.85f

    /** The breadth of a joint between limbs of [ratio] times their resting circumference. */
    fun joint(ratio: Float): Float {
        if (ratio <= 1f) return 1f + (ratio - 1f) * NATURAL
        val q = ((ratio - FROM) / (FULL - FROM)).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
        return 1f + (ratio - 1f) * (NATURAL + (LARGE - NATURAL) * q)
    }

    fun follow(shape: BodyShape): BodyShape {
        fun size(site: String, ratio: Float) = ratio.coerceIn(BodyRig.SMALLEST_FRAME, BodyRig.largest.getValue(site))
        fun side(set: Map<SkeletalAxis, Float>, arm: Float, forearm: Float, thigh: Float, calf: Float): Map<SkeletalAxis, Float> {
            val f = size("forearm", forearm)
            val c = size("calf", calf)
            val wrist = joint(f)
            val ankle = joint(c)
            val hand = 1f + (wrist - 1f) * END_BREADTH
            val palm = 1f + (wrist - 1f) * END_LENGTH
            val foot = 1f + (ankle - 1f) * END_BREADTH
            val sole = 1f + (ankle - 1f) * END_LENGTH
            val all = mapOf(
                SkeletalAxis.ELBOW_BREADTH to 1f + (joint((size("upper_arm", arm) + f) * 0.5f) - 1f) * ELBOW, SkeletalAxis.WRIST_BREADTH to wrist,
                SkeletalAxis.HAND_BREADTH to hand, SkeletalAxis.METACARPUS_LENGTH to palm, SkeletalAxis.PHALANX_LENGTH to palm,
                SkeletalAxis.KNEE_BREADTH to joint((size("thigh", thigh) + c) * 0.5f), SkeletalAxis.ANKLE_BREADTH to ankle,
                SkeletalAxis.FOOT_BREADTH to foot, SkeletalAxis.FOOT_LENGTH to sole, SkeletalAxis.TOE_LENGTH to sole
            )
            return all.filter { it.key !in set && it.key !in shape.skeleton.values && it.value != 1f } + set
        }
        val s = shape.skeleton
        return shape.copy(
            skeleton = s.copy(
                left = side(s.left, shape.upperArmGirthL, shape.forearmGirthL, shape.thighGirthL, shape.calfGirthL),
                right = side(s.right, shape.upperArmGirthR, shape.forearmGirthR, shape.thighGirthR, shape.calfGirthR)
            ),
            coreShare = CORE_SHARE
        )
    }
}
