package com.ashrdev.aznd.ui.body3d

/**
 * How a muscle takes growth by default: [gainScale] multiplies the gain of its site (deep muscles that lift the ones above them get more, hidden ones less),
 * [profile] is the belly profile along origin (t = 0) to insertion (t = 1), [why] the anatomical reason. A shape's own [BodyShape.bellies] replace the profile,
 * [BodyShape.muscleGrowth] adds on top of the gain. Muscles not listed take the baked shape.
 */
class MuscleStyle(val gainScale: Float, val profile: BellyProfile, val why: String)

object BodyAnatomy {
    val styles: Map<String, MuscleStyle> = mapOf(
        "biceps_brachii" to MuscleStyle(1.0f, BellyProfile(0.04f, 0.96f, 0.52f, 1.0f, 1.1f), "peaked belly, thickest just past the middle of the arm"),
        "brachialis" to MuscleStyle(1.3f, BellyProfile(0.05f, 0.95f, 0.5f, 1.0f, 1.0f), "deep; its thickness lifts the biceps, so it takes extra gain"),
        "triceps_brachii" to MuscleStyle(1.1f, BellyProfile(0f, 1f, 0.42f, 1.0f, 1.2f), "horseshoe: heavy proximally, long head fills the upper arm"),
        "brachioradialis" to MuscleStyle(1.0f, BellyProfile(0f, 1f, 0.35f, 1.0f, 1.1f), "belly high on the forearm, long thin tendon"),
        "forearm_extensors" to MuscleStyle(1.0f, BellyProfile(0f, 1f, 0.4f, 1.0f, 1.1f), "mass close to the elbow"),
        "wrist_flexors" to MuscleStyle(1.0f, BellyProfile(0f, 1f, 0.4f, 1.0f, 1.1f), "mass close to the elbow"),
        "quadriceps" to MuscleStyle(1.0f, BellyProfile(0.03f, 0.97f, 0.58f, 1.0f, 0.95f), "outer sweep and a low inner teardrop: fullness moves toward the knee"),
        "hamstrings" to MuscleStyle(0.95f, BellyProfile(0f, 1f, 0.45f, 1.0f, 1.1f), "mid-thigh belly, tendons at both ends"),
        "adductors" to MuscleStyle(0.9f, BellyProfile(0f, 1f, 0.4f, 1.0f, 1.0f), "inner thigh follows the thigh, less than the quads"),
        "gastrocnemius" to MuscleStyle(1.0f, BellyProfile(0.08f, 1f, 0.38f, 0.95f, 1.15f), "diamond: widest in the upper third, tapering to the Achilles, no balloon at the knee"),
        "soleus" to MuscleStyle(0.85f, BellyProfile(0.05f, 1f, 0.5f, 1.0f, 1.0f), "deep under the gastrocnemius, adds width at the sides"),
        "tibialis_anterior" to MuscleStyle(0.9f, BellyProfile(0f, 1f, 0.35f, 1.0f, 1.0f), "shin muscle, belly high"),
        "pectoralis_major" to MuscleStyle(1.0f, BellyProfile(0f, 1f, 0.55f, 1.0f, 1.2f), "thick lower and outer fibres, flat inner border"),
        "latissimus_dorsi" to MuscleStyle(1.0f, BellyProfile(0f, 1f, 0.45f, 1.0f, 1.1f), "wide sheet whose lower outer edge flares"),
        "trapezius" to MuscleStyle(1.0f, BellyProfile(0f, 1f, 0.4f, 1.0f, 1.2f), "mass in the upper and middle parts"),
        "gluteus_maximus" to MuscleStyle(1.1f, BellyProfile(0.02f, 0.98f, 0.45f, 1.0f, 1.3f), "full, blunt belly forming the shelf"),
        "deltoid" to MuscleStyle(1.0f, BellyProfile(0f, 1f, 0.45f, 1.0f, 1.2f), "round cap, thickest mid-belly")
    )

    fun style(stem: String): MuscleStyle? = styles[stem]
}
