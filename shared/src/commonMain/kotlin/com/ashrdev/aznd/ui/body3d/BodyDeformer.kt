package com.ashrdev.aznd.ui.body3d

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The model after a [BodyShape] was applied: positions and smooth normals in metres, the feet on z = 0.
 * [bbox] is minX, minY, minZ, maxX, maxY, maxZ.
 */
/**
 * The deformed muscle/bone surface in armature space. A later skin/fat/hair/clothes shell can bind to it by closest point on this surface plus an
 * offset along the interpolated normal (barycentric on the triangle in [asset]); no extra data is needed in the asset for that.
 */
class DeformedBody(
    val asset: BodyAsset,
    val positions: FloatArray,
    val normals: FloatArray,
    val bbox: FloatArray,
    /** per vertex, 0 muscle belly .. 1 tendon */
    val tendon: FloatArray? = null
)

/**
 * Per-muscle belly profile along the origin->insertion coordinate t (INS1). Data only for the future "look like me" editor: the defaults
 * reproduce the baked growth weight exactly (factor 1 everywhere); changing a value re-shapes where and how much the muscle swells.
 * Attachments stay on the bone because the baked weight is 0 there (the profile only multiplies the baked weight).
 *  - [originEnd]/[insertionEnd]: t where the belly starts/ends (0..1)
 *  - [peakT]: t of the point of highest circumference
 *  - [peakScale]: magnitude of the peak (1 = baked)
 *  - [fullness]: belly fullness (>1 blunter/fuller, <1 sharper)
 */
data class BellyProfile(
    val originEnd: Float = 0f,
    val insertionEnd: Float = 1f,
    val peakT: Float = 0.5f,
    val peakScale: Float = 1f,
    val fullness: Float = 1f
) {
    val isDefault: Boolean get() = this == BellyProfile()

    private fun bump(t: Float, o: Float, e: Float, p: Float, full: Float): Float {
        val u = ((t - o) / (e - o).coerceAtLeast(1e-3f)).coerceIn(0f, 1f)
        val pk = p.coerceIn(0.05f, 0.95f)
        val w = (kotlin.math.ln(0.5f) / kotlin.math.ln(pk))
        val uw = kotlin.math.exp(w * kotlin.math.ln(u.coerceAtLeast(1e-6f)))
        return kotlin.math.sin(kotlin.math.PI.toFloat() * uw).coerceAtLeast(0f).pow(1f / full.coerceAtLeast(0.2f))
    }

    /** multiplier of the baked growth weight at coordinate [t]; exactly 1 for the default profile */
    fun factor(t: Float): Float {
        if (isDefault) return 1f
        val d = bump(t, 0f, 1f, 0.5f, 1f)
        return peakScale * bump(t, originEnd, insertionEnd, peakT, fullness) / d.coerceAtLeast(0.15f)
    }
}

/**
 * Every bone-name to shape-parameter mapping of the deformer. [frame] rules scale the skeleton (bone transforms); [sites] are the
 * measurement sites: each one drives exactly the muscles listed in it and nothing else (no chains, no interpolation between sites).
 * Muscles that no site lists (deltoid, rotator cuff, ...) are not driven by any measurement; they grow only
 * by their own morph weight ([BodyShape.muscleGrowth]) and the group correctives. Changing the rig's bones or the measurements means changing this table only.
 */
internal object BodyRig {
    class Ctx(val shape: BodyShape, val preset: BodyPreset, val left: Boolean) {
        val sign: Float get() = if (left) 1f else -1f
        val arm: Float get() = preset.armLength * shape.armLength
        val leg: Float get() = shape.legLength

        /** Skeletal shoulder (clavicle) length: the sex preset only. */
        val shoulder: Float get() = preset.shoulderLength
    }

    class Frame(val length: Float = 1f, val girthX: Float = 1f, val girthZ: Float = girthX, val offsetX: Float = 0f)

    class FrameRule(val bone: String, val left: Boolean, val value: (Ctx) -> Frame)

    /**
     * Where a site's muscle circumference is measured: a slice of the site's muscles at fraction [at] of [bone]. A [horizontal] slice is the plane
     * z = station height (trunk and neck), otherwise the plane perpendicular to the bone. [band] is the half thickness of the slice in metres.
     */
    class Slice(val bone: String, val at: Float, val band: Float, val horizontal: Boolean)

    /**
     * A measurement site. [muscles] are muscle names without side (a region such as trapezius_upper, or the whole muscle); [left] null means both sides.
     * [ratio] is the target ratio of the site's tape circumference to its default one.
     */
    class Site(
        val name: String,
        val left: Boolean?,
        val muscles: List<String>,
        val slice: Slice,
        /** the muscles the tape runs around, null for the site's own; a trunk tape runs around everything but the arms */
        val trunk: Boolean = false,
        /** the weight up to which muscle answers the measurement before the frame does */
        val natural: Float = 0.72f,
        /** how much of a bigger tape is muscle from the start; round the trunk and the neck the frame has its part in every bigger one */
        val flesh: Float = 1f,
        val ratio: (Ctx) -> Float
    ) {
        fun drives(partName: String): Boolean =
            (left == null || left == partName.endsWith("_left")) && (partName.removeSuffix("_left").removeSuffix("_right") in muscles || stem(partName) in muscles)

        fun taped(partName: String): Boolean = if (trunk) stem(partName) !in armMuscles else drives(partName)
    }

    private val armMuscles = setOf(
        "biceps_brachii", "brachialis", "triceps_brachii", "coracobrachialis", "anconeus", "forearm_extensors", "wrist_flexors", "finger_flexors",
        "brachioradialis", "pronator_teres", "supinator", "deltoid", "rotator_cuff", "adductor_pollicis", "hypothenar_muscles", "thenar_muscles",
        "interossei", "lumbricals", "foot_intrinsics"
    )

    /**
     * What muscle alone cannot reach on a trunk tape makes the trunk itself bigger, ribs and every layer over them alike, so that all shapes stay as they
     * are. [span] holds the heights (metres, rest pose) where the widening starts, is full, stays full and has faded out again.
     */
    class Widening(val site: String, val span: FloatArray) {
        fun share(z: Float): Float {
            fun ease(t: Float): Float = t.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
            return ease((z - span[0]) / (span[1] - span[0])) * ease((span[3] - z) / (span[3] - span[2]))
        }
    }

    val widenings = listOf(
        Widening("chest", floatArrayOf(1.06f, 1.27f, 1.38f, 1.50f)),
        Widening("waist", floatArrayOf(0.88f, 1.05f, 1.08f, 1.27f)),
        Widening("hips", floatArrayOf(0.50f, 0.78f, 0.92f, 1.08f)),
        Widening("neck", floatArrayOf(1.40f, 1.47f, 1.52f, 1.575f))
    )

    /**
     * The largest total ratio of each tape, muscle and frame together. They are far beyond anybody, but they keep the proportions very large bodies have: limbs
     * gain more than the trunk, upper segments more than lower ones, the chest far more than the hips. The waist alone may go on, since bellies do.
     */
    val largest = mapOf("upper_arm" to 3.2f, "forearm" to 2.4f, "thigh" to 2.35f, "calf" to 1.95f, "chest" to 1.9f, "waist" to 2f, "hips" to 1.42f, "neck" to 1.85f)
    const val SMALLEST_FRAME = 0.72f

    /** How much of a bigger chest is height, its limit, and the heights (metres) where the rise starts, is largest and has run out in the neck. */
    const val RISE = 0.16f
    const val RISE_MOST = 0.13f
    const val RISE_FROM = 1.20f
    const val RISE_TOP = 1.41f
    const val RISE_END = 1.57f

    /** The line the trunk widens about lies on the spine, this far behind the origin. */
    const val SPINE_Y = 0.03f

    /** Degrees the thighs and the arms open at full growth, and per unit the limbs are thicker than muscle alone makes them, so that nothing passes through. */
    const val STANCE_LEG = 9f
    const val STANCE_LEG_FRAME = 7f
    const val STANCE_ARM = 22f
    const val STANCE_ARM_FRAME = 13f

    /** Degrees the arms may come back down for each metre the shoulders moved out, and the least they stay open. */
    const val STANCE_ARM_SHIFT = 150f
    const val STANCE_ARM_LEAST = 14f
    /**
     * Muscles of the core have no measurement that says anything about them (a waist tape mostly measures what lies inside): unless they are set themselves they
     * follow the arms, the chest and the thighs at [BodyShape.coreShare] of their average growth.
     */
    val core = setOf("rectus_abdominis", "abdominal_obliques", "erector_spinae")
    val coreLeaders = listOf("upper_arm_l", "upper_arm_r", "chest", "thigh_l", "thigh_r")

    /** Muscles of the trunk that reach the arm: their ends go with it, their bellies stay with the trunk. */
    val trunkToArm = setOf("latissimus_dorsi", "teres_major", "pectoralis_major", "pectoralis_minor", "serratus_anterior", "rhomboids", "trapezius")

    /** What a lat meets when it spreads, and the muscles that are held there. */
    /** Straps on the thigh that keep their width. */
    val straps = listOf("tensor_fasciae_latae", "sartorius")

    val armFlesh = setOf("biceps_brachii", "brachialis", "triceps_brachii", "forearm_extensors", "wrist_flexors", "brachioradialis")
    val underArm = setOf("latissimus_dorsi", "teres_major")

    val legStance = setOf("quadriceps", "adductors", "hamstrings")
    val armStance = setOf("triceps_brachii", "latissimus_dorsi", "biceps_brachii")

    val frame: List<FrameRule> = buildList {
        for ((s, left) in listOf("l" to true, "r" to false)) {
            add(FrameRule("clavicle_$s", left) { Frame(length = it.shoulder) })
            add(FrameRule("scapula_$s", left) { Frame(offsetX = it.sign * it.preset.shoulderOffset) })
            add(FrameRule("upper_arm_$s", left) { Frame(length = it.arm) })
            add(FrameRule("forearm_$s", left) { Frame(length = it.arm) })
            add(FrameRule("hand_$s", left) { Frame(length = it.arm) })
            add(FrameRule("thigh_$s", left) { Frame(length = it.leg, offsetX = it.sign * it.preset.thighHeadOffset) })
            add(FrameRule("shin_$s", left) { Frame(length = it.leg) })
        }
        for (n in 1..12) add(FrameRule("spine_T$n", true) { Frame(girthX = it.preset.chestGirth) })
        add(FrameRule("pelvis", true) {
            Frame(girthX = it.preset.pelvisX * it.shape.hipWidth, girthZ = it.preset.pelvisZ)
        })
    }

    val sites: List<Site> = buildList {
        for ((s, left) in listOf("l" to true, "r" to false)) {
            fun l(l: Float, r: Float) = if (left) l else r
            add(Site("upper_arm_$s", left, listOf("biceps_brachii", "brachialis", "triceps_brachii", "coracobrachialis"), Slice("upper_arm_$s", 0.5f, 0.04f, false)) {
                it.preset.upperArmGirth * l(it.shape.upperArmGirthL, it.shape.upperArmGirthR)
            })
            add(Site("forearm_$s", left, listOf("forearm_extensors", "wrist_flexors", "finger_flexors", "brachioradialis", "pronator_teres", "supinator", "anconeus"), Slice("forearm_$s", 0.35f, 0.04f, false)) {
                it.preset.forearmGirth * l(it.shape.forearmGirthL, it.shape.forearmGirthR)
            })
            add(Site("thigh_$s", left, listOf("quadriceps", "hamstrings", "adductors", "sartorius"), Slice("thigh_$s", 0.45f, 0.04f, false)) {
                it.preset.thighGirth * l(it.shape.thighGirthL, it.shape.thighGirthR)
            })
            // every lower-leg muscle is part of the calf's circumference
            add(Site("calf_$s", left, listOf("gastrocnemius", "soleus", "tibialis_anterior", "fibularis", "deep_posterior_leg", "toe_extensors"), Slice("shin_$s", 0.3f, 0.04f, false), natural = 0.6f) {
                it.preset.calfGirth * l(it.shape.calfGirthL, it.shape.calfGirthR)
            })
        }
        add(Site("chest", null, listOf("pectoralis_major", "pectoralis_minor", "serratus_anterior", "latissimus_dorsi", "teres_major", "rhomboids", "trapezius_middle", "trapezius_lower"), Slice("spine_T8", 0.53f, 0.02f, true), trunk = true, natural = 1f, flesh = 0.65f) { it.shape.chestGirth })
        add(Site("waist", null, listOf("quadratus_lumborum", "transversus_abdominis"), Slice("spine_L3", 0.5f, 0.02f, true), trunk = true) { it.shape.waistGirth })
        add(Site("hips", null, listOf("gluteus_maximus", "gluteus_medius_minimus", "tensor_fasciae_latae", "deep_hip_rotators", "iliopsoas"), Slice("pelvis", 0.02f, 0.02f, true), trunk = true, flesh = 0.5f) { it.shape.hipGirth })
        add(Site("neck", null, listOf("sternocleidomastoid", "splenius", "scalenes", "deep_neck", "levator_scapulae", "trapezius_upper"), Slice("spine_C4", 0.5f, 0.012f, true), trunk = true, natural = 1f, flesh = 0.5f) { it.shape.neckGirth })
    }

    /** Muscle name without side and without the deltoid / pectoralis / trapezius region suffix. */
    fun stem(partName: String): String {
        var n = partName.removeSuffix("_left").removeSuffix("_right")
        for (base in listOf("deltoid", "pectoralis_major", "trapezius")) if (n.startsWith(base + "_")) n = base
        return n
    }
}

/**
 * Bone rotations of a pose: bone name to rotation in degrees about the bone's own x, y and z axes (y runs along the bone), applied at the bone's head
 * on top of its rest orientation; children follow their parent.
 */
class BodyPose(val rotations: Map<String, FloatArray>)

/** What [BodyDeformer.growthReport] says about one site. */
class SiteGrowth(val site: String, val target: Float, val achieved: Float, val weight: Float, val saturated: Boolean) {
    /** the old name of [weight] */
    val gain: Float get() = weight
}

/**
 * Applies a [BodyShape] to a [BodyAsset] by blending precomputed morphs and skinning, in two separate steps.
 *
 * The frame (the sex preset's skeleton proportions: widths, lengths, rib-cage size) is a bone transform: every
 * bone can be stretched along its own axis and across it, its head can be moved, and children follow their parent's
 * stretched frame. Bone meshes only ever change through it.
 *
 * Muscle growth is morph blending (chunk MRP1, see [BodyMorphSet]) in the rest pose, before skinning: rest' = rest + sum of each muscle's hypertrophy (piecewise
 * linear in its weight, through the in-between when there is one) or atrophy (negative weight) morph + the group correctives (weight = min of their drivers'
 * weights). A muscle's weight is its measurement site's common weight plus its own extra from [BodyShape.muscleGrowth]. The site weight is SOLVED, not
 * calibrated: the length of a taut tape around the exact mesh cross-section of the site's slice is brought to the target ratio by a monotone
 * one-dimensional solve, then every site is re-measured on the final surface (neighbouring sites touch) and corrected. What muscle alone cannot reach on the
 * chest and the waist is taken over by the rib cage and the belly wall (see [BodyRig.widenings]). Muscles no site drives (deltoid, rotator cuff, ...) grow only
 * through [BodyShape.muscleGrowth]. An asset without MRP1 has no growth beyond the muscularity blend.
 * Reentrant for deform calls (the solve cache is the only shared state and is only filled).
 */
class BodyDeformer internal constructor(private val asset: BodyAsset, private val siteDefs: List<BodyRig.Site>) {
    /** The deformer with the default measurement sites; the site table (slice bone, position, thickness, muscles) is data in [BodyRig.sites] and can be swapped through the internal constructor. */
    constructor(asset: BodyAsset) : this(asset, BodyRig.sites)

    private val boneCount = asset.bones.size
    private val order = parentsFirst()
    private val invRest = Array(boneCount) { rigidInverse(asset.bones[it].rest) }
    private val restLocal = Array(boneCount) { b ->
        val p = asset.bones[b].parent
        if (p < 0) asset.bones[b].rest.copyOf() else mul(invRest[p], asset.bones[b].rest)
    }
    private val boneIndexByName = asset.bones.withIndex().associate { it.value.name to it.index }
    private val morphSet = asset.morphs
    private val tables: MorphTables? by lazy(LazyThreadSafetyMode.PUBLICATION) { buildTables() }
    private val solveCache = HashMap<String, FloatArray>()
    private val restCache = HashMap<String, Float>()

    /**
     * Optional initial guesses from the morph build's summary (site name to the muscle-shell circumference ratio one unit of site weight gives, e.g. 1.3).
     * The solve starts from them and always refines on the exact cross-section, so wrong or missing hints only cost iterations.
     */
    var circumferenceHints: Map<String, Float> = emptyMap()

    /** after the blend re-measure every site on the final surface and correct its weight, at most twice */
    var refine = true

    /** The channel numbers (see [BodyMorphSet.channels]) with their muscle name, side and measurement site, for diagnostics. */
    val channelNames: List<String> get() = morphSet?.channels?.map { it.name } ?: emptyList()

    /** true when the asset carries morphs, so muscles can grow; without them they only follow the muscularity blend */
    val hasMorphs: Boolean get() = morphSet != null

    private class Entry(val channel: Int, val kind: Int, val local: IntArray, val global: IntArray, val delta: FloatArray)

    private class SiteTables(
        val def: BodyRig.Site,
        /** global vertex of each local vertex (the vertices of the slice triangles) */
        val vertices: IntArray,
        /** triangles of the site's muscles that overlap the slice slab, as local and as global vertex indices: the circumference is measured on the mesh cross-section, so it does not depend on the LOD's vertex sampling */
        val trisLocal: IntArray,
        val trisGlobal: IntArray,
        val centre: FloatArray,
        val ux: FloatArray,
        val uy: FloatArray,
        val axis: FloatArray,
        val entries: List<Entry>,
        val channels: IntArray
    )

    private class MorphTables(
        val sites: List<SiteTables>,
        /** per channel: its measurement site (-1 when no site drives it), muscle stem and side suffix */
        val channelSite: IntArray,
        val channelStem: Array<String>,
        val channelSide: Array<String>,
        /** per channel: the weight at which its morph reaches the elite shape */
        val channelElite: FloatArray,
        val insertionT: FloatArray?
    )

    /** One site's solved weight and the circumference ratio it reaches. */
    private class Solved(val site: String, val target: Float, val achieved: Float, val weight: Float, val saturated: Boolean)

    /** Per-call description of the shape's per-muscle settings. */
    private class ChannelShape(val extra: FloatArray, val profile: Array<BellyProfile?>, val abs: AbShape, val forms: MuscleFormShape, val key: String)

    private fun parentsFirst(): IntArray {
        val result = IntArray(boneCount)
        val placed = BooleanArray(boneCount)
        var n = 0
        while (n < boneCount) {
            var progressed = false
            for (b in 0 until boneCount) {
                if (placed[b]) continue
                val p = asset.bones[b].parent
                if (p < 0 || placed[p]) {
                    result[n++] = b
                    placed[b] = true
                    progressed = true
                }
            }
            check(progressed) { "bone hierarchy has a cycle" }
        }
        return result
    }

    private class BoneParams(n: Int) {
        val length = FloatArray(n) { 1f }
        val girthX = FloatArray(n) { 1f }
        val girthZ = FloatArray(n) { 1f }
        val offset = FloatArray(n * 3)

        /** degrees about the front-back axis of the body, at the bone's head; [bend] about its left-right axis, [twist] about the vertical one */
        val turn = FloatArray(n)
        val bend = FloatArray(n)
        val twist = FloatArray(n)

        /** how much thicker than muscle alone makes it a limb segment is, 1 = not */
        val frame = FloatArray(n) { 1f }
    }

    private fun paramsFor(shape: BodyShape): BoneParams {
        val p = BoneParams(boneCount)
        val preset = BodyPresets.blend(shape.sex)
        for (rule in BodyRig.frame) {
            val i = boneIndexByName[rule.bone] ?: continue
            val f = rule.value(BodyRig.Ctx(shape, preset, rule.left))
            p.length[i] = f.length
            p.girthX[i] = f.girthX
            p.girthZ[i] = f.girthZ
            p.offset[i * 3] = f.offsetX
        }
        return p
    }

    /**
     * Puts the skeleton into the bones: along each bone its length, across it its breadths, and the angles as turns about the axes of the body (x: forward
     * bend, y: to the side, z: twist). The spine keeps its balance: whatever a curve leans forward below its middle it leans back above.
     */
    private fun applySkeleton(k: ResolvedSkeleton, p: BoneParams) {
        fun bone(name: String): Int = boneIndexByName[name] ?: -1
        fun size(name: String, along: Float, x: Float, z: Float) {
            val b = bone(name)
            if (b < 0) return
            p.length[b] *= along
            p.girthX[b] *= x
            p.girthZ[b] *= z
        }
        fun turn(name: String, x: Float = 0f, y: Float = 0f, z: Float = 0f) {
            val b = bone(name)
            if (b < 0) return
            p.bend[b] += x
            p.turn[b] += y
            p.twist[b] += z
        }
        fun between(a: Float, b: Float, t: Float) = a + (b - a) * t.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }

        val head = k[SkeletalAxis.CRANIUM_SIZE]
        size("head", head, head * k[SkeletalAxis.CRANIUM_BREADTH], head * k[SkeletalAxis.CRANIUM_LENGTH])
        val upper = k[SkeletalAxis.UPPER_THORAX_BREADTH]
        val lower = k[SkeletalAxis.LOWER_THORAX_BREADTH]
        val deep = k[SkeletalAxis.THORAX_DEPTH]
        val crest = k[SkeletalAxis.BIILIAC_BREADTH]
        val depth = k[SkeletalAxis.PELVIS_DEPTH]
        // the neck passes from the thorax to the skull
        for (n in 1..7) size("spine_C$n", k[SkeletalAxis.CERVICAL_LENGTH], between(1f + (head - 1f) * 0.6f, 1f + (upper - 1f) * 0.35f, (n - 2) / 5f), between(1f + (head - 1f) * 0.6f, 1f + (deep - 1f) * 0.25f, (n - 2) / 5f))
        for (n in 1..12) size("spine_T$n", k[SkeletalAxis.THORACIC_LENGTH], between(upper, lower, (n - 4) / 5f) * between(1f + (upper - 1f) * -0.35f, 1f, n / 3f), deep)
        for (n in 1..5) size("spine_L$n", k[SkeletalAxis.LUMBAR_LENGTH], between(lower, crest, n / 5f), between(deep, depth, n / 5f))

        // sagittal curves: the lean of every vertebra, then the turn between neighbours
        val tilt = k[SkeletalAxis.PELVIC_TILT]
        val lordosis = k[SkeletalAxis.LUMBAR_LORDOSIS]
        val kyphosis = k[SkeletalAxis.THORACIC_KYPHOSIS]
        val neck = k[SkeletalAxis.CERVICAL_LORDOSIS]
        turn("pelvis", x = tilt)
        var before = tilt
        var atShoulders = 0f
        for (n in 5 downTo 1) {
            val t = (5 - n) / 4f
            val lean = tilt * (1f - t) * 0.8f + lordosis * (0.5f - t)
            turn("spine_L$n", x = lean - before)
            before = lean
        }
        for (n in 12 downTo 1) {
            val lean = kyphosis * ((12 - n) / 11f - 0.5f)
            turn("spine_T$n", x = lean - before)
            before = lean
            if (n == 3) atShoulders = lean
        }
        for (n in 7 downTo 1) {
            val lean = neck * (0.5f - (7 - n) / 6f)
            turn("spine_C$n", x = lean - before)
            before = lean
        }
        turn("head", x = -before)

        for ((s, left) in listOf("l" to true, "r" to false)) {
            val side = if (left) 1f else -1f
            fun v(a: SkeletalAxis) = k[a, left]
            size("clavicle_$s", v(SkeletalAxis.CLAVICLE_LENGTH), between(1f, v(SkeletalAxis.CLAVICLE_LENGTH), 0.4f), between(1f, v(SkeletalAxis.CLAVICLE_LENGTH), 0.4f))
            size("scapula_$s", v(SkeletalAxis.SCAPULA_BREADTH), (v(SkeletalAxis.SCAPULA_BREADTH) + 1f) * 0.5f, v(SkeletalAxis.SCAPULA_HEIGHT))
            val up = v(SkeletalAxis.CLAVICLE_ELEVATION)
            val back = v(SkeletalAxis.CLAVICLE_RETRACTION)
            turn("clavicle_$s", y = -up * side, z = back * side)
            // the shoulder blade glides on the ribs: it keeps most of its direction, the arm all of it
            turn("scapula_$s", y = up * side * 0.85f, z = -back * side * 0.7f)
            turn("upper_arm_$s", x = -atShoulders, y = up * side * 0.15f, z = -back * side * 0.3f)
            val shaft = v(SkeletalAxis.HUMERUS_BREADTH)
            size("upper_arm_$s", v(SkeletalAxis.HUMERUS_LENGTH), shaft, shaft)
            val wrist = v(SkeletalAxis.RADIUS_ULNA_BREADTH)
            size("forearm_$s", v(SkeletalAxis.RADIUS_ULNA_LENGTH), wrist, wrist)
            turn("forearm_$s", y = -v(SkeletalAxis.CARRYING_ANGLE) * side)
            turn("hand_$s", y = v(SkeletalAxis.CARRYING_ANGLE) * side * 0.5f)
            val palm = v(SkeletalAxis.HAND_BREADTH)
            size("hand_$s", v(SkeletalAxis.METACARPUS_LENGTH), palm, 1f + (palm - 1f) * 0.8f)
            size("thumb_mc_$s", v(SkeletalAxis.METACARPUS_LENGTH), palm, 1f + (palm - 1f) * 0.8f)
            for (f in listOf("thumb_prox", "thumb_dist", "index_prox", "index_mid", "index_dist", "middle_prox", "middle_mid", "middle_dist", "ring_prox", "ring_mid", "ring_dist", "little_prox", "little_mid", "little_dist")) {
                size("${f}_$s", v(SkeletalAxis.PHALANX_LENGTH), 1f + (palm - 1f) * 0.7f, 1f + (palm - 1f) * 0.7f)
            }

            val femur = v(SkeletalAxis.FEMUR_BREADTH)
            size("thigh_$s", v(SkeletalAxis.FEMUR_LENGTH), femur, femur)
            val ankle = v(SkeletalAxis.TIBIA_FIBULA_BREADTH)
            size("shin_$s", v(SkeletalAxis.TIBIA_FIBULA_LENGTH), ankle, ankle)
            val instep = 1f + (ankle * v(SkeletalAxis.ANKLE_BREADTH) - 1f) * 0.8f
            size("foot_$s", v(SkeletalAxis.FOOT_LENGTH), v(SkeletalAxis.FOOT_BREADTH), instep)
            size("toes_$s", v(SkeletalAxis.TOE_LENGTH), v(SkeletalAxis.FOOT_BREADTH), instep)
            val valgus = v(SkeletalAxis.KNEE_VALGUS) * side
            val anteversion = v(SkeletalAxis.FEMORAL_TORSION) * side
            val torsion = v(SkeletalAxis.TIBIAL_TORSION) * side
            // knock knees nearly touch and part the feet, bow legs part the knees over close feet: neither lets the legs meet, and the foot stays flat
            val hip = v(SkeletalAxis.KNEE_VALGUS).let { if (it > 0f) it * 0.12f else it * 0.42f } * side
            // a turned femoral neck shows as a turned knee, a twisted shin as a turned foot
            turn("thigh_$s", x = -tilt, y = hip, z = -anteversion)
            turn("shin_$s", y = -valgus, z = torsion * 0.4f)
            turn("foot_$s", y = valgus - hip, z = torsion * 0.6f)
            boneIndexByName["thigh_$s"]?.let { p.offset[it * 3] += side * v(SkeletalAxis.FEMORAL_OFFSET) * 0.001f }
        }
        val sockets = k[SkeletalAxis.BIACETABULAR_BREADTH]
        size("pelvis", k[SkeletalAxis.PELVIS_HEIGHT], sockets, depth)
        for (b in 0 until boneCount) {
            val o = k.bone(asset.bones[b].name) ?: continue
            val blade = asset.bones[b].name.startsWith("scapula_")
            p.length[b] *= if (blade) o.breadth else o.length
            p.girthX[b] *= if (blade) o.depth else o.breadth
            p.girthZ[b] *= if (blade) o.length else o.depth
        }
    }

    /** Opens the legs at the hips when the skeleton brings the knees or the ankles together. */
    private fun partLegs(p: BoneParams, skin: FloatArray): Boolean {
        fun x(name: String): Float {
            val b = boneIndexByName[name] ?: return 0f
            val h = asset.bones[b].head
            return skin[b * 16] * h[0] + skin[b * 16 + 4] * h[1] + skin[b * 16 + 8] * h[2] + skin[b * 16 + 12]
        }
        val hip = asset.bones[boneIndexByName["thigh_l"] ?: return false].head
        var open = 0f
        for (joint in listOf("shin", "foot")) {
            val h = asset.bones[boneIndexByName["${joint}_l"] ?: return false].head
            val missing = LEG_GAP * p.girthX[boneIndexByName["thigh_l"]!!] - (x("${joint}_l") - x("${joint}_r"))
            if (missing > 0f) open = maxOf(open, missing * 0.5f / distance(hip, h) * 180f / PI.toFloat())
        }
        if (open == 0f) return false
        for ((s, side) in listOf("l" to 1f, "r" to -1f)) {
            boneIndexByName["thigh_$s"]?.let { p.turn[it] -= open * side }
            boneIndexByName["foot_$s"]?.let { p.turn[it] += open * side }
        }
        return true
    }

    /**
     * What a turn or stretch of whole bones cannot do: the iliac crests spread apart from the hip sockets, the femoral neck lengthens while its head stays in
     * the socket, and the muscles that hang on the thigh but start on the pelvis follow the pelvis up there. All tissue at a place moves alike, so nothing
     * comes off its bone.
     */
    private fun warpPelvis(k: ResolvedSkeleton, base: FloatArray, disp: FloatArray) {
        val sockets = k[SkeletalAxis.BIACETABULAR_BREADTH]
        val spread = k[SkeletalAxis.BIILIAC_BREADTH] / sockets - 1f
        val tall = k[SkeletalAxis.PELVIS_HEIGHT] - 1f
        val deep = k[SkeletalAxis.PELVIS_DEPTH] - 1f
        val offL = k[SkeletalAxis.FEMORAL_OFFSET, true] * 0.001f
        val offR = -k[SkeletalAxis.FEMORAL_OFFSET, false] * 0.001f
        if (abs(spread) + abs(tall) + abs(deep) + abs(sockets - 1f) + abs(offL) + abs(offR) < 1e-5f) return
        val pelvis = boneIndexByName["pelvis"] ?: return
        val thighL = boneIndexByName["thigh_l"] ?: return
        val thighR = boneIndexByName["thigh_r"] ?: return
        fun ease(t: Float) = t.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
        for (v in 0 until asset.vertexCount) {
            var hip = 0
            var tl = 0
            var tr = 0
            for (i in v * 4 until v * 4 + 4) {
                val w = asset.boneW[i].toInt() and 0xFF
                when (asset.boneIdx[i].toInt() and 0xFF) {
                    pelvis -> hip += w
                    thighL -> tl += w
                    thighR -> tr += w
                }
            }
            if (hip + tl + tr == 0) continue
            val x = base[v * 3] + disp[v * 3]
            val y = base[v * 3 + 1] + disp[v * 3 + 1]
            val z = base[v * 3 + 2] + disp[v * 3 + 2]
            val crest = ease((z - CREST_FROM) / (CREST_FULL - CREST_FROM))
            var dx = x * spread * crest * (hip + tl + tr) / 255f
            var dy = 0f
            var dz = 0f
            for ((share, b, off) in listOf(Triple(tl, thighL, offL), Triple(tr, thighR, offR))) {
                if (share == 0) continue
                val h = asset.bones[b].head
                val s = share / 255f
                val above = ease((z - h[2] + 0.015f) / 0.06f)
                dx += s * above * (sockets - 1f) * (x - h[0])
                dy += s * above * deep * (y - h[1])
                dz += s * above * tall * (z - h[2])
                if (off != 0f) {
                    val r = sqrt((x - h[0]) * (x - h[0]) + (y - h[1]) * (y - h[1]) + (z - h[2]) * (z - h[2]))
                    dx -= s * off * maxOf(1f - ease((r - 0.022f) / 0.045f), above)
                }
            }
            disp[v * 3] += dx
            disp[v * 3 + 1] += dy
            disp[v * 3 + 2] += dz
        }
    }

    private fun baseWithDelta(shape: BodyShape): FloatArray {
        val muscularity = (BodyPresets.blend(shape.sex).muscularity * shape.muscularity).coerceAtLeast(0f)
        val pos = asset.positions
        val delta = asset.muscularDelta
        return FloatArray(pos.size) { pos[it] + muscularity * delta[it] }
    }

    private fun sideOf(name: String) = if (name.endsWith("_left")) "_left" else if (name.endsWith("_right")) "_right" else ""

    private fun buildTables(): MorphTables? {
        val set = morphSet ?: return null
        val n = asset.vertexCount
        val pos = asset.positions
        val nch = set.channels.size
        val channelStem = Array(nch) { BodyRig.stem(set.channels[it].name) }
        val channelSide = Array(nch) { sideOf(set.channels[it].name) }
        val channelSite = IntArray(nch) { c ->
            siteDefs.indexOfFirst { it.drives(set.channels[c].name) }
        }
        val localOf = IntArray(n) { -1 }
        val idx = asset.indices
        val sites = ArrayList<SiteTables>()
        for ((si, def) in siteDefs.withIndex()) {
            val b = boneIndexByName[def.slice.bone]
            val bone = b?.let { asset.bones[it] }
            val chans = (0 until nch).filter { channelSite[it] == si }.toIntArray()
            if (bone == null) {
                sites.add(SiteTables(def, IntArray(0), IntArray(0), IntArray(0), FloatArray(3), FloatArray(3), FloatArray(3), FloatArray(3), emptyList(), chans))
                continue
            }
            val centre = FloatArray(3) { bone.head[it] + (bone.tail[it] - bone.head[it]) * def.slice.at }
            val axis = FloatArray(3)
            val ux = FloatArray(3)
            val uy = FloatArray(3)
            if (def.slice.horizontal) {
                axis[2] = 1f
                ux[0] = 1f
                uy[1] = 1f
            } else {
                for (c in 0 until 3) axis[c] = bone.tail[c] - bone.head[c]
                normalize(axis)
                val ref = if (abs(axis[0]) < 0.8f) floatArrayOf(1f, 0f, 0f) else floatArrayOf(0f, 1f, 0f)
                cross(axis, ref, uy)
                normalize(uy)
                cross(uy, axis, ux)
            }
            val margin = def.slice.band * 2f
            val tg = ArrayList<Int>()
            for (part in asset.parts) if (!part.isBone && def.taped(part.name)) for (ti in part.triStart until part.triStart + part.triCount) {
                val a = idx[ti * 3]; val b2 = idx[ti * 3 + 1]; val c2 = idx[ti * 3 + 2]
                var mn = Float.MAX_VALUE
                var mx = -Float.MAX_VALUE
                for (vv in intArrayOf(a, b2, c2)) {
                    val al = (pos[vv * 3] - centre[0]) * axis[0] + (pos[vv * 3 + 1] - centre[1]) * axis[1] + (pos[vv * 3 + 2] - centre[2]) * axis[2]
                    if (al < mn) mn = al
                    if (al > mx) mx = al
                }
                if (mn < margin && mx > -margin) { tg.add(a); tg.add(b2); tg.add(c2) }
            }
            val trisGlobal = tg.toIntArray()
            val verts = ArrayList<Int>()
            for (v in trisGlobal) if (localOf[v] < 0) { localOf[v] = verts.size; verts.add(v) }
            val trisLocal = IntArray(trisGlobal.size) { localOf[trisGlobal[it]] }
            val entries = ArrayList<Entry>()
            for (c in chans) {
                val ch = set.channels[c]
                for ((kind, m) in listOf(0 to ch.hyper, 1 to ch.mid, 2 to ch.atrophy)) {
                    if (m == null) continue
                    val keep = (0 until m.count).filter { localOf[m.vertex[it]] >= 0 }
                    if (keep.isEmpty()) continue
                    val d = FloatArray(keep.size * 3)
                    keep.forEachIndexed { j, i -> for (k in 0 until 3) d[j * 3 + k] = m.delta[i * 3 + k] }
                    entries.add(Entry(c, kind, IntArray(keep.size) { localOf[m.vertex[keep[it]]] }, IntArray(keep.size) { m.vertex[keep[it]] }, d))
                }
            }
            for (v in verts) localOf[v] = -1
            sites.add(SiteTables(def, verts.toIntArray(), trisLocal, trisGlobal, centre, ux, uy, axis, entries, chans))
        }
        return MorphTables(sites, channelSite, channelStem, channelSide, FloatArray(nch) { set.limitOf(set.channels[it].name).elite }, asset.extra?.insertionT)
    }

    /**
     * The shape's per-muscle settings per channel. [BodyShape.muscleGrowth] amount a becomes an extra weight on top of the site weight:
     * a >= 1 gives (a - 1) / [ELITE_EXTRA] times the muscle's elite weight (amount 1.5 = its elite shape), a < 1 gives (a - 1) * 2 of the way down to its starved shape (amount 0.5).
     * [BodyShape.bellies] is not baked into the morphs (no per-region sub-morphs): a non-default profile scales the morph delta of its muscle by
     * profile.factor(INS1 t) per vertex, a small extra modulation along origin to insertion that is 1 for the default profile.
     */
    private fun channelShape(mt: MorphTables, set: BodyMorphSet, shape: BodyShape): ChannelShape {
        val nch = set.channels.size
        val extra = FloatArray(nch)
        val profile = arrayOfNulls<BellyProfile>(nch)
        val key = StringBuilder()
        if (shape.muscleGrowth.isNotEmpty() || shape.bellies.isNotEmpty()) {
            for (c in 0 until nch) {
                val stem = mt.channelStem[c]
                val side = mt.channelSide[c]
                val amount = shape.muscleGrowth[stem + side] ?: shape.muscleGrowth[stem]
                if (amount != null) {
                    extra[c] = if (amount >= 1f) (amount - 1f) / ELITE_EXTRA * mt.channelElite[c] else ((amount - 1f) * 2f).coerceAtLeast(-1f) * floorOf(set, c)
                    key.append(c).append('=').append(extra[c]).append(';')
                }
                val p = shape.bellies[stem + side] ?: shape.bellies[stem]
                if (p != null && !p.isDefault && mt.insertionT != null) {
                    profile[c] = p
                    key.append(c).append('p').append(p).append(';')
                }
            }
        }
        return ChannelShape(extra, profile, shape.abs, shape.forms, key.toString())
    }

    private fun floorOf(set: BodyMorphSet, c: Int): Float = if (set.channels[c].atrophy != null) 1f else set.limitOf(set.channels[c].name).floor

    /** Adds weight * coefficient * delta of the entries of a morph channel into [out], scaled by the belly profile when there is one. */
    private fun addMorph(m: BodyMorph, c: Float, prof: BellyProfile?, tIns: FloatArray?, out: FloatArray) {
        val v = m.vertex
        val d = m.delta
        if (prof == null || tIns == null) {
            for (i in 0 until m.count) {
                val o = v[i] * 3
                out[o] += c * d[i * 3]; out[o + 1] += c * d[i * 3 + 1]; out[o + 2] += c * d[i * 3 + 2]
            }
        } else {
            for (i in 0 until m.count) {
                val o = v[i] * 3
                val s = c * prof.factor(tIns[v[i]])
                out[o] += s * d[i * 3]; out[o + 1] += s * d[i * 3 + 1]; out[o + 2] += s * d[i * 3 + 2]
            }
        }
    }

    /** The displacement of every vertex for channel weights [w]: hypertrophy / in-between / atrophy of each muscle plus the group correctives. */
    private fun accumulate(set: BodyMorphSet, mt: MorphTables, w: FloatArray, cs: ChannelShape, out: FloatArray) {
        out.fill(0f)
        val coef = FloatArray(3)
        for (ch in set.channels) {
            val x = w[ch.index]
            if (x == 0f) continue
            set.coefficients(x, ch, coef)
            val prof = cs.profile[ch.index]
            if (coef[0] != 0f && ch.hyper != null) addMorph(ch.hyper, coef[0], prof, mt.insertionT, out)
            if (coef[1] != 0f && ch.mid != null) addMorph(ch.mid, coef[1], prof, mt.insertionT, out)
            if (coef[2] != 0f && ch.atrophy != null) addMorph(ch.atrophy, coef[2], prof, mt.insertionT, out)
        }
        for (cr in set.correctives) {
            var c = 1f
            for (d in cr.driverChannels) {
                var best = 0f
                for (i in d) best = maxOf(best, w[i].coerceIn(0f, 1f))
                c = minOf(c, best)
                if (c <= 0f) break
            }
            if (cr.driverChannels.isEmpty() || c <= 0f) continue
            addMorph(cr.morph, c, null, null, out)
        }
        if (!cs.forms.isNeutral) former?.add(cs.forms, w, { floorOf(set, it) }, out)
        addAbs(set, mt, w, cs, out)
    }

    private val former: BodyFormer? by lazy(LazyThreadSafetyMode.PUBLICATION) { morphSet?.let { BodyFormer(asset, it) } }

    /** The blocks of the abs, raised by the growth of each side's rectus. */
    private fun addAbs(set: BodyMorphSet, mt: MorphTables, w: FloatArray, cs: ChannelShape, out: FloatArray) {
        val share = asset.extra?.abShare ?: return
        val relief = AbRelief(cs.abs)
        class Size(val block: Float, val fibre: Float, val swell: Float)
        fun size(side: String): Size {
            val c = set.channels.firstOrNull { it.name == "rectus_abdominis$side" }?.index ?: return Size(AbRelief.HEIGHT, AbRelief.FIBRE, AbRelief.SWELL)
            val x = w[c]
            val grown = x.coerceAtLeast(0f)
            val block = if (x >= 0f) AbRelief.HEIGHT + x * AbRelief.GROWTH else AbRelief.HEIGHT + (AbRelief.HEIGHT - AbRelief.LEAST) * x / floorOf(set, c)
            return Size(block * cs.abs.definition, AbRelief.FIBRE + grown * AbRelief.FIBRE_GROWTH, AbRelief.SWELL + grown * AbRelief.SWELL_GROWTH)
        }
        val l = size("_left")
        val r = size("_right")
        val pos = asset.positions
        for (v in share.indices) {
            if (share[v] == 0f) continue
            val x = pos[v * 3]
            relief.at(x, pos[v * 3 + 2])
            val s = if (x >= 0f) l else r
            val h = (relief.dome * s.block + relief.fibre * s.fibre) * share[v]
            val dy = pos[v * 3 + 1] - BodyRig.SPINE_Y
            val n = sqrt(x * x + dy * dy)
            out[v * 3] += h * x / n + (if (x >= 0f) 1f else -1f) * relief.swell * s.swell * share[v]
            out[v * 3 + 1] += h * dy / n
        }
    }

    /** Length of a taut tape around the site's slice (its convex outline), the mean over a few planes close to each other. */
    private fun tape(t: SiteTables, tris: IntArray, base: FloatArray, d: FloatArray): Float {
        var total = 0f
        for (o in PLANE_OFFSETS) total += tapePlane(t, tris, base, d, t.def.slice.band * o)
        return total / PLANE_OFFSETS.size
    }

    private fun tapePlane(t: SiteTables, tris: IntArray, base: FloatArray, d: FloatArray, offset: Float): Float {
        // the perimeter of a convex outline is the integral over all directions of how far it reaches in that direction
        val reach = FloatArray(BINS) { -Float.MAX_VALUE }
        val ax = t.axis
        val h = FloatArray(3)
        val px = FloatArray(3)
        val py = FloatArray(3)
        val pz = FloatArray(3)
        for (k in 0 until tris.size / 3) {
            for (j in 0 until 3) {
                val v = tris[k * 3 + j]
                px[j] = base[v * 3] + d[v * 3] - t.centre[0]
                py[j] = base[v * 3 + 1] + d[v * 3 + 1] - t.centre[1]
                pz[j] = base[v * 3 + 2] + d[v * 3 + 2] - t.centre[2]
                h[j] = px[j] * ax[0] + py[j] * ax[1] + pz[j] * ax[2] - offset
            }
            for (i in 0 until 3) {
                val j = (i + 1) % 3
                if ((h[i] < 0f) == (h[j] < 0f)) continue
                val u = h[i] / (h[i] - h[j])
                val x = px[i] + (px[j] - px[i]) * u
                val y = py[i] + (py[j] - py[i]) * u
                val z = pz[i] + (pz[j] - pz[i]) * u
                val a = x * t.ux[0] + y * t.ux[1] + z * t.ux[2]
                val c = x * t.uy[0] + y * t.uy[1] + z * t.uy[2]
                for (b in 0 until BINS) {
                    val r = a * BIN_X[b] + c * BIN_Y[b]
                    if (r > reach[b]) reach[b] = r
                }
            }
        }
        var sum = 0f
        for (r in reach) if (r > -Float.MAX_VALUE) sum += r
        return sum * (2f * PI.toFloat() / BINS)
    }

    /** Displacement of the local vertices of a site for channel weights [w] (only the site's own channels, no correctives). */
    private fun siteDisp(set: BodyMorphSet, mt: MorphTables, t: SiteTables, w: FloatArray, cs: ChannelShape, out: FloatArray) {
        out.fill(0f)
        val coef = FloatArray(3)
        var last = -1
        for (e in t.entries) {
            if (e.channel != last) {
                set.coefficients(w[e.channel], set.channels[e.channel], coef)
                last = e.channel
            }
            val c = coef[e.kind]
            if (c == 0f) continue
            val prof = cs.profile[e.channel]
            val tIns = mt.insertionT
            for (i in e.local.indices) {
                val s = if (prof != null && tIns != null) c * prof.factor(tIns[e.global[i]]) else c
                val o = e.local[i] * 3
                out[o] += s * e.delta[i * 3]; out[o + 1] += s * e.delta[i * 3 + 1]; out[o + 2] += s * e.delta[i * 3 + 2]
            }
        }
    }

    private class SiteWork(val t: SiteTables, val base: FloatArray, val disp: FloatArray, val rest: Float)

    private fun siteWork(t: SiteTables, base: FloatArray): SiteWork {
        val lb = FloatArray(t.vertices.size * 3)
        for (i in t.vertices.indices) {
            val v = t.vertices[i]
            lb[i * 3] = base[v * 3]; lb[i * 3 + 1] = base[v * 3 + 1]; lb[i * 3 + 2] = base[v * 3 + 2]
        }
        val none = FloatArray(t.vertices.size * 3)
        return SiteWork(t, lb, none, tape(t, t.trisLocal, lb, none))
    }

    /**
     * The common weight x of a site's muscles (each muscle's own weight is x plus its extra) that brings the tape around the slice to
     * [target] times its rest value: a one-dimensional monotone solve on the exact cross-section of the mesh (from the starved to the largest shape, secant steps
     * guarded by bisection, starting from the hint when there is one). Returns the weight and the ratio reached; [saturated] when the target is out of reach.
     */
    private fun solveSite(set: BodyMorphSet, mt: MorphTables, si: Int, sw: SiteWork, cs: ChannelShape, target: Float, w: FloatArray): Solved {
        val t = sw.t
        val name = t.def.name
        if (t.entries.isEmpty() || sw.rest <= 0f || abs(target - 1f) < 1e-5f && cs.key.isEmpty()) return Solved(name, target, 1f, 0f, t.entries.isEmpty() && abs(target - 1f) > 1e-5f)
        fun ratio(x: Float): Float {
            for (c in t.channels) w[c] = x + cs.extra[c]
            siteDisp(set, mt, t, w, cs, sw.disp)
            return tape(t, t.trisLocal, sw.base, sw.disp) / sw.rest
        }
        var a = set.minWeight
        var b = t.def.natural
        var fa = ratio(a)
        var fb = ratio(b)
        if (target <= fa) return Solved(name, target, fa, a, target < fa - TOL)
        if (target >= fb) return Solved(name, target, fb, b, target > fb + TOL)
        val hint = circumferenceHints[name]
        var x = if (hint != null && hint > 1.001f) ((target - 1f) / (hint - 1f)).coerceIn(a + 0.01f, b - 0.01f) else (target - 1f) / 0.3f
        x = x.coerceIn(a + 0.01f, b - 0.01f)
        var fx = fa
        for (it in 0 until 48) {
            fx = ratio(x)
            if (abs(fx - target) < TOL * 0.5f) break
            if (fx < target) { a = x; fa = fx } else { b = x; fb = fx }
            var next = a + (target - fa) * (b - a) / (fb - fa)
            if (it % 4 == 3 || next <= a + 1e-6f || next >= b - 1e-6f) next = 0.5f * (a + b)
            if (b - a < 1e-5f) {
                if (abs(fa - target) < abs(fb - target)) { x = a; fx = fa } else { x = b; fx = fb }
                break
            }
            x = next
        }
        return Solved(name, target, fx, x, false)
    }

    private fun targetOf(def: BodyRig.Site, shape: BodyShape): Float =
        def.ratio(BodyRig.Ctx(shape, BodyPresets.blend(shape.sex), def.left ?: true)).coerceAtLeast(0.05f)

    private class MorphResult(val disp: FloatArray, val weights: FloatArray, val report: List<Solved>)

    /**
     * Solves the site weights for [shape] (or takes [override], site name to weight), builds the per-channel weights and the full displacement, then
     * re-measures every site on the blended surface and corrects its weight (see [refine]).
     */
    private fun morphDisplacement(shape: BodyShape, base: FloatArray, override: Map<String, Float>?, needDisp: Boolean = true): MorphResult? {
        val set = morphSet ?: return null
        val mt = tables ?: return null
        val cs = channelShape(mt, set, shape)
        val nch = set.channels.size
        val w = FloatArray(nch)
        val nsite = mt.sites.size
        val x = FloatArray(nsite)
        val targets = FloatArray(nsite)
        val wanted = FloatArray(nsite)
        val report = ArrayList<Solved>(nsite)
        val sig = "${shape.sex}|${shape.muscularity}|${cs.key}"
        for ((si, t) in mt.sites.withIndex()) {
            wanted[si] = targetOf(t.def, shape)
            targets[si] = if (wanted[si] > 1f) 1f + (wanted[si] - 1f) * t.def.flesh else wanted[si]
            if (override != null) {
                x[si] = override[t.def.name] ?: 0f
                continue
            }
            val key = "${t.def.name}|${targets[si]}|$sig"
            val cached = solveCache[key]
            if (cached != null) {
                x[si] = cached[0]
                continue
            }
            val sw = siteWork(t, base)
            restCache["${t.def.name}|${shape.sex}|${shape.muscularity}"] = sw.rest
            val s = solveSite(set, mt, si, sw, cs, targets[si], w)
            x[si] = s.weight
            if (solveCache.size > 256) solveCache.clear()
            solveCache[key] = floatArrayOf(s.weight)
        }
        fun fillWeights() {
            var core = 0f
            for (si in 0 until nsite) if (mt.sites[si].def.name in BodyRig.coreLeaders) core += x[si] / BodyRig.coreLeaders.size
            core *= shape.coreShare
            for (c in 0 until nch) w[c] = cs.extra[c] + (if (mt.channelSite[c] >= 0) x[mt.channelSite[c]] else if (mt.channelStem[c] in BodyRig.core) core else 0f)
        }
        val disp = FloatArray(asset.vertexCount * 3)
        fillWeights()
        accumulate(set, mt, w, cs, disp)
        val achieved = FloatArray(nsite) { 1f }
        val restSums = FloatArray(nsite)
        for ((si, t) in mt.sites.withIndex()) {
            if (t.entries.isEmpty()) continue
            val rk = "${t.def.name}|${shape.sex}|${shape.muscularity}"
            restSums[si] = restCache[rk] ?: siteWork(t, base).rest.also { restCache[rk] = it }
        }
        val measure = { si: Int ->
            val t = mt.sites[si]
            if (t.trisGlobal.isEmpty() || restSums[si] <= 0f) 1f else {
                tape(t, t.trisGlobal, base, disp) / restSums[si]
            }
        }
        val active = mt.sites.indices.filter { mt.sites[it].entries.isNotEmpty() }
        val resting = targets.all { abs(it - 1f) < 1e-5f }
        var rounds = if (refine && override == null && !resting) 2 else 0
        for (si in active) achieved[si] = measure(si)
        while (rounds-- > 0) {
            var changed = false
            for (si in active) {
                val err = targets[si] - achieved[si]
                if (abs(err) < TOL) continue
                val slope = if (abs(x[si]) > 0.05f && achieved[si] != 1f) ((achieved[si] - 1f) / x[si]).coerceIn(0.05f, 2f) else 0.3f
                val next = (x[si] + err / slope).coerceIn(set.minWeight, mt.sites[si].def.natural)
                if (next != x[si]) changed = true
                x[si] = next
            }
            if (!changed) break
            fillWeights()
            accumulate(set, mt, w, cs, disp)
            for (si in active) achieved[si] = measure(si)
        }
        for ((si, t) in mt.sites.withIndex()) {
            val sat = t.entries.isEmpty() && abs(targets[si] - 1f) > 1e-5f || abs(achieved[si] - targets[si]) > 0.01f
            report.add(Solved(t.def.name, wanted[si], achieved[si], x[si], sat))
        }
        return MorphResult(disp, w.copyOf(), report)
    }

    /** Per site: target and achieved muscle circumference ratio on the final (blended) surface and the solved site weight. */
    fun growthReport(shape: BodyShape): List<SiteGrowth> {
        val r = morphDisplacement(shape, baseWithDelta(shape), null) ?: return emptyList()
        return r.report.map { SiteGrowth(it.site, it.target, it.achieved, it.weight, it.saturated) }
    }

    /** The weight of each morph channel (muscle name with side) for [shape], for diagnostics and tests. */
    fun channelWeights(shape: BodyShape): Map<String, Float> {
        val set = morphSet ?: return emptyMap()
        val r = morphDisplacement(shape, baseWithDelta(shape), null) ?: return emptyMap()
        return set.channels.associate { it.name to r.weights[it.index] }
    }

    /** The displacement the morphs add to the rest shape for [shape] (three floats a vertex, metres), or null when the asset has no morphs. */
    fun morphDelta(shape: BodyShape): FloatArray? = morphDisplacement(shape, baseWithDelta(shape), null)?.disp

    /** Like [deform] with the site weights given by name instead of solved from the shape's measurements (sites not named get weight 0). */
    fun deform(shape: BodyShape, gains: Map<String, Float>?): DeformedBody = deformInternal(shape, gains, null)

    fun deform(shape: BodyShape): DeformedBody = deformInternal(shape, null, null)

    /** The shaped body in [pose]: the grown rest shape skinned with the bone rotations. */
    fun deform(shape: BodyShape, pose: BodyPose): DeformedBody = deformInternal(shape, null, pose)

    private fun deformInternal(shape: BodyShape, gainOverride: Map<String, Float>?, pose: BodyPose?): DeformedBody {
        val params = paramsFor(shape)
        val n = asset.vertexCount
        val base = baseWithDelta(shape)
        val grown = morphDisplacement(shape, base, gainOverride)
        val disp = grown?.disp ?: FloatArray(n * 3)
        val skeleton = if (shape.skeleton.isNeutral) null else ResolvedSkeleton(shape.skeleton)
        if (grown != null) {
            if (gainOverride == null) enlargeFrame(params, base, disp, grown.report, skeleton)
            openStance(params, grown.weights, if (gainOverride == null) shoulderShift(params) else 0f)
        }
        if (skeleton != null) {
            applySkeleton(skeleton, params)
            warpPelvis(skeleton, base, disp)
        }
        var skin = skinMatrices(params, pose)
        if (skeleton != null && pose == null && partLegs(params, skin)) skin = skinMatrices(params, pose)
        val bi = asset.boneIdx
        val bw = asset.boneW
        val out = FloatArray(n * 3)
        var minZ = Float.MAX_VALUE
        var maxZ = -Float.MAX_VALUE
        for (v in 0 until n) {
            val px = base[v * 3] + disp[v * 3]
            val py = base[v * 3 + 1] + disp[v * 3 + 1]
            val pz = base[v * 3 + 2] + disp[v * 3 + 2]
            var x = 0f
            var y = 0f
            var z = 0f
            for (k in 0 until 4) {
                val w = (bw[v * 4 + k].toInt() and 0xFF) * (1f / 255f)
                if (w == 0f) continue
                val m = (bi[v * 4 + k].toInt() and 0xFF) * 16
                x += w * (skin[m] * px + skin[m + 4] * py + skin[m + 8] * pz + skin[m + 12])
                y += w * (skin[m + 1] * px + skin[m + 5] * py + skin[m + 9] * pz + skin[m + 13])
                z += w * (skin[m + 2] * px + skin[m + 6] * py + skin[m + 10] * pz + skin[m + 14])
            }
            val side = sideSign[v].toInt()
            if (side != 0 && grown != null && x * side < CONTACT_ZONE) {
                // where the two sides meet they press flat against each other: never deeper than the vertex sat before it grew
                var rx = 0f
                for (k in 0 until 4) {
                    val w = (bw[v * 4 + k].toInt() and 0xFF) * (1f / 255f)
                    if (w == 0f) continue
                    val m = (bi[v * 4 + k].toInt() and 0xFF) * 16
                    rx += w * (skin[m] * base[v * 3] + skin[m + 4] * base[v * 3 + 1] + skin[m + 8] * base[v * 3 + 2] + skin[m + 12])
                }
                val from = rx * side
                val to = x * side
                if (to < from) {
                    val floor = minOf(from, CONTACT_GAP)
                    val t = (to - floor) / CONTACT_SOFT
                    val soft = floor + CONTACT_SOFT * (if (t > 20f) t else kotlin.math.ln(1f + kotlin.math.exp(t)))
                    x = minOf(from, soft) * side
                }
            }
            out[v * 3] = x
            out[v * 3 + 1] = y
            out[v * 3 + 2] = z
            if (z < minZ) minZ = z
            if (z > maxZ) maxZ = z
        }
        if (grown != null && pose == null) tuckBack(base, out)

        val scale = if (maxZ > minZ) shape.height / (maxZ - minZ) else 1f
        val bbox = floatArrayOf(
            Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE,
            -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE
        )
        for (v in 0 until n) {
            for (c in 0 until 3) {
                val value = if (c == 2) (out[v * 3 + 2] - minZ) * scale else out[v * 3 + c] * scale
                out[v * 3 + c] = value
                if (value < bbox[c]) bbox[c] = value
                if (value > bbox[c + 3]) bbox[c + 3] = value
            }
        }
        return DeformedBody(asset, out, smoothNormals(asset, out, weldGroup), bbox, BodyTendons.of(asset, shape))
    }

    /**
     * Big lats press against the inside of the hanging arms and tuck in a little under them, they never come out on the other side. Finds how near to the
     * middle each arm comes at every height and holds the lats there; what is not further out than at rest stays as it is.
     */
    private fun tuckBack(base: FloatArray, out: FloatArray) {
        val near = FloatArray(ARM_BINS)
        for (side in listOf("_left" to 1f, "_right" to -1f)) {
            near.fill(Float.MAX_VALUE)
            for (part in asset.parts) if (part.name.endsWith(side.first) && BodyRig.stem(part.name) in BodyRig.armFlesh) {
                for (v in part.vertexStart until part.vertexStart + part.vertexCount) {
                    val b = ((out[v * 3 + 2] - ARM_FROM) / ARM_BIN).toInt()
                    if (b in 0 until ARM_BINS) near[b] = minOf(near[b], out[v * 3] * side.second)
                }
            }
            val first = near.indexOfFirst { it < Float.MAX_VALUE }
            val last = near.indexOfLast { it < Float.MAX_VALUE }
            if (first < 0) continue
            for (b in 0 until ARM_BINS) if (near[b] == Float.MAX_VALUE) near[b] = near[b.coerceIn(first, last)].let { if (it == Float.MAX_VALUE) near[first] else it }
            val limit = FloatArray(ARM_BINS) { b -> var t = 0f; for (k in -8..8) t += near[(b + k).coerceIn(0, ARM_BINS - 1)]; t / 17f + ARM_TUCK }
            // a lat tapers from the armpit to the waist whatever its size: its fibres run from there to the spine and the hip bone, so the most of it sits high
            val flank = FloatArray(ARM_BINS) { -1f }
            for (part in asset.parts) if (part.name == "abdominal_obliques${side.first}") for (v in part.vertexStart until part.vertexStart + part.vertexCount) {
                val b = ((out[v * 3 + 2] - ARM_FROM) / ARM_BIN).toInt()
                if (b in 0 until ARM_BINS) flank[b] = maxOf(flank[b], out[v * 3] * side.second)
            }
            val waistBin = ((LAT_WAIST - ARM_FROM) / ARM_BIN).toInt()
            val waist = flank[waistBin]
            var pit = 0
            for (part in asset.parts) if (part.name == "teres_major${side.first}") {
                var z = 0f
                for (v in part.vertexStart until part.vertexStart + part.vertexCount) z += out[v * 3 + 2]
                pit = ((z / part.vertexCount - LAT_PIT - ARM_FROM) / ARM_BIN).toInt()
            }
            if (waist > 0f && pit > waistBin) for (b in 0 until pit) {
                val t = ((b - waistBin).toFloat() / (pit - waistBin)).coerceIn(0f, 1f)
                limit[b] = minOf(limit[b], waist + LAT_EDGE + (limit[pit] - waist - LAT_EDGE) * (1f - (1f - t).pow(1.35f)))
            }
            for (part in asset.parts) if (part.name.endsWith(side.first) && BodyRig.stem(part.name) in BodyRig.underArm) {
                for (v in part.vertexStart until part.vertexStart + part.vertexCount) {
                    val x = out[v * 3] * side.second
                    val h = ((out[v * 3 + 2] - ARM_FROM) / ARM_BIN - 0.5f).coerceIn(0f, ARM_BINS - 1.001f)
                    val b = h.toInt()
                    // rounded towards the back, or the held side would be a flat wall
                    val behind = (out[v * 3 + 1] - LAT_BACK).coerceAtLeast(0f)
                    val most = maxOf(limit[b] + (limit[b + 1] - limit[b]) * (h - b) - behind * behind * LAT_ROUND, base[v * 3] * side.second)
                    val soft = most - ARM_SOFT
                    if (x > soft) {
                        val held = soft + ARM_SOFT * (1f - kotlin.math.exp((soft - x) / ARM_SOFT))
                        out[v * 3] = side.second * held
                        // what cannot go out makes the muscle thicker
                        out[v * 3 + 1] += LAT_THICKER * (1f - kotlin.math.exp((held - x) / 0.09f))
                    }
                }
            }
        }
    }

    /** How much of each vertex hangs on the trunk and the shoulder blades (1) rather than on the arms and legs (0). */
    private val trunkShare: FloatArray by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val trunk = BooleanArray(boneCount) { b -> asset.bones[b].name.let { it.startsWith("spine_") || it == "pelvis" || it.startsWith("clavicle_") || it.startsWith("scapula_") } }
        FloatArray(asset.vertexCount) { v ->
            var w = 0
            for (k in v * 4 until v * 4 + 4) if (trunk[asset.boneIdx[k].toInt() and 0xFF]) w += asset.boneW[k].toInt() and 0xFF
            w / 255f
        }
    }

    /** +1 for vertices of left parts, -1 for right ones, 0 for parts on the midline and bones. */
    private val sideSign: ByteArray by lazy(LazyThreadSafetyMode.PUBLICATION) {
        ByteArray(asset.vertexCount).also { out ->
            for (p in asset.parts) if (!p.isBone) {
                val s = if (p.name.endsWith("_left")) 1 else if (p.name.endsWith("_right")) -1 else 0
                out.fill(s.toByte(), p.vertexStart, p.vertexStart + p.vertexCount)
            }
        }
    }

    /** How much bigger than its muscle the frame of a site has to be. */
    private fun factor(report: List<Solved>, site: String): Float {
        val r = report.firstOrNull { it.site == site } ?: return 1f
        val most = BodyRig.largest[site.removeSuffix("_l").removeSuffix("_r")] ?: 1f
        val f = (minOf(r.target, most) / r.achieved).coerceIn(BodyRig.SMALLEST_FRAME, most)
        return if (abs(f - 1f) < 2e-3f) 1f else f
    }

    /**
     * The part of every measurement that muscle alone does not reach: the trunk is scaled about the spine and the limbs about their bones, all layers and the
     * bones alike, so the body gets bigger without any muscle changing its shape. Shoulders and hips move out with the trunk they sit on.
     */
    private fun enlargeFrame(p: BoneParams, base: FloatArray, disp: FloatArray, report: List<Solved>, k: ResolvedSkeleton?) {
        val crests = k?.get(SkeletalAxis.BIILIAC_BREADTH) ?: 1f
        // a pelvis that is broad already needs less widening
        val hips = (factor(report, "hips") - 1f) / (if (crests > 1f) 1f + 3f * (crests - 1f) else 1f)
        val limbs = ArrayList<Limb>()
        for (s in listOf("l", "r")) {
            limb(p, report, s, "upper_arm", "upper_arm", "forearm", "forearm", k?.get(SkeletalAxis.ELBOW_BREADTH, s == "l") ?: 1f, k?.get(SkeletalAxis.WRIST_BREADTH, s == "l") ?: 1f, ARM_ROOT, 0f)?.let(limbs::add)
            limb(p, report, s, "thigh", "thigh", "calf", "shin", k?.get(SkeletalAxis.KNEE_BREADTH, s == "l") ?: 1f, k?.get(SkeletalAxis.ANKLE_BREADTH, s == "l") ?: 1f, LEG_ROOT, hips)?.let(limbs::add)
        }
        for (l in limbs) thicken(l, base, disp)
        for (s in listOf("left", "right")) for (name in BodyRig.straps) hold("${name}_$s", if (s == "left") "l" else "r", base, disp)
        val parts = BodyRig.widenings.mapNotNull { w ->
            val f = if (w.site == "hips") hips else factor(report, w.site) - 1f
            if (f == 0f) null else w to f
        }
        if (parts.isEmpty()) return
        fun at(z: Float): Float {
            var f = 0f
            for ((w, x) in parts) f += x * w.share(z)
            return f
        }
        // a bigger chest is taller too: from the lower ribs up everything rises, most at the shoulders, and the neck gives the room
        val rise = ((parts.firstOrNull { it.first.site == "chest" }?.second ?: 0f) * BodyRig.RISE).coerceIn(0f, BodyRig.RISE_MOST)
        fun lift(z: Float): Float {
            val h = (minOf(z, BodyRig.RISE_TOP) - BodyRig.RISE_FROM).coerceAtLeast(0f)
            val q = ((BodyRig.RISE_END - z) / (BodyRig.RISE_END - BodyRig.RISE_TOP)).coerceIn(0f, 1f)
            return rise * h * q * (2f - q)
        }
        for (name in listOf("upper_arm_l", "upper_arm_r", "thigh_l", "thigh_r")) {
            val b = boneIndexByName[name] ?: continue
            val h = asset.bones[b].head
            val f = at(h[2])
            p.offset[b * 3] += f * h[0]
            p.offset[b * 3 + 1] += f * (h[1] - BodyRig.SPINE_Y)
            p.offset[b * 3 + 2] += lift(h[2])
        }
        for (v in trunkShare.indices) {
            if (trunkShare[v] == 0f) continue
            val f = at(base[v * 3 + 2]) * trunkShare[v]
            disp[v * 3 + 2] += lift(base[v * 3 + 2] + disp[v * 3 + 2]) * trunkShare[v]
            if (f == 0f) continue
            disp[v * 3] += f * (base[v * 3] + disp[v * 3])
            disp[v * 3 + 1] += f * (base[v * 3 + 1] + disp[v * 3 + 1] - BodyRig.SPINE_Y)
        }
        // what hangs on a thigh but lies above the hip joint moves like the pelvis under it, not like the joint
        for (name in listOf("thigh_l", "thigh_r")) {
            val b = boneIndexByName[name] ?: continue
            val top = asset.bones[b].head[2]
            for (v in 0 until asset.vertexCount) {
                val z = base[v * 3 + 2]
                if (z <= top) continue
                var share = 0
                for (k in v * 4 until v * 4 + 4) if ((asset.boneIdx[k].toInt() and 0xFF) == b) share += asset.boneW[k].toInt() and 0xFF
                if (share == 0) continue
                val q = ((z - top) / HIP_RISE).coerceIn(0f, 1f)
                val e = q * q * (3f - 2f * q) * share / 255f
                val f = at(z)
                disp[v * 3] += e * (f * (base[v * 3] + disp[v * 3]) - p.offset[b * 3])
                disp[v * 3 + 1] += e * (f * (base[v * 3 + 1] + disp[v * 3 + 1] - BodyRig.SPINE_Y) - p.offset[b * 3 + 1])
            }
        }
    }

    /** A limb that is thicker than its muscle: its joints, and the factor at knots along it (in metres from the first joint). */
    private class Limb(val bones: BooleanArray, val a: FloatArray, val b: FloatArray, val c: FloatArray, val at: FloatArray, val factor: FloatArray, val ball: Float, val trunk: Float, val trunkEnd: Float)

    private fun limb(p: BoneParams, report: List<Solved>, s: String, upperSite: String, upper: String, lowerSite: String, lower: String, joint: Float, end: Float, root: FloatArray, trunk: Float): Limb? {
        val f1 = factor(report, "${upperSite}_$s")
        val f2 = factor(report, "${lowerSite}_$s")
        if (f1 == 1f && f2 == 1f && joint == 1f && end == 1f && trunk == 0f) return null
        val i1 = boneIndexByName["${upper}_$s"] ?: return null
        val i2 = boneIndexByName["${lower}_$s"] ?: return null
        p.frame[i1] = f1
        val a = asset.bones[i1].head
        val b = asset.bones[i2].head
        val c = asset.bones[i2].tail
        val l1 = distance(a, b)
        val l2 = distance(b, c)
        val bones = BooleanArray(boneCount) { asset.bones[it].name.let { n -> n == "${upper}_$s" || n == "${lower}_$s" } }
        return Limb(
            bones, a, b, c,
            // a big muscle is full over its whole belly, not only where the tape runs: above and below that place the factor is a little larger
            floatArrayOf(root[0], root[1], l1 * 0.24f, l1 * 0.45f, l1 * 0.76f, l1, l1 + l2 * 0.12f, l1 + l2 * 0.32f, l1 + l2 * 0.58f, l1 + l2),
            floatArrayOf(
                1f + (f1 - 1f) * root[2], 1f + (f1 - 1f) * root[3], 1f + (f1 - 1f) * root[5], f1, maxOf(1f + (f1 - 1f) * FULL_BELOW, 1f + (joint - 1f) * 0.4f), joint,
                maxOf(1f + (f2 - 1f) * FULL_ABOVE, 1f + (joint - 1f) * 0.6f), f2, maxOf(1f + (f2 - 1f) * 0.95f, 1f + (end - 1f) * 0.45f), end
            ),
            root[4], trunk, l1 * 0.5f
        )
    }

    /**
     * A band or a strap on the thigh goes out with the muscle under it but does not get wider by it: every point keeps its distance from the middle line of
     * the band, along the surface. The tract lies on the vastus wherever that brings it.
     */
    private fun hold(part: String, s: String, base: FloatArray, disp: FloatArray) {
        val p = asset.parts.firstOrNull { it.name == part } ?: return
        val a = asset.bones[boneIndexByName["thigh_$s"] ?: return].head
        val b = asset.bones[boneIndexByName["shin_$s"] ?: return].head
        val l = distance(a, b)
        val range = p.vertexStart until p.vertexStart + p.vertexCount
        val along = FloatArray(p.vertexCount)
        val x0 = FloatArray(STRAP_BINS)
        val y0 = FloatArray(STRAP_BINS)
        val x1 = FloatArray(STRAP_BINS)
        val y1 = FloatArray(STRAP_BINS)
        fun ax(k: Int, t: Float) = a[k] + (b[k] - a[k]) * t
        for (v in range) {
            val t = ((a[2] - base[v * 3 + 2]) / (a[2] - b[2]))
            along[v - p.vertexStart] = t
            val i = (t * STRAP_BINS).toInt()
            if (t < 0f || i >= STRAP_BINS) continue
            x0[i] += base[v * 3] - ax(0, t)
            y0[i] += base[v * 3 + 1] - ax(1, t)
            x1[i] += base[v * 3] + disp[v * 3] - ax(0, t)
            y1[i] += base[v * 3 + 1] + disp[v * 3 + 1] - ax(1, t)
        }
        fun middle(xs: FloatArray, ys: FloatArray, t: Float): Float {
            val q = (t * STRAP_BINS - 0.5f).coerceIn(0f, STRAP_BINS - 1.001f)
            val i = q.toInt()
            val f = q - i
            var x = 0f
            var y = 0f
            for (k in -1..2) {
                val j = (i + k).coerceIn(0, STRAP_BINS - 1)
                val w = when (k) { -1 -> (1f - f) * 0.5f; 0 -> 1f - f * 0.5f; 1 -> 0.5f + f * 0.5f; else -> f * 0.5f }
                val n = sqrt(xs[j] * xs[j] + ys[j] * ys[j])
                if (n > 0f) { x += w * xs[j] / n; y += w * ys[j] / n }
            }
            return atan2(y, x)
        }
        val under = if (part.startsWith("tensor")) thighSurface(s, base, disp, a, b) else null
        val rest = if (under != null) thighSurface(s, base, null, a, b) else null
        // large triangles cut the curve of the muscle: they need more room
        val over = (STRAP_OVER * (STRAP_FINE / p.vertexCount).pow(0.85f)).coerceIn(STRAP_OVER, 0.0075f)
        for (v in range) {
            val t = along[v - p.vertexStart]
            val share = ease((t - 0.06f) / 0.26f) * ease((1f - t) / 0.12f)
            if (share == 0f) continue
            val bx = base[v * 3] - ax(0, t)
            val by = base[v * 3 + 1] - ax(1, t)
            val cx = bx + disp[v * 3]
            val cy = by + disp[v * 3 + 1]
            val r = sqrt(cx * cx + cy * cy)
            if (r < 1e-4f) continue
            val side = turn(atan2(by, bx) - middle(x0, y0, t)) * sqrt(bx * bx + by * by)
            val m = middle(x1, y1, t)
            val now = turn(atan2(cy, cx) - m)
            val angle = m + now + (side * STRAP_GIVE / r - now) * share
            var out = r
            if (under != null && rest != null) {
                val floor = under.at(t, angle)
                val before = rest.at(t, atan2(by, bx))
                if (floor > 0f && before > 0f) out = r + (maxOf(floor + (sqrt(bx * bx + by * by) - before).coerceIn(over, 0.008f), floor + over) - r) * share
            }
            disp[v * 3] += cos(angle) * out - cx
            disp[v * 3 + 1] += sin(angle) * out - cy
        }
    }

    /** How far the outside of the thigh muscles is from the bone line, over the height (0 hip .. 1 knee) and the direction. */
    private class Surface(val r: FloatArray) {
        fun at(t: Float, angle: Float): Float {
            val y = (t * ROWS - 0.5f).coerceIn(0f, ROWS - 1.001f)
            val x = (angle / (2f * PI.toFloat()) + 1f) * COLUMNS
            val i = y.toInt()
            val j = x.toInt()
            var sum = 0f
            var all = 0f
            for (k in 0..1) for (l in 0..1) {
                val q = r[(i + k) * COLUMNS + (j + l) % COLUMNS]
                if (q <= 0f) continue
                val w = (if (k == 0) 1f - (y - i) else y - i) * (if (l == 0) 1f - (x - j) else x - j)
                sum += q * w
                all += w
            }
            return if (all > 0.2f) sum / all else 0f
        }

        companion object {
            const val ROWS = 48
            const val COLUMNS = 96
        }
    }

    private fun thighSurface(s: String, base: FloatArray, disp: FloatArray?, a: FloatArray, b: FloatArray): Surface {
        val r = FloatArray(Surface.ROWS * Surface.COLUMNS)
        val side = if (s == "l") "_left" else "_right"
        for (p in asset.parts) {
            if (p.name != "quadriceps$side" && p.name != "hamstrings$side") continue
            for (v in p.vertexStart until p.vertexStart + p.vertexCount) {
                val t = (a[2] - base[v * 3 + 2]) / (a[2] - b[2])
                val i = (t * Surface.ROWS).toInt()
                if (t < 0f || i >= Surface.ROWS) continue
                val x = base[v * 3] + (disp?.get(v * 3) ?: 0f) - (a[0] + (b[0] - a[0]) * t)
                val y = base[v * 3 + 1] + (disp?.get(v * 3 + 1) ?: 0f) - (a[1] + (b[1] - a[1]) * t)
                val j = ((atan2(y, x) / (2f * PI.toFloat()) + 1f) * Surface.COLUMNS).toInt() % Surface.COLUMNS
                val q = sqrt(x * x + y * y)
                if (q > r[i * Surface.COLUMNS + j]) r[i * Surface.COLUMNS + j] = q
            }
        }
        // cells between the points of a coarse mesh take the value of the points around them
        for (round in 0 until 4) {
            val from = r.copyOf()
            for (i in 0 until Surface.ROWS) for (j in 0 until Surface.COLUMNS) {
                if (from[i * Surface.COLUMNS + j] > 0f) continue
                var most = 0f
                for (k in -1..1) for (l in -1..1) {
                    val row = i + k
                    if (row < 0 || row >= Surface.ROWS) continue
                    most = maxOf(most, from[row * Surface.COLUMNS + (j + l + Surface.COLUMNS) % Surface.COLUMNS])
                }
                r[i * Surface.COLUMNS + j] = most
            }
        }
        // one round of averaging, so that single points do not show on the band
        val out = FloatArray(r.size)
        for (i in 0 until Surface.ROWS) for (j in 0 until Surface.COLUMNS) {
            var sum = 0f
            var n = 0
            var most = 0f
            for (k in -1..1) for (l in -1..1) {
                val q = r[(i + k).coerceIn(0, Surface.ROWS - 1) * Surface.COLUMNS + (j + l + Surface.COLUMNS) % Surface.COLUMNS]
                if (q > 0f) { sum += q; n++; most = maxOf(most, q) }
            }
            out[i * Surface.COLUMNS + j] = if (n > 0) maxOf(0.35f * sum / n + 0.65f * most, r[i * Surface.COLUMNS + j]) else 0f
        }
        return Surface(out)
    }

    private fun turn(angle: Float): Float {
        val full = 2f * PI.toFloat()
        var q = angle
        while (q > PI.toFloat()) q -= full
        while (q < -PI.toFloat()) q += full
        return q
    }

    private fun distance(a: FloatArray, b: FloatArray): Float =
        sqrt((a[0] - b[0]) * (a[0] - b[0]) + (a[1] - b[1]) * (a[1] - b[1]) + (a[2] - b[2]) * (a[2] - b[2]))

    /** Vertices of the muscles that come from the trunk and end on the upper arm. */
    private val trunkMuscle: BooleanArray by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val out = BooleanArray(asset.vertexCount)
        for (part in asset.parts) if (BodyRig.stem(part.name) in BodyRig.trunkToArm) out.fill(true, part.vertexStart, part.vertexStart + part.vertexCount)
        out
    }

    /** Scales everything that hangs on a limb about the limb's axis. */
    private fun thicken(l: Limb, base: FloatArray, disp: FloatArray) {
        val u = FloatArray(3) { l.b[it] - l.a[it] }
        val w = FloatArray(3) { l.c[it] - l.b[it] }
        val lu = distance(l.a, l.b)
        val lw = distance(l.b, l.c)
        for (k in 0 until 3) { u[k] /= lu; w[k] /= lw }
        val d = FloatArray(3)
        val e = FloatArray(3)
        for (v in 0 until asset.vertexCount) {
            var share = 0
            for (k in v * 4 until v * 4 + 4) if (l.bones[asset.boneIdx[k].toInt() and 0xFF]) share += asset.boneW[k].toInt() and 0xFF
            if (share == 0) continue
            var su = 0f
            var sw = 0f
            for (k in 0 until 3) {
                val q = base[v * 3 + k] + disp[v * 3 + k]
                d[k] = q - l.a[k]
                e[k] = q - l.b[k]
                su += (base[v * 3 + k] - l.a[k]) * u[k]
                sw += (base[v * 3 + k] - l.b[k]) * w[k]
            }
            // near the middle joint the two axes are blended, so nothing jumps where one takes over
            val t = ((su - lu + JOINT_BLEND) / (2f * JOINT_BLEND)).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
            val s = su + (lu + sw - su) * t
            var i = 1
            while (i < l.at.size - 1 && s > l.at[i]) i++
            val q = ((s - l.at[i - 1]) / (l.at[i] - l.at[i - 1])).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
            // wider hips run out along the thigh; above the joint its muscles follow the pelvis anyway
            val hips = if (l.trunk == 0f) 0f else l.trunk * (if (su < 0f) 1f - ease(-su / HIP_RISE) else 1f - ease(su / l.trunkEnd))
            val f = (l.factor[i - 1] + (l.factor[i] - l.factor[i - 1]) * q - 1f + hips) * share / 255f
            var du = 0f
            var dw = 0f
            for (k in 0 until 3) { du += d[k] * u[k]; dw += e[k] * w[k] }
            // around the first joint the limb grows in every direction, like the ball it is there; further down only across
            val ball = if (l.ball <= 0f) 0f else 1f - ((su - l.ball * 0.2f) / (l.ball * 0.8f)).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
            val along = du * ball
            var near = 1f
            if (trunkMuscle[v]) {
                var o = 0f
                for (k in 0 until 3) { val g = (d[k] - du * u[k]) * (1f - t) + (e[k] - dw * w[k]) * t; o += g * g }
                near = TRUNK_REACH / sqrt(o + TRUNK_REACH * TRUNK_REACH)
            }
            for (k in 0 until 3) disp[v * 3 + k] += f * near * ((d[k] - du * u[k] + along * u[k]) * (1f - t) + (e[k] - dw * w[k]) * t)
        }
    }


    /** How far (metres) the shoulders moved out with a wider trunk. */
    private fun shoulderShift(p: BoneParams): Float = boneIndexByName["upper_arm_l"]?.let { p.offset[it * 3] } ?: 0f

    /** Arms and legs open a little as they grow; elbows and feet turn back so that the hands stay down and the soles flat. */
    private fun openStance(p: BoneParams, weights: FloatArray, shift: Float) {
        val mt = tables ?: return
        fun most(stems: Set<String>): Float {
            var m = 0f
            for (c in weights.indices) if (mt.channelStem[c] in stems) m = maxOf(m, weights[c])
            return m
        }
        fun thicker(vararg names: String): Float = names.maxOf { n -> boneIndexByName[n]?.let { p.frame[it] } ?: 1f } - 1f
        val leg = most(BodyRig.legStance).coerceIn(0f, 1f) * BodyRig.STANCE_LEG + thicker("thigh_l", "thigh_r").coerceAtLeast(0f) * BodyRig.STANCE_LEG_FRAME
        val arm = most(BodyRig.armStance).coerceIn(0f, 1f) * BodyRig.STANCE_ARM + thicker("upper_arm_l", "upper_arm_r").coerceAtLeast(0f) * BodyRig.STANCE_ARM_FRAME
        val hang = (arm - shift * BodyRig.STANCE_ARM_SHIFT).coerceAtLeast(minOf(arm, BodyRig.STANCE_ARM_LEAST))
        for ((s, sign) in listOf("l" to 1f, "r" to -1f)) {
            fun turn(bone: String, degrees: Float) {
                boneIndexByName[bone]?.let { p.turn[it] += degrees * sign }
            }
            turn("thigh_$s", -leg)
            turn("foot_$s", leg)
            turn("upper_arm_$s", -hang)
            turn("forearm_$s", hang * 0.45f)
        }
    }

    private fun skinMatrices(params: BoneParams, pose: BodyPose?): FloatArray {
        val posed = FloatArray(boneCount * 16)
        val skin = FloatArray(boneCount * 16)
        val local = FloatArray(16)
        val scaledInv = FloatArray(16)
        val rotTmp = FloatArray(16)
        val rotOut = FloatArray(16)
        for (b in order) {
            val parent = asset.bones[b].parent
            restLocal[b].copyInto(local)
            if (params.turn[b] != 0f || params.bend[b] != 0f || params.twist[b] != 0f) {
                turnedBy(asset.bones[b].rest, params.bend[b], params.turn[b], params.twist[b], rotTmp)
                mulInto(local, 0, rotTmp, 0, rotOut, 0)
                rotOut.copyInto(local)
            }
            val rot = pose?.rotations?.get(asset.bones[b].name)
            if (rot != null) {
                rotationMatrix(rot[0], rot[1], rot[2], rotTmp)
                mulInto(local, 0, rotTmp, 0, rotOut, 0)
                rotOut.copyInto(local)
            }
            if (parent >= 0) {
                local[12] *= params.girthX[parent]
                local[13] *= params.length[parent]
                local[14] *= params.girthZ[parent]
                mulInto(posed, parent * 16, local, 0, posed, b * 16)
            } else {
                local.copyInto(posed, b * 16)
            }
            posed[b * 16 + 12] += params.offset[b * 3]
            posed[b * 16 + 13] += params.offset[b * 3 + 1]
            posed[b * 16 + 14] += params.offset[b * 3 + 2]

            val s0 = params.girthX[b]
            val s1 = params.length[b]
            val s2 = params.girthZ[b]
            val inv = invRest[b]
            for (c in 0 until 4) {
                scaledInv[c * 4] = inv[c * 4] * s0
                scaledInv[c * 4 + 1] = inv[c * 4 + 1] * s1
                scaledInv[c * 4 + 2] = inv[c * 4 + 2] * s2
                scaledInv[c * 4 + 3] = inv[c * 4 + 3]
            }
            mulInto(posed, b * 16, scaledInv, 0, skin, b * 16)
        }
        return skin
    }

    private val weldGroup: IntArray by lazy(LazyThreadSafetyMode.PUBLICATION) { weldGroups(asset) }

    internal companion object {
        private const val BINS = 72

        /** the slice planes the tape length is averaged over, in units of the slice half thickness */
        val PLANE_OFFSETS = floatArrayOf(-0.6f, -0.3f, 0f, 0.3f, 0.6f)
        /** a muscleGrowth amount of 1 + this is the elite morph (weight 1) */
        const val ELITE_EXTRA = 0.5f

        /** metres: how near the middle the contact of the two sides is looked at, the gap it leaves and how softly it sets in */
        private const val CONTACT_ZONE = 0.08f
        private const val CONTACT_GAP = 0.0015f
        private const val CONTACT_SOFT = 0.005f

        /** metres: the heights at which the arms are felt for, how far the lats may reach under them and how softly they are held */
        private const val ARM_FROM = 0.7f
        private const val ARM_BIN = 0.01f
        private const val ARM_BINS = 110
        private const val ARM_TUCK = 0.025f
        private const val ARM_SOFT = 0.045f

        /** metres: the heights between which the hip bones widen from the sockets to the crests; the height of the waist, how far below the middle of the teres major a lat is widest, how far it stands off the flank there, and how much thicker held width makes it at most */
        private const val CREST_FROM = 0.885f
        private const val CREST_FULL = 0.985f
        private const val LAT_WAIST = 1.05f
        private const val LAT_PIT = 0.045f
        private const val LAT_EDGE = 0.004f
        private const val LAT_THICKER = 0.02f
        private const val LAT_BACK = 0.07f
        private const val LAT_ROUND = 5f

        /** metres the ankles and the knees keep from each other */
        private const val LEG_GAP = 0.105f

        /** Where along a limb its extra thickness sets in (metres from its first joint: start, nearly full), its share there, the size of the ball around the joint and the share in the upper belly. */
        private val ARM_ROOT = floatArrayOf(-0.05f, 0.03f, 1.05f, 1.2f, 0.14f, FULL_ABOVE)
        private val LEG_ROOT = floatArrayOf(-0.10f, 0.05f, 0.3f, 1.8f, 0f, 1.6f)
        private const val FULL_ABOVE = 1.2f
        private const val FULL_BELOW = 1.04f

        /** metres from a limb's axis up to which a muscle of the trunk that ends on the limb takes part in its thickness */
        private const val TRUNK_REACH = 0.045f
        private const val JOINT_BLEND = 0.03f

        /** metres above the hip joint over which the muscles go over from the thigh to the pelvis */
        private const val HIP_RISE = 0.07f

        private const val STRAP_BINS = 28
        private const val STRAP_GIVE = 1.12f
        private const val STRAP_OVER = 0.0022f
        private const val STRAP_FINE = 6500f

        private fun ease(t: Float): Float = t.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
        /** accepted error of a solved circumference ratio */
        const val TOL = 2e-4f

        private val BIN_X = FloatArray(BINS) { kotlin.math.cos(2f * PI.toFloat() * it / BINS) }
        private val BIN_Y = FloatArray(BINS) { kotlin.math.sin(2f * PI.toFloat() * it / BINS) }

        /** Turns (degrees) about the body's x, then y, then z axis, written in the axes of a bone with rest matrix [rest]. */
        fun turnedBy(rest: FloatArray, ax: Float, ay: Float, az: Float, out: FloatArray) {
            val rad = PI.toFloat() / 180f
            val cx = kotlin.math.cos(ax * rad); val sx = kotlin.math.sin(ax * rad)
            val cy = kotlin.math.cos(ay * rad); val sy = kotlin.math.sin(ay * rad)
            val cz = kotlin.math.cos(az * rad); val sz = kotlin.math.sin(az * rad)
            out.fill(0f)
            out[15] = 1f
            for (col in 0 until 3) {
                val x0 = rest[col * 4]
                val y0 = rest[col * 4 + 1] * cx - rest[col * 4 + 2] * sx
                val z0 = rest[col * 4 + 1] * sx + rest[col * 4 + 2] * cx
                val x1 = cy * x0 + sy * z0
                val z1 = -sy * x0 + cy * z0
                val x2 = cz * x1 - sz * y0
                val y2 = sz * x1 + cz * y0
                for (row in 0 until 3) out[col * 4 + row] = rest[row * 4] * x2 + rest[row * 4 + 1] * y2 + rest[row * 4 + 2] * z1
            }
        }

        /** Vertices at the same rest position (UV seam duplicates and the two sides of a region cut) share one normal, so neither shows a lighting seam. */
        fun weldGroups(asset: BodyAsset): IntArray {
            val pos = asset.positions
            val ids = HashMap<Long, Int>()
            return IntArray(asset.vertexCount) { v ->
                fun q(c: Int) = (round(pos[v * 3 + c] * 1e5f).toInt() + (1 shl 20)).toLong() and 0x1FFFFF
                val key = (q(0) shl 42) or (q(1) shl 21) or q(2)
                ids.getOrPut(key) { ids.size }
            }
        }

        fun smoothNormals(asset: BodyAsset, p: FloatArray, groups: IntArray): FloatArray {
            val idx = asset.indices
            val acc = FloatArray(groups.maxOrNull()?.plus(1)?.times(3) ?: 0)
            var t = 0
            while (t < idx.size) {
                val a = idx[t] * 3
                val b = idx[t + 1] * 3
                val c = idx[t + 2] * 3
                val e1x = p[b] - p[a]
                val e1y = p[b + 1] - p[a + 1]
                val e1z = p[b + 2] - p[a + 2]
                val e2x = p[c] - p[a]
                val e2y = p[c + 1] - p[a + 1]
                val e2z = p[c + 2] - p[a + 2]
                val nx = e1y * e2z - e1z * e2y
                val ny = e1z * e2x - e1x * e2z
                val nz = e1x * e2y - e1y * e2x
                for (k in 0 until 3) {
                    val gi = groups[idx[t + k]] * 3
                    acc[gi] += nx
                    acc[gi + 1] += ny
                    acc[gi + 2] += nz
                }
                t += 3
            }
            val nrm = FloatArray(p.size)
            for (v in 0 until p.size / 3) {
                val gi = groups[v] * 3
                val len = sqrt(acc[gi] * acc[gi] + acc[gi + 1] * acc[gi + 1] + acc[gi + 2] * acc[gi + 2])
                if (len > 1e-12f) {
                    nrm[v * 3] = acc[gi] / len
                    nrm[v * 3 + 1] = acc[gi + 1] / len
                    nrm[v * 3 + 2] = acc[gi + 2] / len
                }
            }
            return nrm
        }

        /** Rotation about x, then y, then z (degrees) as a column-major 4x4 matrix. */
        fun rotationMatrix(rx: Float, ry: Float, rz: Float, out: FloatArray) {
            val a = rx * (PI.toFloat() / 180f)
            val b = ry * (PI.toFloat() / 180f)
            val c = rz * (PI.toFloat() / 180f)
            val sa = kotlin.math.sin(a); val ca = kotlin.math.cos(a)
            val sb = kotlin.math.sin(b); val cb = kotlin.math.cos(b)
            val sc = kotlin.math.sin(c); val cc = kotlin.math.cos(c)
            out.fill(0f)
            out[0] = cb * cc; out[1] = ca * sc + sa * sb * cc; out[2] = sa * sc - ca * sb * cc
            out[4] = -cb * sc; out[5] = ca * cc - sa * sb * sc; out[6] = sa * cc + ca * sb * sc
            out[8] = sb; out[9] = -sa * cb; out[10] = ca * cb
            out[15] = 1f
        }

        fun cross(a: FloatArray, b: FloatArray, out: FloatArray) {
            out[0] = a[1] * b[2] - a[2] * b[1]
            out[1] = a[2] * b[0] - a[0] * b[2]
            out[2] = a[0] * b[1] - a[1] * b[0]
        }

        fun normalize(a: FloatArray) {
            val l = sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2]).coerceAtLeast(1e-9f)
            for (i in 0 until 3) a[i] /= l
        }

        /** out = a * b for column-major 4x4 matrices stored at the given offsets (out may not alias a or b). */
        fun mulInto(a: FloatArray, ao: Int, b: FloatArray, bo: Int, out: FloatArray, oo: Int) {
            for (c in 0 until 4) {
                for (r in 0 until 4) {
                    var s = 0f
                    for (k in 0 until 4) s += a[ao + k * 4 + r] * b[bo + c * 4 + k]
                    out[oo + c * 4 + r] = s
                }
            }
        }

        fun mul(a: FloatArray, b: FloatArray): FloatArray = FloatArray(16).also { mulInto(a, 0, b, 0, it, 0) }

        /** Inverse of a rotation + translation matrix. */
        fun rigidInverse(m: FloatArray): FloatArray {
            val o = FloatArray(16)
            for (r in 0 until 3) for (c in 0 until 3) o[c * 4 + r] = m[r * 4 + c]
            for (r in 0 until 3) {
                o[12 + r] = -(o[r] * m[12] + o[4 + r] * m[13] + o[8 + r] * m[14])
            }
            o[15] = 1f
            return o
        }
    }
}
