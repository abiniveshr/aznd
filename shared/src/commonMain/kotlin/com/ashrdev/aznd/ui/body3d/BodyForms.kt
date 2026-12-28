package com.ashrdev.aznd.ui.body3d

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * What one end of a [MuscleForm] does to a muscle. Places are given as shares: "at" along the muscle (0 origin .. 1 insertion) and "across" along a direction
 * of the body ([dx] towards the side, [dy] backwards, [dz] up; -1 one border .. 1 the other).
 */
internal sealed class FormOp {
    /** Moves the flesh along the muscle by [amount] of its length, most at [at], while both attachments stay on their bones: the belly ends earlier or later. */
    class Slide(val amount: Float, val at: Float, val dx: Float = 0f, val dy: Float = 0f, val dz: Float = 0f, val across: Float = 0f, val width: Float = 9f) : FormOp()

    /** Moves the line where the flesh of a flat muscle turns into its tendon sheet by [amount] metres, towards the middle and down (see [BodyTendons]). */
    class Border(val amount: Float) : FormOp()

    /** Moves flesh from the rest of the muscle to a place on it ([amount] metres where it is most, on the resting model): size stays, only the shape changes. The region [spared] neither gives nor takes. */
    class Fill(val amount: Float, val at: Float, val length: Float, val dx: Float = 0f, val dy: Float = 0f, val dz: Float = 0f, val across: Float = 0f, val width: Float = 9f, val spared: String = "") : FormOp()

    /** Moves the place where a muscle rises highest sideways by [amount] metres; it is [at] metres from the middle of the body and [width] wide. A muscle that has hardly grown is taken as [RESTING_RISE] of a large one. */
    class Peak(val amount: Float, val at: Float, val width: Float) : FormOp()

    /** Lets everything that grew upwards rise by this share more or less, so that the whole line gets steeper or flatter; [RESTING_RISE] counts here too. */
    class Rise(val share: Float) : FormOp()

    /**
     * Moves the heads on the two sides of a furrow apart, each by [more] metres where they meet and by nothing [reach] metres away, or closer together by [less]. [deep]
     * metres under the surface they keep touching, so that a valley opens and no hole. [line] is where the furrow runs on the resting model, in pairs of metres: height
     * and distance from the middle of the body.
     */
    class Furrow(val less: Float, val more: Float, val reach: Float, val deep: Float, val face: Face, val line: FloatArray) : FormOp()

    /** Slides one edge of a flat muscle over what lies under it, [less] metres at -1 and [more] at 1 (see [EdgePlace]). */
    class Edge(val place: EdgePlace, val less: Float, val more: Float) : FormOp()

    /** A form that is not a change to the model but part of how it is built, see [BodyUpperArm]. */
    data object Shaped : FormOp()

    /** One of the three values of the gap over the breastbone, which only make sense together (see [SternalGap]). */
    data object Gap : FormOp()

    companion object {
        /** The share of its largest rise the trapezius counts with at least, since a small one has a slope and a highest place as well. */
        const val RESTING_RISE = 0.5f
    }
}

/** The way a [FormOp.Furrow] opens. */
internal enum class Face { FRONT, BACK }

/** The edges a [FormOp.Edge] can slide. */
internal enum class EdgePlace { PECTORAL_LOWER, TRAPEZIUS_TIP, RECTUS_INNER }

/** The furrows of the model: height, then the distance from the middle, from one end to the other. */
private object Lines {
    val quadricepsInner = floatArrayOf(0.44f, 0.071f, 0.494f, 0.0767f, 0.547f, 0.0822f, 0.60f, 0.0853f, 0.65f, 0.0858f, 0.70f, 0.0848f, 0.75f, 0.082f)
    val quadricepsOuter = floatArrayOf(0.44f, 0.0945f, 0.494f, 0.0986f, 0.543f, 0.109f, 0.586f, 0.119f, 0.63f, 0.1275f, 0.68f, 0.132f)
    val hamstrings = floatArrayOf(0.43f, 0.082f, 0.50f, 0.079f, 0.56f, 0.0755f, 0.60f, 0.071f, 0.655f, 0.0675f, 0.704f, 0.0658f, 0.75f, 0.0648f)
    val gastrocnemius = floatArrayOf(0.22f, 0.0865f, 0.26f, 0.0854f, 0.29f, 0.0842f, 0.32f, 0.0819f, 0.348f, 0.0813f, 0.382f, 0.0812f, 0.404f, 0.0815f, 0.44f, 0.082f)
    val pectoralis = floatArrayOf(1.405f, 0.018f, 1.4005f, 0.0385f, 1.395f, 0.058f, 1.3867f, 0.085f, 1.375f, 0.120f, 1.361f, 0.154f, 1.354f, 0.1855f, 1.344f, 0.212f)
    val deltopectoral = floatArrayOf(1.412f, 0.110f, 1.399f, 0.136f, 1.387f, 0.1565f, 1.379f, 0.169f, 1.366f, 0.186f, 1.350f, 0.203f, 1.33f, 0.219f)
    val deltopectoralTop = floatArrayOf(1.428f, 0.080f, 1.412f, 0.110f, 1.402f, 0.130f, 1.393f, 0.146f)
}

/**
 * Every way a muscle can be shaped that its size does not say: where its belly ends, where it is fullest, which head leads. Attachments never leave the bone.
 * A value runs from -1 ([less]) over 0 (the model) to 1 ([more]). [innate] forms are given by birth, the others also answer to training.
 */
enum class MuscleForm(val term: String, val muscle: String, val less: String, val more: String, val innate: Boolean, internal val stems: List<String>, internal vararg val ops: FormOp) {
    BICEPS_DISTAL("Distal musculotendinous junction", "Biceps brachii", "Long tendon, gap at the elbow", "Belly runs to the elbow", true, listOf("biceps_brachii"), FormOp.Slide(0.085f, 0.76f), FormOp.Fill(-0.05f, 0.5f, 0.16f)),
    BICEPS_PEAK("Belly peak", "Biceps brachii", "Long and flat", "Short and high", true, listOf("biceps_brachii"), FormOp.Fill(0.22f, 0.52f, 0.15f)),
    BICEPS_SPLIT("Separation of the heads", "Biceps brachii", "Heads grown together", "Deep furrow between them", true, listOf("biceps_brachii"), FormOp.Shaped),
    BICEPS_HEADS("Head balance", "Biceps brachii", "Short head fuller", "Long head fuller", false, listOf("biceps_brachii"), FormOp.Fill(0.16f, 0.52f, 0.4f, dx = 1f, across = 0.7f, width = 0.7f)),
    BRACHIALIS_LATERAL("Lateral prominence", "Brachialis", "Hidden under the biceps", "Stands out beside the biceps", false, listOf("brachialis"), FormOp.Fill(0.2f, 0.55f, 0.35f, dx = 1f, across = 0.8f, width = 0.7f)),
    TRICEPS_DISTAL("Distal musculotendinous junction", "Triceps brachii", "Short high belly, long tendon", "Low full belly", true, listOf("triceps_brachii"), FormOp.Shaped),
    TRICEPS_LONG_HEAD("Long head fullness", "Triceps brachii", "Flat inner side", "Full inner side", false, listOf("triceps_brachii"), FormOp.Shaped),
    TRICEPS_LATERAL_HEAD("Lateral head fullness", "Triceps brachii", "Flat outer side", "Sharp outer sweep", false, listOf("triceps_brachii"), FormOp.Shaped),
    TRICEPS_SPLIT("Separation of the long and lateral head", "Triceps brachii", "One smooth back", "Deep furrow between them", false, listOf("triceps_brachii"), FormOp.Shaped),
    TRICEPS_MEDIAL_HEAD("Medial head extent", "Triceps brachii", "Small", "Bulges above the elbow", true, listOf("triceps_brachii"), FormOp.Shaped),

    FOREARM_DISTAL("Distal musculotendinous junctions", "Forearm", "Long tendons, thin wrist", "Bellies run to the wrist", true, listOf("forearm_extensors", "wrist_flexors", "finger_flexors", "brachioradialis"), FormOp.Slide(0.075f, 0.46f)),
    BRACHIORADIALIS_ORIGIN("Origin height", "Brachioradialis", "Starts low", "Climbs up the humerus", true, listOf("brachioradialis"), FormOp.Slide(-0.06f, 0.24f)),
    FOREARM_FLEXORS("Flexor fullness", "Wrist flexors", "Low on the belly", "Full near the elbow", false, listOf("wrist_flexors", "finger_flexors"), FormOp.Fill(0.18f, 0.25f, 0.15f)),
    FOREARM_EXTENSORS("Extensor fullness", "Forearm extensors", "Low on the belly", "Full near the elbow", false, listOf("forearm_extensors"), FormOp.Fill(0.18f, 0.25f, 0.15f)),

    DELTOID_INSERTION("Distal extent", "Deltoid", "Short round cap", "Long taper", true, listOf("deltoid"), FormOp.Slide(0.075f, 0.62f)),
    DELTOID_ROUNDNESS("Cap roundness", "Deltoid", "Sloping", "Round", false, listOf("deltoid"), FormOp.Fill(0.1f, 0.6f, 0.32f)),
    DELTOID_BALANCE("Anterior-posterior balance", "Deltoid", "Front leads", "Rear leads", false, listOf("deltoid"), FormOp.Fill(0.14f, 0.45f, 0.5f, dy = 1f, across = 0.8f, width = 0.7f)),
    DELTOID_LATERAL("Lateral projection", "Deltoid", "Narrow", "Wide", false, listOf("deltoid"), FormOp.Fill(0.17f, 0.72f, 0.4f, dx = 1f, across = 0.8f, width = 0.55f)),
    DELTOPECTORAL_GROOVE("Deltopectoral groove", "Deltoid", "Runs into the chest", "Clear gap to the chest", true, listOf("deltoid", "pectoralis_major"), FormOp.Furrow(0f, 0.0065f, 0.036f, 0.045f, Face.FRONT, Lines.deltopectoral), FormOp.Furrow(0.007f, 0f, 0.026f, 0.045f, Face.FRONT, Lines.deltopectoralTop)),

    PECTORAL_GAP("Distance over the sternum", "Pectoralis major", "Almost touching", "Wide gap", true, listOf("pectoralis_major"), FormOp.Gap),
    PECTORAL_GAP_HEIGHT("Narrowest level of the gap", "Pectoralis major", "Closest low", "Closest high", true, listOf("pectoralis_major"), FormOp.Gap),
    PECTORAL_GAP_TAPER("Taper of the gap", "Pectoralis major", "Opens upwards", "Opens downwards", true, listOf("pectoralis_major"), FormOp.Gap),
    PECTORAL_GAP_TOP("Gap at the manubrium", "Pectoralis major", "Closed", "Wide", true, listOf("pectoralis_major"), FormOp.Gap),
    PECTORAL_GAP_UPPER("Gap at the sternal angle", "Pectoralis major", "Closed", "Wide", true, listOf("pectoralis_major"), FormOp.Gap),
    PECTORAL_GAP_MIDDLE("Gap at the middle of the sternum", "Pectoralis major", "Closed", "Wide", true, listOf("pectoralis_major"), FormOp.Gap),
    PECTORAL_GAP_LOWER("Gap at the lower sternum", "Pectoralis major", "Closed", "Wide", true, listOf("pectoralis_major"), FormOp.Gap),
    PECTORAL_GAP_BOTTOM("Gap at the xiphoid process", "Pectoralis major", "Closed", "Wide", true, listOf("pectoralis_major"), FormOp.Gap),
    PECTORAL_LEVEL("Level of the inferior border", "Pectoralis major", "High, short chest", "Low, long chest", true, listOf("pectoralis_major"), FormOp.Edge(EdgePlace.PECTORAL_LOWER, 0.013f, -0.013f)),
    PECTORAL_SPLIT("Clavicular-sternal cleft", "Pectoralis major", "One smooth plate", "Upper chest stands apart", true, listOf("pectoralis_major"), FormOp.Furrow(0.0025f, 0.006f, 0.034f, 0.014f, Face.FRONT, Lines.pectoralis)),
    PECTORAL_MEDIAL("Sternal fullness", "Pectoralis major", "Hollow by the sternum", "Full to the sternum", true, listOf("pectoralis_major"), FormOp.Fill(0.16f, 0.16f, 0.14f)),
    PECTORAL_LATERAL("Lateral fullness", "Pectoralis major", "Tapers early", "Full to the armpit", true, listOf("pectoralis_major"), FormOp.Fill(0.15f, 0.62f, 0.15f)),
    PECTORAL_CLAVICULAR("Clavicular-sternal balance", "Pectoralis major", "Lower chest leads", "Upper chest leads", false, listOf("pectoralis_major"), FormOp.Fill(0.15f, 0.4f, 0.5f, dz = 1f, across = 0.7f, width = 0.65f)),
    PECTORAL_LOWER_BORDER("Inferior border", "Pectoralis major", "Soft, sloping", "Full, sharp line", false, listOf("pectoralis_major"), FormOp.Fill(0.16f, 0.35f, 0.4f, dz = -1f, across = 0.75f, width = 0.35f)),

    TRAPEZIUS_SLOPE("Descending part", "Trapezius", "Flat shoulder line", "Steep, high yoke", false, listOf("trapezius"), FormOp.Rise(0.24f)),
    TRAPEZIUS_PEAK("Peak position", "Trapezius", "Beside the neck", "Out towards the shoulder", true, listOf("trapezius"), FormOp.Peak(0.032f, 0.075f, 0.05f)),
    TRAPEZIUS_MIDDLE("Transverse part", "Trapezius", "Thin mid back", "Thick mid back", false, listOf("trapezius"), FormOp.Fill(0.15f, 0.5f, 0.5f, dz = 1f, across = 0.05f, width = 0.35f, spared = "trapezius_upper")),
    TRAPEZIUS_LOWER("Ascending part", "Trapezius", "Ends high", "Reaches far down", true, listOf("trapezius"), FormOp.Edge(EdgePlace.TRAPEZIUS_TIP, 0.046f, -0.03f), FormOp.Fill(0.17f, 0.4f, 0.5f, dz = -1f, across = 0.6f, width = 0.35f, spared = "trapezius_upper")),
    LATISSIMUS_LOWER("Inferior extent of the belly", "Latissimus dorsi", "High, long lumbar sheet", "Low, runs to the waist", true, listOf("latissimus_dorsi"), FormOp.Border(0.032f), FormOp.Fill(0.1f, 0.35f, 0.16f)),
    LATISSIMUS_WIDTH("Lateral flare", "Latissimus dorsi", "Narrow", "Wide", false, listOf("latissimus_dorsi"), FormOp.Fill(0.14f, 0.6f, 0.3f, dx = 1f, across = 0.6f, width = 0.5f)),
    LATISSIMUS_WIDEST("Widest point", "Latissimus dorsi", "Low", "High, near the armpit", true, listOf("latissimus_dorsi"), FormOp.Fill(0.14f, 0.72f, 0.16f)),
    TERES_MAJOR("Prominence", "Teres major", "Flat near the arm", "Round bulge", false, listOf("teres_major"), FormOp.Fill(0.2f, 0.45f, 0.2f)),
    ERECTOR_LUMBAR("Lumbar fullness", "Erector spinae", "Full higher up", "Thick lumbar columns", false, listOf("erector_spinae"), FormOp.Fill(0.18f, 0.12f, 0.16f)),
    LINEA_ALBA("Width of the linea alba", "Rectus abdominis", "Thin line", "Wide gap", true, listOf("rectus_abdominis"), FormOp.Edge(EdgePlace.RECTUS_INNER, -0.0032f, 0.010f)),
    OBLIQUE_LOWER("Lower muscular border", "External oblique", "High, wide aponeurosis", "Low, over the hip bone", true, listOf("abdominal_obliques"), FormOp.Border(0.03f)),
    OBLIQUE_FLANK("Flank fullness", "External oblique", "Straight flank", "Full flank over the crest", false, listOf("abdominal_obliques"), FormOp.Fill(0.16f, 0.55f, 0.25f, dx = 1f, across = 0.8f, width = 0.5f)),
    OBLIQUE_RIDGES("Look when lean", "External oblique", "Block over the crest", "Slanting ridges", true, listOf("abdominal_obliques"), FormOp.Shaped),
    SERRATUS_SLIPS("Lower slips", "Serratus anterior", "Upper slips lead", "Lower slips lead", true, listOf("serratus_anterior"), FormOp.Fill(0.2f, 0.4f, 0.6f, dz = -1f, across = 0.55f, width = 0.5f)),

    GLUTEUS_MAXIMUS_HEIGHT("Vertical fullness", "Gluteus maximus", "Lower part leads", "Upper shelf", false, listOf("gluteus_maximus"), FormOp.Fill(0.17f, 0.45f, 0.6f, dz = 1f, across = 0.6f, width = 0.55f)),
    GLUTEUS_MAXIMUS_PROJECTION("Projection", "Gluteus maximus", "Flat and wide", "Round", false, listOf("gluteus_maximus"), FormOp.Fill(0.18f, 0.42f, 0.25f)),
    GLUTEUS_MEDIUS_FILL("Lateral fullness", "Gluteus medius", "Dip above the hip joint", "Filled", false, listOf("gluteus_medius_minimus"), FormOp.Fill(0.18f, 0.62f, 0.25f)),

    VASTUS_MEDIALIS_DISTAL("Distal extent", "Vastus medialis", "Ends high above the patella", "Low teardrop", true, listOf("quadriceps"), FormOp.Slide(0.05f, 0.8f, dx = -1f, across = 0.7f, width = 0.6f)),
    VASTUS_MEDIALIS_FULLNESS("Teardrop fullness", "Vastus medialis", "Flat", "Bulbous", false, listOf("quadriceps"), FormOp.Fill(0.18f, 0.76f, 0.1f, dx = -1f, across = 0.7f, width = 0.55f)),
    VASTUS_LATERALIS_SWEEP("Outer sweep", "Vastus lateralis", "Straight outer line", "Curved outer line", false, listOf("quadriceps"), FormOp.Fill(0.16f, 0.45f, 0.22f, dx = 1f, across = 0.75f, width = 0.55f)),
    VASTUS_LATERALIS_HEIGHT("Height of the sweep", "Vastus lateralis", "Low, near the knee", "High", true, listOf("quadriceps"), FormOp.Fill(0.14f, 0.28f, 0.14f, dx = 1f, across = 0.75f, width = 0.6f)),
    RECTUS_FEMORIS_DISTAL("Distal musculotendinous junction", "Rectus femoris", "Long tendon", "Belly runs low", true, listOf("quadriceps"), FormOp.Slide(0.05f, 0.7f, dx = 1f, across = 0.1f, width = 0.35f)),
    QUADRICEPS_SPLIT("Separation of the heads", "Rectus femoris", "One smooth thigh", "Heads stand apart", false, listOf("quadriceps"), FormOp.Furrow(0.0028f, 0.0055f, 0.026f, 0.015f, Face.FRONT, Lines.quadricepsInner), FormOp.Furrow(0.0028f, 0.0055f, 0.026f, 0.015f, Face.FRONT, Lines.quadricepsOuter)),
    HAMSTRING_SPLIT("Separation of biceps femoris and semitendinosus", "Hamstrings", "One smooth back", "Deep split", false, listOf("hamstrings"), FormOp.Furrow(0.0028f, 0.0055f, 0.026f, 0.016f, Face.BACK, Lines.hamstrings)),
    HAMSTRING_DISTAL("Distal musculotendinous junctions", "Hamstrings", "High, long cords", "Low, full to the knee", true, listOf("hamstrings"), FormOp.Slide(0.08f, 0.74f)),
    HAMSTRING_HEIGHT("Proximal-distal fullness", "Hamstrings", "Full low", "Full high", false, listOf("hamstrings"), FormOp.Fill(0.15f, 0.3f, 0.18f)),
    HAMSTRING_BALANCE("Medial-lateral balance", "Hamstrings", "Inner side leads", "Outer side leads", false, listOf("hamstrings"), FormOp.Fill(0.14f, 0.5f, 0.5f, dx = 1f, across = 0.7f, width = 0.7f)),
    ADDUCTOR_HEIGHT("Height of the mass", "Adductors", "Carries down to the knee", "High in the groin", true, listOf("adductors"), FormOp.Fill(0.16f, 0.25f, 0.2f)),

    GASTROCNEMIUS_DISTAL("Musculotendinous junction", "Gastrocnemius", "High calf, long Achilles tendon", "Low calf", true, listOf("gastrocnemius"), FormOp.Slide(0.1f, 0.68f)),
    GASTROCNEMIUS_PEAK("Belly peak", "Gastrocnemius", "Long and flat", "Round", true, listOf("gastrocnemius"), FormOp.Fill(0.18f, 0.55f, 0.15f)),
    GASTROCNEMIUS_SPLIT("Separation of the heads", "Gastrocnemius", "One smooth calf", "Deep split", false, listOf("gastrocnemius"), FormOp.Furrow(0.0025f, 0.005f, 0.026f, 0.014f, Face.BACK, Lines.gastrocnemius)),
    GASTROCNEMIUS_HEADS("Head balance", "Gastrocnemius", "Lateral head leads", "Medial head leads", false, listOf("gastrocnemius"), FormOp.Fill(0.15f, 0.55f, 0.4f, dx = -1f, across = 0.7f, width = 0.7f)),
    GASTROCNEMIUS_OFFSET("Medial head extent", "Gastrocnemius", "Heads end level", "Medial head hangs lower", true, listOf("gastrocnemius"), FormOp.Slide(0.05f, 0.7f, dx = -1f, across = 0.8f, width = 0.6f)),
    SOLEUS_DISTAL("Distal extent", "Soleus", "Ends high, thin ankle", "Runs low", true, listOf("soleus"), FormOp.Slide(0.08f, 0.74f)),
    SOLEUS_FLARE("Side flare", "Soleus", "Hidden", "Visible beside the calf", false, listOf("soleus"), FormOp.Fill(0.16f, 0.55f, 0.3f, dx = 1f, across = 0.9f, width = 0.5f), FormOp.Fill(0.16f, 0.55f, 0.3f, dx = -1f, across = 0.9f, width = 0.5f)),
    TIBIALIS_ANTERIOR_DISTAL("Distal musculotendinous junction", "Tibialis anterior", "Ends high", "Runs to the ankle", true, listOf("tibialis_anterior"), FormOp.Slide(0.07f, 0.55f)),
    TIBIALIS_ANTERIOR_PEAK("Belly peak", "Tibialis anterior", "Mid shin", "High", true, listOf("tibialis_anterior"), FormOp.Fill(0.16f, 0.25f, 0.16f)),
}

/** The forms of a body's muscles. [values] is for both sides, [left] and [right] what differs there; missing ones are 0. Anything outside -1..1 is brought back. */
data class MuscleFormShape(
    val values: Map<MuscleForm, Float> = emptyMap(),
    val left: Map<MuscleForm, Float> = emptyMap(),
    val right: Map<MuscleForm, Float> = emptyMap()
) {
    val isNeutral: Boolean get() = values.isEmpty() && left.isEmpty() && right.isEmpty()

    fun value(form: MuscleForm, onLeft: Boolean): Float {
        val v = (if (onLeft) left[form] else right[form]) ?: values[form] ?: 0f
        return if (v.isNaN()) 0f else v.coerceIn(-1f, 1f)
    }

    fun with(form: MuscleForm, value: Float): MuscleFormShape = copy(values = values + (form to value), left = left - form, right = right - form)

    fun with(form: MuscleForm, onLeft: Boolean, value: Float): MuscleFormShape =
        if (onLeft) copy(left = left + (form to value)) else copy(right = right + (form to value))
}

/** Works the [MuscleForm]s out on one asset. What belongs to a form is found once and kept. */
internal class BodyFormer(private val asset: BodyAsset, private val set: BodyMorphSet) {
    /** A muscle of one side as the forms see it: its parts, its line from origin to insertion and its extent along any direction. */
    private inner class Muscle(stems: List<String>, val side: String) {
        val parts = asset.parts.filter { !it.isBone && it.name.endsWith(side) && BodyRig.stem(it.name) in stems }
        val sign = if (side == "_left") 1f else -1f
        val axis = FloatArray(3)
        val low: Float
        val length: Float

        init {
            val t = asset.extra?.insertionT
            val pos = asset.positions
            val from = FloatArray(4)
            val to = FloatArray(4)
            // one muscle of several keeps its own line; the regions of one muscle (pectoralis, deltoid) share theirs
            for (p in parts) {
                val ts = FloatArray(p.vertexCount) { t?.get(p.vertexStart + it) ?: 0f }.also { it.sort() }
                if (ts.isEmpty()) continue
                val a = ts[ts.size / 12]
                val b = ts[ts.size - 1 - ts.size / 12]
                for (v in p.vertexStart until p.vertexStart + p.vertexCount) {
                    val q = t?.get(v) ?: 0f
                    val sum = if (q <= a) from else if (q >= b) to else continue
                    for (k in 0 until 3) sum[k] += pos[v * 3 + k]
                    sum[3] += 1f
                }
            }
            for (k in 0 until 3) axis[k] = to[k] / to[3].coerceAtLeast(1f) - from[k] / from[3].coerceAtLeast(1f)
            val n = sqrt(axis[0] * axis[0] + axis[1] * axis[1] + axis[2] * axis[2]).coerceAtLeast(1e-6f)
            for (k in 0 until 3) axis[k] /= n
            val e = extent(axis)
            low = e[0]
            length = e[1] - e[0]
        }

        fun extent(d: FloatArray): FloatArray {
            val all = FloatArray(parts.sumOf { it.vertexCount })
            var i = 0
            for (p in parts) for (v in p.vertexStart until p.vertexStart + p.vertexCount) all[i++] = dot(v, d)
            all.sort()
            if (all.isEmpty()) return floatArrayOf(0f, 1f)
            return floatArrayOf(all[all.size / 200], all[all.size - 1 - all.size / 200])
        }

        fun dot(v: Int, d: FloatArray): Float = asset.positions[v * 3] * d[0] + asset.positions[v * 3 + 1] * d[1] + asset.positions[v * 3 + 2] * d[2]
        fun along(v: Int): Float = (dot(v, axis) - low) / length
    }

    /** Where across a muscle an operation acts: 1 at its place, falling off over its width. */
    private class Across(m: Muscle, dx: Float, dy: Float, dz: Float, val at: Float, val width: Float) {
        private val d = floatArrayOf(dx * m.sign, dy, dz)

        init {
            // the muscles of the limbs run a little askew: without this "outer" would partly mean "lower"
            val askew = d[0] * m.axis[0] + d[1] * m.axis[1] + d[2] * m.axis[2]
            if (abs(m.axis[2]) > UPRIGHT && abs(askew) < ASKEW) for (k in 0 until 3) d[k] -= askew * m.axis[k]
        }

        private val everywhere = dx == 0f && dy == 0f && dz == 0f
        private val e = if (everywhere) floatArrayOf(0f, 1f) else m.extent(d)
        private val muscle = m
        fun share(v: Int): Float {
            if (everywhere) return 1f
            val q = (muscle.dot(v, d) - e[0]) / (e[1] - e[0]) * 2f - 1f
            val x = (q - at) / width
            return if ((at > 0.45f && x > 0f) || (at < -0.45f && x < 0f)) 1f else exp(-x * x)
        }
    }

    private val muscles = HashMap<String, Muscle>()
    private val shares = HashMap<String, FloatArray>()

    private fun muscle(form: MuscleForm, side: String): Muscle = muscles.getOrPut(form.stems.joinToString() + side) { Muscle(form.stems, side) }

    /** Adds what [shape] changes to [out]; [w] are the weights the muscles have grown by. */
    fun add(shape: MuscleFormShape, w: FloatArray, floor: (Int) -> Float, out: FloatArray) {
        for (form in MuscleForm.entries) for (side in SIDES) {
            val x = shape.value(form, side == "_left")
            if (x == 0f) continue
            if (form.ops[0] === FormOp.Gap) {
                if (form == GAP.firstOrNull { shape.value(it, side == "_left") != 0f }) gap(shape, side, out)
                continue
            }
            for ((i, op) in form.ops.withIndex()) when (op) {
                is FormOp.Slide -> slide(form, side, i, op, x, out)
                is FormOp.Border -> Unit
                is FormOp.Fill -> fill(form, side, i, op, x, w, floor, out)
                is FormOp.Furrow -> furrow(form, side, i, op, x, w, floor, out)
                is FormOp.Edge -> edge(form, side, op, x, out)
                is FormOp.Gap, is FormOp.Shaped -> Unit
                is FormOp.Peak -> peak(form, side, op, x, out)
                is FormOp.Rise -> rising(form, side, out) { _, up -> up * op.share * x }
            }
        }
    }

    private fun slide(form: MuscleForm, side: String, index: Int, op: FormOp.Slide, x: Float, out: FloatArray) {
        // muscles of a group that lie side by side (the forearm) slide each on its own line
        for (stem in form.stems) {
            val m = muscles.getOrPut("$stem$side") { Muscle(listOf(stem), side) }
            val count = m.parts.sumOf { it.vertexCount }
            val share = shares.getOrPut("${form.name}$side$index$stem") {
                val across = Across(m, op.dx, op.dy, op.dz, op.across, op.width)
                var i = 0
                val s = FloatArray(count)
                for (p in m.parts) for (v in p.vertexStart until p.vertexStart + p.vertexCount) {
                    val t = m.along(v)
                    // nothing moves at the attachments, and nothing may overtake what lies ahead of it
                    s[i++] = (if (t < op.at) ease(t / op.at) else ease((1f - t) / (1f - op.at))) * across.share(v)
                }
                s
            }
            val most = MOST_STRETCH * minOf(op.at, 1f - op.at)
            val far = (op.amount * x).coerceIn(-most, most) * m.length
            var i = 0
            for (p in m.parts) for (v in p.vertexStart until p.vertexStart + p.vertexCount) {
                val s = share[i++] * far
                for (k in 0 until 3) out[v * 3 + k] += s * m.axis[k]
            }
        }
    }

    private fun fill(form: MuscleForm, side: String, index: Int, op: FormOp.Fill, x: Float, w: FloatArray, floor: (Int) -> Float, out: FloatArray) {
        val m = muscle(form, side)
        val own = set.channels.filter { it.hyper != null && takesPart(it, form, side, op) }
        val found = own.map { c ->
            val h = c.hyper!!
            shares.getOrPut("${form.name}$side$index#${c.index}") {
                val across = Across(m, op.dx, op.dy, op.dz, op.across, op.width)
                val s = FloatArray(h.count) { i ->
                    val v = h.vertex[i]
                    val t = (m.along(v) - op.at) / op.length
                    exp(-t * t) * across.share(v)
                }
                val mean = mean(form, side, index, op, m, across)
                for (i in s.indices) s[i] -= mean
                s
            }
        }
        for ((n, c) in own.withIndex()) {
            val h = c.hyper!!
            val share = found[n]
            // a bigger muscle differs by more, and nothing gets thinner than a starved one
            val grown = w[c.index]
            val a = (op.amount * FILL / most(form, side, index)).coerceAtMost(FILL_WEIGHT) * x * (1f + 1.6f * grown.coerceAtLeast(0f))
            val least = -(grown + floor(c.index)) * 0.95f
            for (i in 0 until h.count) {
                val f = (a * share[i]).coerceAtLeast(least)
                val o = h.vertex[i] * 3
                out[o] += f * h.delta[i * 3]
                out[o + 1] += f * h.delta[i * 3 + 1]
                out[o + 2] += f * h.delta[i * 3 + 2]
            }
        }
    }

    private fun takesPart(c: BodyMorphChannel, form: MuscleForm, side: String, op: FormOp.Fill): Boolean =
        c.name.endsWith(side) && BodyRig.stem(c.name) in form.stems && (op.spared.isEmpty() || !c.name.startsWith(op.spared))

    private fun peak(form: MuscleForm, side: String, op: FormOp.Peak, x: Float, out: FloatArray) {
        val to = op.at + op.amount * x
        val spread = 2f * op.width * op.width
        rising(form, side, out) { v, up ->
            val a = abs(asset.positions[v * 3])
            up * (exp(((a - op.at) * (a - op.at) - (a - to) * (a - to)) / spread).coerceIn(PEAK_LEAST, PEAK_MOST) - 1f)
        }
    }

    /** Lifts every vertex of a muscle by what [more] makes of its place and of how far it has risen, which is at least the resting rise. */
    private inline fun rising(form: MuscleForm, side: String, out: FloatArray, more: (Int, Float) -> Float) {
        val parts = muscle(form, side).parts
        val least = shares.getOrPut("rise ${form.stems.first()}$side") {
            val z = FloatArray(asset.vertexCount)
            for (c in set.channels) {
                val h = c.hyper ?: continue
                if (parts.any { it.name == c.name }) for (i in 0 until h.count) z[h.vertex[i]] += h.delta[i * 3 + 2]
            }
            parts.flatMap { p -> List(p.vertexCount) { (z[p.vertexStart + it] * FormOp.RESTING_RISE).coerceAtLeast(0f) } }.toFloatArray()
        }
        var i = 0
        for (p in parts) for (v in p.vertexStart until p.vertexStart + p.vertexCount) {
            val up = maxOf(out[v * 3 + 2], least[i++])
            if (up > 0f) out[v * 3 + 2] += more(v, up)
        }
    }

    private fun furrow(form: MuscleForm, side: String, index: Int, op: FormOp.Furrow, x: Float, w: FloatArray, floor: (Int) -> Float, out: FloatArray) {
        val m = muscle(form, side)
        val line = op.line
        // across the furrow, in the plane it is seen in
        val dz = line[line.size - 2] - line[0]
        val dq = line[line.size - 1] - line[1]
        val n = sqrt(dz * dz + dq * dq)
        val nz = -dq / n
        val nq = dz / n
        val share = shares.getOrPut("${form.name}$side$index") { apart(m, op, nz, nq) }
        val far = x * (if (x > 0f) op.more else op.less)
        if (far == 0f) return
        var i = 0
        for (p in m.parts) {
            val c = set.channels.firstOrNull { it.name == p.name }?.index
            val grown = if (c == null) 0f else w[c]
            // the furrows between bigger muscles are wider, starved ones have little to give
            val a = far * (if (c == null || grown >= 0f) 1f + grown else 1f + 0.35f * (grown / floor(c)).coerceAtLeast(-1f))
            for (v in p.vertexStart until p.vertexStart + p.vertexCount) {
                val s = share[i++] * a
                if (s == 0f) continue
                out[v * 3] += s * nq * m.sign
                out[v * 3 + 2] += s * nz
            }
        }
    }

    /** How far each place of a muscle goes when its heads part at a furrow: 1 where they meet, + on one side of it and - on the other. A head goes one way as a whole. */
    private fun apart(m: Muscle, op: FormOp.Furrow, nz: Float, nq: Float): FloatArray {
        val pos = asset.positions
        val line = op.line
        val segments = line.size / 2 - 1
        val count = m.parts.sumOf { it.vertexCount }
        val s = FloatArray(count)
        val over = FloatArray(count)
        val at = FloatArray(count)
        val up = FloatArray(count)
        val surface = FloatArray(STATIONS) { -Float.MAX_VALUE }
        val head = heads(m)
        val lean = FloatArray(count)
        var i = 0
        for (p in m.parts) for (v in p.vertexStart until p.vertexStart + p.vertexCount) {
            val z = pos[v * 3 + 2]
            val q = pos[v * 3] * m.sign
            var best = Float.MAX_VALUE
            var place = 0f
            for (k in 0 until segments) {
                val az = line[k * 2]
                val aq = line[k * 2 + 1]
                val lz = line[k * 2 + 2] - az
                val lq = line[k * 2 + 3] - aq
                val t = (((z - az) * lz + (q - aq) * lq) / (lz * lz + lq * lq)).coerceIn(0f, 1f)
                val ez = z - az - t * lz
                val eq = q - aq - t * lq
                val d = ez * ez + eq * eq
                if (d < best) {
                    best = d
                    place = (k + t) / segments
                    over[i] = ez * nz + eq * nq
                }
            }
            at[i] = place
            up[i] = if (op.face == Face.FRONT) -pos[v * 3 + 1] else pos[v * 3 + 1]
            if (best < BESIDE * BESIDE) (place * (STATIONS - 1)).roundToInt().let { surface[it] = maxOf(surface[it], up[i]) }
            s[i] = ease(1f - sqrt(best) / op.reach) * ease(place / LINE_END) * ease((1f - place) / LINE_END)
            lean[head[i]] += over[i] * s[i]
            i++
        }
        for (k in 1 until STATIONS) if (surface[k] == -Float.MAX_VALUE) surface[k] = surface[k - 1]
        for (k in STATIONS - 2 downTo 0) if (surface[k] == -Float.MAX_VALUE) surface[k] = surface[k + 1]
        for (k in s.indices) {
            val t = (at[k] * (STATIONS - 1)).coerceIn(0f, STATIONS - 1.001f)
            val top = surface[t.toInt()] + (surface[t.toInt() + 1] - surface[t.toInt()]) * (t - t.toInt())
            s[k] *= ease(1f - (top - up[k] - 0.15f * op.deep) / op.deep) * (if (lean[head[k]] < 0f) -1f else 1f)
        }
        return s
    }

    /** The number of the head each vertex of a muscle belongs to: what hangs together in the mesh, seams or not. */
    private fun heads(m: Muscle): IntArray {
        val pos = asset.positions
        val from = m.parts.minOf { it.vertexStart }
        val place = IntArray(m.parts.maxOf { it.vertexStart + it.vertexCount } - from)
        val up = IntArray(m.parts.sumOf { it.vertexCount }) { it }
        fun top(a: Int): Int {
            var b = a
            while (up[b] != b) { up[b] = up[up[b]]; b = up[b] }
            return b
        }
        var n = 0
        for (p in m.parts) {
            val seen = HashMap<Long, Int>()
            for (v in p.vertexStart until p.vertexStart + p.vertexCount) {
                fun q(c: Int) = ((pos[v * 3 + c] * 1e5f).roundToInt() + (1 shl 20)).toLong() and 0x1FFFFF
                place[v - from] = n
                val same = seen.getOrPut((q(0) shl 42) or (q(1) shl 21) or q(2)) { n }
                if (same != n) up[top(n)] = top(same)
                n++
            }
            for (t in p.triStart until p.triStart + p.triCount) {
                val a = place[asset.indices[t * 3] - from]
                up[top(place[asset.indices[t * 3 + 1] - from])] = top(a)
                up[top(place[asset.indices[t * 3 + 2] - from])] = top(a)
            }
        }
        return IntArray(up.size) { top(it) }
    }

    private val front: BodyWall by lazy(LazyThreadSafetyMode.PUBLICATION) { BodyWall(asset, setOf("rib_cage", "intercostals", "rectus_abdominis", "abdominal_obliques"), false) }
    private val back: BodyWall by lazy(LazyThreadSafetyMode.PUBLICATION) { BodyWall(asset, setOf("thoracic_spine", "lumbar_spine", "erector_spinae", "latissimus_dorsi", "rhomboids"), true) }

    private fun edge(form: MuscleForm, side: String, op: FormOp.Edge, x: Float, out: FloatArray) {
        val far = if (x < 0f) -x * op.less else x * op.more
        val m = muscle(form, side)
        for (p in m.parts) for (v in p.vertexStart until p.vertexStart + p.vertexCount) {
            val u = asset.positions[v * 3] * m.sign
            val z = asset.positions[v * 3 + 2]
            when (op.place) {
                EdgePlace.PECTORAL_LOWER -> {
                    val s = far * ease((1.335f - z) / 0.105f) * ease((0.175f - u) / 0.05f)
                    if (s == 0f) continue
                    out[v * 3 + 1] += front.at(u, z + s) - front.at(u, z)
                    out[v * 3 + 2] += s
                }
                EdgePlace.TRAPEZIUS_TIP -> {
                    val s = far * ease((1.345f - z) / 0.225f)
                    if (s == 0f) continue
                    out[v * 3 + 1] += back.at(u, z + s) - back.at(u, z) + LIFT * ease(s / 0.02f)
                    out[v * 3 + 2] += s
                }
                EdgePlace.RECTUS_INNER -> {
                    val s = far * LINEA.at(z) * ease((AbRelief.edge(z) - 0.004f - u) / (AbRelief.edge(z) - 0.008f))
                    out[v * 3] += s * m.sign
                }
            }
        }
    }

    private fun gap(shape: MuscleFormShape, side: String, out: FloatArray) {
        val left = side == "_left"
        val g = SternalGap(shape.value(MuscleForm.PECTORAL_GAP, left), shape.value(MuscleForm.PECTORAL_GAP_HEIGHT, left), shape.value(MuscleForm.PECTORAL_GAP_TAPER, left), FloatArray(GAP_POINTS.size) { shape.value(GAP_POINTS[it], left) })
        val m = muscle(MuscleForm.PECTORAL_GAP, side)
        for (p in m.parts) for (v in p.vertexStart until p.vertexStart + p.vertexCount) {
            val u = asset.positions[v * 3] * m.sign
            if (u >= SternalGap.REACH) continue
            val z = asset.positions[v * 3 + 2]
            val s = g.at(z) * ease((SternalGap.REACH - u) / (SternalGap.REACH - SternalGap.EDGE))
            out[v * 3] += s * m.sign
            out[v * 3 + 1] += front.at(u + s, z) - front.at(u, z)
        }
    }

    /** The largest displacement a fill makes per unit of weight. */
    private fun most(form: MuscleForm, side: String, index: Int): Float = shares.getOrPut("most ${form.name}$side$index") {
        var most = 1e-4f
        for (c in set.channels) {
            val h = c.hyper ?: continue
            val s = shares["${form.name}$side$index#${c.index}"] ?: continue
            for (i in 0 until h.count) {
                val d = sqrt(h.delta[i * 3] * h.delta[i * 3] + h.delta[i * 3 + 1] * h.delta[i * 3 + 1] + h.delta[i * 3 + 2] * h.delta[i * 3 + 2]) * s[i]
                if (d > most) most = d
            }
        }
        floatArrayOf(most)
    }[0]

    /** The average of an operation over the whole muscle, weighted by how much each place grows: taken off, the volume stays. */
    private fun mean(form: MuscleForm, side: String, index: Int, op: FormOp.Fill, m: Muscle, across: Across): Float = shares.getOrPut("mean ${form.name}$side$index") {
        var sum = 0.0
        var all = 1e-9
        for (c in set.channels) {
            val h = c.hyper ?: continue
            if (!takesPart(c, form, side, op)) continue
            for (i in 0 until h.count) {
                val d = abs(h.delta[i * 3]) + abs(h.delta[i * 3 + 1]) + abs(h.delta[i * 3 + 2])
                val t = (m.along(h.vertex[i]) - op.at) / op.length
                sum += (d * exp(-t * t) * across.share(h.vertex[i])).toDouble()
                all += d.toDouble()
            }
        }
        floatArrayOf((sum / all).toFloat())
    }[0]

    private fun ease(t: Float): Float = t.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }

    private companion object {
        val SIDES = listOf("_left", "_right")
        const val MOST_STRETCH = 0.42f

        /** how much lower and higher a place may get when a peak moves */
        const val PEAK_LEAST = 0.45f
        const val PEAK_MOST = 1.8f

        /** metres a fill of amount 1 makes, and the most weight it may put on a muscle to get there */
        const val FILL = 0.042f
        const val FILL_WEIGHT = 0.9f

        /** a muscle that runs this much along the body belongs to a limb, and is askew by no more than this */
        const val UPRIGHT = 0.9f
        const val ASKEW = 0.25f

        /** the share of a furrow's line over which it runs out at each end, how many places the surface is measured at along it and how far beside it */
        const val LINE_END = 0.25f
        const val STATIONS = 9
        const val BESIDE = 0.012f

        /** metres a muscle that slides over others is lifted, so that they do not show through it */
        const val LIFT = 0.0045f

        /** the points of the gap from the top of the breastbone to its lower end */
        val GAP_POINTS = listOf(MuscleForm.PECTORAL_GAP_TOP, MuscleForm.PECTORAL_GAP_UPPER, MuscleForm.PECTORAL_GAP_MIDDLE, MuscleForm.PECTORAL_GAP_LOWER, MuscleForm.PECTORAL_GAP_BOTTOM)
        val GAP = listOf(MuscleForm.PECTORAL_GAP, MuscleForm.PECTORAL_GAP_HEIGHT, MuscleForm.PECTORAL_GAP_TAPER) + GAP_POINTS

        /** how much of its widening the linea alba shows at each height: most a little above the navel, none at the pubis */
        val LINEA = HeightCurve(floatArrayOf(0.90f, 0.98f, 1.03f, 1.08f, 1.14f, 1.25f), floatArrayOf(0f, 0.25f, 0.65f, 1f, 0.9f, 0.6f))
    }
}

/** A value that changes with the height on the resting model. */
private class HeightCurve(private val z: FloatArray, private val value: FloatArray) {
    fun at(h: Float): Float {
        if (h <= z[0]) return value[0]
        for (i in 1 until z.size) if (h <= z[i]) {
            val t = (h - z[i - 1]) / (z[i] - z[i - 1])
            return value[i - 1] + (value[i] - value[i - 1]) * t * t * (3f - 2f * t)
        }
        return value.last()
    }
}

/**
 * How far the inner edge of the chest muscle moves away from the middle at each height: [gap] opens or closes it along the whole breastbone, [height] says where the
 * two sides come closest [taper] opens it towards its lower (+) or upper (-) end and [points] widen or close it place by place. The muscle arises from its half of the front of the breastbone, so the edge
 * runs between the middle and the side of that bone.
 */
private class SternalGap(private val gap: Float, private val height: Float, private val taper: Float, private val points: FloatArray) {
    /** What the points say at [q], from -1 at the lower end to 1 at the upper one. */
    private fun point(q: Float): Float {
        val t = ((1f - q) * 0.5f).coerceIn(0f, 1f) * (points.size - 1)
        val i = t.toInt().coerceAtMost(points.size - 2)
        val s = t - i
        return points[i] + (points[i + 1] - points[i]) * s * s * (3f - 2f * s)
    }

    fun at(z: Float): Float {
        // -1 at the lower end of the bone, 1 at the upper
        val q = ((z - MIDDLE) / HALF).coerceIn(-1.2f, 1.2f)
        val here = gap + point(q)
        val even = if (here > 0f) here * WIDE else here * NARROW
        val slope = abs(taper) * TAPER * (1f - q * (if (taper > 0f) 1f else -1f)).coerceAtLeast(0f) * 0.5f
        val d = (q - 0.55f * height) / 0.62f
        val near = exp(-d * d)
        val waist = abs(height) * (WAIST * (1f - near) - (NARROW + even.coerceAtLeast(0f) * 0.6f) * near)
        // the origin on the collarbone varies less than the one on the breastbone
        val s = (even + slope + waist) * (1f - 0.45f * ((z - 1.365f) / 0.035f).coerceIn(0f, 1f))
        if (s < 0f) return s.coerceAtLeast(-NARROW)
        return MOST * (1f - exp(-s / MOST * (1f + 0.5f * s / MOST)))
    }

    companion object {
        const val EDGE = 0.006f
        const val REACH = 0.115f
        private const val MIDDLE = 1.307f
        private const val HALF = 0.062f
        private const val WIDE = 0.017f

        /** more than there is room for: the deformer holds back what comes near the middle, and the two edges end up a few millimetres apart */
        private const val NARROW = 0.0115f

        private const val TAPER = 0.018f
        private const val WAIST = 0.011f
        private const val MOST = 0.019f
    }
}

/** The surface a flat muscle glides on, as its depth over height and distance from the middle: what slides over it keeps its distance to it. */
private class BodyWall(asset: BodyAsset, stems: Set<String>, back: Boolean) {
    private val y = FloatArray(ROWS * COLUMNS)

    init {
        val none = Float.MAX_VALUE
        y.fill(none)
        val pos = asset.positions
        val sign = if (back) -1f else 1f
        fun put(px: Float, py: Float, pz: Float) {
            // only the side that faces out
            if ((py - 0.03f) * sign > -0.02f) return
            val c = (abs(px) / CELL).toInt()
            val r = ((pz - LOW) / CELL).toInt()
            if (pz < LOW || c >= COLUMNS || r >= ROWS) return
            y[r * COLUMNS + c] = minOf(y[r * COLUMNS + c], py * sign)
        }
        for (p in asset.parts) if (BodyRig.stem(p.name) in stems) for (t in p.triStart until p.triStart + p.triCount) {
            val a = asset.indices[t * 3] * 3
            val b = asset.indices[t * 3 + 1] * 3
            val c = asset.indices[t * 3 + 2] * 3
            put(pos[a], pos[a + 1], pos[a + 2])
            put((pos[a] + pos[b]) / 2f, (pos[a + 1] + pos[b + 1]) / 2f, (pos[a + 2] + pos[b + 2]) / 2f)
            put((pos[c] + pos[b]) / 2f, (pos[c + 1] + pos[b + 1]) / 2f, (pos[c + 2] + pos[b + 2]) / 2f)
            put((pos[a] + pos[b] + pos[c]) / 3f, (pos[a + 1] + pos[b + 1] + pos[c + 1]) / 3f, (pos[a + 2] + pos[b + 2] + pos[c + 2]) / 3f)
        }
        // holes take the mean of their neighbours, then everything is smoothed
        repeat(SMOOTH) {
            val old = y.copyOf()
            for (r in 0 until ROWS) for (c in 0 until COLUMNS) {
                var sum = 0f
                var n = 0
                for (i in -1..1) for (j in -1..1) {
                    val q = old[(r + i).coerceIn(0, ROWS - 1) * COLUMNS + abs(c + j).coerceAtMost(COLUMNS - 1)]
                    if (q != none) { sum += q; n++ }
                }
                if (n > 0) y[r * COLUMNS + c] = sum / n
            }
        }
        for (i in y.indices) y[i] = if (y[i] == none) 0f else y[i] * sign
    }

    fun at(x: Float, z: Float): Float {
        val c = (abs(x) / CELL - 0.5f).coerceIn(0f, COLUMNS - 1.001f)
        val r = ((z - LOW) / CELL - 0.5f).coerceIn(0f, ROWS - 1.001f)
        val i = r.toInt() * COLUMNS + c.toInt()
        val s = c - c.toInt()
        val t = r - r.toInt()
        return (y[i] * (1f - s) + y[i + 1] * s) * (1f - t) + (y[i + COLUMNS] * (1f - s) + y[i + COLUMNS + 1] * s) * t
    }

    private companion object {
        const val CELL = 0.007f
        const val LOW = 1.0f
        const val ROWS = 64
        const val COLUMNS = 28
        const val SMOOTH = 3
    }
}

/**
 * How much of every vertex is tendon on a given shape. Most of it is in the asset and moves with its muscle; the borders of the two large tendon sheets and the lines
 * across the abs differ from body to body and are drawn here.
 */
internal object BodyTendons {
    /** What reaches up under the chest muscle to the lower end of the breastbone. */
    private val UNDER_CHEST = setOf("rectus_abdominis", "transversus_abdominis", "diaphragm")

    private val LAT_Z = floatArrayOf(0.95f, 1.00f, 1.06f, 1.12f, 1.18f, 1.21f)
    private val LAT_X = floatArrayOf(0.155f, 0.128f, 0.098f, 0.066f, 0.030f, 0.0f)

    fun of(asset: BodyAsset, shape: BodyShape): FloatArray? {
        val out = asset.extra?.tendon?.copyOf() ?: return null
        asset.upperArm.tendon(out, shape.forms)
        val share = asset.extra.abShare
        val pos = asset.positions
        if (share != null) {
            val relief = AbRelief(shape.abs)
            for (v in share.indices) if (share[v] > 0f) {
                relief.at(pos[v * 3], pos[v * 3 + 2])
                out[v] = maxOf(out[v], relief.tendon * share[v])
            }
        }
        for (part in asset.parts) {
            val stem = BodyRig.stem(part.name)
            val gap = stem == "intercostals"
            if (!gap && stem !in UNDER_CHEST) continue
            for (v in part.vertexStart until part.vertexStart + part.vertexCount) {
                if (pos[v * 3 + 1] > 0f) continue
                val u = abs(pos[v * 3])
                // between the cartilages of the ribs the muscle is a membrane, and what ends at the tip of the breastbone does so as tendon
                val sheet = if (gap) ease((0.105f - u) / 0.03f) else ease((0.06f - u) / 0.02f) * ease((pos[v * 3 + 2] - 1.222f) / 0.012f)
                if (sheet > out[v]) out[v] = sheet
            }
        }
        for (part in asset.parts) {
            val left = part.name.endsWith("_left")
            val form = when (BodyRig.stem(part.name)) {
                "latissimus_dorsi" -> MuscleForm.LATISSIMUS_LOWER
                "abdominal_obliques" -> MuscleForm.OBLIQUE_LOWER
                else -> continue
            }
            val x = shape.forms.value(form, left)
            if (x == 0f) continue
            val shift = x * form.ops.sumOf { (it as? FormOp.Border)?.amount?.toDouble() ?: 0.0 }.toFloat()
            for (v in part.vertexStart until part.vertexStart + part.vertexCount) {
                val u = abs(pos[v * 3])
                val y = pos[v * 3 + 1]
                val z = pos[v * 3 + 2]
                out[v] = if (form == MuscleForm.LATISSIMUS_LOWER) {
                    val line = lat(z) - shift
                    ease((line - u + 0.0035f * sin(pos[v * 3] * 260f) + 0.0035f * sin(y * 230f + 1f)) / 0.014f + 0.5f) * ease(y / 0.02f)
                } else {
                    // the strip beside the abs stays, only the lower border moves
                    val beside = 1f - ease((u - AbRelief.edge(z) - 0.007f) / 0.009f)
                    val low = 0.985f - shift - 0.35f * (u - 0.075f) + 0.012f * sin(u * 95f + 1f)
                    if (y < 0f) maxOf(beside * ease((1.26f - z) / 0.01f), ease((low - z) / 0.016f + 0.5f)) else 0f
                }
            }
        }
        return out
    }

    private fun lat(z: Float): Float {
        if (z <= LAT_Z[0]) return LAT_X[0]
        for (i in 1 until LAT_Z.size) if (z <= LAT_Z[i]) return LAT_X[i - 1] + (LAT_X[i] - LAT_X[i - 1]) * (z - LAT_Z[i - 1]) / (LAT_Z[i] - LAT_Z[i - 1])
        return LAT_X.last()
    }

    private fun ease(t: Float): Float = t.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
}
