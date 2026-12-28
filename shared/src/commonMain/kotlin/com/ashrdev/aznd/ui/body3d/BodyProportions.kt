package com.ashrdev.aznd.ui.body3d

import kotlin.math.pow

/**
 * What the app adds to a shape so that it looks like one body. The model itself connects nothing: every joint, hand and foot keeps the size it is given.
 * Here the values nobody has set get one that suits the rest; a value that was set is only touched where no body could have it.
 *
 * Bone answers years of load with a little breadth, about a tenth of what the muscle over it gains. On limbs larger than people get, the joints have to
 * follow much more, or they look like sticks under the muscle. The change from the one to the other is gradual.
 */
object BodyProportions {
    /**
     * The largest each tape gets, without its fat and next to the average of the sex: about 85 cm round the arm, 180 round the chest and 110 round the thigh of a man.
     * That is more than anybody has, and still one body.
     */
    private val LARGEST = mapOf("upper_arm" to 2.84f, "forearm" to 2.10f, "thigh" to 1.98f, "calf" to 1.80f, "chest" to 1.86f, "neck" to 1.74f, "waist" to 1.75f, "hips" to 1.42f)

    /** What a tape may be next to another one that was set: so many times a power of it. Nobody has the arms of a champion on the chest of a beginner. */
    private val BESIDE = mapOf(
        "upper_arm" to listOf(Tie("chest", 1.5f, 1.30f), Tie("forearm", 1.45f, 1.30f)), "forearm" to listOf(Tie("upper_arm", 0.62f, 1.20f)),
        "chest" to listOf(Tie("upper_arm", 0.62f, 1.28f), Tie("thigh", 0.9f, 1.38f)), "neck" to listOf(Tie("chest", 0.9f, 1.28f)),
        "thigh" to listOf(Tie("calf", 1.1f, 1.28f), Tie("chest", 0.95f, 1.35f)), "calf" to listOf(Tie("thigh", 0.85f, 1.25f))
    )

    /** What goes along with a tape beyond [TRAINED] when nobody set it: a power of the growth. */
    private val ALONG = mapOf(
        "upper_arm" to mapOf("forearm" to 0.62f, "chest" to 0.62f, "neck" to 0.45f, "thigh" to 0.40f, "calf" to 0.30f), "forearm" to mapOf("upper_arm" to 0.80f, "chest" to 0.45f),
        "chest" to mapOf("upper_arm" to 1.10f, "neck" to 0.70f, "forearm" to 0.65f, "thigh" to 0.65f, "calf" to 0.45f, "waist" to 0.25f, "hips" to 0.20f),
        "thigh" to mapOf("calf" to 0.75f, "hips" to 0.45f, "chest" to 0.45f, "upper_arm" to 0.55f, "forearm" to 0.35f, "neck" to 0.30f), "calf" to mapOf("thigh" to 0.80f),
        "neck" to mapOf("chest" to 0.50f, "upper_arm" to 0.50f)
    )
    private const val TRAINED = 1.10f

    private class Tie(val site: String, val power: Float, val room: Float)

    private fun plain(site: String) = site.removeSuffix("_l").removeSuffix("_r")

    /** The tape of [name] that is on the side of [site], or the larger of both. */
    private fun next(shape: BodyShape, site: String, name: String): Float? {
        val own = BodyShape.siteOf.values.filter { plain(it) == name && it !in shape.free }
        val same = own.filter { it == name || site == plain(site) || it.takeLast(2) == site.takeLast(2) }
        return same.maxOfOrNull { shape.tape(it) }
    }

    /** The largest the tape of [site] can be on [shape], as a ratio like those of the shape. */
    internal fun most(site: String, shape: BodyShape): Float {
        val name = plain(site)
        val alone = LARGEST[name] ?: return Float.MAX_VALUE
        return (BESIDE[name] ?: return alone).fold(alone) { most, tie -> next(shape, site, tie.site)?.let { minOf(most, tie.room * it.pow(tie.power)) } ?: most }.coerceAtLeast(minOf(1f, alone))
    }

    /** [shape] with sizes that go together: none is larger than [LARGEST] or than the ones beside it allow, and what nobody set grows along with a large one. */
    internal fun together(shape: BodyShape): BodyShape {
        var out = shape
        for (site in BodyShape.siteOf.values) if (site !in shape.free) most(site, shape).let { if (shape.tape(site) > it) out = out.withTape(site, it) }
        val set = out
        for (site in shape.free) {
            val along = ALONG.entries.maxOfOrNull { (driver, on) -> on[plain(site)]?.let { p -> next(set, site, driver)?.let { (it / TRAINED).coerceAtLeast(1f).pow(p) } } ?: 1f } ?: 1f
            if (along > 1.01f) out = out.withTape(site, along)
        }
        return out
    }

    /**
     * Who carries more fat has more muscle and bone under it too, most of all in the legs: how much the tape without its fat gains with every percent of body fat
     * above the usual, for men and women. Thigh, calf, upper arm and waist are fitted to the tapes and scans of 9000 adults from 20 to 59 (NHANES 1999-2004), the
     * others are set between them.
     */
    private val CARRIED = mapOf(
        "thigh" to (0.0086f to 0.0094f), "calf" to (0.0096f to 0.0093f), "hips" to (0.0060f to 0.0060f), "waist" to (0.0084f to 0f), "chest" to (0.0050f to 0.0040f),
        "upper_arm" to (0.0042f to 0.0036f), "forearm" to (0.0045f to 0.0045f), "neck" to (0.0040f to 0.0040f)
    )

    /** Percent above the usual body fat up to which that goes on. */
    private const val CARRIED_MOST = 20f

    /** [shape] with what a body of [percent] fat has under it at the tapes [unset], which nobody measured. */
    internal fun carry(shape: BodyShape, percent: Float, unset: Set<String>): BodyShape {
        val more = (percent - FatModel.median(shape.sex)).coerceIn(0f, CARRIED_MOST)
        if (more <= 0f) return shape
        return unset.fold(shape) { all, site ->
            val (man, woman) = CARRIED[plain(site)] ?: return@fold all
            all.withTape(site, (if (site in all.free) 1f else all.tape(site)) * (1f + (man + (woman - man) * shape.sex) * more))
        }
    }

    private const val NATURAL = 0.11f
    private const val LARGE = 0.42f
    private const val FROM = 1.25f
    private const val FULL = 1.9f

    /** What hands and feet take of the growth of the wrist and the ankle, across and along. */
    private const val END_BREADTH = 0.95f
    private const val END_LENGTH = 0.6f

    /** Hands and feet get no larger than this, however large the limb is. */
    private const val END_MOST = 1.18f

    /** The elbow lies between a very big and a smaller limb and takes less than the average of the two. */
    private const val ELBOW = 0.82f

    private const val CORE_SHARE = 0.85f

    /** The breadth of a joint between limbs of [ratio] times their resting circumference. */
    fun joint(ratio: Float): Float {
        if (ratio <= 1f) return 1f + (ratio - 1f) * NATURAL
        val q = ((ratio - FROM) / (FULL - FROM)).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
        return 1f + (ratio - 1f) * (NATURAL + (LARGE - NATURAL) * q)
    }

    /** [shape] as one body: its joints follow the limbs and the muscles of the core the others. */
    fun follow(shape: BodyShape): BodyShape = shape.copy(coreShare = CORE_SHARE, proportioned = true)

    /** [skeleton] with a value for every joint, hand and foot it does not set, for limbs whose tapes are [ratio] (by site name) times the resting ones. */
    fun joints(skeleton: SkeletonShape, ratio: (String) -> Float): SkeletonShape {
        fun side(set: Map<SkeletalAxis, Float>, s: String): Map<SkeletalAxis, Float> {
            fun size(site: String) = ratio("${site}_$s").coerceIn(BodyRig.SMALLEST_FRAME, BodyRig.largest.getValue(site))
            val f = size("forearm")
            val c = size("calf")
            val wrist = joint(f)
            val ankle = joint(c)
            val hand = (1f + (wrist - 1f) * END_BREADTH).coerceAtMost(END_MOST)
            val palm = (1f + (wrist - 1f) * END_LENGTH).coerceAtMost(END_MOST)
            val foot = (1f + (ankle - 1f) * END_BREADTH).coerceAtMost(END_MOST)
            val sole = (1f + (ankle - 1f) * END_LENGTH).coerceAtMost(END_MOST)
            val all = mapOf(
                SkeletalAxis.ELBOW_BREADTH to 1f + (joint((size("upper_arm") + f) * 0.5f) - 1f) * ELBOW, SkeletalAxis.WRIST_BREADTH to wrist,
                SkeletalAxis.HAND_BREADTH to hand, SkeletalAxis.METACARPUS_LENGTH to palm, SkeletalAxis.PHALANX_LENGTH to palm,
                SkeletalAxis.KNEE_BREADTH to joint((size("thigh") + c) * 0.5f), SkeletalAxis.ANKLE_BREADTH to ankle,
                SkeletalAxis.FOOT_BREADTH to foot, SkeletalAxis.FOOT_LENGTH to sole, SkeletalAxis.TOE_LENGTH to sole
            )
            return all.filter { it.key !in set && it.key !in skeleton.values && it.value != 1f } + set
        }
        return skeleton.copy(left = side(skeleton.left, "l"), right = side(skeleton.right, "r"))
    }
}
