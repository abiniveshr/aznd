package com.ashrdev.aznd.ui.body3d

import com.ashrdev.aznd.domain.body.MeasurementSite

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
) {
    /** For a body larger than anybody is: the same one as large as people are, and what made this one of it. */
    internal var grown: Grown? = null
        private set

    internal constructor(asset: BodyAsset, positions: FloatArray, normals: FloatArray, bbox: FloatArray, tendon: FloatArray?, grown: Grown?) : this(asset, positions, normals, bbox, tendon) {
        this.grown = grown
    }

    internal class Grown(val growth: BodyGrowth, val sound: FloatArray, val warp: BodyGrowth.Warp, val arm: FloatArray, val leg: FloatArray)
}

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
    val largest = mapOf("upper_arm" to 3.6f, "forearm" to 2.8f, "thigh" to 2.35f, "calf" to 1.95f, "chest" to 1.9f, "waist" to 2f, "hips" to 1.42f, "neck" to 1.85f)

    /** The same for what is not fat, where that is more: hardly any of a very large arm is. */
    val largestLean = mapOf("upper_arm" to 4.3f, "forearm" to 3.05f)
    const val SMALLEST_FRAME = 0.72f

    /** The smallest ratio of each tape that starved muscle and a small frame reach together. */
    val smallest = mapOf("upper_arm" to 0.72f, "forearm" to 0.75f, "thigh" to 0.725f, "calf" to 0.73f, "chest" to 0.795f, "waist" to 0.725f, "hips" to 0.805f, "neck" to 0.895f)

    /** The tapes next to each that can hold it: their muscles or their share of the frame reach into it. */
    val beside = mapOf(
        "upper_arm" to setOf("chest", "forearm"), "forearm" to setOf("upper_arm"), "thigh" to setOf("hips", "calf"), "calf" to setOf("thigh"),
        "chest" to setOf("upper_arm", "waist", "neck"), "waist" to setOf("chest", "hips", "upper_arm", "thigh"), "hips" to setOf("thigh", "waist"), "neck" to setOf("chest")
    )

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

    /** How far below the joint an arm and a thigh need the room for the fat, metres. */
    const val ROOM_ARM = 0.30f
    const val ROOM_LEG = 0.40f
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

    /** The deltoid has no tape of its own either: it grows with the arm of its side and the chest. */
    const val DELTOID_SHARE = 1.20f
    const val ARM_NATURAL = 1.926f
    const val ARM_PAST = 0.7f

    /** The chest muscles stand out most where a tape goes round them, and the slice of the ribs they are measured at says less than that. */
    fun chest(ratio: Float, sex: Float): Float = ratio * (1f - (0.024f - 0.014f * sex) * ((ratio - 1f) / 0.2f).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) })

    /** How much larger the shoulders usually are for a larger chest, what a tape round them that says something else makes of the deltoid, and at most. */
    const val SHOULDERS_BY_CHEST = 0.94f
    const val DELTOID_BY_TAPE = 21f
    const val DELTOID_TAPE_MOST = 0.35f
    const val DELTOID_LEAST = -0.85f
    const val DELTOID_MOST = 1.05f

    /** Muscles of the trunk that reach the arm: their ends go with it, their bellies stay with the trunk. */
    val trunkToArm = setOf("latissimus_dorsi", "teres_major", "pectoralis_major", "pectoralis_minor", "serratus_anterior", "rhomboids", "trapezius")

    /** What a lat meets when it spreads, and the muscles that are held there. */
    /** Straps on the thigh that keep their width. */
    val straps = listOf("tensor_fasciae_latae", "sartorius")

    /** Where a limb is joined: these breadths belong to the limb a tape goes round. */
    val joints = setOf(SkeletalAxis.ELBOW_BREADTH, SkeletalAxis.WRIST_BREADTH, SkeletalAxis.KNEE_BREADTH, SkeletalAxis.ANKLE_BREADTH)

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
        for (n in 1..12) add(FrameRule("spine_T$n", true) { Frame(girthX = it.preset.thoraxGirth) })
        // the atlas is as broad as the skull asks for, the rest goes over to the thorax
        for (n in 1..7) add(FrameRule("spine_C$n", true) { Frame(girthX = 1f + (it.preset.cervicalGirth - 1f) * minOf(1f, (n - 1) / 3f)) })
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
        add(Site("chest", null, listOf("pectoralis_major", "pectoralis_minor", "serratus_anterior", "latissimus_dorsi", "teres_major", "rhomboids", "trapezius_middle", "trapezius_lower"), Slice("spine_T8", 0.53f, 0.02f, true), trunk = true, natural = 1f, flesh = 0.65f) { it.preset.chestGirth * BodyRig.chest(it.shape.chestGirth, it.shape.sex) })
        add(Site("waist", null, listOf("quadratus_lumborum", "transversus_abdominis"), Slice("spine_L3", 0.5f, 0.02f, true), trunk = true) { it.preset.waistGirth * it.shape.waistGirth })
        add(Site("hips", null, listOf("gluteus_maximus", "gluteus_medius_minimus", "tensor_fasciae_latae", "deep_hip_rotators", "iliopsoas"), Slice("pelvis", 0.02f, 0.02f, true), trunk = true, flesh = 0.5f) { it.preset.hipGirth * it.shape.hipGirth })
        add(Site("neck", null, listOf("sternocleidomastoid", "splenius", "scalenes", "deep_neck", "levator_scapulae", "trapezius_upper"), Slice("spine_C4", 0.5f, 0.012f, true), trunk = true, natural = 1f, flesh = 0.5f) { it.preset.neckGirth * it.shape.neckGirth })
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

/**
 * What a [BodyShape] comes to once everything in it has been brought together. [tapes] is the size every tape really has, by site name and in the unit of the
 * girths of [BodyShape]; it differs from what was asked for where something else does not leave room. [amounts] is the size of every muscle in the unit of
 * [BodyShape.muscleGrowth], by name with side, and [most] the largest it can have. [skeleton] is the frame with the joints that follow the limbs.
 */
class BodyState(val tapes: Map<String, Float>, val amounts: Map<String, Float>, val most: Map<String, Float>, val skeleton: SkeletonShape)

/**
 * Applies a [BodyShape] to a [BodyAsset] by blending precomputed morphs and skinning, in two separate steps.
 *
 * The frame (the sex preset's skeleton proportions: widths, lengths, rib-cage size) is a bone transform: every
 * bone can be stretched along its own axis and across it, its head can be moved, and children follow their parent's
 * stretched frame. Bone meshes only ever change through it.
 *
 * Muscle growth is morph blending (chunk MRP1, see [BodyMorphSet]) in the rest pose, before skinning: rest' = rest + sum of each muscle's hypertrophy (piecewise
 * linear in its weight, through the in-between when there is one) or atrophy (negative weight) morph + the group correctives (weight = min of their drivers'
 * weights). A muscle with a size of its own in [BodyShape.muscleGrowth] has the weight of that size. All the others of a measurement site share one weight, which
 * is SOLVED, not calibrated: the length of a taut tape around the exact mesh cross-section of the site's slice, with everything it runs around, is brought to the
 * target ratio by a monotone one-dimensional solve. What muscle alone cannot reach is taken over by the frame (see [BodyRig.widenings]). A site in
 * [BodyShape.free] has no target: its tape is whatever its muscles make it. Muscles no site drives (deltoid, rotator cuff, ...) grow only
 * through [BodyShape.muscleGrowth]. An asset without MRP1 has no growth beyond the muscularity blend.
 * One call at a time: what was worked out last is kept for the next.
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
    private val solveCache = HashMap<String, Float>()
    private val restCache = HashMap<String, Float>()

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
        /** the parts of all morphs that reach the slice, whichever site moves them */
        val entries: List<Entry>,
        val correctives: List<Pair<BodyCorrective, Entry>>,
        /** the channels the site drives, and all that reach its slice */
        val channels: IntArray,
        val reaching: IntArray
    )

    private class MorphTables(
        sites: () -> List<SiteTables>,
        /** per channel: its measurement site (-1 when no site drives it), muscle stem and side suffix */
        val channelSite: IntArray,
        val channelStem: Array<String>,
        val channelSide: Array<String>,
        /** per channel: the weight at which its morph reaches the elite shape */
        val channelElite: FloatArray,
        val insertionT: FloatArray?
    ) {
        /** Only solving needs the slices, a model that is given its solution does without. */
        val sites: List<SiteTables> by lazy(LazyThreadSafetyMode.PUBLICATION) { sites() }
    }

    /** Per-call description of the shape's per-muscle settings; [size] is the weight of a muscle that has one of its own and NaN for all others. */
    private class ChannelShape(val size: FloatArray, val profile: Array<BellyProfile?>, val abs: AbShape, val forms: MuscleFormShape, val key: String)

    /** A shape worked out: the weight of every channel, how much wider the frame is at every site, and what the tapes come to. It holds for every level of detail but for [disp]. */
    internal class Solution(val weights: FloatArray, val frame: Map<String, Float>, val tapes: FloatArray, val skeleton: SkeletonShape, val disp: FloatArray)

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
        val slim = BodyStature.neck(k.stature)
        // the neck passes from the thorax to the skull
        for (n in 1..7) size("spine_C$n", k[SkeletalAxis.CERVICAL_LENGTH], slim * between(1f + (head - 1f) * 0.6f, 1f + (upper - 1f) * 0.35f, (n - 2) / 5f), slim * between(1f + (head - 1f) * 0.6f, 1f + (deep - 1f) * 0.25f, (n - 2) / 5f))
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
     * the socket, and the muscles that hang on the thigh but start on the pelvis follow the pelvis up there. A wide [outlet] opens the pubic arch: the seat
     * bones move apart below the joints, with all that starts on them. All tissue at a place moves alike, so nothing comes off its bone.
     */
    private fun warpPelvis(k: ResolvedSkeleton, outlet: Float, base: FloatArray, disp: FloatArray) {
        val sockets = k[SkeletalAxis.BIACETABULAR_BREADTH]
        val spread = k[SkeletalAxis.BIILIAC_BREADTH] / sockets - 1f
        val tall = k[SkeletalAxis.PELVIS_HEIGHT] - 1f
        val deep = k[SkeletalAxis.PELVIS_DEPTH] - 1f
        val offL = k[SkeletalAxis.FEMORAL_OFFSET, true] * 0.001f
        val offR = -k[SkeletalAxis.FEMORAL_OFFSET, false] * 0.001f
        if (abs(spread) + abs(tall) + abs(deep) + abs(sockets - 1f) + abs(offL) + abs(offR) + outlet < 1e-5f) return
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
            if (outlet != 0f && z < OUTLET_FROM && !thighBone[v]) {
                dx += x * outlet * ease((OUTLET_FROM - z) / (OUTLET_FROM - OUTLET_FULL)) * (1f - ease((abs(x) - OUTLET_REACH) / OUTLET_FADE)) *
                    (1f - ease((OUTLET_FULL - OUTLET_FADE - z) / OUTLET_RUN)) * (hip + tl + tr) / 255f
            }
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

    /** The vertices of the thigh bones, which stay in their sockets whatever the pelvis does beside them. */
    private val thighBone: BooleanArray by lazy(LazyThreadSafetyMode.PUBLICATION) {
        BooleanArray(asset.vertexCount).also { out -> for (p in asset.parts) if (p.name.startsWith("femur")) out.fill(true, p.vertexStart, p.vertexStart + p.vertexCount) }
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
        val nch = set.channels.size
        val channelStem = Array(nch) { BodyRig.stem(set.channels[it].name) }
        val channelSide = Array(nch) { sideOf(set.channels[it].name) }
        val channelSite = IntArray(nch) { c ->
            siteDefs.indexOfFirst { it.drives(set.channels[c].name) }
        }
        return MorphTables({ buildSites(set, channelSite) }, channelSite, channelStem, channelSide, FloatArray(nch) { set.limitOf(set.channels[it].name).elite }, asset.extra?.insertionT)
    }

    private fun buildSites(set: BodyMorphSet, channelSite: IntArray): List<SiteTables> {
        val nch = set.channels.size
        val pos = asset.positions
        val localOf = IntArray(asset.vertexCount) { -1 }
        val idx = asset.indices
        val sites = ArrayList<SiteTables>()
        for ((si, def) in siteDefs.withIndex()) {
            val b = boneIndexByName[def.slice.bone]
            val bone = b?.let { asset.bones[it] }
            val chans = (0 until nch).filter { channelSite[it] == si }.toIntArray()
            if (bone == null) {
                sites.add(SiteTables(def, IntArray(0), IntArray(0), IntArray(0), FloatArray(3), FloatArray(3), FloatArray(3), FloatArray(3), emptyList(), emptyList(), chans, IntArray(0)))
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
            fun entry(c: Int, kind: Int, m: BodyMorph): Entry? {
                val keep = (0 until m.count).filter { localOf[m.vertex[it]] >= 0 }
                if (keep.isEmpty()) return null
                val d = FloatArray(keep.size * 3)
                keep.forEachIndexed { j, i -> for (k in 0 until 3) d[j * 3 + k] = m.delta[i * 3 + k] }
                return Entry(c, kind, IntArray(keep.size) { localOf[m.vertex[keep[it]]] }, IntArray(keep.size) { m.vertex[keep[it]] }, d)
            }
            val entries = ArrayList<Entry>()
            for (ch in set.channels) for ((kind, m) in listOf(0 to ch.hyper, 1 to ch.mid, 2 to ch.atrophy)) if (m != null) entry(ch.index, kind, m)?.let(entries::add)
            val correctives = set.correctives.mapNotNull { cr -> entry(-1, 0, cr.morph)?.let { cr to it } }
            for (v in verts) localOf[v] = -1
            sites.add(SiteTables(def, verts.toIntArray(), trisLocal, trisGlobal, centre, ux, uy, axis, entries, correctives, chans, entries.map { it.channel }.distinct().toIntArray()))
        }
        return sites
    }

    /**
     * The shape's per-muscle settings per channel. A size a of [BodyShape.muscleGrowth] is the weight
     * (a - 1) / [ELITE_EXTRA] times the muscle's elite weight for a >= 1 (1.5 = its elite shape), and (a - 1) * 2 of the way down to its starved shape below (0.5).
     * Both count from the weight the muscle has in the average body of the shape's sex, see [restingWeights].
     * [BodyShape.bellies] is not baked into the morphs (no per-region sub-morphs): a non-default profile scales the morph delta of its muscle by
     * profile.factor(INS1 t) per vertex, a small extra modulation along origin to insertion that is 1 for the default profile.
     */
    private fun channelShape(mt: MorphTables, set: BodyMorphSet, shape: BodyShape): ChannelShape {
        val nch = set.channels.size
        val size = FloatArray(nch) { Float.NaN }
        val profile = arrayOfNulls<BellyProfile>(nch)
        val key = StringBuilder()
        val rest = if (shape.muscleGrowth.isEmpty()) null else restingWeights(mt, set, shape.sex)
        if (shape.muscleGrowth.isNotEmpty() || shape.bellies.isNotEmpty()) {
            for (c in 0 until nch) {
                val stem = mt.channelStem[c]
                val side = mt.channelSide[c]
                val amount = shape.muscleGrowth[stem + side] ?: shape.muscleGrowth[stem]
                if (amount != null && !amount.isNaN()) {
                    val from = rest?.get(c) ?: 0f
                    size[c] = if (amount >= 1f) (from + (amount - 1f) / ELITE_EXTRA * mt.channelElite[c]).coerceAtMost(set.mostOf(set.channels[c].name))
                    else from + ((amount - 1f) * 2f).coerceAtLeast(-1f) * (floorOf(set, c) + from)
                }
                val p = shape.bellies[stem + side] ?: shape.bellies[stem]
                if (p != null && !p.isDefault && mt.insertionT != null) {
                    profile[c] = p
                    key.append(c).append('p').append(p).append(';')
                }
            }
        }
        return ChannelShape(size, profile, shape.abs, BodyPresets.forms(shape), key.toString())
    }

    /** The size a channel of weight [w] has when [rest] is its weight at rest, the other way round from [channelShape]. */
    private fun amountOf(mt: MorphTables, set: BodyMorphSet, c: Int, w: Float, rest: Float): Float =
        if (w >= rest) 1f + (minOf(w, set.mostOf(set.channels[c].name)) - rest) / mt.channelElite[c] * ELITE_EXTRA
        else 1f + maxOf((w - rest) / (floorOf(set, c) + rest).coerceAtLeast(1e-3f), -1f) * 0.5f

    private val restingWeights = HashMap<Float, FloatArray>()

    /** The weight of every channel in the average body of [sex], the size the muscles are told against. */
    private fun restingWeights(mt: MorphTables, set: BodyMorphSet, sex: Float): FloatArray = restingWeights.getOrPut(sex) {
        if (sex <= 0f) FloatArray(set.channels.size) { if (mt.channelSite[it] >= 0) 0f else BodyPresets.untaped(mt.channelStem[it], 0f) }
        else BodyProportions.follow(BodyShape(sex = sex, free = mt.sites.map { it.def.name }.toSet())).let { solve(it, baseWithDelta(it), tapesOnly = true)!!.weights }
    }

    private fun floorOf(set: BodyMorphSet, c: Int): Float = set.limitOf(set.channels[c].name).let { if (set.channels[c].atrophy != null) it.least else it.floor }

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

    /** How much of a group corrective weights [w] call for: as much as the least of its drivers. */
    private fun driven(cr: BodyCorrective, w: FloatArray): Float {
        if (cr.driverChannels.isEmpty()) return 0f
        var c = 1f
        for (d in cr.driverChannels) {
            var best = 0f
            for (i in d) best = maxOf(best, w[i].coerceIn(0f, 1f))
            c = minOf(c, best)
            if (c <= 0f) break
        }
        return c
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
            val c = driven(cr, w)
            if (c > 0f) addMorph(cr.morph, c, null, null, out)
        }
        if (!cs.forms.isNeutral) former?.add(cs.forms, w, { floorOf(set, it) }, out)
        addAbs(set, w, cs, out)
    }

    private val former: BodyFormer? by lazy(LazyThreadSafetyMode.PUBLICATION) { morphSet?.let { BodyFormer(asset, it) } }

    /** The blocks of the abs, raised by the growth of each side's rectus. */
    private fun addAbs(set: BodyMorphSet, w: FloatArray, cs: ChannelShape, out: FloatArray) {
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
        // the perimeter of a convex outline is the integral over all directions of how far it reaches in that direction
        val planes = PLANE_OFFSETS.size
        val reach = FloatArray(BINS * planes) { -Float.MAX_VALUE }
        // the least reach of each plane: a point nearer to the middle than that cannot change anything
        val least = FloatArray(planes) { -Float.MAX_VALUE }
        val since = IntArray(planes)
        val band = t.def.slice.band
        val ax = t.axis[0]
        val ay = t.axis[1]
        val az = t.axis[2]
        val h = FloatArray(3)
        val px = FloatArray(3)
        val py = FloatArray(3)
        val pz = FloatArray(3)
        for (k in 0 until tris.size / 3) {
            for (j in 0 until 3) {
                val v = tris[k * 3 + j] * 3
                px[j] = base[v] + d[v] - t.centre[0]
                py[j] = base[v + 1] + d[v + 1] - t.centre[1]
                pz[j] = base[v + 2] + d[v + 2] - t.centre[2]
                h[j] = px[j] * ax + py[j] * ay + pz[j] * az
            }
            val low = minOf(h[0], h[1], h[2])
            val high = maxOf(h[0], h[1], h[2])
            for (plane in 0 until planes) {
                val offset = band * PLANE_OFFSETS[plane]
                if (low - offset >= 0f || high - offset < 0f) continue
                for (i in 0 until 3) {
                    val j = if (i == 2) 0 else i + 1
                    val hi = h[i] - offset
                    val hj = h[j] - offset
                    if ((hi < 0f) == (hj < 0f)) continue
                    val u = hi / (hi - hj)
                    val x = px[i] + (px[j] - px[i]) * u
                    val y = py[i] + (py[j] - py[i]) * u
                    val z = pz[i] + (pz[j] - pz[i]) * u
                    val a = x * t.ux[0] + y * t.ux[1] + z * t.ux[2]
                    val c = x * t.uy[0] + y * t.uy[1] + z * t.uy[2]
                    if (least[plane] > 0f && a * a + c * c < least[plane] * least[plane] * 0.9999f) continue
                    val from = plane * BINS
                    for (b in 0 until BINS) {
                        val r = a * BIN_X[b] + c * BIN_Y[b]
                        if (r > reach[from + b]) reach[from + b] = r
                    }
                    if (++since[plane] == 24) {
                        since[plane] = 0
                        var m = Float.MAX_VALUE
                        for (b in from until from + BINS) if (reach[b] < m) m = reach[b]
                        least[plane] = m
                    }
                }
            }
        }
        var total = 0f
        for (plane in 0 until planes) {
            var sum = 0f
            for (b in plane * BINS until (plane + 1) * BINS) if (reach[b] > -Float.MAX_VALUE) sum += reach[b]
            total += sum * (2f * PI.toFloat() / BINS)
        }
        return total / planes
    }

    /** Displacement of the local vertices of a site for channel weights [w] (without forms and the relief of the abs). */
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
        for ((cr, e) in t.correctives) {
            val c = driven(cr, w)
            if (c > 0f) for (i in e.local.indices) for (k in 0 until 3) out[e.local[i] * 3 + k] += c * e.delta[i * 3 + k]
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
     * The common weight of a site's [moving] muscles that brings the tape around the slice to [target] times its rest value, with every other muscle as [w] says:
     * a one-dimensional monotone solve on the exact cross-section of the mesh (from the starved to the largest shape, secant steps guarded by bisection).
     * The nearest end when the target is out of reach.
     */
    private fun solveSite(set: BodyMorphSet, mt: MorphTables, sw: SiteWork, cs: ChannelShape, target: Float, moving: List<Int>, w: FloatArray): Float {
        val t = sw.t
        if (moving.isEmpty() || sw.rest <= 0f) return 0f
        fun ratio(x: Float): Float {
            for (c in moving) w[c] = x
            siteDisp(set, mt, t, w, cs, sw.disp)
            return tape(t, t.trisLocal, sw.base, sw.disp) / sw.rest
        }
        var a = set.minWeight
        var b = t.def.natural
        var fa = ratio(a)
        var fb = ratio(b)
        if (target <= fa) return a
        if (target >= fb) return b
        var x = ((target - 1f) / 0.3f).coerceIn(a + 0.01f, b - 0.01f)
        for (it in 0 until 48) {
            val fx = ratio(x)
            if (abs(fx - target) < TOL * 0.5f) break
            if (fx < target) { a = x; fa = fx } else { b = x; fb = fx }
            var next = a + (target - fa) * (b - a) / (fb - fa)
            if (it % 4 == 3 || next <= a + 1e-6f || next >= b - 1e-6f) next = 0.5f * (a + b)
            if (b - a < 1e-5f) {
                x = if (abs(fa - target) < abs(fb - target)) a else b
                break
            }
            x = next
        }
        return x
    }

    /** The girth the sex preset gives a site: the size of a tape nobody set. */
    private fun presetOf(def: BodyRig.Site, sex: Float): Float =
        def.ratio(BodyRig.Ctx(BodyShape(sex = sex), BodyPresets.blend(sex), def.left ?: true)).coerceAtLeast(0.05f)

    private fun targetOf(def: BodyRig.Site, shape: BodyShape): Float =
        def.ratio(BodyRig.Ctx(shape, BodyPresets.blend(shape.sex), def.left ?: true)).coerceIn(0.05f, (BodyRig.largestLean[siteOf(def)] ?: BodyRig.largest[siteOf(def)])?.times(maxOf(1f, presetOf(def, shape.sex))) ?: 9f)

    private fun siteOf(def: BodyRig.Site): String = def.name.removeSuffix("_l").removeSuffix("_r")

    /** Every vertex any slice needs, each once. */
    private val sliceVertices: IntArray by lazy(LazyThreadSafetyMode.PUBLICATION) { tables?.sites?.flatMap { it.vertices.asList() }?.distinct()?.toIntArray() ?: IntArray(0) }

    /** Per site how small the frame may get: together with starved muscles it makes the smallest tape there is. */
    private val leastFrame: FloatArray by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val set = morphSet!!
        val mt = tables!!
        val base = baseWithDelta(BodyShape())
        val none = channelShape(mt, set, BodyShape())
        FloatArray(mt.sites.size) { si ->
            val sw = siteWork(mt.sites[si], base)
            val w = FloatArray(set.channels.size)
            for (c in mt.sites[si].channels) w[c] = set.minWeight
            siteDisp(set, mt, sw.t, w, none, sw.disp)
            (BodyRig.SMALLEST_FRAME * sw.rest / tape(sw.t, sw.t.trisLocal, sw.base, sw.disp)).coerceIn(BodyRig.SMALLEST_FRAME, 1f)
        }
    }

    private var lastSolved: Pair<BodyShape, Solution>? = null

    /** What the forms and the relief of the abs add to every tape, for the last ones seen. */
    private var lastRelief: Pair<Any, FloatArray>? = null

    /**
     * Brings everything in [shape] together. First the muscles: those with a size of their own have it, the others of every site answer its tape. Then the frame:
     * every tape is measured on the surface as it ends up, with all that lies in it, and the frame under it corrected until the tape is right or the frame can give no
     * more. What the tapes are then is what they are, whatever was asked for. With [tapesOnly] just the slices are worked out and the displacement is not whole.
     */
    private fun solve(shape: BodyShape, base: FloatArray, tapesOnly: Boolean = false): Solution? {
        lastSolved?.let { if (it.first == shape) return it.second }
        val set = morphSet ?: return null
        val mt = tables ?: return null
        val cs = channelShape(mt, set, shape)
        val nch = set.channels.size
        val nsite = mt.sites.size
        val free = BooleanArray(nsite) { mt.sites[it].def.name in shape.free }
        val wanted = FloatArray(nsite) { if (free[it]) presetOf(mt.sites[it].def, shape.sex) else targetOf(mt.sites[it].def, shape) }
        val flesh = FloatArray(nsite) { if (wanted[it] > 1f) 1f + (wanted[it] - 1f) * mt.sites[it].def.flesh else wanted[it] }
        val x = FloatArray(nsite)
        val w = FloatArray(nch)
        val sig = "${shape.sex}|${shape.muscularity}|${cs.key}"
        val works = arrayOfNulls<SiteWork>(nsite)
        /** what each tape says about the body as a whole: the weight of its muscles if none had a size of its own */
        val lead = FloatArray(nsite)
        /** the same for the average body of the sex */
        val usual = FloatArray(nsite)
        val chest = mt.sites.indexOfFirst { it.def.name == "chest" }
        fun deltoid(side: String): Float {
            val arm = mt.sites.indexOfFirst { it.def.name == "upper_arm_$side" }
            var by = BodyPresets.untaped("deltoid", shape.sex)
            if (arm < 0 || chest < 0) return by
            // an arm past its natural end takes the shoulder along as it is: with growth of its own on top that would stand over the arm like a roof
            val own = 1f - ((wanted[arm] / BodyRig.ARM_NATURAL - 1f) / BodyRig.ARM_PAST).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
            by += BodyRig.DELTOID_SHARE * (1f - 0.25f * shape.sex) * ((lead[arm] - usual[arm] + lead[chest] - usual[chest]) / 2f).coerceAtLeast(0f) * own
            if (!shape.shoulderWidth.isNaN()) {
                val off = shape.shoulderWidth - (1f + BodyRig.SHOULDERS_BY_CHEST * (shape.chestGirth - 1f))
                by += (off * BodyRig.DELTOID_BY_TAPE).coerceIn(-BodyRig.DELTOID_TAPE_MOST, BodyRig.DELTOID_TAPE_MOST)
            }
            return by.coerceIn(BodyRig.DELTOID_LEAST, BodyRig.DELTOID_MOST)
        }
        fun weigh() {
            val shoulders = floatArrayOf(deltoid("l"), deltoid("r"))
            var core = 0f
            for (si in 0 until nsite) if (mt.sites[si].def.name in BodyRig.coreLeaders) core += lead[si] / BodyRig.coreLeaders.size
            core *= shape.coreShare
            for (c in 0 until nch) w[c] = if (!cs.size[c].isNaN()) cs.size[c] else if (mt.channelSite[c] >= 0) x[mt.channelSite[c]] else if (mt.channelStem[c] in BodyRig.core) core
            else if (mt.channelStem[c] == "deltoid") shoulders[if (mt.channelSide[c].startsWith("_r")) 1 else 0] else BodyPresets.untaped(mt.channelStem[c], shape.sex)
        }
        /** The weight for one site as things are; [alone] as if nothing else had grown. */
        fun weight(si: Int, relief: Float, alone: Boolean, aim: Float = flesh[si]): Float {
            val t = mt.sites[si]
            val target = aim - relief
            val moving = if (alone) t.channels.asList() else t.channels.filter { cs.size[it].isNaN() }
            val others = if (alone) emptyList() else t.reaching.filter { it !in moving && w[it] != 0f }
            if (abs(target - 1f) < 1e-5f && others.isEmpty()) return 0f
            val key = StringBuilder(t.def.name).append('|').append(target).append('|').append(sig).append(alone)
            for (c in others) key.append('|').append(c).append('=').append(w[c])
            return solveCache.getOrPut(key.toString()) {
                if (solveCache.size > 400) solveCache.clear()
                val work = works[si] ?: siteWork(t, base).also { works[si] = it }
                solveSite(set, mt, work, cs, target, moving, if (alone) FloatArray(nch) else w.copyOf())
            }
        }
        val resting = (0 until nsite).all { abs(wanted[it] - 1f) < 1e-5f } && cs.size.indices.all { (if (cs.size[it].isNaN()) BodyPresets.untaped(mt.channelStem[it], shape.sex) else cs.size[it]) == 0f }
        val disp = FloatArray(asset.vertexCount * 3)
        // the abs of the resting model lie in its waist already
        val plain by lazy(LazyThreadSafetyMode.NONE) { FloatArray(disp.size).also { addAbs(set, w, channelShape(mt, set, BodyShape()), it) } }
        val rest = FloatArray(nsite) { si ->
            val t = mt.sites[si]
            if (t.entries.isEmpty()) 0f else restCache.getOrPut("${t.def.name}|${shape.sex}|${shape.muscularity}") { tape(t, t.trisGlobal, base, plain) }
        }
        val active = (0 until nsite).filter { rest[it] > 0f }
        val achieved = FloatArray(nsite) { 1f }
        fun measure(d: FloatArray, out: FloatArray, sites: List<Int> = active) = BodyWork.each(sites) { out[it] = tape(mt.sites[it], mt.sites[it].trisGlobal, base, d) / rest[it] }
        val reliefOf: Any = Triple(BodyPresets.forms(shape), shape.abs, "${shape.sex}|${shape.muscularity}")
        var relief = lastRelief?.takeIf { it.first == reliefOf }?.second ?: FloatArray(nsite)
        // the tapes that have to be right; what the others come to is measured at the end
        val held = active.filter { !free[it] }
        for (attempt in 0 until 2) {
            if (!resting) {
                for (si in active) {
                    if (free[si] || shape.coreShare > 0f && mt.sites[si].def.name in BodyRig.coreLeaders) {
                        lead[si] = weight(si, 0f, true)
                        val average = presetOf(mt.sites[si].def, shape.sex)
                        usual[si] = weight(si, 0f, true, if (average > 1f) 1f + (average - 1f) * mt.sites[si].def.flesh else average)
                    }
                    if (free[si]) x[si] = lead[si]
                }
                weigh()
                for (round in 0 until 3) {
                    var moved = 0f
                    for (si in active) if (!free[si]) {
                        val to = weight(si, relief[si], false)
                        moved = maxOf(moved, abs(to - x[si]))
                        x[si] = to
                        weigh()
                    }
                    if (moved < 2e-4f) break
                }
            }
            weigh()
            if (tapesOnly) {
                BodyWork.each(active) { si ->
                    val work = works[si] ?: siteWork(mt.sites[si], base).also { works[si] = it }
                    siteDisp(set, mt, work.t, w, cs, work.disp)
                }
                for (si in active) works[si]!!.let { work -> for ((i, v) in work.t.vertices.withIndex()) for (k in 0 until 3) disp[v * 3 + k] = work.disp[i * 3 + k] }
                measure(disp, achieved)
                for (si in active) achieved[si] += relief[si]
                break
            }
            accumulate(set, mt, w, cs, disp)
            measure(disp, achieved)
            if (resting || attempt == 1 || lastRelief?.first == reliefOf) break
            val now = FloatArray(nsite)
            BodyWork.each(active) { si ->
                val work = works[si] ?: siteWork(mt.sites[si], base).also { works[si] = it }
                siteDisp(set, mt, work.t, w, cs, work.disp)
                now[si] = achieved[si] - tape(work.t, work.t.trisLocal, work.base, work.disp) / work.rest
            }
            val off = active.maxOfOrNull { if (free[it]) 0f else abs(now[it] - relief[it]) } ?: 0f
            relief = now
            lastRelief = reliefOf to now
            if (off < 0.004f) break
        }

        val skeleton = if (shape.proportioned) BodyProportions.joints(shape.skeleton) { site -> mt.sites.indexOfFirst { it.def.name == site }.let { if (it < 0) 1f else if (free[it]) achieved[it] else wanted[it] } } else shape.skeleton
        val frame = FloatArray(nsite) { 1f }
        val tapes = achieved.copyOf()
        if (!resting) {
            val joints = ResolvedSkeleton(SkeletonShape(skeleton.values.filter { it.key in BodyRig.joints }, skeleton.left.filter { it.key in BodyRig.joints }, skeleton.right.filter { it.key in BodyRig.joints }), shape.sex, shape.stature)
            fun limited(si: Int, f: Float): Float = f.coerceIn(leastFrame[si] * minOf(1f, presetOf(mt.sites[si].def, shape.sex)), BodyRig.largest[siteOf(mt.sites[si].def)] ?: 1f).let { if (abs(it - 1f) < 2e-3f) 1f else it }
            for (si in active) if (!free[si]) frame[si] = limited(si, wanted[si] / achieved[si])
            // no muscle makes the waist of either sex: the frame does, whatever the muscles round it come to
            for (si in active) if (free[si] && mt.sites[si].def.name == "waist") frame[si] = limited(si, wanted[si])
            val tried = FloatArray(disp.size)
            for (round in 0 until FRAME_ROUNDS) {
                for (v in sliceVertices) for (k in v * 3 until v * 3 + 3) tried[k] = disp[k]
                enlargeFrame(BoneParams(boneCount), base, tried, names(mt, frame), joints, sliceVertices)
                measure(tried, tapes, held)
                if (tapesOnly) for (si in held) tapes[si] += relief[si]
                if (round == FRAME_ROUNDS - 1) break
                var off = false
                for (si in held) {
                    val to = limited(si, frame[si] * wanted[si] / tapes[si])
                    if (abs(to - frame[si]) > 1.5e-3f) { off = true; frame[si] = to }
                }
                if (!off) break
            }
            if (!tapesOnly) measure(tried, tapes, active.filter { free[it] })
        }
        for (si in 0 until nsite) tapes[si] /= presetOf(mt.sites[si].def, shape.sex)
        if (chest >= 0) tapes[chest] *= shape.chestGirth / BodyRig.chest(shape.chestGirth, shape.sex)
        return Solution(w, names(mt, frame), tapes, skeleton, disp).also { if (!tapesOnly) lastSolved = shape to it }
    }

    private fun names(mt: MorphTables, values: FloatArray): Map<String, Float> = mt.sites.indices.associate { mt.sites[it].def.name to values[it] }

    /** The tapes of [solved] by their sites, next to the average of the sex. */
    internal fun tapes(solved: Solution?): Map<String, Float> = tables?.let { mt -> solved?.let { names(mt, it.tapes) } }.orEmpty()

    /** What [asked] comes to, see [BodyState]; null when the asset has no morphs. */
    fun state(asked: BodyShape): BodyState? {
        val growth = BodyGrowth.of(asked)
        val shape = growth?.sound ?: asked
        val s = solve(shape, baseWithDelta(shape)) ?: return null
        val mt = tables!!
        val set = morphSet!!
        val rest = restingWeights(mt, set, shape.sex)
        fun amounts(weight: (Int) -> Float): Map<String, Float> = set.channels.indices.groupBy { mt.channelStem[it] + mt.channelSide[it] }
            .mapValues { (_, all) -> all.sumOf { amountOf(mt, set, it, weight(it), rest[it]).toDouble() }.toFloat() / all.size }
        return BodyState(names(mt, s.tapes).mapValues { it.value * (growth?.gain(it.key) ?: 1f) }, amounts { s.weights[it] }, amounts { Float.MAX_VALUE }, s.skeleton)
    }

    /** The muscles, by name without side, that lie in the tape of [site]. */
    fun lyingIn(site: String): Set<String> = tables?.let { mt -> mt.sites.firstOrNull { it.def.name == site }?.reaching?.map { mt.channelStem[it] }?.toSet() }.orEmpty()

    /** The smallest the tape of [site] can get while everything else in [shape] stays as it was asked for. */
    fun smallest(shape: BodyShape, site: String): Float {
        val si = tables?.sites?.indexOfFirst { it.def.name == site } ?: -1
        if (si < 0) return BodyRig.SMALLEST_FRAME
        val low = shape.withTape(site, 0.05f)
        return (solve(low, baseWithDelta(low), tapesOnly = true) ?: return BodyRig.SMALLEST_FRAME).tapes[si]
    }

    /** The displacement the morphs add to the rest shape for [shape] (three floats a vertex, metres), or null when the asset has no morphs. */
    fun morphDelta(shape: BodyShape): FloatArray? = solve(shape, baseWithDelta(shape))?.disp?.copyOf()

    fun deform(shape: BodyShape): DeformedBody = deformInternal(shape, null)

    /** The shaped body in [pose]: the grown rest shape skinned with the bone rotations. */
    fun deform(shape: BodyShape, pose: BodyPose): DeformedBody = deformInternal(shape, pose)

    /** [shape] solved on this model, for [deform] on another level of detail. */
    internal fun solved(shape: BodyShape): Solution? = (BodyGrowth.of(shape)?.sound ?: shape).let { solve(it, baseWithDelta(it)) }

    /** The body in [shape] as [solved] on another level, so that both have the same muscles and the same frame. */
    internal fun deform(shape: BodyShape, solved: Solution?): DeformedBody = deformInternal(shape, null, solved)

    private fun displaced(shape: BodyShape, weights: FloatArray): FloatArray {
        val out = FloatArray(asset.vertexCount * 3)
        val set = morphSet ?: return out
        val mt = tables ?: return out
        accumulate(set, mt, weights, channelShape(mt, set, shape.copy(muscleGrowth = emptyMap())), out)
        return out
    }

    private fun deformInternal(asked: BodyShape, pose: BodyPose?, solved: Solution? = null): DeformedBody {
        val growth = BodyGrowth.of(asked)
        val shape = growth?.sound ?: asked
        val params = paramsFor(shape)
        val n = asset.vertexCount
        val base = baseWithDelta(shape)
        val grown = solved ?: solve(shape, base)
        val disp = if (solved != null) displaced(shape, solved.weights) else grown?.disp?.copyOf() ?: FloatArray(n * 3)
        val frame = grown?.skeleton ?: shape.skeleton
        val skeleton = ResolvedSkeleton(frame, shape.sex, shape.stature)
        if (grown != null) {
            enlargeFrame(params, base, disp, grown.frame, skeleton)
            openStance(params, grown.weights, shoulderShift(params))
        }
        if (shape.armRoom > 0f || shape.legRoom > 0f) makeRoom(params, shape)
        if (skeleton != null) {
            applySkeleton(skeleton, params)
            warpPelvis(skeleton, BodyPresets.blend(shape.sex).outlet, base, disp)
        }
        var skin = skinMatrices(params, pose)
        if (skeleton != null && pose == null && partLegs(params, skin)) skin = skinMatrices(params, pose)
        val bi = asset.boneIdx
        val bw = asset.boneW
        val out = FloatArray(n * 3)
        val skinned = skin
        val spans = BodyWork.parts(n) { _, from, to ->
            var minZ = Float.MAX_VALUE
            var maxZ = -Float.MAX_VALUE
            for (v in from until to) {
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
                    x += w * (skinned[m] * px + skinned[m + 4] * py + skinned[m + 8] * pz + skinned[m + 12])
                    y += w * (skinned[m + 1] * px + skinned[m + 5] * py + skinned[m + 9] * pz + skinned[m + 13])
                    z += w * (skinned[m + 2] * px + skinned[m + 6] * py + skinned[m + 10] * pz + skinned[m + 14])
                }
                val side = sideSign[v].toInt()
                if (side != 0 && grown != null && x * side < CONTACT_ZONE) {
                    // where the two sides meet they press flat against each other: never deeper than the vertex sat before it grew
                    var rx = 0f
                    for (k in 0 until 4) {
                        val w = (bw[v * 4 + k].toInt() and 0xFF) * (1f / 255f)
                        if (w == 0f) continue
                        val m = (bi[v * 4 + k].toInt() and 0xFF) * 16
                        rx += w * (skinned[m] * base[v * 3] + skinned[m + 4] * base[v * 3 + 1] + skinned[m + 8] * base[v * 3 + 2] + skinned[m + 12])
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
            floatArrayOf(minZ, maxZ)
        }
        val minZ = spans.minOf { it[0] }
        val maxZ = spans.maxOf { it[1] }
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
        fun joint(bone: String, end: Boolean = false): FloatArray {
            val b = boneIndexByName.getValue(bone)
            val p = if (end) asset.bones[b].tail else asset.bones[b].head
            val m = b * 16
            val q = FloatArray(3) { c -> skinned[m + c] * p[0] + skinned[m + 4 + c] * p[1] + skinned[m + 8 + c] * p[2] + skinned[m + 12 + c] }
            return floatArrayOf(q[0] * scale, q[1] * scale, (q[2] - minZ) * scale)
        }
        for ((s, side) in listOf("l" to "_left", "r" to "_right")) {
            val m = boneIndexByName.getValue("upper_arm_$s") * 16
            val x = if (s == "l") 1f else -1f
            // the second time takes what the smoothing of the first left
            repeat(2) { BodyArm.fill(out, asset.parts, asset.indices, side, joint("upper_arm_$s"), joint("forearm_$s"), FloatArray(3) { x * skinned[m + it] }, FloatArray(3) { -skinned[m + 4 + it] }) }
        }
        asset.upperArm.shape(out, shape.forms)
        if (grown != null) asset.upperArm.fit(out, armRound(shape, grown))
        asset.upperArm.drape(out)
        asset.upperArm.unfold(out)
        for ((s, side) in listOf("l" to "_left", "r" to "_right")) {
            val m = boneIndexByName.getValue("upper_arm_$s") * 16
            BodyDeltoidEnd.lay(out, asset.parts, side, joint("upper_arm_$s"), joint("forearm_$s"), FloatArray(3) { (if (s == "l") 1f else -1f) * skinned[m + it] })
        }
        asset.anchors.hold(out)
        asset.pectoralSlip.lay(out)
        asset.pectoralSlab.flatten(out)
        for ((s, side) in listOf("l" to "_left", "r" to "_right")) {
            fun back(bone: String, way: Float) = boneIndexByName.getValue(bone).let { m -> FloatArray(3) { way * skinned[m * 16 + 4 + it] } }
            fun lay(muscle: List<String>, bones: List<String>, top: String, end: String, way: Float, from: Float, full: Float, wide: Float, thick: Float) =
                BodyJoints.lay(out, asset.parts, asset.indices, muscle.map { it + side }, bones.map { it + side }, joint("${top}_$s"), joint("${end}_$s"), back("${top}_$s", way), from, full, wide, thick)
            lay(listOf("quadriceps"), listOf("patella", "tibia"), "thigh", "shin", -1f, 0.84f, 0.95f, 0.022f, 0.0025f)
            lay(listOf("gastrocnemius", "soleus"), listOf("foot_skeleton"), "shin", "foot", 1f, 0.90f, 1.0f, 0.016f, 0.003f)
        }
        BodyWaist.order(out, asset.parts, asset.indices)
        val more = growth?.let { g ->
            val limbs = Array(4) { i ->
                val s = if (i % 2 == 0) "l" else "r"
                if (i < 2) joint("upper_arm_$s") + joint("forearm_$s") + joint("hand_$s") + joint("hand_$s", true) else joint("thigh_$s") + joint("shin_$s") + joint("foot_$s") + joint("foot_$s", true)
            }
            val sound = out.copyOf()
            val joints = BodyGrowth.Joints(limbs, joint("pelvis"), joint("spine_C4"), joint("spine_C4", true).also { it[2] += 0.08f * scale }, shape.height / OuterBody.REST_HEIGHT)
            val warp = g.warp(sound, joints, armPart, legPart)
            warp.apply(out, armPart, legPart)
            for (c in 0 until 3) {
                bbox[c] = Float.MAX_VALUE
                bbox[c + 3] = -Float.MAX_VALUE
            }
            for (i in out.indices) {
                bbox[i % 3] = minOf(bbox[i % 3], out[i])
                bbox[i % 3 + 3] = maxOf(bbox[i % 3 + 3], out[i])
            }
            DeformedBody.Grown(g, sound, warp, armPart, legPart)
        }
        return DeformedBody(asset, out, smoothNormals(asset, out, weldGroup), bbox, BodyTendons.of(asset, shape), more)
    }

    /** How far round the muscles of each upper arm are to be, metres: what the tape says less the skin and fat of most people. */
    // the skin, spanning from muscle to muscle, goes a little over the muscles and what covers them: that much is taken off them
    private fun armRound(shape: BodyShape, grown: Solution): FloatArray {
        val usual = FatModel.girths(shape.sex, FatShape(FatModel.median(shape.sex)))
        return FloatArray(2) { side ->
            val tape = if (side == 0) MeasurementSite.BICEP_LEFT else MeasurementSite.BICEP_RIGHT
            val site = BodyShape.siteOf.getValue(tape)
            val by = if (site in shape.free) tapes(grown)[site] ?: 1f else shape.tape(site)
            by * (BodyReference.unit(tape, shape.sex, shape.height * 100f, shape.skeleton, shape.keepProportions) - usual.getValue(tape)) / 100f - 0.011f
        }
    }

    /** How much of every vertex goes by an arm and by a leg, more than 0 on the left and less on the right. */
    private val armPart: FloatArray by lazy(LazyThreadSafetyMode.PUBLICATION) { limbPart("upper_arm") }
    private val legPart: FloatArray by lazy(LazyThreadSafetyMode.PUBLICATION) { limbPart("thigh") }

    private fun limbPart(root: String): FloatArray {
        val sign = FloatArray(boneCount)
        for (b in 0 until boneCount) {
            var at = b
            while (at >= 0) {
                if (asset.bones[at].name == "${root}_l") sign[b] = 1f
                if (asset.bones[at].name == "${root}_r") sign[b] = -1f
                at = asset.bones[at].parent
            }
        }
        return FloatArray(asset.vertexCount) { v -> (0 until 4).sumOf { k -> (sign[asset.boneIdx[v * 4 + k].toInt() and 0xFF] * (asset.boneW[v * 4 + k].toInt() and 0xFF)).toDouble() }.toFloat() / 255f }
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

    /**
     * The part of every measurement that muscle alone does not reach: the trunk is scaled about the spine and the limbs about their bones, all layers and the
     * bones alike, so the body gets bigger without any muscle changing its shape. Shoulders and hips move out with the trunk they sit on. [frame] says by how much
     * at every site. With [only] nothing but these vertices is moved.
     */
    private fun enlargeFrame(p: BoneParams, base: FloatArray, disp: FloatArray, frame: Map<String, Float>, k: ResolvedSkeleton?, only: IntArray? = null) {
        fun factor(site: String) = frame[site] ?: 1f
        val crests = k?.own(SkeletalAxis.BIILIAC_BREADTH) ?: 1f
        // a pelvis that is broad already needs less widening
        val hips = (factor("hips") - 1f) / (if (crests > 1f) 1f + 3f * (crests - 1f) else 1f)
        val limbs = ArrayList<Limb>()
        for (s in listOf("l", "r")) {
            limb(p, frame, s, "upper_arm", "upper_arm", "forearm", "forearm", k?.get(SkeletalAxis.ELBOW_BREADTH, s == "l") ?: 1f, k?.get(SkeletalAxis.WRIST_BREADTH, s == "l") ?: 1f, ARM_ROOT, 0f)?.let(limbs::add)
            limb(p, frame, s, "thigh", "thigh", "calf", "shin", k?.get(SkeletalAxis.KNEE_BREADTH, s == "l") ?: 1f, k?.get(SkeletalAxis.ANKLE_BREADTH, s == "l") ?: 1f, LEG_ROOT, hips)?.let(limbs::add)
        }
        for (l in limbs) thicken(l, base, disp, only)
        if (only == null) for (s in listOf("left", "right")) for (name in BodyRig.straps) hold("${name}_$s", if (s == "left") "l" else "r", base, disp)
        val parts = BodyRig.widenings.mapNotNull { w ->
            val f = if (w.site == "hips") hips else factor(w.site) - 1f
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
        over(only) { from, to -> for (i in from until to) {
            val v = only?.get(i) ?: i
            if (trunkShare[v] == 0f) continue
            val f = at(base[v * 3 + 2]) * trunkShare[v]
            disp[v * 3 + 2] += lift(base[v * 3 + 2] + disp[v * 3 + 2]) * trunkShare[v]
            if (f == 0f) continue
            disp[v * 3] += f * (base[v * 3] + disp[v * 3])
            disp[v * 3 + 1] += f * (base[v * 3 + 1] + disp[v * 3 + 1] - BodyRig.SPINE_Y)
        } }
        // what hangs on a thigh but lies above the hip joint moves like the pelvis under it, not like the joint
        for (name in listOf("thigh_l", "thigh_r")) {
            val b = boneIndexByName[name] ?: continue
            val top = asset.bones[b].head[2]
            over(only) { from, to -> for (i in from until to) {
                val v = only?.get(i) ?: i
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
            } }
        }
    }

    /** A limb that is thicker than its muscle: its joints, and the factor at knots along it (in metres from the first joint). */
    private class Limb(val bones: BooleanArray, val a: FloatArray, val b: FloatArray, val c: FloatArray, val at: FloatArray, val factor: FloatArray, val ball: Float, val trunk: Float, val trunkEnd: Float)

    private fun limb(p: BoneParams, frame: Map<String, Float>, s: String, upperSite: String, upper: String, lowerSite: String, lower: String, joint: Float, end: Float, root: FloatArray, trunk: Float): Limb? {
        val f1 = frame["${upperSite}_$s"] ?: 1f
        val f2 = frame["${lowerSite}_$s"] ?: 1f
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
        val area = areas.getOrPut(part) { areaOf(p) }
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
            val w = area[v - p.vertexStart]
            x0[i] += w * (base[v * 3] - ax(0, t))
            y0[i] += w * (base[v * 3 + 1] - ax(1, t))
            x1[i] += w * (base[v * 3] + disp[v * 3] - ax(0, t))
            y1[i] += w * (base[v * 3 + 1] + disp[v * 3 + 1] - ax(1, t))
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
        val rest = if (under != null) restingThigh.getOrPut(s) { thighSurface(s, asset.positions, null, a, b) } else null
        // large triangles cut the curve of the muscle: they need more room, but the draft only shows how the model moves
        val over = if (asset.lod == BodyQuality.DRAFT) STRAP_OVER else (STRAP_OVER * (STRAP_FINE / p.vertexCount).pow(0.85f)).coerceIn(STRAP_OVER, 0.0075f)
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

    private val restingThigh = HashMap<String, Surface>()
    private val areas = HashMap<String, FloatArray>()

    /** The area around every vertex of [p] at rest, so that the middle of a band does not depend on where a mesh has more vertices. */
    private fun areaOf(p: BodyPart): FloatArray {
        val out = FloatArray(p.vertexCount)
        val pos = asset.positions
        val u = FloatArray(3)
        val v = FloatArray(3)
        val n = FloatArray(3)
        for (t in p.triStart until p.triStart + p.triCount) {
            val a = asset.indices[t * 3]
            val b = asset.indices[t * 3 + 1]
            val c = asset.indices[t * 3 + 2]
            for (k in 0 until 3) { u[k] = pos[b * 3 + k] - pos[a * 3 + k]; v[k] = pos[c * 3 + k] - pos[a * 3 + k] }
            cross(u, v, n)
            val s = sqrt(n[0] * n[0] + n[1] * n[1] + n[2] * n[2])
            out[a - p.vertexStart] += s
            out[b - p.vertexStart] += s
            out[c - p.vertexStart] += s
        }
        return out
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
            fun put(px: Float, py: Float, z: Float) {
                val t = (a[2] - z) / (a[2] - b[2])
                val i = (t * Surface.ROWS).toInt()
                if (t < 0f || i >= Surface.ROWS) return
                val x = px - (a[0] + (b[0] - a[0]) * t)
                val y = py - (a[1] + (b[1] - a[1]) * t)
                val j = (roundTo(y, x) * Surface.COLUMNS).toInt() % Surface.COLUMNS
                val q = sqrt(x * x + y * y)
                if (q > r[i * Surface.COLUMNS + j]) r[i * Surface.COLUMNS + j] = q
            }
            fun x(v: Int) = base[v * 3] + (disp?.get(v * 3) ?: 0f)
            fun y(v: Int) = base[v * 3 + 1] + (disp?.get(v * 3 + 1) ?: 0f)
            for (v in p.vertexStart until p.vertexStart + p.vertexCount) put(x(v), y(v), base[v * 3 + 2])
            // triangles larger than a cell are felt for inside too
            for (t in p.triStart until p.triStart + p.triCount) {
                val i = asset.indices[t * 3]
                val j = asset.indices[t * 3 + 1]
                val k = asset.indices[t * 3 + 2]
                fun edge(m: Int, n: Int) = maxOf(abs(base[m * 3] - base[n * 3]), abs(base[m * 3 + 1] - base[n * 3 + 1]), abs(base[m * 3 + 2] - base[n * 3 + 2]))
                val steps = (maxOf(edge(i, j), edge(j, k), edge(k, i)) / SURFACE_STEP).toInt() + 1
                if (steps > 1) for (m in 0..steps) for (n in 0..steps - m) {
                    val v = m.toFloat() / steps
                    val w = n.toFloat() / steps
                    val u = 1f - v - w
                    put(u * x(i) + v * x(j) + w * x(k), u * y(i) + v * y(j) + w * y(k), u * base[i * 3 + 2] + v * base[j * 3 + 2] + w * base[k * 3 + 2])
                }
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

    /** atan2 as a share of the full circle, 0..1, good to a hundredth of a degree. */
    private fun roundTo(y: Float, x: Float): Float {
        val ax = abs(x)
        val ay = abs(y)
        val q = minOf(ax, ay) / maxOf(ax, ay, 1e-12f)
        val s = q * q
        var t = (((-0.0464964749f * s + 0.15931422f) * s - 0.327622764f) * s * q + q) / (2f * PI.toFloat())
        if (ay > ax) t = 0.25f - t
        if (x < 0f) t = 0.5f - t
        return if (y < 0f) 1f - t else t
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

    /** Runs [body] over the vertices in [only], or all, split between the threads. */
    private fun over(only: IntArray?, body: (Int, Int) -> Unit) = BodyWork.ranges(only?.size ?: asset.vertexCount, body)

    /** Scales everything that hangs on a limb about the limb's axis. */
    private fun thicken(l: Limb, base: FloatArray, disp: FloatArray, only: IntArray?) = over(only) { from, to ->
        val u = FloatArray(3) { l.b[it] - l.a[it] }
        val w = FloatArray(3) { l.c[it] - l.b[it] }
        val lu = distance(l.a, l.b)
        val lw = distance(l.b, l.c)
        for (k in 0 until 3) { u[k] /= lu; w[k] /= lw }
        val d = FloatArray(3)
        val e = FloatArray(3)
        for (i0 in from until to) {
            val v = only?.get(i0) ?: i0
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
            // but not without end: what is higher up would pass what lies below and the muscle fold
            val along = if (f > ALONG_MOST) du * ball * ALONG_MOST / f else du * ball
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

    /** Turns the arms and the legs outwards by what [BodyShape.armRoom] and [BodyShape.legRoom] ask for. */
    private fun makeRoom(p: BoneParams, shape: BodyShape) {
        fun turn(bone: String, degrees: Float) = listOf("l" to 1f, "r" to -1f).forEach { (s, sign) -> boneIndexByName["${bone}_$s"]?.let { p.turn[it] += degrees * sign } }
        val arm = shape.armRoom / BodyRig.ROOM_ARM * 180f / PI.toFloat()
        val leg = shape.legRoom / BodyRig.ROOM_LEG * 180f / PI.toFloat()
        turn("thigh", -leg)
        turn("foot", leg)
        turn("upper_arm", -arm)
        turn("forearm", arm * 0.3f)
    }

    /** Arms and legs open a little as they grow; elbows and feet turn back so that the hands stay down and the soles flat. */
    private fun openStance(p: BoneParams, weights: FloatArray, shift: Float) {
        val mt = tables ?: return
        fun most(stems: Set<String>, side: String): Float {
            var m = 0f
            for (c in weights.indices) if (mt.channelStem[c] in stems && mt.channelSide[c].startsWith("_$side")) m = maxOf(m, weights[c])
            return m.coerceIn(0f, 1f)
        }
        fun thicker(name: String): Float = ((boneIndexByName[name]?.let { p.frame[it] } ?: 1f) - 1f).coerceAtLeast(0f)
        fun open(side: String): Float = most(BodyRig.legStance, side) * BodyRig.STANCE_LEG + thicker("thigh_$side") * BodyRig.STANCE_LEG_FRAME
        // the thighs share the room between them, every arm hangs beside its own half of the trunk
        val leg = (open("l") + open("r")) / 2f
        for ((s, sign) in listOf("l" to 1f, "r" to -1f)) {
            val arm = most(BodyRig.armStance, s) * BodyRig.STANCE_ARM + thicker("upper_arm_$s") * BodyRig.STANCE_ARM_FRAME
            val hang = (arm - shift * BodyRig.STANCE_ARM_SHIFT).coerceAtLeast(minOf(arm, BodyRig.STANCE_ARM_LEAST))
            fun turn(bone: String, degrees: Float) {
                boneIndexByName[bone]?.let { p.turn[it] += degrees * sign }
            }
            turn("thigh_$s", -leg)
            turn("foot_$s", leg)
            turn("upper_arm_$s", -hang)
            turn("forearm_$s", hang * 0.8f)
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

        /** metres: the heights between which the pelvis widens to the seat bones, how far to the side that reaches, where it has faded out there, and how far down the thigh it runs out */
        private const val OUTLET_FROM = 0.875f
        private const val OUTLET_FULL = 0.815f
        private const val OUTLET_REACH = 0.055f
        private const val OUTLET_FADE = 0.035f
        private const val OUTLET_RUN = 0.12f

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

        /** The most a limb grows along itself around its first joint. */
        private const val ALONG_MOST = 0.6f
        private const val FULL_BELOW = 1.04f

        /** metres from a limb's axis up to which a muscle of the trunk that ends on the limb takes part in its thickness */
        private const val TRUNK_REACH = 0.045f
        private const val JOINT_BLEND = 0.03f

        /** metres above the hip joint over which the muscles go over from the thigh to the pelvis */
        private const val HIP_RISE = 0.07f

        /** metres between the places at which the surface of the thigh is felt for */
        private const val SURFACE_STEP = 0.006f

        private const val STRAP_BINS = 28
        private const val STRAP_GIVE = 1.12f
        private const val STRAP_OVER = 0.0022f
        private const val STRAP_FINE = 6500f

        private fun ease(t: Float): Float = t.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
        /** accepted error of a solved circumference ratio */
        const val TOL = 2e-4f

        /** how often the frame is corrected until the tapes are right */
        private const val FRAME_ROUNDS = 4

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
            val size = (groups.maxOrNull() ?: return FloatArray(p.size)) + 1
            val sums = BodyWork.parts(idx.size / 3) { _, from, to ->
                val acc = FloatArray(size * 3)
                for (tri in from until to) {
                    val t = tri * 3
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
                }
                acc
            }
            val nrm = FloatArray(p.size)
            BodyWork.ranges(p.size / 3) { from, to ->
                for (v in from until to) {
                    val gi = groups[v] * 3
                    var x = 0f
                    var y = 0f
                    var z = 0f
                    for (acc in sums) {
                        x += acc[gi]
                        y += acc[gi + 1]
                        z += acc[gi + 2]
                    }
                    val len = sqrt(x * x + y * y + z * z)
                    if (len > 1e-12f) {
                        nrm[v * 3] = x / len
                        nrm[v * 3 + 1] = y / len
                        nrm[v * 3 + 2] = z / len
                    }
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
