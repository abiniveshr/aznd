package com.ashrdev.aznd.ui.body3d

import androidx.compose.ui.graphics.Color
import com.ashrdev.aznd.domain.workout.Muscle

/** Which side of the body a part sits on. The model's left is +X. */
enum class Side(val label: String?) {
    CENTRE(null),
    LEFT("left"),
    RIGHT("right")
}

/** Coarse grouping of [Muscle]s, used for the group colouring of the body view. */
enum class MuscleGroup(val label: String) {
    CHEST("Chest"),
    SHOULDERS("Shoulders"),
    ARMS("Arms"),
    NECK("Neck"),
    BACK("Back"),
    CORE("Core"),
    LEGS("Legs")
}

/** The group this muscle is shown under in the body view. */
val Muscle.group: MuscleGroup
    get() = when (this) {
        Muscle.UPPER_CHEST, Muscle.CHEST, Muscle.LOWER_CHEST, Muscle.SERRATUS_ANTERIOR -> MuscleGroup.CHEST
        Muscle.FRONT_DELTS, Muscle.SIDE_DELTS, Muscle.REAR_DELTS, Muscle.ROTATOR_CUFF -> MuscleGroup.SHOULDERS
        Muscle.TRICEPS, Muscle.BICEPS, Muscle.BRACHIALIS, Muscle.FOREARMS -> MuscleGroup.ARMS
        Muscle.NECK -> MuscleGroup.NECK
        Muscle.TRAPS, Muscle.UPPER_BACK, Muscle.LATS, Muscle.LOWER_BACK -> MuscleGroup.BACK
        Muscle.ABS, Muscle.OBLIQUES, Muscle.HIP_FLEXORS -> MuscleGroup.CORE
        Muscle.GLUTES, Muscle.QUADS, Muscle.HAMSTRINGS, Muscle.ADDUCTORS, Muscle.ABDUCTORS,
        Muscle.CALVES, Muscle.TIBIALIS_ANTERIOR -> MuscleGroup.LEGS
    }

/**
 * One drawable piece of the model: a muscle or a bone. [muscle] and [group] are null for parts that are
 * only there as anatomy (deep muscles, hand and foot muscles, every bone).
 */
data class BodyPartInfo(
    val name: String,
    val label: String,
    val muscle: Muscle?,
    val group: MuscleGroup?,
    val side: Side,
    val isBone: Boolean,
    /** Muscles of the head: without the skull they would hang in the air, so they are drawn with the bones only. */
    val withBones: Boolean = false,
    /** The group whose hue colours this part in the line and hologram looks; deep muscles borrow the group they work with. */
    val tint: MuscleGroup? = group
)

/** Maps the part names of the asset onto the app's [Muscle]s. */
object BodyParts {
    private val muscleByBase: Map<String, Muscle> = mapOf(
        "pectoralis_major_upper" to Muscle.UPPER_CHEST,
        "pectoralis_major_mid" to Muscle.CHEST,
        "pectoralis_major_lower" to Muscle.LOWER_CHEST,
        "serratus_anterior" to Muscle.SERRATUS_ANTERIOR,
        "deltoid_front" to Muscle.FRONT_DELTS,
        "deltoid_side" to Muscle.SIDE_DELTS,
        "deltoid_rear" to Muscle.REAR_DELTS,
        "rotator_cuff" to Muscle.ROTATOR_CUFF,
        "teres_major" to Muscle.UPPER_BACK,
        "triceps_brachii" to Muscle.TRICEPS,
        "anconeus" to Muscle.TRICEPS,
        "biceps_brachii" to Muscle.BICEPS,
        "brachialis" to Muscle.BRACHIALIS,
        "brachioradialis" to Muscle.FOREARMS,
        "finger_flexors" to Muscle.FOREARMS,
        "forearm_extensors" to Muscle.FOREARMS,
        "wrist_flexors" to Muscle.FOREARMS,
        "pronator_teres" to Muscle.FOREARMS,
        "supinator" to Muscle.FOREARMS,
        "sternocleidomastoid" to Muscle.NECK,
        "splenius" to Muscle.NECK,
        "scalenes" to Muscle.NECK,
        "deep_neck" to Muscle.NECK,
        "levator_scapulae" to Muscle.NECK,
        "jaw_muscles" to Muscle.NECK,
        "trapezius_upper" to Muscle.TRAPS,
        "trapezius_middle" to Muscle.UPPER_BACK,
        "trapezius_lower" to Muscle.UPPER_BACK,
        "rhomboids" to Muscle.UPPER_BACK,
        "latissimus_dorsi" to Muscle.LATS,
        "erector_spinae" to Muscle.LOWER_BACK,
        "quadratus_lumborum" to Muscle.LOWER_BACK,
        "transversospinales" to Muscle.LOWER_BACK,
        "rectus_abdominis" to Muscle.ABS,
        "transversus_abdominis" to Muscle.ABS,
        "abdominal_obliques" to Muscle.OBLIQUES,
        "iliopsoas" to Muscle.HIP_FLEXORS,
        "sartorius" to Muscle.HIP_FLEXORS,
        "tensor_fasciae_latae" to Muscle.ABDUCTORS,
        "gluteus_medius_minimus" to Muscle.ABDUCTORS,
        "gluteus_maximus" to Muscle.GLUTES,
        "quadriceps" to Muscle.QUADS,
        "hamstrings" to Muscle.HAMSTRINGS,
        "adductors" to Muscle.ADDUCTORS,
        "gastrocnemius" to Muscle.CALVES,
        "soleus" to Muscle.CALVES,
        "tibialis_anterior" to Muscle.TIBIALIS_ANTERIOR
    )

    /** Muscles that are in the model but have no [Muscle] to be coloured by. */
    private val anatomyOnly: Set<String> = setOf(
        "pectoralis_minor", "coracobrachialis", "diaphragm", "intercostals", "pelvic_floor",
        "serratus_posterior", "deep_hip_rotators", "deep_posterior_leg", "fibularis", "toe_extensors",
        "foot_intrinsics", "adductor_pollicis", "hypothenar_muscles", "interossei", "lumbricals",
        "thenar_muscles"
    )

    private val tintOfAnatomy: Map<String, MuscleGroup> = mapOf(
        "pectoralis_minor" to MuscleGroup.CHEST,
        "coracobrachialis" to MuscleGroup.ARMS,
        "diaphragm" to MuscleGroup.CORE,
        "intercostals" to MuscleGroup.CHEST,
        "pelvic_floor" to MuscleGroup.CORE,
        "serratus_posterior" to MuscleGroup.BACK,
        "deep_hip_rotators" to MuscleGroup.LEGS,
        "deep_posterior_leg" to MuscleGroup.LEGS,
        "fibularis" to MuscleGroup.LEGS,
        "toe_extensors" to MuscleGroup.LEGS,
        "foot_intrinsics" to MuscleGroup.LEGS,
        "adductor_pollicis" to MuscleGroup.ARMS,
        "hypothenar_muscles" to MuscleGroup.ARMS,
        "interossei" to MuscleGroup.ARMS,
        "lumbricals" to MuscleGroup.ARMS,
        "thenar_muscles" to MuscleGroup.ARMS
    )

    /** The part names (without side) of the muscle [stem]: "deltoid" has three. */
    fun partsOf(stem: String): List<String> = (muscleByBase.keys + anatomyOnly).filter { BodyRig.stem(it) == stem }

    /** The colour of a part (name without side) in the group colouring. */
    fun colorOf(base: String, colors: BodyColors): Color =
        muscleByBase[base]?.let { colors.muscle(it) } ?: tintOfAnatomy[base]?.let { colors.group(it) } ?: colors.neutralMuscle

    /** Part name without its _left / _right suffix. */
    fun baseName(name: String): String = when {
        name.endsWith("_left") -> name.dropLast(5)
        name.endsWith("_right") -> name.dropLast(6)
        else -> name
    }

    fun sideOf(name: String): Side = when {
        name.endsWith("_left") -> Side.LEFT
        name.endsWith("_right") -> Side.RIGHT
        else -> Side.CENTRE
    }

    /** True for a muscle part name that is neither mapped nor a known anatomy-only part. */
    fun isUnknownMuscle(name: String): Boolean {
        val base = baseName(name)
        return base !in muscleByBase && base !in anatomyOnly
    }

    fun info(name: String, isBone: Boolean, side: Side): BodyPartInfo {
        val base = baseName(name)
        val muscle = if (isBone) null else muscleByBase[base]
        val text = base.replace('_', ' ').replaceFirstChar { it.uppercase() }
        val label = if (side.label != null) "$text (${side.label})" else text
        return BodyPartInfo(name, label, muscle, muscle?.group, side, isBone, base == "jaw_muscles", muscle?.group ?: tintOfAnatomy[base])
    }
}
