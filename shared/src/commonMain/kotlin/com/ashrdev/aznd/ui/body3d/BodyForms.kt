package com.ashrdev.aznd.ui.body3d

import kotlin.math.abs
import kotlin.math.exp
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

    /** Moves flesh from the rest of the muscle to a place on it ([amount] metres where it is most, on the resting model): size stays, only the shape changes. */
    class Fill(val amount: Float, val at: Float, val length: Float, val dx: Float = 0f, val dy: Float = 0f, val dz: Float = 0f, val across: Float = 0f, val width: Float = 9f) : FormOp()

    /** Moves the place where a muscle rises highest sideways by [amount] metres; it is [at] metres from the middle of the body and [width] wide. What has not grown has no peak to move. */
    class Peak(val amount: Float, val at: Float, val width: Float) : FormOp()

    /** Lets everything that grew upwards rise by this share more or less, so that the whole line gets steeper or flatter. */
    class Rise(val share: Float) : FormOp()
}

/**
 * Every way a muscle can be shaped that its size does not say: where its belly ends, where it is fullest, which head leads. Attachments never leave the bone.
 * A value runs from -1 ([less]) over 0 (the model) to 1 ([more]). [innate] forms are given by birth, the others also answer to training.
 */
enum class MuscleForm(val term: String, val muscle: String, val less: String, val more: String, val innate: Boolean, internal val stems: List<String>, internal vararg val ops: FormOp) {
    BICEPS_DISTAL("Distal musculotendinous junction", "Biceps brachii", "Long tendon, gap at the elbow", "Belly runs to the elbow", true, listOf("biceps_brachii"), FormOp.Slide(0.085f, 0.76f), FormOp.Fill(-0.05f, 0.5f, 0.16f)),
    BICEPS_PEAK("Belly peak", "Biceps brachii", "Long and flat", "Short and high", true, listOf("biceps_brachii"), FormOp.Fill(0.22f, 0.52f, 0.15f)),
    BICEPS_HEADS("Head balance", "Biceps brachii", "Short head fuller", "Long head fuller", false, listOf("biceps_brachii"), FormOp.Fill(0.16f, 0.52f, 0.4f, dx = 1f, across = 0.7f, width = 0.7f)),
    BRACHIALIS_LATERAL("Lateral prominence", "Brachialis", "Hidden under the biceps", "Stands out beside the biceps", false, listOf("brachialis"), FormOp.Fill(0.2f, 0.55f, 0.35f, dx = 1f, across = 0.8f, width = 0.7f)),
    TRICEPS_DISTAL("Distal musculotendinous junction", "Triceps brachii", "Long flat tendon", "Belly runs low", true, listOf("triceps_brachii"), FormOp.Slide(0.08f, 0.74f)),
    TRICEPS_LONG_HEAD("Long head fullness", "Triceps brachii", "Flat inner side", "Full, hangs low", false, listOf("triceps_brachii"), FormOp.Fill(0.18f, 0.42f, 0.3f, dx = -1f, across = 0.75f, width = 0.7f)),
    TRICEPS_LATERAL_HEAD("Lateral head fullness", "Triceps brachii", "Flat outer side", "Sharp outer sweep", false, listOf("triceps_brachii"), FormOp.Fill(0.18f, 0.4f, 0.24f, dx = 1f, across = 0.75f, width = 0.6f)),
    TRICEPS_MEDIAL_HEAD("Medial head extent", "Triceps brachii", "Small", "Bulges above the elbow", true, listOf("triceps_brachii"), FormOp.Fill(0.15f, 0.72f, 0.12f, dx = -1f, across = 0.5f, width = 0.8f)),

    FOREARM_DISTAL("Distal musculotendinous junctions", "Forearm", "Long tendons, thin wrist", "Bellies run to the wrist", true, listOf("forearm_extensors", "wrist_flexors", "finger_flexors", "brachioradialis"), FormOp.Slide(0.075f, 0.46f)),
    BRACHIORADIALIS_ORIGIN("Origin height", "Brachioradialis", "Starts low", "Climbs up the humerus", true, listOf("brachioradialis"), FormOp.Slide(-0.06f, 0.24f)),
    FOREARM_FLEXORS("Flexor fullness", "Wrist flexors", "Low on the belly", "Full near the elbow", false, listOf("wrist_flexors", "finger_flexors"), FormOp.Fill(0.18f, 0.25f, 0.15f)),
    FOREARM_EXTENSORS("Extensor fullness", "Forearm extensors", "Low on the belly", "Full near the elbow", false, listOf("forearm_extensors"), FormOp.Fill(0.18f, 0.25f, 0.15f)),

    DELTOID_INSERTION("Distal extent", "Deltoid", "Short round cap", "Long taper", true, listOf("deltoid"), FormOp.Slide(0.075f, 0.62f)),
    DELTOID_ROUNDNESS("Cap roundness", "Deltoid", "Sloping", "Round", false, listOf("deltoid"), FormOp.Fill(0.14f, 0.42f, 0.22f)),
    DELTOID_BALANCE("Anterior-posterior balance", "Deltoid", "Front leads", "Rear leads", false, listOf("deltoid"), FormOp.Fill(0.14f, 0.45f, 0.5f, dy = 1f, across = 0.8f, width = 0.7f)),
    DELTOID_LATERAL("Lateral projection", "Deltoid", "Narrow", "Wide", false, listOf("deltoid"), FormOp.Fill(0.13f, 0.45f, 0.4f, dx = 1f, across = 0.9f, width = 0.6f)),

    PECTORAL_MEDIAL("Sternal fullness", "Pectoralis major", "Hollow by the sternum", "Full to the sternum", true, listOf("pectoralis_major"), FormOp.Fill(0.16f, 0.16f, 0.14f)),
    PECTORAL_LATERAL("Lateral fullness", "Pectoralis major", "Tapers early", "Full to the armpit", true, listOf("pectoralis_major"), FormOp.Fill(0.15f, 0.62f, 0.15f)),
    PECTORAL_CLAVICULAR("Clavicular-sternal balance", "Pectoralis major", "Lower chest leads", "Upper chest leads", false, listOf("pectoralis_major"), FormOp.Fill(0.15f, 0.4f, 0.5f, dz = 1f, across = 0.7f, width = 0.65f)),
    PECTORAL_LOWER_BORDER("Inferior border", "Pectoralis major", "Soft, sloping", "Full, sharp line", false, listOf("pectoralis_major"), FormOp.Fill(0.16f, 0.35f, 0.4f, dz = -1f, across = 0.75f, width = 0.35f)),

    TRAPEZIUS_SLOPE("Descending part", "Trapezius", "Flat shoulder line", "Steep, high yoke", false, listOf("trapezius"), FormOp.Rise(0.24f)),
    TRAPEZIUS_PEAK("Peak position", "Trapezius", "Beside the neck", "Out towards the shoulder", true, listOf("trapezius"), FormOp.Peak(0.032f, 0.075f, 0.05f)),
    TRAPEZIUS_MIDDLE("Transverse part", "Trapezius", "Thin mid back", "Thick mid back", false, listOf("trapezius"), FormOp.Fill(0.15f, 0.5f, 0.5f, dz = 1f, across = 0.05f, width = 0.35f)),
    TRAPEZIUS_LOWER("Ascending part", "Trapezius", "Ends high", "Reaches far down", true, listOf("trapezius"), FormOp.Fill(0.17f, 0.4f, 0.5f, dz = -1f, across = 0.6f, width = 0.35f)),
    LATISSIMUS_LOWER("Inferior extent of the belly", "Latissimus dorsi", "High, long lumbar sheet", "Low, runs to the waist", true, listOf("latissimus_dorsi"), FormOp.Border(0.032f), FormOp.Fill(0.1f, 0.35f, 0.16f)),
    LATISSIMUS_WIDTH("Lateral flare", "Latissimus dorsi", "Narrow", "Wide", false, listOf("latissimus_dorsi"), FormOp.Fill(0.14f, 0.6f, 0.3f, dx = 1f, across = 0.6f, width = 0.5f)),
    LATISSIMUS_WIDEST("Widest point", "Latissimus dorsi", "Low", "High, near the armpit", true, listOf("latissimus_dorsi"), FormOp.Fill(0.14f, 0.72f, 0.16f)),
    TERES_MAJOR("Prominence", "Teres major", "Flat near the arm", "Round bulge", false, listOf("teres_major"), FormOp.Fill(0.2f, 0.45f, 0.2f)),
    ERECTOR_LUMBAR("Lumbar fullness", "Erector spinae", "Full higher up", "Thick lumbar columns", false, listOf("erector_spinae"), FormOp.Fill(0.18f, 0.12f, 0.16f)),
    OBLIQUE_LOWER("Lower muscular border", "External oblique", "High, wide aponeurosis", "Low, over the hip bone", true, listOf("abdominal_obliques"), FormOp.Border(0.03f)),
    OBLIQUE_FLANK("Flank fullness", "External oblique", "Straight flank", "Full flank over the crest", false, listOf("abdominal_obliques"), FormOp.Fill(0.16f, 0.55f, 0.25f, dx = 1f, across = 0.8f, width = 0.5f)),
    SERRATUS_SLIPS("Lower slips", "Serratus anterior", "Upper slips lead", "Lower slips lead", true, listOf("serratus_anterior"), FormOp.Fill(0.2f, 0.4f, 0.6f, dz = -1f, across = 0.55f, width = 0.5f)),

    GLUTEUS_MAXIMUS_HEIGHT("Vertical fullness", "Gluteus maximus", "Lower part leads", "Upper shelf", false, listOf("gluteus_maximus"), FormOp.Fill(0.17f, 0.45f, 0.6f, dz = 1f, across = 0.6f, width = 0.55f)),
    GLUTEUS_MAXIMUS_PROJECTION("Projection", "Gluteus maximus", "Flat and wide", "Round", false, listOf("gluteus_maximus"), FormOp.Fill(0.18f, 0.42f, 0.25f)),
    GLUTEUS_MEDIUS_FILL("Lateral fullness", "Gluteus medius", "Dip above the hip joint", "Filled", false, listOf("gluteus_medius_minimus"), FormOp.Fill(0.18f, 0.62f, 0.25f)),

    VASTUS_MEDIALIS_DISTAL("Distal extent", "Vastus medialis", "Ends high above the patella", "Low teardrop", true, listOf("quadriceps"), FormOp.Slide(0.05f, 0.8f, dx = -1f, across = 0.7f, width = 0.6f)),
    VASTUS_MEDIALIS_FULLNESS("Teardrop fullness", "Vastus medialis", "Flat", "Bulbous", false, listOf("quadriceps"), FormOp.Fill(0.18f, 0.76f, 0.1f, dx = -1f, across = 0.7f, width = 0.55f)),
    VASTUS_LATERALIS_SWEEP("Outer sweep", "Vastus lateralis", "Straight outer line", "Curved outer line", false, listOf("quadriceps"), FormOp.Fill(0.16f, 0.45f, 0.22f, dx = 1f, across = 0.75f, width = 0.55f)),
    VASTUS_LATERALIS_HEIGHT("Height of the sweep", "Vastus lateralis", "Low, near the knee", "High", true, listOf("quadriceps"), FormOp.Fill(0.14f, 0.28f, 0.14f, dx = 1f, across = 0.75f, width = 0.6f)),
    RECTUS_FEMORIS_DISTAL("Distal musculotendinous junction", "Rectus femoris", "Long tendon", "Belly runs low", true, listOf("quadriceps"), FormOp.Slide(0.05f, 0.7f, dx = 1f, across = 0.1f, width = 0.35f)),
    HAMSTRING_DISTAL("Distal musculotendinous junctions", "Hamstrings", "High, long cords", "Low, full to the knee", true, listOf("hamstrings"), FormOp.Slide(0.08f, 0.74f)),
    HAMSTRING_HEIGHT("Proximal-distal fullness", "Hamstrings", "Full low", "Full high", false, listOf("hamstrings"), FormOp.Fill(0.15f, 0.3f, 0.18f)),
    HAMSTRING_BALANCE("Medial-lateral balance", "Hamstrings", "Inner side leads", "Outer side leads", false, listOf("hamstrings"), FormOp.Fill(0.14f, 0.5f, 0.5f, dx = 1f, across = 0.7f, width = 0.7f)),
    ADDUCTOR_HEIGHT("Height of the mass", "Adductors", "Carries down to the knee", "High in the groin", true, listOf("adductors"), FormOp.Fill(0.16f, 0.25f, 0.2f)),

    GASTROCNEMIUS_DISTAL("Musculotendinous junction", "Gastrocnemius", "High calf, long Achilles tendon", "Low calf", true, listOf("gastrocnemius"), FormOp.Slide(0.1f, 0.68f)),
    GASTROCNEMIUS_PEAK("Belly peak", "Gastrocnemius", "Long and flat", "Round", true, listOf("gastrocnemius"), FormOp.Fill(0.18f, 0.55f, 0.15f)),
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
            for ((i, op) in form.ops.withIndex()) when (op) {
                is FormOp.Slide -> slide(form, side, i, op, x, out)
                is FormOp.Border -> Unit
                is FormOp.Fill -> fill(form, side, i, op, x, w, floor, out)
                is FormOp.Peak -> peak(form, side, op, x, out)
                is FormOp.Rise -> for (p in muscle(form, side).parts) for (v in p.vertexStart until p.vertexStart + p.vertexCount) if (out[v * 3 + 2] > 0f) out[v * 3 + 2] *= 1f + op.share * x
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
        val own = set.channels.filter { it.hyper != null && it.name.endsWith(side) && BodyRig.stem(it.name) in form.stems }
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

    private fun peak(form: MuscleForm, side: String, op: FormOp.Peak, x: Float, out: FloatArray) {
        val to = op.at + op.amount * x
        val spread = 2f * op.width * op.width
        for (p in muscle(form, side).parts) for (v in p.vertexStart until p.vertexStart + p.vertexCount) {
            val up = out[v * 3 + 2]
            if (up <= 0f) continue
            val a = abs(asset.positions[v * 3])
            val f = exp(((a - op.at) * (a - op.at) - (a - to) * (a - to)) / spread).coerceIn(PEAK_LEAST, PEAK_MOST)
            out[v * 3 + 2] = up * f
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
            if (!c.name.endsWith(side) || BodyRig.stem(c.name) !in form.stems) continue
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
        const val FILL_WEIGHT = 0.5f
    }
}

/**
 * How much of every vertex is tendon on a given shape. Most of it is in the asset and moves with its muscle; the borders of the two large tendon sheets and the lines
 * across the abs differ from body to body and are drawn here.
 */
internal object BodyTendons {
    private val LAT_Z = floatArrayOf(0.95f, 1.00f, 1.06f, 1.12f, 1.18f, 1.21f)
    private val LAT_X = floatArrayOf(0.155f, 0.128f, 0.098f, 0.066f, 0.030f, 0.0f)

    fun of(asset: BodyAsset, shape: BodyShape): FloatArray? {
        val out = asset.extra?.tendon?.copyOf() ?: return null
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
