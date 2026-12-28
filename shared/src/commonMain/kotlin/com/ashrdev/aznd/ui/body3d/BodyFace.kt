package com.ashrdev.aznd.ui.body3d

import com.ashrdev.aznd.platform.AppAssets
import kotlin.math.max
import kotlin.math.sqrt

/**
 * What can be chosen about a face. Every control runs from [least] to 1 with 0 as it is; [low] and [high] name the ends and [hint] says in a line what it does.
 * [gain] is how many times the bundled shape the high end of the control is, and [back] the low end.
 */
enum class FaceControl(
    val label: String,
    val low: String,
    val high: String,
    val hint: String,
    internal val more: String,
    internal val less: String? = "",
    internal val gain: Float = 1f,
    internal val back: Float = gain
) {
    FULLNESS("Face fullness", "Lean", "Full", "How much soft tissue the whole face carries.", "full", gain = 0.7f, back = 0.8f),
    WIDTH("Face width", "Narrow", "Wide", "How broad the head is from side to side.", "width", gain = 0.5f, back = 0.5f),
    CHEEKS("Cheeks", "Hollow", "Round", "The soft part of the cheeks.", "cheek", gain = 0.8f, back = 0.8f),
    CHEEKBONES("Cheekbones", "Flat", "Marked", "How far the bones under the eyes stand out.", "bones", gain = 0.75f, back = 0.9f),
    JAW_WIDTH("Jaw width", "Narrow", "Wide", "The breadth of the lower face.", "jaw_width", gain = 1f, back = 1f),
    JAW_ANGLE("Jaw angle", "Soft", "Square", "How sharp the corner of the jaw is.", "jaw_angle", gain = 0.8f, back = 1f),
    CHIN("Chin", "Set back", "Forward", "How far the chin comes out.", "chin", gain = 0.45f, back = 0.8f),
    CHIN_HEIGHT("Chin height", "Short", "Long", "The distance from the lips to the tip of the chin.", "chin_height", gain = 0.4f, back = 0.8f),
    NOSE_WIDTH("Nose width", "Narrow", "Wide", "The breadth of the nose.", "nose_width", gain = 1.2f, back = 1.1f),
    NOSE_HEIGHT("Nose length", "Short", "Long", "The length of the nose from the brow down.", "nose_height", gain = 0.8f, back = 0.7f),
    NOSE_DEPTH("Nose depth", "Flat", "Projected", "How far the nose comes forward.", "nose_depth", gain = 0.45f, back = 0.55f),
    NOSE_BRIDGE("Nose bridge", "Curved in", "Curved out", "The line of the nose seen from the side.", "nose_bridge", gain = 0.5f, back = 0.4f),
    UPPER_LIP("Upper lip", "Thin", "Full", "The volume of the upper lip.", "lip_upper", gain = 1.1f, back = 1f),
    LOWER_LIP("Lower lip", "Thin", "Full", "The volume of the lower lip.", "lip_lower", gain = 1f, back = 1f),
    MOUTH_WIDTH("Mouth width", "Narrow", "Wide", "The distance between the corners of the mouth.", "mouth_width", gain = 1.1f, back = 1f),
    EYE_SIZE("Eye size", "Small", "Large", "The size of the eyes and of the lids round them.", "eye_size", gain = 0.8f, back = 0.8f),
    EYELID_FOLD("Eyelid fold", "Open corner", "Covered corner", "The fold of skin at the inner corner of the eyes.", "eye_fold", gain = 0.7f, back = 0.7f),
    BROW_ANGLE("Brow angle", "Level", "Raised", "The slant of the brow ridge towards the temples.", "brow", gain = 0.6f, back = 0.6f),
    HEAD_SHAPE("Head shape", "Round", "Square", "The outline of the head seen from the front.", "square", "round", gain = 0.4f, back = 0.6f),
    HEAD_OVAL("Oval head", "As it is", "Oval", "A longer outline that narrows to the chin.", "oval", null, gain = 0.6f, back = 0.6f),
    EARS("Ears", "Small", "Large", "The size of the ears.", "ears", gain = 0.8f, back = 0.8f),
    NECK("Neck", "Slim", "Thick", "The girth of the neck, on top of what the muscles give it.", "neck", gain = 0.9f, back = 0.9f);

    /** The end at the low side; a control without a second shape starts at 0. */
    val least: Float get() = if (less == null) 0f else -1f
}

/**
 * A face. [age] is in years, adults only. [mix] is the share of each of the three kinds of proportions, equal at first. [sliders] and [forms] hold for both sides unless
 * the left or right maps say otherwise. [development] is how far the bones have grown, from -1 for small ones to 1 for more than there is, a caricature.
 */
data class FaceShape(
    val age: Float = 30f,
    val mix: List<Float> = listOf(1f, 1f, 1f),
    val sliders: Map<FaceControl, Float> = emptyMap(),
    val leftSliders: Map<FaceControl, Float> = emptyMap(),
    val rightSliders: Map<FaceControl, Float> = emptyMap(),
    val forms: Map<FaceForm, Float> = emptyMap(),
    val leftForms: Map<FaceForm, Float> = emptyMap(),
    val rightForms: Map<FaceForm, Float> = emptyMap(),
    val development: Float = 0f
) {
    val isEven: Boolean get() = leftSliders.isEmpty() && rightSliders.isEmpty() && leftForms.isEmpty() && rightForms.isEmpty()

    fun value(c: FaceControl, left: Boolean): Float = (if (left) leftSliders[c] else rightSliders[c]) ?: sliders[c] ?: 0f

    fun value(f: FaceForm, left: Boolean): Float = (if (left) leftForms[f] else rightForms[f]) ?: forms[f] ?: 0f

    /** Whether the two sides have different values. */
    fun differs(c: FaceControl): Boolean = value(c, true) != value(c, false)

    fun differs(f: FaceForm): Boolean = value(f, true) != value(f, false)

    fun with(c: FaceControl, v: Float): FaceShape = copy(sliders = sliders + (c to v), leftSliders = leftSliders - c, rightSliders = rightSliders - c)

    fun with(f: FaceForm, v: Float): FaceShape = copy(forms = forms + (f to v), leftForms = leftForms - f, rightForms = rightForms - f)

    fun with(c: FaceControl, left: Boolean, v: Float): FaceShape = if (left) copy(leftSliders = leftSliders + (c to v)) else copy(rightSliders = rightSliders + (c to v))

    fun with(f: FaceForm, left: Boolean, v: Float): FaceShape = if (left) copy(leftForms = leftForms + (f to v)) else copy(rightForms = rightForms + (f to v))

    /** This face as [style] draws faces: wider eyes and a smaller nose the further it is from life. */
    internal fun drawnAs(style: RenderStyle): FaceShape {
        val much = when (style) {
            RenderStyle.ANIME -> 1f
            RenderStyle.STYLISED -> 0.45f
            else -> return this
        }
        fun more(at: Map<FaceForm, Float>, always: Boolean) = at + DRAWN.filterKeys { always || it in at }.mapValues { (f, v) -> ((at[f] ?: 0f) + v * much).coerceIn(-FaceForm.MOST, FaceForm.MOST) }
        fun size(at: Map<FaceControl, Float>, always: Boolean) = if (!always && FaceControl.EYE_SIZE !in at) at else at + (FaceControl.EYE_SIZE to ((at[FaceControl.EYE_SIZE] ?: 0f) + 0.8f * much).coerceIn(-1f, 1f))
        return copy(sliders = size(sliders, true), leftSliders = size(leftSliders, false), rightSliders = size(rightSliders, false), forms = more(forms, true), leftForms = more(leftForms, false), rightForms = more(rightForms, false))
    }

    /** Both sides at what lies between them. */
    fun synchronized(c: FaceControl): FaceShape = with(c, (value(c, true) + value(c, false)) / 2f)

    fun synchronized(f: FaceForm): FaceShape = with(f, (value(f, true) + value(f, false)) / 2f)

    companion object {
        const val YOUNGEST = 18f
        const val OLDEST = 90f
        val PROPORTIONS = listOf("Type A", "Type B", "Type C")
        private val DRAWN = mapOf(FaceForm.EYE_OPENING to 1.1f, FaceForm.EYE_LENGTH to 0.7f, FaceForm.NOSE_TIP_SIZE to -0.8f, FaceForm.NOSTRILS to -0.8f, FaceForm.NOSE_ROOT to -0.5f)
    }
}

/** How much of every vertex of the skin is lips, scalp, beard area and brows, 0 to 1. */
class FaceMasks(val lips: FloatArray, val scalp: FloatArray, val beard: FloatArray, val brows: FloatArray)

/** The bundled shapes of the face, on the corners of the cage of the skin. */
internal class FaceAsset(
    private val shapes: Map<String, Shape>,
    /** The corners of the lids round the left and the right eye. */
    private val lids: List<IntArray>,
    private val masks: List<ByteArray>
) {
    /** Offsets of corners [at], and how the middle of each eye moves and how much the eye grows: four numbers an eye. */
    class Shape(val at: IntArray, val by: FloatArray, val eyes: FloatArray)

    /** How much of each shape makes the [left] or right side of [face] on a body of [sex] with [fatPercent] of fat, whose muscle is [mass] from average to very much, 0 to 1. */
    fun weights(face: FaceShape, sex: Float, fatPercent: Float, mass: Float, left: Boolean = true): Map<String, Float> {
        val out = LinkedHashMap<String, Float>()
        fun put(name: String, by: Float) {
            if (by != 0f) out[name] = (out[name] ?: 0f) + by
        }
        val age = face.age.coerceIn(FaceShape.YOUNGEST, FaceShape.OLDEST)
        put("base", 1f)
        // the bundled shapes alone leave the chin too short and the nose too flat for a grown face
        for ((name, by) in GROWN) put(name, by.first + (by.second - by.first) * sex)
        put("woman", sex)
        put("age", (age - 30f) / 50f)
        // the usual face of a woman beyond that: a softer jaw and brow, fuller lips, a slimmer neck
        for ((name, by) in WOMAN) put(name, by * sex)
        val mix = face.mix.map { it.coerceAtLeast(0f) }
        val whole = mix.sum()
        if (whole > 0f && mix.size == 3) for ((i, name) in listOf("type_a", "type_b", "type_c").withIndex()) put(name, mix[i] / whole - 1f / 3f)
        for (control in FaceControl.entries) {
            val value = face.value(control, left)
            if (value == 0f || value.isNaN()) continue
            val v = value.coerceIn(control.least, 1f) * if (value > 0f) control.gain else control.back
            val less = control.less
            if (less == "") put(control.more + if (v > 0f) "+" else "-", if (v > 0f) v else -v)
            else if (v > 0f) put(control.more, v)
            else if (less != null) put(less, -v)
        }
        val grown = face.development.coerceIn(-1f, 1f)
        if (grown > 0f) {
            for ((name, by) in FaceForm.MAN_SHAPES) put(name, by * grown * (1f - sex))
            for ((name, by) in FaceForm.WOMAN_SHAPES) put(name, by * grown * sex)
        } else if (grown < 0f) for ((name, by) in FaceForm.SMALL_SHAPES) put(name, -by * grown)
        // what the body does to the face
        val fat = fatPercent - 8f * sex
        put("full+", ((fat - 18f) / 27f).coerceIn(0f, 1f))
        put("full-", ((16f - fat) / 11f).coerceIn(0f, 1f) * 0.8f)
        put("cheek+", ((fat - 20f) / 25f).coerceIn(0f, 1f) * 0.7f)
        put("cheek-", ((11f - fat) / 6f).coerceIn(0f, 1f) * 0.6f)
        put("double", (((fat - 26f) / 22f).coerceIn(0f, 1f) * (1f + 0.5f * ((age - 50f) / 30f).coerceIn(0f, 1f))).coerceAtMost(1.3f))
        put("jaw_angle+", 0.35f * mass)
        put("neck+", 0.2f * mass)
        // two that pull against each other cancel out, and no one of them goes far past its end
        for (name in out.keys.filter { it.endsWith("+") }) {
            val less = name.dropLast(1) + "-"
            val other = out[less] ?: continue
            val both = out.getValue(name) - other
            out[name] = max(0f, both)
            out[less] = max(0f, -both)
        }
        for ((name, by) in out.entries.map { it.key to it.value }) if (name != "base" && name != "woman") out[name] = by.coerceIn(-MOST, MOST)
        return out
    }

    /**
     * What [face] moves every corner of the cage of [skin] by, metres, the eyes included. The corners of the lids are kept off the eyes whatever is chosen.
     */
    fun cageDelta(skin: SkinAsset, face: FaceShape, sex: Float, fatPercent: Float, mass: Float): FloatArray {
        val out = FloatArray(skin.cageCount * 3)
        val eyes = FloatArray(8)
        make(skin, face, sex, fatPercent, mass, out, eyes)
        val plain = FaceShape(age = face.age, mix = face.mix)
        if (face != plain) {
            val usual = FloatArray(out.size)
            make(skin, plain, sex, fatPercent, mass, usual, FloatArray(8))
            FaceForms.of(skin).hold(out, usual)
        }
        for (side in 0..1) {
            val sign = if (side == 0) 1f else -1f
            val rest = floatArrayOf(EYE_X * sign, EYE_Y, EYE_Z)
            val middle = FloatArray(3) { rest[it] + eyes[side * 4 + it] }
            val grown = 1f + eyes[side * 4 + 3]
            for (v in 0 until skin.cageCount) if (skin.eye[v] && skin.cage[v * 3] * sign > 0f) {
                for (k in 0 until 3) out[v * 3 + k] = middle[k] - rest[k] + (skin.cage[v * 3 + k] - rest[k]) * (grown - 1f)
            }
            val clear = EYE_R * grown + CLEAR
            for (v in lids[side]) {
                var far = 0f
                val d = FloatArray(3) { k -> (skin.cage[v * 3 + k] + skin.womanCage[v * 3 + k] * sex + out[v * 3 + k] - middle[k]).also { far += it * it } }
                far = sqrt(far)
                if (far < clear && far > 1e-6f) for (k in 0 until 3) out[v * 3 + k] += d[k] * (clear / far - 1f)
            }
        }
        return out
    }

    private fun make(skin: SkinAsset, face: FaceShape, sex: Float, fatPercent: Float, mass: Float, out: FloatArray, eyes: FloatArray) {
        val left = weights(face, sex, fatPercent, mass)
        val right = if (face.isEven) left else weights(face, sex, fatPercent, mass, false)
        for (name in left.keys + right.keys) {
            val shape = shapes[name] ?: continue
            val a = left[name] ?: 0f
            val b = right[name] ?: 0f
            for (i in shape.at.indices) {
                val by = if (a == b) a else b + (a - b) * FaceForms.share(skin.cage[shape.at[i] * 3] * 1000f)
                for (k in 0 until 3) out[shape.at[i] * 3 + k] += shape.by[i * 3 + k] * by
            }
            for (k in 0 until 8) eyes[k] += shape.eyes[k] * if (k < 4) a else b
        }
        val grown = face.development.coerceIn(-1f, 1f)
        val usual = HashMap<FaceForm, Float>()
        fun put(all: List<Pair<FaceForm, Float>>, by: Float) {
            if (by != 0f) for ((form, much) in all) usual[form] = (usual[form] ?: 0f) + much * by
        }
        put(FaceForm.FEMALE, sex)
        put(FaceForm.MAN, max(0f, grown) * (1f - sex))
        put(FaceForm.WOMAN, max(0f, grown) * sex)
        put(FaceForm.SMALL, max(0f, -grown))
        FaceForms.of(skin).lay({ form, onLeft -> (usual[form] ?: 0f) + face.value(form, onLeft) }, left["chin_height+"] ?: 0f, out, eyes)
    }

    /** The masks for every vertex of [skin]. Corners after those of the masks lie on the trunk. */
    fun masks(skin: SkinAsset): FaceMasks {
        val n = skin.cageCount
        fun of(k: Int, v: Int) = masks[k].let { m -> if (v < m.size) (m[v].toInt() and 0xFF) / 255f else 0f }
        val three = skin.subdivision.apply(FloatArray(n * 3) { of(it % 3, it / 3) })
        val fourth = skin.subdivision.apply(FloatArray(n * 3) { if (it % 3 == 0) of(3, it / 3) else 0f })
        fun take(from: FloatArray, k: Int) = FloatArray(skin.count) { from[it * 3 + k].coerceIn(0f, 1f) }
        return FaceMasks(take(three, 0), take(three, 1), take(three, 2), take(fourth, 0))
    }

    companion object {
        /** The most of one bundled shape, whatever adds up to it. */
        private const val MOST = 1.9f

        /** What brings the face to the proportions measured on adults, a man and a woman. */
        private val GROWN = listOf("chin_height+" to (0.80f to 0.62f), "chin+" to (0.35f to 0.05f), "nose_depth+" to (0.95f to 0.75f), "eye_size+" to (0.75f to 0.40f))

        private val WOMAN = listOf(
            "jaw_angle-" to 0.65f, "jaw_width-" to 0.10f, "width-" to 0.12f, "brow+" to 0.35f, "cheek+" to 0.35f, "lip_upper+" to 0.6f, "lip_lower+" to 0.5f, "nose_width-" to 0.25f, "eye_size+" to 0.2f, "neck-" to 0.45f
        )

        /** The eyes of the skin as they are bundled: middle of the left one and radius, metres. */
        private const val EYE_X = 0.0325f
        private const val EYE_Y = -0.0655f
        private const val EYE_Z = 1.5925f
        private const val EYE_R = 0.0126f

        /** So far the lids stay off the eyes. */
        private const val CLEAR = 0.0004f

        private var cached: FaceAsset? = null

        /** Reads a file; call it off the main thread. */
        fun load(): FaceAsset = cached ?: parse(AppAssets.readBytes("body/body_face.bin")).also { cached = it }

        fun parse(bytes: ByteArray): FaceAsset {
            val r = LeReader(bytes)
            require(r.string(4) == "AZFC" && r.u16() == 1) { "not a face file" }
            val count = r.u16()
            val corners = r.i32()
            val shapes = HashMap<String, Shape>(count * 2)
            repeat(count) {
                val length = bytes[r.pos].toInt()
                r.pos += 1
                val name = r.string(length)
                val eyes = r.floats(8)
                val n = r.i32()
                val at = IntArray(n) { r.u16() }
                shapes[name] = Shape(at, FloatArray(n * 3) { r.i16() / 100000f }, eyes)
            }
            val lids = List(2) { r.i32().let { n -> IntArray(n) { r.u16() } } }
            val masks = List(4) { bytes.copyOfRange(r.pos, r.pos + corners).also { r.pos += corners } }
            return FaceAsset(shapes, lids, masks)
        }
    }
}
