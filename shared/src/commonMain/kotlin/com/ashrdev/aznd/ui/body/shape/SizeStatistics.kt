package com.ashrdev.aznd.ui.body.shape

import com.ashrdev.aznd.domain.body.MeasurementSite
import com.ashrdev.aznd.ui.body3d.FatArea
import com.ashrdev.aznd.ui.body3d.FatForm
import com.ashrdev.aznd.ui.body3d.MuscleForm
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

    /** Where the slider of each tape ends, near what the largest athletes and the heaviest twentieth come to, in centimetres: men and women. */
    val natural = mapOf(
        MeasurementSite.NECK to (52f to 40f), MeasurementSite.CHEST to (150f to 130f), MeasurementSite.WAIST to (140f to 130f), MeasurementSite.HIPS to (135f to 140f),
        MeasurementSite.BICEP_LEFT to (55f to 44f), MeasurementSite.FOREARM_LEFT to (42f to 32f), MeasurementSite.THIGH_LEFT to (82f to 80f), MeasurementSite.CALF_LEFT to (50f to 47f)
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

    fun fat(a: FatArea): String = when (a) {
        FatArea.BELLY -> "Belly"
        FatArea.FLANKS -> "Flanks"
        FatArea.CHEST -> "Chest"
        FatArea.UPPER_BACK -> "Back"
        FatArea.ARMS -> "Arms"
        FatArea.BUTTOCKS -> "Buttocks"
        FatArea.HIPS -> "Outer hips"
        FatArea.THIGHS -> "Thighs"
        FatArea.LOWER_LEGS -> "Calves"
        FatArea.FACE -> "Face"
    }

    fun fatForm(f: FatForm): String = when (f) {
        FatForm.HIP_DIPS -> "Hip dips"
        FatForm.BELLY_SHAPE -> "Belly shape"
        FatForm.OUTER_THIGHS -> "Outer thighs"
        FatForm.WAIST_CURVE -> "Waist curve"
        FatForm.HIP_HEIGHT -> "Hip height"
        FatForm.SEAT_HEIGHT -> "Seat, side"
        FatForm.SEAT_WIDTH -> "Seat, back"
        FatForm.INNER_THIGHS -> "Inner thighs"
        FatForm.ARM_BACKS -> "Upper arms"
        FatForm.KNEES -> "Knees"
        FatForm.BACK_ROLL -> "Back roll"
        FatForm.BUST_HEIGHT -> "Height"
        FatForm.BUST_DISTANCE -> "Gap"
        FatForm.BUST_WIDTH -> "Width"
        FatForm.BUST_FULLNESS -> "Fullness"
        FatForm.BUST_DROP -> "Sag"
        FatForm.BUST_SIDES -> "Sides"
        FatForm.BUST_TAPER -> "Shape"
        FatForm.BUST_TURN -> "Direction"
        FatForm.BUST_SUPPORT -> "Support"
    }

    fun fatFormDetail(f: FatForm): String = when (f) {
        FatForm.HIP_DIPS -> "Trochanteric depression: bone shape, normal in everyone"
        FatForm.BELLY_SHAPE -> "Above against below the navel"
        FatForm.OUTER_THIGHS -> "Below the greater trochanter"
        FatForm.WAIST_CURVE -> "Between the ribs and the iliac crest"
        FatForm.HIP_HEIGHT -> "Where the hips are widest"
        FatForm.SEAT_HEIGHT -> "Where the seat is fullest, seen from the side"
        FatForm.SEAT_WIDTH -> "The side of the buttock, seen from behind"
        FatForm.INNER_THIGHS -> "Over the adductors, high up"
        FatForm.ARM_BACKS -> "Over the lower half of the triceps"
        FatForm.KNEES -> "Inside and above the kneecap"
        FatForm.BACK_ROLL -> "Along the lower edge of the shoulder blades"
        FatForm.BUST_HEIGHT -> "Where the base sits on the ribs"
        FatForm.BUST_DISTANCE -> "Space over the breastbone"
        FatForm.BUST_WIDTH -> "Same volume: narrow stands out further"
        FatForm.BUST_FULLNESS -> "Volume above against below"
        FatForm.BUST_DROP -> "How far the weight has come down"
        FatForm.BUST_SIDES -> "A difference is usual"
        FatForm.BUST_TAPER -> "Round or tapering towards the front"
        FatForm.BUST_TURN -> "Where the fullest place faces"
        FatForm.BUST_SUPPORT -> "How firmly the sports bra holds"
    }

    /** What the two ends of its slider mean. */
    fun fatEnds(f: FatForm): Pair<String, String> = when (f) {
        FatForm.HIP_DIPS -> "Deeper" to "Filled"
        FatForm.BELLY_SHAPE -> "Fuller above" to "Fuller below"
        FatForm.OUTER_THIGHS -> "Straight" to "Full"
        FatForm.WAIST_CURVE -> "Straight" to "Curved in"
        FatForm.HIP_HEIGHT -> "Widest low" to "Widest high"
        FatForm.SEAT_HEIGHT -> "Fuller below" to "Fuller above"
        FatForm.SEAT_WIDTH -> "Round" to "Square"
        FatForm.INNER_THIGHS -> "Space between" to "Touching"
        FatForm.ARM_BACKS -> "Even" to "Fuller low"
        FatForm.KNEES -> "Defined" to "Soft"
        FatForm.BACK_ROLL -> "Smooth" to "Soft roll"
        FatForm.BUST_HEIGHT -> "Lower" to "Higher"
        FatForm.BUST_DISTANCE -> "Close together" to "Wide apart"
        FatForm.BUST_WIDTH -> "Narrow, forward" to "Wide, shallow"
        FatForm.BUST_FULLNESS -> "Fuller below" to "Fuller above"
        FatForm.BUST_DROP -> "High, firm" to "Low, hanging"
        FatForm.BUST_SIDES -> "Right larger" to "Left larger"
        FatForm.BUST_TAPER -> "Round" to "Tapering"
        FatForm.BUST_TURN -> "Forward" to "Outward"
        FatForm.BUST_SUPPORT -> "Light" to "Firm"
    }

    /** Where the thickness of an area is taken. */
    fun fatPlace(a: FatArea): String = when (a) {
        FatArea.BELLY -> "Beside the navel"
        FatArea.FLANKS -> "Above the iliac crest"
        FatArea.CHEST -> "Over the pectoralis"
        FatArea.UPPER_BACK -> "Below the shoulder blade"
        FatArea.ARMS -> "Over the triceps"
        FatArea.BUTTOCKS -> "Over the gluteus maximus"
        FatArea.HIPS -> "Over the greater trochanter"
        FatArea.THIGHS -> "Middle of the front"
        FatArea.LOWER_LEGS -> "Over the calf"
        FatArea.FACE -> "Under the chin"
    }

    /** The name of a logged tape, with its side unless it stands for [both]. */
    fun nameOf(site: MeasurementSite, both: Boolean = false): String {
        name[site]?.let { left -> return if (both || !site.name.endsWith("_LEFT")) left else "Left ${left.lowercase()}" }
        val pair = name.entries.firstOrNull { it.key.name.removeSuffix("_LEFT") == site.name.removeSuffix("_RIGHT") }?.value ?: return site.label
        return "Right ${pair.lowercase()}"
    }

    /** Everyday names; the anatomical ones stand under them. */
    fun muscle(stem: String): String = when (stem) {
        "trapezius" -> "Traps"
        "sternocleidomastoid" -> "Front of neck"
        "deltoid" -> "Delts"
        "rotator_cuff" -> "Rotator cuff"
        "pectoralis_major" -> "Pecs"
        "serratus_anterior" -> "Serratus"
        "latissimus_dorsi" -> "Lats"
        "teres_major" -> "Teres major"
        "rhomboids" -> "Rhomboids"
        "erector_spinae" -> "Lower back"
        "rectus_abdominis" -> "Abs"
        "abdominal_obliques" -> "Obliques"
        "biceps_brachii" -> "Biceps"
        "triceps_brachii" -> "Triceps"
        "brachioradialis" -> "Thumb side"
        "forearm_extensors" -> "Extensors"
        "wrist_flexors" -> "Wrist flexors"
        "finger_flexors" -> "Finger flexors"
        "gluteus_maximus" -> "Glutes"
        "gluteus_medius_minimus" -> "Side glutes"
        "tensor_fasciae_latae" -> "Front hip"
        "quadriceps" -> "Quads"
        "sartorius" -> "Sartorius"
        "gastrocnemius" -> "Upper calf"
        "soleus" -> "Lower calf"
        "tibialis_anterior" -> "Shin muscle"
        "fibularis" -> "Outer calf"
        else -> term(stem)
    }

    /** The anatomical name of a muscle of the model. */
    fun term(stem: String): String = when (stem) {
        "gluteus_medius_minimus" -> "Gluteus medius and minimus"
        "abdominal_obliques" -> "External and internal obliques"
        else -> stem.replace('_', ' ').replaceFirstChar { it.uppercase() }
    }

    fun form(f: MuscleForm): String = when (f) {
        MuscleForm.BICEPS_DISTAL -> "Biceps end"
        MuscleForm.BICEPS_PEAK -> "Biceps peak"
        MuscleForm.BICEPS_SPLIT -> "Biceps split"
        MuscleForm.BICEPS_HEADS -> "Biceps heads"
        MuscleForm.BRACHIALIS_LATERAL -> "Brachialis"
        MuscleForm.TRICEPS_DISTAL -> "Triceps end"
        MuscleForm.TRICEPS_LONG_HEAD -> "Long head"
        MuscleForm.TRICEPS_LATERAL_HEAD -> "Outer head"
        MuscleForm.TRICEPS_SPLIT -> "Triceps split"
        MuscleForm.TRICEPS_MEDIAL_HEAD -> "Inner head"
        MuscleForm.FOREARM_DISTAL -> "Forearm ends"
        MuscleForm.BRACHIORADIALIS_ORIGIN -> "Thumb side start"
        MuscleForm.FOREARM_FLEXORS -> "Flexors"
        MuscleForm.FOREARM_EXTENSORS -> "Extensors"
        MuscleForm.DELTOID_INSERTION -> "Delt length"
        MuscleForm.DELTOID_ROUNDNESS -> "Roundness"
        MuscleForm.DELTOID_BALANCE -> "Front or rear"
        MuscleForm.DELTOID_LATERAL -> "Cap width"
        MuscleForm.DELTOPECTORAL_GROOVE -> "Gap to the chest"
        MuscleForm.PECTORAL_GAP -> "Width"
        MuscleForm.PECTORAL_GAP_TOP -> "Top"
        MuscleForm.PECTORAL_GAP_UPPER -> "Upper"
        MuscleForm.PECTORAL_GAP_MIDDLE -> "Middle"
        MuscleForm.PECTORAL_GAP_LOWER -> "Lower"
        MuscleForm.PECTORAL_GAP_BOTTOM -> "Bottom"
        MuscleForm.PECTORAL_GAP_HEIGHT -> "Height"
        MuscleForm.PECTORAL_GAP_TAPER -> "Taper"
        MuscleForm.PECTORAL_LEVEL -> "Chest bottom"
        MuscleForm.PECTORAL_SPLIT -> "Upper chest split"
        MuscleForm.PECTORAL_MEDIAL -> "Inner pecs"
        MuscleForm.PECTORAL_LATERAL -> "Outer pecs"
        MuscleForm.PECTORAL_CLAVICULAR -> "Lower or upper"
        MuscleForm.PECTORAL_LOWER_BORDER -> "Lower line"
        MuscleForm.TRAPEZIUS_SLOPE -> "Trap height"
        MuscleForm.TRAPEZIUS_PEAK -> "Trap peak place"
        MuscleForm.TRAPEZIUS_MIDDLE -> "Middle traps"
        MuscleForm.TRAPEZIUS_LOWER -> "Lower trap end"
        MuscleForm.LATISSIMUS_LOWER -> "Lat end"
        MuscleForm.LATISSIMUS_WIDTH -> "Lat width"
        MuscleForm.LATISSIMUS_WIDEST -> "Widest point"
        MuscleForm.TERES_MAJOR -> "Teres major"
        MuscleForm.ERECTOR_LUMBAR -> "Lower back"
        MuscleForm.LINEA_ALBA -> "Middle gap"
        MuscleForm.OBLIQUE_LOWER -> "Oblique end"
        MuscleForm.OBLIQUE_FLANK -> "Flank"
        MuscleForm.OBLIQUE_RIDGES -> "Oblique ridges"
        MuscleForm.SERRATUS_SLIPS -> "Serratus slips"
        MuscleForm.GLUTEUS_MAXIMUS_HEIGHT -> "Lower or upper"
        MuscleForm.GLUTEUS_MAXIMUS_PROJECTION -> "Projection"
        MuscleForm.GLUTEUS_MEDIUS_FILL -> "Hip dip"
        MuscleForm.VASTUS_MEDIALIS_DISTAL -> "Teardrop end"
        MuscleForm.VASTUS_MEDIALIS_FULLNESS -> "Teardrop"
        MuscleForm.VASTUS_LATERALIS_SWEEP -> "Outer sweep"
        MuscleForm.VASTUS_LATERALIS_HEIGHT -> "Sweep height"
        MuscleForm.RECTUS_FEMORIS_DISTAL -> "Middle quad end"
        MuscleForm.QUADRICEPS_SPLIT -> "Quad split"
        MuscleForm.HAMSTRING_SPLIT -> "Hamstring split"
        MuscleForm.HAMSTRING_DISTAL -> "Hamstring ends"
        MuscleForm.HAMSTRING_HEIGHT -> "Hamstring height"
        MuscleForm.HAMSTRING_BALANCE -> "Inner or outer"
        MuscleForm.ADDUCTOR_HEIGHT -> "Inner thigh"
        MuscleForm.GASTROCNEMIUS_DISTAL -> "Calf end"
        MuscleForm.GASTROCNEMIUS_PEAK -> "Calf peak"
        MuscleForm.GASTROCNEMIUS_SPLIT -> "Calf split"
        MuscleForm.GASTROCNEMIUS_HEADS -> "Calf heads"
        MuscleForm.GASTROCNEMIUS_OFFSET -> "Inner head end"
        MuscleForm.SOLEUS_DISTAL -> "Soleus end"
        MuscleForm.SOLEUS_FLARE -> "Soleus flare"
        MuscleForm.TIBIALIS_ANTERIOR_DISTAL -> "Shin muscle end"
        MuscleForm.TIBIALIS_ANTERIOR_PEAK -> "Shin peak"
    }

    fun bone(a: SkeletalAxis): String = when (a) {
        SkeletalAxis.CRANIUM_SIZE -> "Head size"
        SkeletalAxis.CRANIUM_BREADTH -> "Head width"
        SkeletalAxis.CRANIUM_LENGTH -> "Head depth"
        SkeletalAxis.CERVICAL_LENGTH -> "Neck length"
        SkeletalAxis.CERVICAL_LORDOSIS -> "Neck curve"
        SkeletalAxis.THORACIC_LENGTH -> "Upper back length"
        SkeletalAxis.THORACIC_KYPHOSIS -> "Upper back curve"
        SkeletalAxis.UPPER_THORAX_BREADTH -> "Upper rib width"
        SkeletalAxis.LOWER_THORAX_BREADTH -> "Lower rib width"
        SkeletalAxis.THORAX_DEPTH -> "Rib depth"
        SkeletalAxis.LUMBAR_LENGTH -> "Lower back length"
        SkeletalAxis.LUMBAR_LORDOSIS -> "Lower back curve"
        SkeletalAxis.CLAVICLE_LENGTH -> "Shoulder width"
        SkeletalAxis.CLAVICLE_ELEVATION -> "Shoulder height"
        SkeletalAxis.CLAVICLE_RETRACTION -> "Forward or back"
        SkeletalAxis.SCAPULA_HEIGHT -> "Blade height"
        SkeletalAxis.SCAPULA_BREADTH -> "Blade width"
        SkeletalAxis.HUMERUS_LENGTH -> "Upper arm length"
        SkeletalAxis.HUMERUS_BREADTH -> "Upper arm bone"
        SkeletalAxis.ELBOW_BREADTH -> "Elbow"
        SkeletalAxis.CARRYING_ANGLE -> "Elbow angle"
        SkeletalAxis.RADIUS_ULNA_LENGTH -> "Forearm length"
        SkeletalAxis.RADIUS_ULNA_BREADTH -> "Forearm bones"
        SkeletalAxis.WRIST_BREADTH -> "Wrist"
        SkeletalAxis.METACARPUS_LENGTH -> "Palm length"
        SkeletalAxis.HAND_BREADTH -> "Hand width"
        SkeletalAxis.PHALANX_LENGTH -> "Finger length"
        SkeletalAxis.PELVIS_HEIGHT -> "Pelvis height"
        SkeletalAxis.BIILIAC_BREADTH -> "Hip bone width"
        SkeletalAxis.BIACETABULAR_BREADTH -> "Hip joint width"
        SkeletalAxis.PELVIS_DEPTH -> "Pelvis depth"
        SkeletalAxis.PELVIC_TILT -> "Pelvic tilt"
        SkeletalAxis.FEMORAL_OFFSET -> "Hip offset"
        SkeletalAxis.FEMUR_LENGTH -> "Thigh length"
        SkeletalAxis.FEMUR_BREADTH -> "Thigh bone"
        SkeletalAxis.KNEE_BREADTH -> "Knee"
        SkeletalAxis.FEMORAL_TORSION -> "Thigh twist"
        SkeletalAxis.KNEE_VALGUS -> "Knee angle"
        SkeletalAxis.TIBIA_FIBULA_LENGTH -> "Shin length"
        SkeletalAxis.TIBIA_FIBULA_BREADTH -> "Shin bones"
        SkeletalAxis.ANKLE_BREADTH -> "Ankle"
        SkeletalAxis.TIBIAL_TORSION -> "Shin twist"
        SkeletalAxis.FOOT_LENGTH -> "Foot length"
        SkeletalAxis.FOOT_BREADTH -> "Foot width"
        SkeletalAxis.TOE_LENGTH -> "Toe length"
    }
}
