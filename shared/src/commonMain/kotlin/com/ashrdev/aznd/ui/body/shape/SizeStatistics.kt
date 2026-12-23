package com.ashrdev.aznd.ui.body.shape

import com.ashrdev.aznd.domain.body.MeasurementSite
import com.ashrdev.aznd.ui.body3d.SkeletalAxis

/** Names for the sliders, and the span about 95 of 100 adults lie in: mean and two standard deviations of ANSUR II (US Army, 4082 men and 1986 women, 2012), in centimetres. */
internal object SizeStatistics {
    private fun span(mean: Float, deviation: Float) = (mean - 2f * deviation)..(mean + 2f * deviation)

    val male = mapOf(
        MeasurementSite.HEIGHT to span(175.62f, 6.86f), MeasurementSite.NECK to span(39.76f, 2.58f), MeasurementSite.CHEST to span(105.87f, 8.74f),
        MeasurementSite.WAIST to span(94.06f, 11.17f), MeasurementSite.HIPS to span(101.95f, 7.67f), MeasurementSite.BICEP_LEFT to span(35.81f, 3.46f),
        MeasurementSite.FOREARM_LEFT to span(31.01f, 2.20f), MeasurementSite.THIGH_LEFT to span(62.51f, 5.85f), MeasurementSite.CALF_LEFT to span(39.23f, 2.97f)
    )
    val female = mapOf(
        MeasurementSite.HEIGHT to span(162.85f, 6.42f), MeasurementSite.NECK to span(32.98f, 1.92f), MeasurementSite.CHEST to span(94.69f, 8.27f),
        MeasurementSite.WAIST to span(86.09f, 9.99f), MeasurementSite.HIPS to span(102.12f, 7.59f), MeasurementSite.BICEP_LEFT to span(30.56f, 3.08f),
        MeasurementSite.FOREARM_LEFT to span(26.41f, 1.85f), MeasurementSite.THIGH_LEFT to span(61.61f, 5.58f), MeasurementSite.CALF_LEFT to span(37.33f, 2.85f)
    )

    /** The tape of the model each value belongs to. */
    val tape = mapOf(
        MeasurementSite.NECK to "neck", MeasurementSite.CHEST to "chest", MeasurementSite.WAIST to "waist", MeasurementSite.HIPS to "hips",
        MeasurementSite.BICEP_LEFT to "upper_arm", MeasurementSite.FOREARM_LEFT to "forearm", MeasurementSite.THIGH_LEFT to "thigh", MeasurementSite.CALF_LEFT to "calf"
    )

    val name = mapOf(
        MeasurementSite.HEIGHT to "Height", MeasurementSite.NECK to "Neck", MeasurementSite.CHEST to "Chest", MeasurementSite.WAIST to "Waist", MeasurementSite.HIPS to "Hips",
        MeasurementSite.BICEP_LEFT to "Upper arm", MeasurementSite.FOREARM_LEFT to "Forearm", MeasurementSite.THIGH_LEFT to "Thigh", MeasurementSite.CALF_LEFT to "Calf"
    )

    fun muscle(stem: String): String = when (stem) {
        "gluteus_medius_minimus" -> "Gluteus medius"
        "wrist_flexors" -> "Wrist flexors"
        "abdominal_obliques" -> "Obliques"
        else -> stem.replace('_', ' ').replaceFirstChar { it.uppercase() }
    }

    /** A name of a bone value short enough for the dial. */
    fun bone(a: SkeletalAxis): String = when (a) {
        SkeletalAxis.CERVICAL_LENGTH -> "Neck length"
        SkeletalAxis.CERVICAL_LORDOSIS -> "Neck curve"
        SkeletalAxis.CRANIUM_SIZE -> "Head size"
        SkeletalAxis.CRANIUM_BREADTH -> "Head breadth"
        SkeletalAxis.CRANIUM_LENGTH -> "Head length"
        SkeletalAxis.THORACIC_LENGTH -> "Upper back length"
        SkeletalAxis.THORACIC_KYPHOSIS -> "Upper back curve"
        SkeletalAxis.LUMBAR_LENGTH -> "Lower back length"
        SkeletalAxis.LUMBAR_LORDOSIS -> "Lower back curve"
        SkeletalAxis.UPPER_THORAX_BREADTH -> "Upper rib breadth"
        SkeletalAxis.LOWER_THORAX_BREADTH -> "Lower rib breadth"
        SkeletalAxis.THORAX_DEPTH -> "Chest depth"
        SkeletalAxis.ELBOW_BREADTH -> "Elbow"
        SkeletalAxis.WRIST_BREADTH -> "Wrist"
        SkeletalAxis.KNEE_BREADTH -> "Knee"
        SkeletalAxis.ANKLE_BREADTH -> "Ankle"
        SkeletalAxis.HUMERUS_LENGTH -> "Upper arm length"
        SkeletalAxis.HUMERUS_BREADTH -> "Upper arm breadth"
        SkeletalAxis.CARRYING_ANGLE -> "Elbow angle"
        SkeletalAxis.FEMUR_LENGTH -> "Thigh length"
        SkeletalAxis.FEMUR_BREADTH -> "Thigh breadth"
        SkeletalAxis.RADIUS_ULNA_LENGTH -> "Forearm length"
        SkeletalAxis.RADIUS_ULNA_BREADTH -> "Forearm breadth"
        SkeletalAxis.METACARPUS_LENGTH -> "Palm length"
        SkeletalAxis.HAND_BREADTH -> "Hand breadth"
        SkeletalAxis.PHALANX_LENGTH -> "Finger length"
        SkeletalAxis.TIBIA_FIBULA_LENGTH -> "Shin length"
        SkeletalAxis.TIBIA_FIBULA_BREADTH -> "Shin breadth"
        SkeletalAxis.FOOT_LENGTH -> "Foot length"
        SkeletalAxis.FOOT_BREADTH -> "Foot breadth"
        SkeletalAxis.TOE_LENGTH -> "Toe length"
        SkeletalAxis.PELVIC_TILT -> "Pelvic tilt"
        else -> a.term.substringBefore(" (")
    }
}
