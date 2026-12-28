package com.ashrdev.aznd.ui.body3d

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sqrt

/**
 * A soft brush on the resting head: what lies round ([x], [y], [z]) within about ([rx], [ry], [rz]) moves by ([dx], [dy], [dz]), all in millimetres. It works on
 * both sides, with x counted outwards from the middle; y points to the back.
 */
internal class FaceBrush(val x: Float, val y: Float, val z: Float, val rx: Float, val ry: Float, val rz: Float, val dx: Float, val dy: Float, val dz: Float)

/** What a [FaceForm] belongs to. */
enum class FaceBone(val label: String) { SKULL("Skull and forehead"), ORBITS("Eyes"), MIDFACE("Cheekbones and upper jaw"), NOSE("Nose"), MOUTH("Mouth"), JAW("Lower jaw and chin"), NECK("Under the jaw"), EARS("Ears") }

/**
 * The bones, angles and folds of a face one by one, made of brushes. A value goes from [least] to 1 for what is found in people; the engine takes up to [MOST] for
 * caricatures. Each has a left and a right side. [ball] moves the eye along with its lids: outwards, back and up, millimetres.
 */
enum class FaceForm(val label: String, val low: String, val high: String, val least: Float, val bone: FaceBone, internal val brushes: List<FaceBrush>, internal val ball: FloatArray? = null) {
    FOREHEAD("Forehead slope", "Upright", "Sloping", -1f, FaceBone.SKULL, listOf(FaceBrush(0f, -82f, 1662f, 52f, 40f, 26f, 0f, 6f, 0f))),
    FOREHEAD_HEIGHT("Forehead height", "Low", "High", -1f, FaceBone.SKULL, listOf(FaceBrush(0f, -70f, 1672f, 62f, 60f, 34f, 0f, -1f, 6f), FaceBrush(0f, 0f, 1705f, 75f, 90f, 30f, 0f, 0f, 5f))),
    FOREHEAD_WIDTH("Forehead width", "Narrow", "Wide", -1f, FaceBone.SKULL, listOf(FaceBrush(48f, -66f, 1650f, 26f, 34f, 28f, 3.4f, -1f, 0f))),
    FOREHEAD_BOSS("Forehead roundness", "Flat", "Domed", -1f, FaceBone.SKULL, listOf(FaceBrush(18f, -90f, 1650f, 30f, 24f, 22f, 0f, -4f, 0f))),
    BROW_RIDGE("Brow ridge", "Smooth", "Heavy", -1f, FaceBone.SKULL, listOf(FaceBrush(22f, -90f, 1612f, 20f, 20f, 7.5f, 0f, -3.6f, -1.2f))),
    TEMPLES("Temples", "Hollow", "Full", -1f, FaceBone.SKULL, listOf(FaceBrush(66f, -48f, 1624f, 16f, 30f, 20f, 3f, 0f, 0f))),
    SKULL_WIDTH("Skull width", "Narrow", "Wide", -1f, FaceBone.SKULL, listOf(FaceBrush(74f, 22f, 1655f, 34f, 60f, 46f, 5f, 0f, 0f))),
    SKULL_TOP("Crown", "Flat", "High", -1f, FaceBone.SKULL, listOf(FaceBrush(0f, 20f, 1712f, 60f, 62f, 24f, 0f, 0f, 7f))),
    SKULL_BACK("Back of the head", "Flat", "Round", -1f, FaceBone.SKULL, listOf(FaceBrush(0f, 108f, 1630f, 60f, 36f, 48f, 0f, 9f, 0f))),
    EYE_SPACING("Eye spacing", "Close", "Wide", -1f, FaceBone.ORBITS, listOf(FaceBrush(32.5f, -78f, 1592.5f, 17f, 30f, 13f, 2.6f, 0f, 0f)), floatArrayOf(2.6f, 0f, 0f)),
    EYE_HEIGHT("Eye height", "Low", "High", -1f, FaceBone.ORBITS, listOf(FaceBrush(32.5f, -78f, 1592.5f, 20f, 30f, 16f, 0f, 0f, 2.4f)), floatArrayOf(0f, 0f, 2.4f)),
    EYE_DEPTH("Eye depth", "Forward", "Deep set", -1f, FaceBone.ORBITS, listOf(FaceBrush(32.5f, -78f, 1592.5f, 15f, 30f, 11f, 0f, 2.2f, 0f)), floatArrayOf(0f, 2.2f, 0f)),
    EYE_OPENING("Eye opening", "Narrow", "Wide", -1f, FaceBone.ORBITS, listOf(FaceBrush(32.5f, -80f, 1597f, 11f, 12f, 4.5f, 0f, 0f, 2f), FaceBrush(32.5f, -80f, 1586.5f, 11f, 12f, 4f, 0f, 0f, -1.4f))),
    EYE_LENGTH("Eye length", "Short", "Long", -1f, FaceBone.ORBITS, listOf(FaceBrush(46f, -73f, 1591f, 6f, 14f, 6f, 2.6f, 0.6f, 0f), FaceBrush(20.5f, -76f, 1590.5f, 4.5f, 12f, 5f, -1.4f, 0f, 0f))),
    EYE_TILT("Eye tilt", "Down", "Up", -1f, FaceBone.ORBITS, listOf(FaceBrush(45.5f, -73f, 1591.5f, 7f, 14f, 7f, 0f, 0f, 3.2f), FaceBrush(20.5f, -76f, 1590.5f, 5f, 12f, 5f, 0f, 0f, -1.2f))),
    LID_DROOP("Upper lid", "Lifted", "Drooping", -1f, FaceBone.ORBITS, listOf(FaceBrush(33.5f, -80f, 1597f, 11f, 12f, 4.6f, 0f, -0.3f, -3f))),
    LOWER_LID("Lower lid", "Low", "Raised", -1f, FaceBone.ORBITS, listOf(FaceBrush(33.5f, -79f, 1586f, 11f, 12f, 4.6f, 0f, -0.3f, 2.4f))),
    LID_HOOD("Hooded lid", "Open", "Hooded", -1f, FaceBone.ORBITS, listOf(FaceBrush(37f, -84f, 1603.5f, 13f, 14f, 5f, 0f, -1.6f, -3f))),
    EYE_BAGS("Eye bags", "None", "Full", 0f, FaceBone.ORBITS, listOf(FaceBrush(33f, -84f, 1577.5f, 12f, 12f, 5f, 0f, -2f, -0.6f))),
    ZYGOMA_FORWARD("Cheekbone depth", "Flat", "Forward", -1f, FaceBone.MIDFACE, listOf(FaceBrush(46f, -72f, 1568f, 18f, 26f, 12f, 0f, -4f, 0.6f))),
    ZYGOMA_WIDTH("Cheekbone width", "Narrow", "Wide", -1f, FaceBone.MIDFACE, listOf(FaceBrush(63f, -48f, 1572f, 16f, 34f, 13f, 4.4f, 0f, 0f))),
    ZYGOMA_HEIGHT("Cheekbone height", "Low", "High", -1f, FaceBone.MIDFACE, listOf(FaceBrush(52f, -64f, 1566f, 22f, 30f, 14f, 0f, 0f, 4f))),
    FORWARD_GROWTH("Forward growth", "Set back", "Forward", -1f, FaceBone.MIDFACE, listOf(FaceBrush(0f, -100f, 1552f, 42f, 50f, 24f, 0f, -5f, 0f), FaceBrush(46f, -68f, 1567f, 22f, 30f, 14f, 0.8f, -3.5f, 1f), FaceBrush(0f, -90f, 1505f, 36f, 40f, 20f, 0f, -6f, 0f))),
    MIDFACE_LENGTH("Midface length", "Short", "Long", -1f, FaceBone.MIDFACE, listOf(FaceBrush(0f, -95f, 1535f, 60f, 60f, 20f, 0f, 0f, -4f), FaceBrush(0f, -85f, 1500f, 64f, 70f, 24f, 0f, 0f, -4f), FaceBrush(0f, -104f, 1562f, 16f, 24f, 9f, 0f, 0f, -2.6f))),
    PALATE("Palate width", "Narrow", "Wide", -1f, FaceBone.MIDFACE, listOf(FaceBrush(27f, -88f, 1534f, 18f, 30f, 15f, 2.6f, 0f, 0f), FaceBrush(38f, -72f, 1546f, 18f, 30f, 20f, 3f, 0f, 0f))),
    SMILE_FOLD("Smile folds", "None", "Deep", 0f, FaceBone.MIDFACE, listOf(FaceBrush(29f, -90f, 1547f, 3.4f, 12f, 11f, 0f, 2f, 0f), FaceBrush(35f, -86f, 1549f, 6f, 12f, 11f, 0f, -1f, 0f))),
    NOSE_TIP("Nose tip", "Down", "Up", -1f, FaceBone.NOSE, listOf(FaceBrush(0f, -112f, 1562f, 11f, 13f, 9f, 0f, -0.4f, 3.6f))),
    NOSE_TIP_SIZE("Nose tip size", "Fine", "Bulbous", -1f, FaceBone.NOSE, listOf(FaceBrush(6f, -109f, 1565f, 6f, 10f, 7f, 1.8f, -0.8f, 0f))),
    NOSE_HUMP("Nose hump", "Scooped", "Hump", -1f, FaceBone.NOSE, listOf(FaceBrush(0f, -102f, 1588f, 7f, 18f, 9f, 0f, -2.6f, 0f))),
    NOSE_ROOT("Nose bridge width", "Thin", "Broad", -1f, FaceBone.NOSE, listOf(FaceBrush(8f, -95f, 1591f, 7f, 20f, 15f, 2.4f, 0f, 0f))),
    NOSE_ROOT_DEPTH("Nose root", "Deep", "High", -1f, FaceBone.NOSE, listOf(FaceBrush(0f, -90f, 1604f, 11f, 18f, 9f, 0f, -3.4f, 0f))),
    NOSTRILS("Nostrils", "Narrow", "Flared", -1f, FaceBone.NOSE, listOf(FaceBrush(14.5f, -100f, 1557f, 7f, 14f, 6.5f, 2.6f, 0f, 0.4f))),
    NOSE_BEND("Nose bend", "Left", "Right", -1f, FaceBone.NOSE, emptyList()),
    PHILTRUM("Philtrum", "Flat", "Deep", 0f, FaceBone.MOUTH, listOf(FaceBrush(0f, -104f, 1543.5f, 3.2f, 12f, 6f, 0f, 1.8f, 0f))),
    MOUTH_HEIGHT("Mouth height", "Low", "High", -1f, FaceBone.MOUTH, listOf(FaceBrush(0f, -98f, 1532f, 34f, 34f, 13f, 0f, 0f, 3f))),
    MOUTH_FORWARD("Mouth depth", "Set back", "Forward", -1f, FaceBone.MOUTH, listOf(FaceBrush(0f, -100f, 1532f, 26f, 34f, 15f, 0f, -4f, 0f))),
    MOUTH_CORNERS("Mouth corners", "Down", "Up", -1f, FaceBone.MOUTH, listOf(FaceBrush(24f, -90f, 1531.5f, 8f, 20f, 7f, 0f, 0.4f, 2.8f))),
    LIP_BOW("Cupid’s bow", "Flat", "Sharp", -1f, FaceBone.MOUTH, listOf(FaceBrush(5.5f, -105f, 1540f, 3.6f, 10f, 3.2f, 0f, -0.3f, 1.2f), FaceBrush(0f, -105f, 1540f, 2.4f, 10f, 3f, 0f, 0.2f, -0.8f))),
    RAMUS("Jaw corner height", "High", "Low", -1f, FaceBone.JAW, listOf(FaceBrush(56f, 0f, 1507f, 18f, 28f, 20f, 0f, 0f, -9f), FaceBrush(42f, -34f, 1498f, 16f, 22f, 13f, 0f, 0f, -4f))),
    JAW_CORNER("Jaw corner depth", "Forward", "Back", -1f, FaceBone.JAW, listOf(FaceBrush(56f, 0f, 1510f, 16f, 30f, 16f, 0f, 5f, 0f))),
    JAW_FLARE("Jaw corner flare", "Drawn in", "Flared", -1f, FaceBone.JAW, listOf(FaceBrush(57f, -4f, 1511f, 15f, 26f, 15f, 4f, 0f, 0f))),
    JAW_BODY("Jaw length", "Short", "Long", -1f, FaceBone.JAW, listOf(FaceBrush(0f, -90f, 1506f, 34f, 34f, 18f, 0f, -6f, 0f), FaceBrush(32f, -66f, 1504f, 20f, 30f, 14f, 0f, -3f, 0f))),
    JAWLINE("Jawline", "Soft", "Carved", -1f, FaceBone.JAW, listOf(FaceBrush(56f, -8f, 1514f, 12f, 20f, 12f, 2.6f, 0f, -0.6f), FaceBrush(45f, -42f, 1506f, 13f, 24f, 9f, 1.8f, -0.6f, -0.6f), FaceBrush(42f, -24f, 1484f, 22f, 34f, 12f, -5f, 0f, 3.5f))),
    CHIN_WIDTH("Chin width", "Pointed", "Broad", -1f, FaceBone.JAW, listOf(FaceBrush(15f, -90f, 1503f, 11f, 22f, 13f, 3.6f, 0f, 0f))),
    CHIN_TILT("Chin roundness", "Flat", "Ball", -1f, FaceBone.JAW, listOf(FaceBrush(0f, -94f, 1505f, 13f, 16f, 8f, 0f, -3f, 0f), FaceBrush(0f, -96f, 1515f, 16f, 16f, 4.5f, 0f, 1.8f, 0f))),
    CHIN_CLEFT("Chin cleft", "None", "Deep", 0f, FaceBone.JAW, listOf(FaceBrush(0f, -97f, 1506f, 3.2f, 12f, 8f, 0f, 2.4f, 0f))),
    HYOID("Hyoid", "Low", "High", -1f, FaceBone.NECK, listOf(FaceBrush(0f, -42f, 1478f, 38f, 34f, 20f, 0f, 7f, 11f), FaceBrush(26f, -34f, 1476f, 20f, 30f, 14f, -2f, 2f, 5f))),
    DOUBLE_CHIN("Under the chin", "Tight", "Full", -1f, FaceBone.NECK, listOf(FaceBrush(0f, -58f, 1486f, 32f, 30f, 14f, 0f, -2f, -7f))),
    EAR_ANGLE("Ears stand off", "Flat", "Stand out", -1f, FaceBone.EARS, listOf(FaceBrush(84f, 16f, 1600f, 13f, 26f, 30f, 6f, -1f, 0f))),
    EAR_HEIGHT("Ear height", "Low", "High", -1f, FaceBone.EARS, listOf(FaceBrush(82f, 8f, 1597f, 15f, 34f, 42f, 0f, 0f, 6f))),
    EAR_LOBE("Ear lobes", "Small", "Long", -1f, FaceBone.EARS, listOf(FaceBrush(77f, -1f, 1563f, 10f, 14f, 8f, 0.6f, 0f, -4f)));

    /** Whether the two sides can differ; what bends to one side has none. */
    val sided: Boolean get() = this != NOSE_BEND

    companion object {
        /** How far past what is found in people a value may go. */
        const val MOST = 2f

        /**
         * What the one dial for the growth of the bones sets at its ends, forms and, by name, bundled shapes: the strongest of a man, beyond what there is, the
         * strongest of a woman, and bones that stayed small.
         */
        internal val MAN = listOf(
            FORWARD_GROWTH to 1.2f, PALATE to 1.1f, HYOID to 1.5f, JAWLINE to 1.7f, RAMUS to 0.9f, JAW_FLARE to 0.9f, JAW_BODY to 0.4f, CHIN_WIDTH to 1.5f, CHIN_CLEFT to 0.5f, BROW_RIDGE to 1.5f,
            FOREHEAD to 0.5f, TEMPLES to -0.4f, ZYGOMA_FORWARD to 0.8f, ZYGOMA_WIDTH to 0.7f, ZYGOMA_HEIGHT to 0.4f, EYE_TILT to 0.7f, LOWER_LID to 0.8f, LID_HOOD to 0.9f, EYE_DEPTH to 0.9f,
            EYE_OPENING to -0.4f, NOSE_ROOT_DEPTH to 0.5f, SMILE_FOLD to 0.3f
        )
        internal val MAN_SHAPES = listOf("jaw_width+" to 0.7f, "chin+" to 0.6f, "chin_height+" to 0.65f, "bones+" to 0.7f, "cheek-" to 0.9f, "neck+" to 1.2f)
        internal val WOMAN = listOf(
            FORWARD_GROWTH to 0.9f, PALATE to 0.8f, HYOID to 1.2f, JAWLINE to 1.2f, RAMUS to -0.3f, CHIN_WIDTH to -0.5f, BROW_RIDGE to -0.6f, FOREHEAD to -0.5f, ZYGOMA_FORWARD to 1.2f, ZYGOMA_WIDTH to 0.7f,
            ZYGOMA_HEIGHT to 1f, EYE_TILT to 1.1f, EYE_LENGTH to 0.7f, EYE_OPENING to 0.4f, LOWER_LID to 0.3f, NOSE_TIP to 0.7f, NOSE_TIP_SIZE to -0.6f, NOSE_ROOT to -0.4f, LIP_BOW to 0.8f, MOUTH_CORNERS to 0.3f
        )
        internal val WOMAN_SHAPES = listOf("cheek-" to 0.7f, "bones+" to 0.7f, "lip_upper+" to 0.5f, "lip_lower+" to 0.5f)
        internal val SMALL = listOf(
            FORWARD_GROWTH to -1.4f, PALATE to -1.2f, HYOID to -0.6f, JAWLINE to -1.2f, RAMUS to -0.9f, JAW_BODY to -1.1f, CHIN_WIDTH to -0.5f, BROW_RIDGE to -0.8f, ZYGOMA_FORWARD to -1.2f, ZYGOMA_WIDTH to -0.6f,
            ZYGOMA_HEIGHT to -0.5f, MIDFACE_LENGTH to 0.9f, EYE_TILT to -0.9f, LOWER_LID to -0.9f, LID_DROOP to 0.4f, EYE_BAGS to 0.8f, EYE_DEPTH to -0.6f, NOSE_HUMP to 0.7f, NOSE_TIP to -0.4f, SMILE_FOLD to 0.4f,
            MOUTH_CORNERS to -0.4f
        )
        internal val SMALL_SHAPES = listOf("jaw_width-" to 0.5f, "chin-" to 0.7f, "bones-" to 0.8f, "neck-" to 0.6f, "lip_upper-" to 0.3f)

        /** What the usual woman has other than the usual man: an upright forehead without a ridge, a narrow chin, a steeper jaw, full cheeks and open eyes. */
        internal val FEMALE = listOf(
            BROW_RIDGE to -0.8f, FOREHEAD to -0.6f, FOREHEAD_BOSS to 0.3f, CHIN_WIDTH to -0.7f, RAMUS to -0.45f, JAW_FLARE to -0.4f, ZYGOMA_FORWARD to 0.35f, EYE_OPENING to 0.25f, EYE_TILT to 0.2f, NOSE_TIP to 0.35f,
            NOSE_ROOT_DEPTH to -0.3f, NOSE_TIP_SIZE to -0.2f, LIP_BOW to 0.3f, SKULL_BACK to 0.7f, SKULL_WIDTH to 0.35f
        )
    }
}

/** Lays the brushes of the forms on the corners of the cage of [skin] and sees to it that no mixture of them tears or folds it. */
internal class FaceForms(private val skin: SkinAsset) {
    private val head = (0 until skin.cageCount).filter { skin.cage[it * 3 + 2] > LOWEST && !skin.eye[it] }.toIntArray()
    private val slot = IntArray(skin.cageCount) { -1 }.also { for ((i, v) in head.withIndex()) it[v] = i }
    private val quads = (0 until skin.cageQuads.size / 4).filter { q -> (0..3).all { slot[skin.cageQuads[q * 4 + it]] >= 0 } }.toIntArray()

    /** A longer chin leaves the corner of the jaw where it is, a good way above it; the bundled shape takes both down. For a whole of that shape. */
    private val corner = listOf(FaceBrush(56f, 0f, 1505f, 20f, 30f, 24f, 0f, 0f, 15f), FaceBrush(42f, -36f, 1497f, 16f, 22f, 15f, 0f, 0f, 6f))

    /** What brings nose, lip and chin of the resting face to the distances measured on young adults: the nose further out, the mouth further under it. */
    private val measured = listOf(
        FaceBrush(0f, -112f, 1566f, 11f, 13f, 10f, 0f, -4.2f, 0f), FaceBrush(0f, -100f, 1529f, 36f, 40f, 11f, 0f, 0f, -3.6f), FaceBrush(0f, -88f, 1503f, 44f, 50f, 17f, 0f, 0f, -3.4f), FaceBrush(15f, -98f, 1557f, 7f, 14f, 7f, 1.6f, 0f, 0f), FaceBrush(74f, 22f, 1655f, 34f, 60f, 46f, 3.2f, 0f, 0f), FaceBrush(24f, -90f, 1531f, 9f, 20f, 9f, 1.2f, 0f, 0f)
    )

    /** [value] gives every form for the left (true) and the right side, and [longer] how much of the bundled longer chin is in the face. */
    fun lay(value: (FaceForm, Boolean) -> Float, longer: Float, out: FloatArray, eyes: FloatArray) {
        brush(measured, 0.001f, 0.001f, out)
        if (longer > 0f) brush(corner, longer / 1000f, longer / 1000f, out)
        for (form in FaceForm.entries) {
            fun much(left: Boolean) = value(form, left).let { if (it.isNaN()) 0f else it.coerceIn(if (form.least < 0f) -FaceForm.MOST else 0f, FaceForm.MOST) } / 1000f
            val left = much(true)
            val right = if (form.sided) much(false) else left
            if (left == 0f && right == 0f) continue
            form.ball?.let { b ->
                for (side in 0..1) {
                    val m = if (side == 0) left else right
                    eyes[side * 4] += b[0] * m * if (side == 0) 1f else -1f
                    eyes[side * 4 + 1] += b[1] * m
                    eyes[side * 4 + 2] += b[2] * m
                }
            }
            if (form == FaceForm.NOSE_BEND) bend(left, out) else brush(form.brushes, left, right, out)
        }
    }

    /** The bridge goes to one side and the tip a little back again. */
    private fun bend(much: Float, out: FloatArray) {
        for (v in head) {
            val x = skin.cage[v * 3] * 1000f
            val dy = (skin.cage[v * 3 + 1] * 1000f + 103f) / 16f
            val z = skin.cage[v * 3 + 2] * 1000f
            val a = exp(-(x / 13f) * (x / 13f) - dy * dy - ((z - 1583f) / 11f).let { it * it })
            val b = exp(-(x / 14f) * (x / 14f) - dy * dy - ((z - 1563f) / 9f).let { it * it })
            out[v * 3] -= much * (4.5f * a + 2f * b)
        }
    }

    private fun brush(brushes: List<FaceBrush>, left: Float, right: Float, out: FloatArray) {
        for (v in head) {
            val x = skin.cage[v * 3] * 1000f
            val y = skin.cage[v * 3 + 1] * 1000f
            val z = skin.cage[v * 3 + 2] * 1000f
            // where the sides differ one goes over into the other round the middle
            val much = if (left == right) left else right + (left - right) * share(x)
            val side = if (x < 0f) -1f else 1f
            for (b in brushes) {
                val dx = (abs(x) - b.x) / b.rx
                val dy = (y - b.y) / b.ry
                val dz = (z - b.z) / b.rz
                val far = dx * dx + dy * dy + dz * dz
                if (far > 9f) continue
                val w = exp(-far) * much
                // nothing leaves the middle line sideways
                out[v * 3] += b.dx * w * side * (abs(x) / 4f).coerceAtMost(1f)
                out[v * 3 + 1] += b.dy * w
                out[v * 3 + 2] += b.dz * w
            }
        }
    }

    /**
     * Holds [out] to what skin can do whatever was asked for together. [usual] is the same face without anything asked: where an edge of the net gets more than
     * [LONG] times as long as there or less than [SHORT] of it, or a patch turns over, the places round it move more like each other until it is not so any more.
     */
    fun hold(out: FloatArray, usual: FloatArray) {
        val links = skin.coarse.links
        val more = FloatArray(head.size * 3) { out[head[it / 3] * 3 + it % 3] - usual[head[it / 3] * 3 + it % 3] }
        // nothing goes further than bone and flesh would take it, and it gets there slowly
        for (i in head.indices) {
            val far = sqrt(more[i * 3] * more[i * 3] + more[i * 3 + 1] * more[i * 3 + 1] + more[i * 3 + 2] * more[i * 3 + 2])
            if (far > FREE) (FREE + (FAR - FREE) * (1f - exp(-(far - FREE) / (FAR - FREE)))).let { for (k in i * 3 until i * 3 + 3) more[k] *= it / far }
        }
        val at = FloatArray(3)
        fun place(v: Int, moved: Boolean): FloatArray {
            val i = slot[v]
            for (k in 0..2) at[k] = skin.cage[v * 3 + k] + usual[v * 3 + k] + if (moved && i >= 0) more[i * 3 + k] else 0f
            return at
        }
        val a = FloatArray(12)
        fun normal(q: Int, moved: Boolean, to: FloatArray) {
            for (c in 0..3) place(skin.cageQuads[q * 4 + c], moved).copyInto(a, c * 3)
            val ux = a[6] - a[0]; val uy = a[7] - a[1]; val uz = a[8] - a[2]
            val wx = a[9] - a[3]; val wy = a[10] - a[4]; val wz = a[11] - a[5]
            to[0] = uy * wz - uz * wy
            to[1] = uz * wx - ux * wz
            to[2] = ux * wy - uy * wx
        }
        val before = FloatArray(3)
        val after = FloatArray(3)
        repeat(ROUNDS) {
            val bad = FloatArray(head.size)
            var any = false
            for ((i, v) in head.withIndex()) {
                for (e in links.start[v] until links.start[v + 1]) {
                    val u = links.next[e]
                    val j = slot[u]
                    var was = 0f
                    var now = 0f
                    for (k in 0..2) {
                        val d = skin.cage[u * 3 + k] + usual[u * 3 + k] - skin.cage[v * 3 + k] - usual[v * 3 + k]
                        val m = d + (if (j >= 0) more[j * 3 + k] else 0f) - more[i * 3 + k]
                        was += d * d
                        now += m * m
                    }
                    if (was < 1e-8f) continue
                    val r = sqrt(now / was)
                    if (r > LONG || r < SHORT) { bad[i] = 1f; any = true }
                }
            }
            for (q in quads) {
                normal(q, false, before)
                normal(q, true, after)
                val dot = before[0] * after[0] + before[1] * after[1] + before[2] * after[2]
                val size = sqrt((before[0] * before[0] + before[1] * before[1] + before[2] * before[2]) * (after[0] * after[0] + after[1] * after[1] + after[2] * after[2]))
                if (dot < TURNED * size) for (c in 0..3) { bad[slot[skin.cageQuads[q * 4 + c]]] = 1f; any = true }
            }
            if (!any) return@repeat
            // the places beside them give way too
            val soft = bad.copyOf()
            for ((i, v) in head.withIndex()) for (e in links.start[v] until links.start[v + 1]) slot[links.next[e]].let { j -> if (j >= 0 && bad[j] > 0f) soft[i] = max(soft[i], 0.6f) }
            val old = more.copyOf()
            for ((i, v) in head.withIndex()) if (soft[i] > 0f) for (k in 0..2) {
                var sum = 0f
                for (e in links.start[v] until links.start[v + 1]) slot[links.next[e]].let { j -> sum += if (j >= 0) old[j * 3 + k] else 0f }
                more[i * 3 + k] += (sum / (links.start[v + 1] - links.start[v]).coerceAtLeast(1) - old[i * 3 + k]) * 0.7f * soft[i]
            }
        }
        // what does not come right that way was too much altogether
        for (time in 0 until 8) {
            if (!torn(usual, more)) break
            for (i in more.indices) more[i] *= 0.86f
        }
        for ((i, v) in head.withIndex()) for (k in 0..2) out[v * 3 + k] = usual[v * 3 + k] + more[i * 3 + k]
    }

    private fun torn(usual: FloatArray, more: FloatArray): Boolean {
        val links = skin.coarse.links
        for ((i, v) in head.withIndex()) for (e in links.start[v] until links.start[v + 1]) {
            val u = links.next[e]
            val j = slot[u]
            var was = 0f
            var now = 0f
            for (k in 0..2) {
                val d = skin.cage[u * 3 + k] + usual[u * 3 + k] - skin.cage[v * 3 + k] - usual[v * 3 + k]
                val m = d + (if (j >= 0) more[j * 3 + k] else 0f) - more[i * 3 + k]
                was += d * d
                now += m * m
            }
            if (was > 1e-7f && (now > was * TORN * TORN || now < was / (TORN * TORN * 1.6f))) return true
        }
        return false
    }

    companion object {
        private const val LOWEST = 1.40f

        /** An edge this many times as long as it should be shows. */
        private const val TORN = 2.4f

        /** Metres a place moves freely, and the most it can. */
        private const val FREE = 0.018f
        private const val FAR = 0.042f

        private const val LONG = 2.1f
        private const val SHORT = 0.42f

        /** The cosine of how far a patch may turn. */
        private const val TURNED = 0.25f
        private const val ROUNDS = 30

        /** How much of the left side counts [x] millimetres to the left of the middle. */
        fun share(x: Float): Float = ((x + 7f) / 14f).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }

        private var cached: FaceForms? = null

        fun of(skin: SkinAsset): FaceForms = cached?.takeIf { it.skin === skin } ?: FaceForms(skin).also { cached = it }
    }
}
