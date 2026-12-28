package com.ashrdev.aznd.ui.body3d

import com.ashrdev.aznd.domain.body.MeasurementSite
import com.ashrdev.aznd.domain.nutrition.Sex

/**
 * Proportions of the body model. [sex] blends the male preset (0) into the female one (1); [height] is the
 * standing height in metres; every other value is a multiplier around 1.0 applied on top of that blend.
 */
data class BodyShape(
    val sex: Float = 0f,
    val height: Float = BodyPresets.male.height,
    val muscularity: Float = 1f,
    /** The tape round the shoulders, NaN when there is none: they follow the arms and the chest then. */
    val shoulderWidth: Float = Float.NaN,
    val chestGirth: Float = 1f,
    val waistGirth: Float = 1f,
    val hipGirth: Float = 1f,
    val hipWidth: Float = 1f,
    val neckGirth: Float = 1f,
    val armLength: Float = 1f,
    val legLength: Float = 1f,
    val upperArmGirthL: Float = 1f,
    val upperArmGirthR: Float = 1f,
    val forearmGirthL: Float = 1f,
    val forearmGirthR: Float = 1f,
    val thighGirthL: Float = 1f,
    val thighGirthR: Float = 1f,
    val calfGirthL: Float = 1f,
    val calfGirthR: Float = 1f,
    /**
     * The size of single muscles, keyed by muscle name without region suffix ("biceps_brachii", "deltoid",
     * "latissimus_dorsi", ...) and optionally with a side ("biceps_brachii_left"; a side entry wins). 1 = the resting model, 1.5 = the muscle's elite hypertrophy
     * shape, above that it continues linearly up to the largest shape, 0.5 = the starved shape. A muscle named here has that size whatever the tapes say; the
     * others of its measurement site make up the rest of the tape. Muscles no site drives stay at rest unless they are named.
     */
    val muscleGrowth: Map<String, Float> = emptyMap(),
    /**
     * Belly profiles (origin end, insertion end, peak position, peak magnitude, fullness) of single muscles, same keys as [muscleGrowth]. The morphs have no
     * per-region sub-morphs, so a non-default profile scales the muscle's morph delta per vertex by its factor along the INS1 origin-to-insertion coordinate.
     */
    val bellies: Map<String, BellyProfile> = emptyMap(),
    /** The blocks of the abs: lines, sizes and edges of each side. */
    val abs: AbShape = AbShape(),
    /** The bones: lengths, breadths, angles. The girths above are relative to the body with this skeleton. */
    val skeleton: SkeletonShape = SkeletonShape(),
    /** The shape of the muscles apart from their size: where bellies end and are fullest, which head leads. */
    val forms: MuscleFormShape = MuscleFormShape(),
    /** How much of the average growth of arms, chest and thighs the muscles of the core take over, 0 = they grow by [muscleGrowth] alone. */
    val coreShare: Float = 0f,
    /** Whether joints, hands and feet nobody set follow the limbs, see [BodyProportions]. */
    val proportioned: Boolean = false,
    /** Measurement sites (their names in [BodyRig.sites]) nobody measured or set: their girth above does not count, the tape is what the muscles make it. */
    val free: Set<String> = emptySet(),
    /** How much further, in metres, each arm stands off the trunk and each thigh off the other, for what lies over the muscles. */
    val armRoom: Float = 0f,
    val legRoom: Float = 0f,
    /** Whether another [height] only makes the body larger or smaller. Otherwise its proportions change with it as they do in people. */
    val keepProportions: Boolean = true
) {
    /** See [BodyStature]. */
    internal val stature: Float get() = BodyStature.of(height, sex, keepProportions)

    /** The ratio of the tape of [site]. */
    internal fun tape(site: String): Float = when (site) {
        "upper_arm_l" -> upperArmGirthL
        "upper_arm_r" -> upperArmGirthR
        "forearm_l" -> forearmGirthL
        "forearm_r" -> forearmGirthR
        "thigh_l" -> thighGirthL
        "thigh_r" -> thighGirthR
        "calf_l" -> calfGirthL
        "calf_r" -> calfGirthR
        "chest" -> chestGirth
        "waist" -> waistGirth
        "hips" -> hipGirth
        "neck" -> neckGirth
        else -> 1f
    }

    /** This shape with the tape of [site] at [ratio]. */
    internal fun withTape(site: String, ratio: Float): BodyShape = when (site) {
        "upper_arm_l" -> copy(upperArmGirthL = ratio)
        "upper_arm_r" -> copy(upperArmGirthR = ratio)
        "forearm_l" -> copy(forearmGirthL = ratio)
        "forearm_r" -> copy(forearmGirthR = ratio)
        "thigh_l" -> copy(thighGirthL = ratio)
        "thigh_r" -> copy(thighGirthR = ratio)
        "calf_l" -> copy(calfGirthL = ratio)
        "calf_r" -> copy(calfGirthR = ratio)
        "chest" -> copy(chestGirth = ratio)
        "waist" -> copy(waistGirth = ratio)
        "hips" -> copy(hipGirth = ratio)
        "neck" -> copy(neckGirth = ratio)
        else -> this
    }.copy(free = free - site)

    companion object {
        /** The site of the model behind each logged tape. */
        val siteOf: Map<MeasurementSite, String> = mapOf(
            MeasurementSite.NECK to "neck", MeasurementSite.CHEST to "chest", MeasurementSite.WAIST to "waist", MeasurementSite.HIPS to "hips",
            MeasurementSite.BICEP_LEFT to "upper_arm_l", MeasurementSite.BICEP_RIGHT to "upper_arm_r", MeasurementSite.FOREARM_LEFT to "forearm_l",
            MeasurementSite.FOREARM_RIGHT to "forearm_r", MeasurementSite.THIGH_LEFT to "thigh_l", MeasurementSite.THIGH_RIGHT to "thigh_r",
            MeasurementSite.CALF_LEFT to "calf_l", MeasurementSite.CALF_RIGHT to "calf_r"
        )

        /** What the bones alone make of the tape of [site]. */
        internal fun bonesOf(skeleton: SkeletonShape, site: MeasurementSite): Float = SkeletonGirths(skeleton).let { b ->
            when (site) {
                MeasurementSite.CHEST -> b.chest
                MeasurementSite.WAIST -> b.waist
                MeasurementSite.HIPS -> b.hips
                MeasurementSite.BICEP_LEFT -> b.arm(true)
                MeasurementSite.BICEP_RIGHT -> b.arm(false)
                MeasurementSite.FOREARM_LEFT -> b.forearm(true)
                MeasurementSite.FOREARM_RIGHT -> b.forearm(false)
                MeasurementSite.THIGH_LEFT -> b.thigh(true)
                MeasurementSite.THIGH_RIGHT -> b.thigh(false)
                MeasurementSite.CALF_LEFT -> b.calf(true)
                MeasurementSite.CALF_RIGHT -> b.calf(false)
                else -> 1f
            }
        }

        val Default = BodyShape()

        /** The preset figure for [sex] (0 male .. 1 female), at that sex's preset height. */
        fun forSex(sex: Float): BodyShape =
            BodyShape(sex = sex, height = BodyPresets.blend(sex).height)

        /**
         * A shape from logged tape measurements (centimetres). Each logged value is compared with a reference
         * for the sex and the ratio (no upper or lower limit) scales the matching part. Missing sites follow their muscles.
         * Body fat is ignored. A null [sex] uses the male figure. Unless the figure is to [keepProportions], a tape has its centimetres at every height.
         */
        fun fromMeasurements(sex: Sex?, latest: Map<MeasurementSite, Double>, skeleton: SkeletonShape = SkeletonShape(), keepProportions: Boolean = false): BodyShape {
            val s = if (sex == Sex.FEMALE) 1f else 0f
            val height = (latest[MeasurementSite.HEIGHT] ?: BodyReference.cm(MeasurementSite.HEIGHT, s)).toFloat()
            // a tape goes round bone and muscle: what a broader skeleton or the height already explains is not muscle
            fun ratio(site: MeasurementSite): Float =
                ((latest[site] ?: return 1f) / BodyReference.cm(site, s)).toFloat().coerceAtLeast(0.05f) / bonesOf(skeleton, site) / BodyStature.tape(site, height, s, keepProportions)
            return BodyProportions.follow(BodyShape(
                sex = s,
                height = height / 100f,
                shoulderWidth = if (MeasurementSite.SHOULDERS in latest) ratio(MeasurementSite.SHOULDERS) else Float.NaN,
                chestGirth = ratio(MeasurementSite.CHEST),
                waistGirth = ratio(MeasurementSite.WAIST),
                hipGirth = ratio(MeasurementSite.HIPS),
                neckGirth = ratio(MeasurementSite.NECK),
                upperArmGirthL = ratio(MeasurementSite.BICEP_LEFT),
                upperArmGirthR = ratio(MeasurementSite.BICEP_RIGHT),
                forearmGirthL = ratio(MeasurementSite.FOREARM_LEFT),
                forearmGirthR = ratio(MeasurementSite.FOREARM_RIGHT),
                thighGirthL = ratio(MeasurementSite.THIGH_LEFT),
                thighGirthR = ratio(MeasurementSite.THIGH_RIGHT),
                calfGirthL = ratio(MeasurementSite.CALF_LEFT),
                calfGirthR = ratio(MeasurementSite.CALF_RIGHT),
                skeleton = skeleton,
                free = siteOf.filter { it.key !in latest }.values.toSet(),
                keepProportions = keepProportions
            ))
        }
    }
}

/** The tape values (centimetres) of the resting model of each sex: a body with these measurements is the model as it is. */
object BodyReference {
    /** The means of the 4082 men of ANSUR II (2012), to the half centimetre. */
    private val male = mapOf(
        MeasurementSite.HEIGHT to 175.5, MeasurementSite.NECK to 40.0, MeasurementSite.SHOULDERS to 118.0, MeasurementSite.CHEST to 106.0,
        MeasurementSite.WAIST to 94.0, MeasurementSite.HIPS to 102.0, MeasurementSite.BICEP_LEFT to 36.0, MeasurementSite.BICEP_RIGHT to 36.0,
        MeasurementSite.FOREARM_LEFT to 31.0, MeasurementSite.FOREARM_RIGHT to 31.0, MeasurementSite.THIGH_LEFT to 62.5,
        MeasurementSite.THIGH_RIGHT to 62.5, MeasurementSite.CALF_LEFT to 39.0, MeasurementSite.CALF_RIGHT to 39.0
    )
    /** The means of the 1986 women of ANSUR II (2012), to the half centimetre. */
    private val female = mapOf(
        MeasurementSite.HEIGHT to 163.0, MeasurementSite.NECK to 33.0, MeasurementSite.SHOULDERS to 103.0, MeasurementSite.CHEST to 94.5,
        MeasurementSite.WAIST to 86.0, MeasurementSite.HIPS to 102.0, MeasurementSite.BICEP_LEFT to 30.5, MeasurementSite.BICEP_RIGHT to 30.5,
        MeasurementSite.FOREARM_LEFT to 26.5, MeasurementSite.FOREARM_RIGHT to 26.5, MeasurementSite.THIGH_LEFT to 61.5,
        MeasurementSite.THIGH_RIGHT to 61.5, MeasurementSite.CALF_LEFT to 37.5, MeasurementSite.CALF_RIGHT to 37.5
    )

    /** [sex] 0 male .. 1 female. Body fat is no tape value and has none. */
    fun cm(site: MeasurementSite, sex: Float): Double {
        val m = male[site] ?: return 1.0
        return m + ((female[site] ?: m) - m) * sex
    }

    /** What the tape of [site] says on the model with [skeleton] at [height] centimetres, before anything is asked of it. */
    internal fun unit(site: MeasurementSite, sex: Float, height: Float, skeleton: SkeletonShape, keepProportions: Boolean): Float =
        cm(site, sex).toFloat() * BodyShape.bonesOf(skeleton, site) * BodyStature.tape(site, height, sex, keepProportions)

    /**
     * The breadth from one acromion to the other (centimetres) of a body [height] centimetres tall with clavicles [clavicle] times as long as the model's, while the
     * chest has its resting size; a wider one carries the shoulders further out.
     */
    fun shoulders(sex: Float, height: Float, clavicle: Float, keepProportions: Boolean): Float {
        val preset = BodyPresets.blend(sex)
        val half = SHOULDER_ROOT + SHOULDER_REACH * preset.shoulderLength * clavicle + preset.shoulderOffset
        return 200f * half * (MALE_SIZE + (FEMALE_SIZE - MALE_SIZE) * sex.coerceIn(0f, 1f)) * BodyStature.shoulders(height, sex, keepProportions)
    }

    /** Metres from the middle of the model to the clavicle and from there to the acromion, and how large the average man and woman are next to it. */
    private const val SHOULDER_ROOT = 0.0401f
    private const val SHOULDER_REACH = 0.169f
    private const val MALE_SIZE = 1.003f
    private const val FEMALE_SIZE = 0.922f
}

/**
 * The values a sex preset fixes, before the [BodyShape] multipliers. Offsets are metres, +X is the body's left. The girths of chest, neck, hips and limbs are
 * tapes at rest; [thoraxGirth] and [cervicalGirth] are the bones with everything on them. [outlet] is how much further apart the seat bones are than the hip joints
 * alone put them. What else differs in the bones is in [BodyPresets.femaleFrame].
 */
data class BodyPreset(
    val height: Float,
    val muscularity: Float,
    val shoulderLength: Float,
    val shoulderOffset: Float,
    val thoraxGirth: Float,
    val cervicalGirth: Float,
    val chestGirth: Float,
    val waistGirth: Float,
    val hipGirth: Float,
    val pelvisX: Float,
    val pelvisZ: Float,
    val thighHeadOffset: Float,
    val neckGirth: Float,
    val armLength: Float,
    val upperArmGirth: Float,
    val forearmGirth: Float,
    val thighGirth: Float,
    val calfGirth: Float,
    val outlet: Float
)

/** All sex preset constants, in one place. */
object BodyPresets {
    val male = BodyPreset(
        height = 1.755f,
        muscularity = 0.5f,
        shoulderLength = 1.0f,
        shoulderOffset = 0f,
        thoraxGirth = 0.96f,
        cervicalGirth = 1.0f,
        chestGirth = 0.995f,
        waistGirth = 0.98f,
        hipGirth = 1.052f,
        pelvisX = 0.92f,
        pelvisZ = 1.0f,
        thighHeadOffset = 0f,
        neckGirth = 1.0f,
        armLength = 1.0f,
        upperArmGirth = 1.14f,
        forearmGirth = 1.19f,
        thighGirth = 1.05f,
        calfGirth = 1.05f,
        outlet = 0f
    )

    val female = BodyPreset(
        height = 1.63f,
        muscularity = 0.2f,
        shoulderLength = 0.875f,
        shoulderOffset = 0f,
        thoraxGirth = 0.88f,
        cervicalGirth = 0.86f,
        chestGirth = 0.825f,
        waistGirth = 0.92f,
        hipGirth = 0.973f,
        pelvisX = 0.92f,
        pelvisZ = 1.05f,
        thighHeadOffset = 0.0017f,
        neckGirth = 1.0f,
        armLength = 1.0f,
        upperArmGirth = 0.875f,
        forearmGirth = 1.08f,
        thighGirth = 0.96f,
        calfGirth = 1.013f,
        outlet = 0.16f
    )

    /**
     * The skeleton of the average woman next to that of the average man at the same height, in the unit of each [SkeletalAxis]. A slider counts from here, so its
     * neutral is the average of either sex. Breadths and lengths follow ANSUR II, the pelvis its breadths on CT; tilt, torsion and knee angle are half to all of
     * the mean difference between the sexes; shafts, shoulder blades, lordosis and carrying angle are general anatomical knowledge.
     */
    val femaleFrame: Map<SkeletalAxis, Float> = mapOf(
        SkeletalAxis.CRANIUM_SIZE to 1.0f,
        SkeletalAxis.CRANIUM_LENGTH to 0.935f,
        SkeletalAxis.CLAVICLE_ELEVATION to -2f,
        SkeletalAxis.LOWER_THORAX_BREADTH to 0.98f,
        SkeletalAxis.LUMBAR_LORDOSIS to 4f,
        SkeletalAxis.SCAPULA_HEIGHT to 0.96f,
        SkeletalAxis.SCAPULA_BREADTH to 0.96f,
        SkeletalAxis.HUMERUS_BREADTH to 0.94f,
        SkeletalAxis.CARRYING_ANGLE to 3f,
        SkeletalAxis.RADIUS_ULNA_LENGTH to 0.97f,
        SkeletalAxis.RADIUS_ULNA_BREADTH to 0.95f,
        SkeletalAxis.HAND_BREADTH to 0.95f,
        SkeletalAxis.PELVIS_HEIGHT to 0.97f,
        SkeletalAxis.BIILIAC_BREADTH to 1.08f,
        SkeletalAxis.BIACETABULAR_BREADTH to 1.107f,
        SkeletalAxis.PELVIC_TILT to 3f,
        SkeletalAxis.FEMUR_BREADTH to 0.955f,
        SkeletalAxis.FEMORAL_TORSION to 4f,
        SkeletalAxis.KNEE_VALGUS to 1.8f,
        SkeletalAxis.TIBIA_FIBULA_BREADTH to 0.965f,
        SkeletalAxis.ANKLE_BREADTH to 1.02f,
        SkeletalAxis.FOOT_LENGTH to 1.10f,
        SkeletalAxis.FOOT_BREADTH to 0.975f,
        SkeletalAxis.TOE_LENGTH to 1.08f
    )

    /** The same for the average man next to the bones the model was made from: a shorter skull and longer feet, both from ANSUR II. */
    private val maleFrame: Map<SkeletalAxis, Float> = mapOf(
        SkeletalAxis.CLAVICLE_ELEVATION to -4f,
        SkeletalAxis.CRANIUM_LENGTH to 0.935f,
        SkeletalAxis.FOOT_LENGTH to 1.12f,
        SkeletalAxis.TOE_LENGTH to 1.10f
    )

    /** What the average body of [sex] makes of [axis]: a factor for a ratio, something to add for an angle or a distance. */
    fun frame(axis: SkeletalAxis, sex: Float): Float {
        val man = maleFrame[axis] ?: axis.neutral
        return man + ((femaleFrame[axis] ?: axis.neutral) - man) * sex.coerceIn(0f, 1f)
    }

    /**
     * What the average body of [sex] has more or less of the muscles that no tape tells anything about, as a weight of their growth. The cross-sections of a woman's
     * upper body are about 40 % smaller than a man's.
     */
    fun untaped(muscle: String, sex: Float): Float = when (muscle) {
        // the largest muscle of the arm and shoulder: the resting model has two thirds of what a man has
        "deltoid" -> 0.10f - 0.24f * sex.coerceIn(0f, 1f)
        "supraspinatus", "infraspinatus", "teres_minor", "subscapularis" -> -0.15f * sex.coerceIn(0f, 1f)
        else -> 0f
    }

    /** The forms of [shape] with what the muscles of a woman have by themselves: less breadth at the side of the shoulder. */
    fun forms(shape: BodyShape): MuscleFormShape {
        val sex = shape.sex.coerceIn(0f, 1f)
        if (sex == 0f) return shape.forms
        val a = MuscleForm.DELTOID_LATERAL
        fun v(left: Boolean) = shape.forms.value(a, left) - 0.4f * sex
        return shape.forms.with(a, true, v(true)).with(a, false, v(false))
    }

    /** Linear blend of the two presets; [sex] is clamped to 0..1. */
    fun blend(sex: Float): BodyPreset {
        val t = sex.coerceIn(0f, 1f)
        fun l(a: Float, b: Float) = a + (b - a) * t
        val m = male
        val f = female
        return BodyPreset(
            l(m.height, f.height), l(m.muscularity, f.muscularity), l(m.shoulderLength, f.shoulderLength),
            l(m.shoulderOffset, f.shoulderOffset), l(m.thoraxGirth, f.thoraxGirth), l(m.cervicalGirth, f.cervicalGirth),
            l(m.chestGirth, f.chestGirth), l(m.waistGirth, f.waistGirth), l(m.hipGirth, f.hipGirth),
            l(m.pelvisX, f.pelvisX), l(m.pelvisZ, f.pelvisZ), l(m.thighHeadOffset, f.thighHeadOffset),
            l(m.neckGirth, f.neckGirth), l(m.armLength, f.armLength), l(m.upperArmGirth, f.upperArmGirth),
            l(m.forearmGirth, f.forearmGirth), l(m.thighGirth, f.thighGirth), l(m.calfGirth, f.calfGirth), l(m.outlet, f.outlet)
        )
    }
}
