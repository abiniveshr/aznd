package com.ashrdev.aznd.ui.body3d

import com.ashrdev.aznd.domain.body.MeasurementSite
import kotlin.math.pow

/**
 * What height changes in a body besides its size. Tall people are not average people enlarged: their legs are longer for their height, head, hands, feet,
 * breadths and girths smaller. Every part has a power of the height, 1 = it grows as much as the whole body. They come from the regressions of the 1988
 * survey of the US Army (Natick TR-90/036, table 15 for men and 16 for women) on height and weight, with weight rising along with height as it does on average;
 * where both sexes could be read the value is the mean, they hardly differ. The joints of the model lie elsewhere than the marks on the skin, so legs and spine are
 * rounded up together to make up the whole height.
 */
internal object BodyStature {
    private val lengths = mapOf(
        SkeletalAxis.THORACIC_LENGTH to 0.96f, SkeletalAxis.LUMBAR_LENGTH to 0.96f, SkeletalAxis.CERVICAL_LENGTH to 1f, SkeletalAxis.PELVIS_HEIGHT to 0.96f,
        SkeletalAxis.FEMUR_LENGTH to 1.125f, SkeletalAxis.TIBIA_FIBULA_LENGTH to 1.235f, SkeletalAxis.FOOT_LENGTH to 0.875f, SkeletalAxis.TOE_LENGTH to 0.875f,
        SkeletalAxis.HUMERUS_LENGTH to 1.06f, SkeletalAxis.RADIUS_ULNA_LENGTH to 1.08f, SkeletalAxis.METACARPUS_LENGTH to 0.865f, SkeletalAxis.PHALANX_LENGTH to 0.865f
    )

    /** The skull keeps its shape but for its breadth, which hardly follows height at all. */
    private val breadths = mapOf(
        SkeletalAxis.CRANIUM_SIZE to 0.32f, SkeletalAxis.CRANIUM_BREADTH to 0.79f,
        SkeletalAxis.UPPER_THORAX_BREADTH to 0.53f, SkeletalAxis.LOWER_THORAX_BREADTH to 0.53f, SkeletalAxis.THORAX_DEPTH to 0.47f,
        SkeletalAxis.CLAVICLE_LENGTH to 0.6f, SkeletalAxis.SCAPULA_BREADTH to 0.6f, SkeletalAxis.SCAPULA_HEIGHT to 0.75f,
        SkeletalAxis.BIILIAC_BREADTH to 0.74f, SkeletalAxis.BIACETABULAR_BREADTH to 0.66f, SkeletalAxis.PELVIS_DEPTH to 0.7f,
        SkeletalAxis.HUMERUS_BREADTH to 0.38f, SkeletalAxis.RADIUS_ULNA_BREADTH to 0.475f, SkeletalAxis.FEMUR_BREADTH to 0.52f, SkeletalAxis.TIBIA_FIBULA_BREADTH to 0.525f,
        SkeletalAxis.HAND_BREADTH to 0.565f, SkeletalAxis.FOOT_BREADTH to 0.605f,
        // a joint counts on top of the shafts it joins
        SkeletalAxis.ELBOW_BREADTH to 1.19f, SkeletalAxis.WRIST_BREADTH to 1.125f, SkeletalAxis.KNEE_BREADTH to 1.13f, SkeletalAxis.ANKLE_BREADTH to 1.045f
    )
    private val powers = lengths + breadths

    /** What the breadths above make of each tape of the model. */
    private val tapes = mapOf(
        MeasurementSite.NECK to 0.35f, MeasurementSite.CHEST to 0.62f, MeasurementSite.WAIST to 0.54f, MeasurementSite.HIPS to 0.585f,
        MeasurementSite.BICEP_LEFT to 0.39f, MeasurementSite.BICEP_RIGHT to 0.39f, MeasurementSite.FOREARM_LEFT to 0.485f, MeasurementSite.FOREARM_RIGHT to 0.485f,
        MeasurementSite.THIGH_LEFT to 0.53f, MeasurementSite.THIGH_RIGHT to 0.53f, MeasurementSite.CALF_LEFT to 0.53f, MeasurementSite.CALF_RIGHT to 0.53f
    )

    /** How thick the neck gets besides what skull and thorax make of it. */
    private const val NECK = 0.78f

    /** The heights, next to the average, that people were measured at; past them only the size changes. */
    private const val SHORTEST = 0.78f
    private const val TALLEST = 1.33f

    /** The height in metres of the average body of [sex]. */
    private fun average(sex: Float): Float = BodyPresets.blend(sex).height

    /** [height] in metres next to the average of [sex]; 1 when a body keeps its proportions at every height. */
    fun of(height: Float, sex: Float, keepProportions: Boolean): Float = if (keepProportions) 1f else (height / average(sex)).coerceIn(SHORTEST, TALLEST)

    /** What [stature] makes of [axis] next to a body that only got larger. */
    fun frame(axis: SkeletalAxis, stature: Float): Float = powers[axis]?.let { stature.pow(it - 1f) } ?: 1f

    fun neck(stature: Float): Float = stature.pow(NECK - 1f)

    /** How much larger than the average the tape of [site] is at [height] centimetres when nothing else is known; 1 when the figure keeps its proportions. */
    fun tape(site: MeasurementSite, height: Float, sex: Float, keepProportions: Boolean): Float {
        if (keepProportions) return 1f
        val own = of(height / 100f, sex, false)
        return height / 100f / average(sex) * own.pow((tapes[site] ?: 1f) - 1f)
    }

    /** The same for the breadth from one acromion to the other, which is as much larger as the body when it keeps its proportions. */
    fun shoulders(height: Float, sex: Float, keepProportions: Boolean): Float =
        height / 100f / average(sex) * of(height / 100f, sex, keepProportions).pow(powers.getValue(SkeletalAxis.CLAVICLE_LENGTH) - 1f)
}
