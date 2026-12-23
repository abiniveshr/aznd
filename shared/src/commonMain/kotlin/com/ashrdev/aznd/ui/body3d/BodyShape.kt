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
    val shoulderWidth: Float = 1f,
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
     * Per-muscle morph weight on top of the measurement sites, keyed by muscle name without region suffix ("biceps_brachii", "deltoid",
     * "latissimus_dorsi", ...) and optionally with a side ("biceps_brachii_left"; a side entry wins). 1 = nothing extra, 1.5 = the muscle's elite hypertrophy shape
     * on top of the site weight, above that it continues linearly up to the largest shape, 0.5 = the starved shape. Muscles inside
     * a measurement site still end at the site's circumference (the site weight is solved with the extras included), so the extras redistribute growth
     * within the site; muscles no site drives grow by their extra alone.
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
    val coreShare: Float = 0f
) {
    companion object {
        /** The default male figure. */
        val Default = BodyShape()

        /** The preset figure for [sex] (0 male .. 1 female), at that sex's preset height. */
        fun forSex(sex: Float): BodyShape =
            BodyShape(sex = sex, height = BodyPresets.blend(sex).height)

        /**
         * A shape from logged tape measurements (centimetres). Each logged value is compared with a reference
         * for the sex and the ratio (no upper or lower limit) scales the matching part. Missing sites stay at 1.
         * Body fat is ignored. A null [sex] uses the male figure.
         */
        fun fromMeasurements(sex: Sex?, latest: Map<MeasurementSite, Double>, skeleton: SkeletonShape = SkeletonShape()): BodyShape {
            val s = if (sex == Sex.FEMALE) 1f else 0f
            // a tape goes round bone and muscle: what a broader skeleton already explains is not muscle
            val bones = SkeletonGirths(skeleton)
            fun ratio(site: MeasurementSite): Float = ((latest[site] ?: return 1f) / BodyReference.cm(site, s)).toFloat().coerceAtLeast(0.05f)
            return BodyProportions.follow(BodyShape(
                sex = s,
                height = BodyPresets.blend(s).height * ratio(MeasurementSite.HEIGHT),
                shoulderWidth = ratio(MeasurementSite.SHOULDERS),
                chestGirth = ratio(MeasurementSite.CHEST) / bones.chest,
                waistGirth = ratio(MeasurementSite.WAIST) / bones.waist,
                hipGirth = ratio(MeasurementSite.HIPS) / bones.hips,
                neckGirth = ratio(MeasurementSite.NECK),
                upperArmGirthL = ratio(MeasurementSite.BICEP_LEFT) / bones.arm(true),
                upperArmGirthR = ratio(MeasurementSite.BICEP_RIGHT) / bones.arm(false),
                forearmGirthL = ratio(MeasurementSite.FOREARM_LEFT) / bones.forearm(true),
                forearmGirthR = ratio(MeasurementSite.FOREARM_RIGHT) / bones.forearm(false),
                thighGirthL = ratio(MeasurementSite.THIGH_LEFT) / bones.thigh(true),
                thighGirthR = ratio(MeasurementSite.THIGH_RIGHT) / bones.thigh(false),
                calfGirthL = ratio(MeasurementSite.CALF_LEFT) / bones.calf(true),
                calfGirthR = ratio(MeasurementSite.CALF_RIGHT) / bones.calf(false),
                skeleton = skeleton
            ))
        }
    }
}

/** The tape values (centimetres) of the resting model of each sex: a body with these measurements is the model as it is. */
object BodyReference {
    private val male = mapOf(
        MeasurementSite.HEIGHT to 175.0, MeasurementSite.NECK to 38.0, MeasurementSite.SHOULDERS to 118.0, MeasurementSite.CHEST to 100.0,
        MeasurementSite.WAIST to 86.0, MeasurementSite.HIPS to 98.0, MeasurementSite.BICEP_LEFT to 33.0, MeasurementSite.BICEP_RIGHT to 33.0,
        MeasurementSite.FOREARM_LEFT to 28.0, MeasurementSite.FOREARM_RIGHT to 28.0, MeasurementSite.THIGH_LEFT to 56.0,
        MeasurementSite.THIGH_RIGHT to 56.0, MeasurementSite.CALF_LEFT to 38.0, MeasurementSite.CALF_RIGHT to 38.0
    )
    private val female = mapOf(
        MeasurementSite.HEIGHT to 163.0, MeasurementSite.NECK to 32.0, MeasurementSite.SHOULDERS to 104.0, MeasurementSite.CHEST to 90.0,
        MeasurementSite.WAIST to 72.0, MeasurementSite.HIPS to 100.0, MeasurementSite.BICEP_LEFT to 28.0, MeasurementSite.BICEP_RIGHT to 28.0,
        MeasurementSite.FOREARM_LEFT to 24.0, MeasurementSite.FOREARM_RIGHT to 24.0, MeasurementSite.THIGH_LEFT to 56.0,
        MeasurementSite.THIGH_RIGHT to 56.0, MeasurementSite.CALF_LEFT to 36.0, MeasurementSite.CALF_RIGHT to 36.0
    )

    /** [sex] 0 male .. 1 female. Body fat is no tape value and has none. */
    fun cm(site: MeasurementSite, sex: Float): Double {
        val m = male[site] ?: return 1.0
        return m + ((female[site] ?: m) - m) * sex
    }
}

/** The values a sex preset fixes, before the [BodyShape] multipliers. Offsets are metres, +X is the body's left. */
data class BodyPreset(
    val height: Float,
    val muscularity: Float,
    val shoulderLength: Float,
    val shoulderOffset: Float,
    val chestGirth: Float,
    val lumbarGirth: Float,
    val pelvisX: Float,
    val pelvisZ: Float,
    val thighHeadOffset: Float,
    val neckGirth: Float,
    val armLength: Float,
    val upperArmGirth: Float,
    val forearmGirth: Float,
    val thighGirth: Float,
    val calfGirth: Float
)

/** All sex preset constants, in one place. */
object BodyPresets {
    val male = BodyPreset(
        height = 1.75f,
        muscularity = 0.5f,
        shoulderLength = 1.0f,
        shoulderOffset = 0f,
        chestGirth = 1.0f,
        lumbarGirth = 0.97f,
        pelvisX = 0.98f,
        pelvisZ = 1.0f,
        thighHeadOffset = 0f,
        neckGirth = 1.0f,
        armLength = 1.0f,
        upperArmGirth = 1.0f,
        forearmGirth = 1.0f,
        thighGirth = 1.0f,
        calfGirth = 1.0f
    )

    val female = BodyPreset(
        height = 1.63f,
        muscularity = 0.2f,
        shoulderLength = 0.88f,
        shoulderOffset = -0.02f,
        chestGirth = 0.92f,
        lumbarGirth = 0.84f,
        pelvisX = 1.15f,
        pelvisZ = 1.05f,
        thighHeadOffset = 0.018f,
        neckGirth = 0.85f,
        armLength = 0.97f,
        upperArmGirth = 0.85f,
        forearmGirth = 0.85f,
        thighGirth = 1.02f,
        calfGirth = 0.95f
    )

    /** Linear blend of the two presets; [sex] is clamped to 0..1. */
    fun blend(sex: Float): BodyPreset {
        val t = sex.coerceIn(0f, 1f)
        fun l(a: Float, b: Float) = a + (b - a) * t
        val m = male
        val f = female
        return BodyPreset(
            l(m.height, f.height), l(m.muscularity, f.muscularity), l(m.shoulderLength, f.shoulderLength),
            l(m.shoulderOffset, f.shoulderOffset), l(m.chestGirth, f.chestGirth), l(m.lumbarGirth, f.lumbarGirth),
            l(m.pelvisX, f.pelvisX), l(m.pelvisZ, f.pelvisZ), l(m.thighHeadOffset, f.thighHeadOffset),
            l(m.neckGirth, f.neckGirth), l(m.armLength, f.armLength), l(m.upperArmGirth, f.upperArmGirth),
            l(m.forearmGirth, f.forearmGirth), l(m.thighGirth, f.thighGirth), l(m.calfGirth, f.calfGirth)
        )
    }
}
