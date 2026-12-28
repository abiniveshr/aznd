package com.ashrdev.aznd.ui.body3d

/** What a [SkeletalAxis] is measured in. */
enum class AxisUnit { RATIO, DEGREES, MILLIMETRES }

/** Part of the skeleton an axis belongs to, for grouping. */
enum class SkeletalRegion(val term: String) {
    SKULL("Skull"), CERVICAL_SPINE("Cervical spine"), THORAX("Thorax"), LUMBAR_SPINE("Lumbar spine"), PECTORAL_GIRDLE("Pectoral girdle"),
    ARM("Brachium"), FOREARM("Antebrachium"), HAND("Manus"), PELVIS("Pelvic girdle"), THIGH("Femoral region"), LEG("Crural region"), FOOT("Pes")
}

/**
 * Every way the skeleton can differ from the resting model. [term] is the anatomical name. A RATIO is relative to the model (1 = as it is), an angle or a
 * distance is added to it (0 = as it is). [usualLow]..[usualHigh] holds about 95 % of adults of one sex at the same height (from published means and standard
 * deviations of the bone or, where there are none, of its neighbours), [low]..[high] is what the model accepts: beyond people, but never so far that a joint
 * comes apart. [sided] axes can differ between left and right.
 */
enum class SkeletalAxis(
    val term: String,
    val region: SkeletalRegion,
    val unit: AxisUnit,
    val low: Float,
    val usualLow: Float,
    val usualHigh: Float,
    val high: Float,
    val sided: Boolean = false
) {
    CRANIUM_SIZE("Cranial size", SkeletalRegion.SKULL, AxisUnit.RATIO, 0.82f, 0.94f, 1.06f, 1.2f),
    CRANIUM_BREADTH("Cranial breadth", SkeletalRegion.SKULL, AxisUnit.RATIO, 0.85f, 0.93f, 1.07f, 1.15f),
    CRANIUM_LENGTH("Cranial length", SkeletalRegion.SKULL, AxisUnit.RATIO, 0.85f, 0.93f, 1.07f, 1.15f),

    CERVICAL_LENGTH("Cervical column length (C1-C7)", SkeletalRegion.CERVICAL_SPINE, AxisUnit.RATIO, 0.72f, 0.88f, 1.12f, 1.4f),
    CERVICAL_LORDOSIS("Cervical lordosis", SkeletalRegion.CERVICAL_SPINE, AxisUnit.DEGREES, -20f, -12f, 12f, 22f),

    THORACIC_LENGTH("Thoracic column length (T1-T12)", SkeletalRegion.THORAX, AxisUnit.RATIO, 0.78f, 0.9f, 1.1f, 1.28f),
    THORACIC_KYPHOSIS("Thoracic kyphosis", SkeletalRegion.THORAX, AxisUnit.DEGREES, -22f, -14f, 14f, 28f),
    UPPER_THORAX_BREADTH("Upper thoracic breadth (ribs 1-6)", SkeletalRegion.THORAX, AxisUnit.RATIO, 0.8f, 0.9f, 1.1f, 1.28f),
    LOWER_THORAX_BREADTH("Lower thoracic breadth (ribs 7-12)", SkeletalRegion.THORAX, AxisUnit.RATIO, 0.78f, 0.88f, 1.12f, 1.3f),
    THORAX_DEPTH("Thoracic depth (sternum to spine)", SkeletalRegion.THORAX, AxisUnit.RATIO, 0.78f, 0.88f, 1.12f, 1.35f),

    LUMBAR_LENGTH("Lumbar column length (L1-L5)", SkeletalRegion.LUMBAR_SPINE, AxisUnit.RATIO, 0.72f, 0.88f, 1.12f, 1.35f),
    LUMBAR_LORDOSIS("Lumbar lordosis", SkeletalRegion.LUMBAR_SPINE, AxisUnit.DEGREES, -26f, -18f, 18f, 28f),

    CLAVICLE_LENGTH("Clavicular length", SkeletalRegion.PECTORAL_GIRDLE, AxisUnit.RATIO, 0.76f, 0.88f, 1.12f, 1.34f, true),
    CLAVICLE_ELEVATION("Clavicular elevation", SkeletalRegion.PECTORAL_GIRDLE, AxisUnit.DEGREES, -9f, -6f, 6f, 13f, true),
    CLAVICLE_RETRACTION("Clavicular retraction", SkeletalRegion.PECTORAL_GIRDLE, AxisUnit.DEGREES, -12f, -7f, 7f, 10f, true),
    SCAPULA_HEIGHT("Scapular height", SkeletalRegion.PECTORAL_GIRDLE, AxisUnit.RATIO, 0.8f, 0.89f, 1.11f, 1.25f, true),
    SCAPULA_BREADTH("Scapular breadth", SkeletalRegion.PECTORAL_GIRDLE, AxisUnit.RATIO, 0.82f, 0.9f, 1.1f, 1.22f, true),

    HUMERUS_LENGTH("Humeral length", SkeletalRegion.ARM, AxisUnit.RATIO, 0.75f, 0.91f, 1.09f, 1.35f, true),
    HUMERUS_BREADTH("Humeral shaft and head breadth", SkeletalRegion.ARM, AxisUnit.RATIO, 0.8f, 0.88f, 1.12f, 1.3f, true),
    ELBOW_BREADTH("Biepicondylar breadth (elbow)", SkeletalRegion.ARM, AxisUnit.RATIO, 0.8f, 0.89f, 1.11f, 2f, true),
    CARRYING_ANGLE("Cubital (carrying) angle", SkeletalRegion.ARM, AxisUnit.DEGREES, -8f, -6f, 8f, 14f, true),

    RADIUS_ULNA_LENGTH("Radial and ulnar length", SkeletalRegion.FOREARM, AxisUnit.RATIO, 0.75f, 0.9f, 1.1f, 1.35f, true),
    RADIUS_ULNA_BREADTH("Radial and ulnar shaft breadth", SkeletalRegion.FOREARM, AxisUnit.RATIO, 0.8f, 0.89f, 1.11f, 1.3f, true),

    WRIST_BREADTH("Bistyloid breadth (wrist)", SkeletalRegion.FOREARM, AxisUnit.RATIO, 0.8f, 0.89f, 1.11f, 1.9f, true),

    METACARPUS_LENGTH("Carpal and metacarpal length", SkeletalRegion.HAND, AxisUnit.RATIO, 0.78f, 0.9f, 1.1f, 1.5f, true),
    HAND_BREADTH("Metacarpal breadth", SkeletalRegion.HAND, AxisUnit.RATIO, 0.8f, 0.9f, 1.1f, 1.7f, true),
    PHALANX_LENGTH("Phalangeal length", SkeletalRegion.HAND, AxisUnit.RATIO, 0.75f, 0.9f, 1.1f, 1.5f, true),

    PELVIS_HEIGHT("Pelvic height", SkeletalRegion.PELVIS, AxisUnit.RATIO, 0.82f, 0.9f, 1.1f, 1.22f),
    BIILIAC_BREADTH("Bi-iliac breadth", SkeletalRegion.PELVIS, AxisUnit.RATIO, 0.78f, 0.88f, 1.12f, 1.35f),
    BIACETABULAR_BREADTH("Interacetabular breadth", SkeletalRegion.PELVIS, AxisUnit.RATIO, 0.84f, 0.9f, 1.1f, 1.25f),
    PELVIS_DEPTH("Pelvic depth", SkeletalRegion.PELVIS, AxisUnit.RATIO, 0.84f, 0.9f, 1.1f, 1.22f),
    PELVIC_TILT("Anterior pelvic tilt", SkeletalRegion.PELVIS, AxisUnit.DEGREES, -14f, -10f, 10f, 18f),

    FEMORAL_OFFSET("Femoral offset", SkeletalRegion.THIGH, AxisUnit.MILLIMETRES, -14f, -13f, 13f, 22f, true),
    FEMUR_LENGTH("Femoral length", SkeletalRegion.THIGH, AxisUnit.RATIO, 0.75f, 0.91f, 1.09f, 1.35f, true),
    FEMUR_BREADTH("Femoral shaft breadth", SkeletalRegion.THIGH, AxisUnit.RATIO, 0.82f, 0.9f, 1.1f, 1.28f, true),
    KNEE_BREADTH("Bicondylar breadth (knee)", SkeletalRegion.THIGH, AxisUnit.RATIO, 0.82f, 0.9f, 1.1f, 1.8f, true),
    FEMORAL_TORSION("Femoral anteversion", SkeletalRegion.THIGH, AxisUnit.DEGREES, -16f, -13f, 13f, 20f, true),

    KNEE_VALGUS("Tibiofemoral valgus", SkeletalRegion.LEG, AxisUnit.DEGREES, -9f, -5f, 5f, 9f, true),
    TIBIA_FIBULA_LENGTH("Tibial and fibular length", SkeletalRegion.LEG, AxisUnit.RATIO, 0.75f, 0.9f, 1.1f, 1.35f, true),
    TIBIA_FIBULA_BREADTH("Tibial and fibular shaft breadth", SkeletalRegion.LEG, AxisUnit.RATIO, 0.82f, 0.9f, 1.1f, 1.28f, true),
    ANKLE_BREADTH("Bimalleolar breadth (ankle)", SkeletalRegion.LEG, AxisUnit.RATIO, 0.82f, 0.9f, 1.1f, 1.7f, true),
    TIBIAL_TORSION("Tibial torsion", SkeletalRegion.LEG, AxisUnit.DEGREES, -14f, -12f, 12f, 18f, true),

    FOOT_LENGTH("Tarsal and metatarsal length", SkeletalRegion.FOOT, AxisUnit.RATIO, 0.78f, 0.91f, 1.09f, 1.45f, true),
    FOOT_BREADTH("Metatarsal breadth", SkeletalRegion.FOOT, AxisUnit.RATIO, 0.82f, 0.9f, 1.1f, 1.6f, true),
    TOE_LENGTH("Pedal phalangeal length", SkeletalRegion.FOOT, AxisUnit.RATIO, 0.75f, 0.88f, 1.12f, 1.45f, true);

    /** The value that leaves the model as it is. */
    val neutral: Float get() = if (unit == AxisUnit.RATIO) 1f else 0f
}

/** Size of one single bone of the rig on top of the axes: along it, across it from side to side and across it from front to back (1 = as it is). */
data class BoneSize(val length: Float = 1f, val breadth: Float = 1f, val depth: Float = 1f)

/**
 * The frame of a body. [values] holds what applies to the whole body or to both sides, [left] and [right] what differs on one side; what is missing is neutral.
 * [bones] changes single bones by their rig name ("spine_T7", "ring_mid_l", "clavicle_r") within [BONE_LOW]..[BONE_HIGH], for what the axes do not reach.
 * Any numbers may be put in: [resolve] brings them inside the limits of each axis and of each axis against its neighbours.
 */
data class SkeletonShape(
    val values: Map<SkeletalAxis, Float> = emptyMap(),
    val left: Map<SkeletalAxis, Float> = emptyMap(),
    val right: Map<SkeletalAxis, Float> = emptyMap(),
    val bones: Map<String, BoneSize> = emptyMap()
) {
    val isNeutral: Boolean get() = values.isEmpty() && left.isEmpty() && right.isEmpty() && bones.isEmpty()

    fun with(axis: SkeletalAxis, value: Float): SkeletonShape = copy(values = values + (axis to value), left = left - axis, right = right - axis)

    fun with(axis: SkeletalAxis, onLeft: Boolean, value: Float): SkeletonShape =
        if (!axis.sided) with(axis, value) else if (onLeft) copy(left = left + (axis to value)) else copy(right = right + (axis to value))

    companion object {
        const val BONE_LOW = 0.78f
        const val BONE_HIGH = 1.28f

        /**
         * Two bones that meet or lie on each other, and how far their ratio may drift from the model's: the shoulder blade has to stay on the ribs, the forearm
         * and the arm (brachial index) and the leg and the thigh (crural index) belong to one body, the hip sockets lie inside the pelvis.
         */
        internal class Pair(val bone: SkeletalAxis, val neighbour: SkeletalAxis, val low: Float, val high: Float)

        internal val pairs = listOf(
            Pair(SkeletalAxis.UPPER_THORAX_BREADTH, SkeletalAxis.LOWER_THORAX_BREADTH, 0.84f, 1.2f),
            Pair(SkeletalAxis.CLAVICLE_LENGTH, SkeletalAxis.UPPER_THORAX_BREADTH, 0.86f, 1.3f),
            Pair(SkeletalAxis.SCAPULA_HEIGHT, SkeletalAxis.THORACIC_LENGTH, 0.82f, 1.22f),
            Pair(SkeletalAxis.SCAPULA_BREADTH, SkeletalAxis.CLAVICLE_LENGTH, 0.8f, 1.12f),
            Pair(SkeletalAxis.RADIUS_ULNA_LENGTH, SkeletalAxis.HUMERUS_LENGTH, 0.8f, 1.25f),
            Pair(SkeletalAxis.RADIUS_ULNA_BREADTH, SkeletalAxis.HUMERUS_BREADTH, 0.82f, 1.2f),
            Pair(SkeletalAxis.HAND_BREADTH, SkeletalAxis.WRIST_BREADTH, 0.72f, 1.35f),
            Pair(SkeletalAxis.BIACETABULAR_BREADTH, SkeletalAxis.BIILIAC_BREADTH, 0.84f, 1.16f),
            Pair(SkeletalAxis.BIILIAC_BREADTH, SkeletalAxis.LOWER_THORAX_BREADTH, 0.72f, 1.42f),
            Pair(SkeletalAxis.TIBIA_FIBULA_LENGTH, SkeletalAxis.FEMUR_LENGTH, 0.8f, 1.25f),
            Pair(SkeletalAxis.TIBIA_FIBULA_BREADTH, SkeletalAxis.FEMUR_BREADTH, 0.84f, 1.18f),
            Pair(SkeletalAxis.FOOT_BREADTH, SkeletalAxis.ANKLE_BREADTH, 0.72f, 1.35f)
        )

        /** How much longer one leg may be than the other: more than people walk with unnoticed, little enough that both feet reach the ground. */
        internal const val LEG_DIFFERENCE = 0.03f
        internal val legLengths = setOf(SkeletalAxis.FEMUR_LENGTH, SkeletalAxis.TIBIA_FIBULA_LENGTH)
    }
}

/**
 * A [SkeletonShape] with every value inside its limits; [SkeletonShape] itself keeps what was asked for. With a [sex] the values count from the average skeleton of
 * that sex and [get] gives what they come to on the model; without one they are what the sliders say. [stature] is the height next to the average, see [BodyStature].
 */
internal class ResolvedSkeleton(shape: SkeletonShape, sex: Float = 0f, val stature: Float = 1f) {
    private val l = FloatArray(SkeletalAxis.entries.size)
    private val r = FloatArray(SkeletalAxis.entries.size)
    private val bones = shape.bones
    private val frame = FloatArray(SkeletalAxis.entries.size) { BodyPresets.frame(SkeletalAxis.entries[it], sex) * BodyStature.frame(SkeletalAxis.entries[it], stature) }

    init {
        for (a in SkeletalAxis.entries) {
            fun put(v: Float?): Float = if (v == null || v.isNaN()) a.neutral else v.coerceIn(a.low, a.high)
            l[a.ordinal] = put(shape.left[a] ?: shape.values[a])
            r[a.ordinal] = put(shape.right[a] ?: shape.values[a])
        }
        for (a in SkeletonShape.legLengths) {
            val m = (l[a.ordinal] + r[a.ordinal]) * 0.5f
            val d = SkeletonShape.LEG_DIFFERENCE * 0.5f
            l[a.ordinal] = l[a.ordinal].coerceIn(m * (1f - d), m * (1f + d))
            r[a.ordinal] = r[a.ordinal].coerceIn(m * (1f - d), m * (1f + d))
        }
        for (p in SkeletonShape.pairs) for (side in listOf(l, r)) {
            val n = side[p.neighbour.ordinal]
            side[p.bone.ordinal] = side[p.bone.ordinal].coerceIn(n * p.low, n * p.high)
        }
        // what is one bone for both sides is the same on both
        for (a in SkeletalAxis.entries) if (!a.sided) { val m = (l[a.ordinal] + r[a.ordinal]) * 0.5f; l[a.ordinal] = m; r[a.ordinal] = m }
    }

    operator fun get(a: SkeletalAxis, left: Boolean = true): Float =
        own(a, left).let { if (a.unit == AxisUnit.RATIO) it * frame[a.ordinal] else it + frame[a.ordinal] }

    /** The value on its own, without what sex and height add to it. */
    fun own(a: SkeletalAxis, left: Boolean = true): Float = if (left) l[a.ordinal] else r[a.ordinal]

    /** Between what [a] can be set next to the bones it is joined to; [alone] when only this side moves. */
    fun limits(a: SkeletalAxis, left: Boolean, alone: Boolean = true): ClosedFloatingPointRange<Float> {
        var low = a.low
        var high = a.high
        for (p in SkeletonShape.pairs) if (p.bone == a) {
            low = maxOf(low, this[p.neighbour, left] * p.low)
            high = minOf(high, this[p.neighbour, left] * p.high)
        }
        if (alone && a in SkeletonShape.legLengths) {
            low = maxOf(low, this[a, !left] * (1f - SkeletonShape.LEG_DIFFERENCE))
            high = minOf(high, this[a, !left] * (1f + SkeletonShape.LEG_DIFFERENCE))
        }
        return minOf(low, high)..high
    }

    /** What else has to change so that [a] can be [value]: the bone, whether the left one, and the nearest value that leaves room. */
    fun room(a: SkeletalAxis, left: Boolean, value: Float, alone: Boolean): List<Triple<SkeletalAxis, Boolean, Float>> {
        val out = ArrayList<Triple<SkeletalAxis, Boolean, Float>>()
        if (alone && a in SkeletonShape.legLengths) {
            val o = this[a, !left]
            val to = o.coerceIn(value / (1f + SkeletonShape.LEG_DIFFERENCE), value / (1f - SkeletonShape.LEG_DIFFERENCE))
            if (to != o) out.add(Triple(a, !left, to))
        }
        for (p in SkeletonShape.pairs) if (p.bone == a) {
            val n = this[p.neighbour, left]
            val to = n.coerceIn(value / p.high, value / p.low).coerceIn(p.neighbour.low, p.neighbour.high)
            if (to != n) {
                out.add(Triple(p.neighbour, left, to))
                out.addAll(room(p.neighbour, left, to, alone))
            }
        }
        return out
    }

    fun bone(name: String): BoneSize? = bones[name]?.let { b ->
        fun c(v: Float) = if (v.isNaN()) 1f else v.coerceIn(SkeletonShape.BONE_LOW, SkeletonShape.BONE_HIGH)
        BoneSize(c(b.length), c(b.breadth), c(b.depth))
    }
}

/** How much a tape round each part grows with the bones alone, 1 = not at all. */
internal class SkeletonGirths(shape: SkeletonShape) {
    private val k = ResolvedSkeleton(shape)
    val chest = (k[SkeletalAxis.UPPER_THORAX_BREADTH] + k[SkeletalAxis.LOWER_THORAX_BREADTH] + 2f * k[SkeletalAxis.THORAX_DEPTH]) / 4f
    val waist = (k[SkeletalAxis.LOWER_THORAX_BREADTH] + k[SkeletalAxis.BIILIAC_BREADTH] + k[SkeletalAxis.THORAX_DEPTH] + k[SkeletalAxis.PELVIS_DEPTH]) / 4f
    val hips = (k[SkeletalAxis.BIACETABULAR_BREADTH] + k[SkeletalAxis.PELVIS_DEPTH]) / 2f
    fun arm(left: Boolean) = k[SkeletalAxis.HUMERUS_BREADTH, left]
    fun forearm(left: Boolean) = k[SkeletalAxis.RADIUS_ULNA_BREADTH, left]
    fun thigh(left: Boolean) = k[SkeletalAxis.FEMUR_BREADTH, left]
    fun calf(left: Boolean) = k[SkeletalAxis.TIBIA_FIBULA_BREADTH, left]
}
