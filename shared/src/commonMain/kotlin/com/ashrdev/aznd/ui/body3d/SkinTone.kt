package com.ashrdev.aznd.ui.body3d

import com.ashrdev.aznd.platform.json.JSONObject
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** What the outer layer is drawn as: the fat itself, or skin over it. */
enum class Surface { FAT, SKIN }

enum class Undertone(val label: String) { NEUTRAL("Neutral"), COOL("Cool"), WARM("Warm"), OLIVE("Olive") }

/** How the skin takes the light. [oil] and [sweat] go from 0 to 1. */
enum class Finish(val label: String, val roughness: Float, val oil: Float, val sweat: Float) {
    MATTE("Matte", 0.62f, 0f, 0f),
    NORMAL("Normal", 0.52f, 0.15f, 0f),
    OILY("Oily", 0.45f, 0.7f, 0f),
    STAGE_TAN("Stage tan", 0.50f, 0.6f, 0f),
    SWEATY("Sweaty", 0.46f, 0.5f, 0.8f)
}

/** Where freckles are, besides the nose and cheeks. */
enum class FreckleArea(val label: String, val shoulders: Boolean, val arms: Boolean) {
    FACE("Face", false, false),
    SHOULDERS("Face and shoulders", true, false),
    ARMS("Face, shoulders and forearms", true, true)
}

/** How much is drawn: [LOW] is the plain layer in the colour of the tone, [MAX] has one more light than [MEDIUM]. */
enum class SkinTier { LOW, MEDIUM, MAX }

/**
 * The look of the skin as chosen. [tone] goes from 1 (lightest) to 10. A null [vascular], [striation] or [marks] follows the body. [tanLine] is how much darker
 * what the sun sees is than what clothes cover. [areolaSize] is a diameter in millimetres and [areolaDark] goes from 0 to 1; both are for a man only.
 */
data class SkinChoice(
    val tone: Int = 5,
    val under: Undertone = Undertone.NEUTRAL,
    val finish: Finish = Finish.NORMAL,
    val freckles: Float = 0f,
    val freckleArea: FreckleArea = FreckleArea.FACE,
    val moles: Int = 6,
    val marks: Float? = null,
    val vascular: Float? = null,
    val veinType: VeinType = VeinType.NATURAL,
    /** The width of the veins, how much they branch, both 0 to 1, and which of the patterns they follow, from 1. */
    val veinWidth: Float = 0.5f,
    val veinBranches: Float = 0.5f,
    val veinPattern: Int = 1,
    val striation: Float? = null,
    val tanLine: Float = 0.3f,
    val areolaSize: Float = 12f,
    val areolaDark: Float = 0.6f,
    val pore: Float = 1f,
    val eyeColour: EyeColour = EyeColour.DARK_BROWN,
    val hair: Hair = Hair.BALD,
    val hairColour: HairColour = HairColour.DARK_BROWN,
    /** How full the brows are and how much of a beard is there, both 0 to 1. A woman has no beard. */
    val brows: Float = 0.5f,
    /** Hair with a volume: how it turns, how long it is, how dense, and how long the beard is, all but the first 0 to 1. */
    val hairType: HairType = HairType.STRAIGHT,
    val hairLength: Float = 0f,
    /** Where it is combed to, and how much shorter the sides of short hair are, 0 to 1. */
    val hairStyle: HairStyle = HairStyle.NATURAL,
    val hairFade: Float = 0.5f,
    val hairDensity: Float = 0.8f,
    val beardLength: Float = 0f,
    val stubble: Float = 0.12f,
    val look: FaceLook = FaceLook(),
    val age: Int = 30,
    /** Two more lights from behind, as on a stage. */
    val stageLights: Boolean = false,
    val bodyHair: BodyHair = BodyHair(),
    /** How the figure is drawn. */
    val render: RenderStyle = RenderStyle.REALISTIC
) {
    internal val veins: VeinPlan get() = VeinPlan(veinType, veinWidth, veinBranches, veinPattern)

    companion object {
        const val VEIN_PATTERNS = 12
    }
}

/**
 * How hair turns: [turns] for each metre of it with [fine] pieces each, [width] of a turn in metres and how [round] it is, 0 for a wave along the head, how wide its [locks]
 * are in metres, how much it [stands] away from the head instead of lying on it, and how [loose] the locks are from their neighbours.
 */
enum class HairType(
    val label: String, internal val turns: Float, internal val fine: Float, internal val width: Float, internal val round: Float, internal val locks: Float,
    internal val stands: Float, internal val loose: Float
) {
    STRAIGHT("Straight", 0f, 0f, 0f, 0f, 0.0085f, 0f, 0f), WAVY("Wavy", 17f, 9f, 0.0042f, 0.35f, 0.0085f, 0.15f, 1.2f),
    CURLY("Curly", 42f, 8f, 0.0052f, 1f, 0.0052f, 0.65f, 5f), COILY("Coily", 95f, 7f, 0.0034f, 1f, 0.0040f, 1.30f, 6.3f)
}

/** Where hair is combed to, and how much of it goes up from the skin before it lies down. */
enum class HairStyle(val label: String, internal val lift: Float) {
    NATURAL("Natural", 0.40f), FORWARD("Forward", 0.35f), SIDE_PART("Side part", 0.50f), MIDDLE_PART("Middle part", 0.40f), SWEPT_BACK("Swept back", 0.55f), UP("Up", 1.35f)
}

/** Hair on the body, every amount 0 to 1 with 1 for a very hairy man; [length] of the longest in shares of 35 mm. */
data class BodyHair(val chest: Float = 0.35f, val belly: Float = 0.45f, val arms: Float = 0.40f, val legs: Float = 0.50f, val armpits: Float = 0.55f, val length: Float = 0.45f) {
    internal val none: Boolean get() = chest <= 0f && belly <= 0f && arms <= 0f && legs <= 0f && armpits <= 0f

    /** What of it a woman gets: fine hair on arms and legs. */
    internal fun on(woman: Boolean): BodyHair = if (woman) BodyHair(0f, 0f, arms * 0.25f, legs * 0.20f, 0f, length * 0.6f) else this

    companion object {
        val NONE = BodyHair(0f, 0f, 0f, 0f, 0f)
    }
}

/**
 * The looks a figure can be drawn in. [art] goes from skin as a camera sees it (0) to a clean drawn one (1), [locks] is how much wider and fewer the locks of hair are,
 * and [plain] looks are drawn with flat light of their own instead of the lamps of the stage.
 */
enum class RenderStyle(val label: String, internal val art: Float, internal val locks: Float, internal val plain: Boolean) {
    REALISTIC("Realistic", 0.35f, 1f, false), STYLISED("Stylised", 1f, 1.7f, false), PS2("PlayStation 2", 0f, 2.6f, true), VOXEL("Voxel", 0f, 1.6f, true), ANIME("Anime", 1f, 2.4f, true);

    companion object {
        /** The ones that can be chosen; the cubes are not ready for that yet. */
        val offered: List<RenderStyle> = entries - VOXEL
    }
}

/** The parts of a beard. */
enum class BeardStyle(val label: String, val moustache: Float, val chin: Float, val cheeks: Float, val sides: Float) {
    FULL("Full", 1f, 1f, 1f, 1f), SHORT_BOXED("Boxed", 1f, 1f, 0.75f, 0.6f), GOATEE("Goatee", 1f, 1f, 0f, 0f), MOUSTACHE("Moustache", 1f, 0f, 0f, 0f), CHIN("Chin", 0f, 1f, 0f, 0f),
    STRAP("Chin strap", 0f, 1f, 0.5f, 1f), SIDEBURNS("Sideburns", 0f, 0f, 0.35f, 1f)
}

/**
 * What is drawn on a face. The shape of the brows goes from -1 to 1 with 0 as it is; [browGap] below -1 joins them. Everything else goes from 0 to 1: how many
 * spots and scars there are, how red and how uneven the skin is, how dark it is under the eyes, how much colour is on cheeks and lips, how far the hairline went back.
 */
data class FaceLook(
    val browArch: Float = 0f, val browTilt: Float = 0f, val browThickness: Float = 0f, val browLength: Float = 0f, val browGap: Float = 0f, val browHeight: Float = 0f,
    val acne: Float = 0f, val scars: Float = 0f, val redness: Float = 0f, val uneven: Float = 0.3f, val circles: Float = 0.15f, val blush: Float = 0.2f, val lips: Float = 0.5f,
    val hairline: Float = 0f, val beard: BeardStyle = BeardStyle.FULL
) {
    fun toJson(): JSONObject = JSONObject().also { o -> for ((name, v) in numbers()) o.put(name, v.toDouble()) }.put("beard", beard.name)

    private fun numbers() = listOf(
        "browArch" to browArch, "browTilt" to browTilt, "browThickness" to browThickness, "browLength" to browLength, "browGap" to browGap, "browHeight" to browHeight, "acne" to acne, "scars" to scars,
        "redness" to redness, "uneven" to uneven, "circles" to circles, "blush" to blush, "lips" to lips, "hairline" to hairline
    )

    companion object {
        /** Reads what [toJson] wrote. */
        fun fromJson(o: JSONObject): FaceLook {
            val d = FaceLook()
            fun brow(name: String, other: Float, least: Float = -1f) = o.optDouble(name, other.toDouble()).toFloat().coerceIn(least, 1f)
            fun share(name: String, other: Float) = brow(name, other, 0f)
            return FaceLook(
                brow("browArch", d.browArch), brow("browTilt", d.browTilt), brow("browThickness", d.browThickness), brow("browLength", d.browLength), brow("browGap", d.browGap, -2f), brow("browHeight", d.browHeight),
                share("acne", d.acne), share("scars", d.scars), share("redness", d.redness), share("uneven", d.uneven), share("circles", d.circles), share("blush", d.blush), share("lips", d.lips),
                share("hairline", d.hairline), BeardStyle.entries.firstOrNull { it.name == o.optString("beard") } ?: d.beard
            )
        }
    }
}

/** Hair that lies so close to the head that it is only colour. */
enum class Hair(val label: String, val much: Float) { BALD("Bald", 0f), SHAVED("Shaved", 0.45f), CROPPED("Cropped", 1f) }

/** Linear colours of hair. */
enum class HairColour(val label: String, val rgb: FloatArray) {
    BLACK("Black", floatArrayOf(0.010f, 0.008f, 0.007f)),
    DARK_BROWN("Dark brown", floatArrayOf(0.026f, 0.016f, 0.010f)),
    BROWN("Brown", floatArrayOf(0.070f, 0.040f, 0.022f)),
    BLOND("Blond", floatArrayOf(0.230f, 0.150f, 0.075f)),
    RED("Red", floatArrayOf(0.140f, 0.045f, 0.018f)),
    GREY("Grey", floatArrayOf(0.220f, 0.215f, 0.210f))
}

/** Linear colours of the iris. */
enum class EyeColour(val label: String, val rgb: FloatArray) {
    DARK_BROWN("Dark brown", floatArrayOf(0.045f, 0.022f, 0.010f)),
    BROWN("Brown", floatArrayOf(0.110f, 0.050f, 0.018f)),
    HAZEL("Hazel", floatArrayOf(0.092f, 0.058f, 0.022f)),
    GREEN("Green", floatArrayOf(0.060f, 0.084f, 0.046f)),
    BLUE("Blue", floatArrayOf(0.070f, 0.115f, 0.175f)),
    GREY("Grey", floatArrayOf(0.170f, 0.200f, 0.230f))
}

/** What the body views show. No [choice] is the fat layer. */
object SkinStudio {
    var choice by mutableStateOf<SkinChoice?>(null)

    /** The face of every figure in the app. */
    var face by mutableStateOf(FaceShape())

    /** Null goes by the quality of the model. */
    var tier by mutableStateOf<SkinTier?>(null)

    val surface: Surface get() = if (choice == null) Surface.FAT else Surface.SKIN
}

object SkinTone {
    const val TONES = 10

    /** Linear albedo of every tone, three numbers for each of the [Undertone]s. From a model of melanin and blood in skin. */
    private val ALBEDO = arrayOf(
        floatArrayOf(.536f, .414f, .368f, .520f, .383f, .400f, .550f, .412f, .348f, .531f, .422f, .307f),
        floatArrayOf(.500f, .370f, .310f, .504f, .363f, .368f, .513f, .368f, .294f, .494f, .377f, .260f),
        floatArrayOf(.465f, .329f, .261f, .469f, .323f, .308f, .475f, .328f, .248f, .459f, .335f, .220f),
        floatArrayOf(.419f, .280f, .207f, .423f, .275f, .243f, .427f, .278f, .198f, .412f, .285f, .176f),
        floatArrayOf(.362f, .225f, .156f, .367f, .221f, .181f, .368f, .224f, .151f, .355f, .229f, .135f),
        floatArrayOf(.285f, .162f, .107f, .289f, .159f, .121f, .288f, .161f, .105f, .279f, .165f, .095f),
        floatArrayOf(.213f, .113f, .076f, .217f, .111f, .083f, .215f, .112f, .075f, .209f, .115f, .069f),
        floatArrayOf(.157f, .081f, .058f, .159f, .080f, .062f, .158f, .081f, .058f, .155f, .082f, .054f),
        floatArrayOf(.108f, .057f, .045f, .108f, .056f, .047f, .108f, .056f, .045f, .106f, .057f, .043f),
        floatArrayOf(.079f, .044f, .037f, .079f, .044f, .038f, .079f, .044f, .037f, .078f, .044f, .036f)
    )

    fun albedo(tone: Int, under: Undertone): FloatArray =
        ALBEDO[tone.coerceIn(1, TONES) - 1].copyOfRange(under.ordinal * 3, under.ordinal * 3 + 3)

    /** A stage tan lies over the tone. */
    fun albedo(choice: SkinChoice): FloatArray = albedo(choice.tone, choice.under).also { c ->
        if (choice.finish == Finish.STAGE_TAN) for (k in 0 until 3) c[k] *= tan(k)
    }

    fun tan(channel: Int): Float = 1f + (TAN[channel] - 1f) * TAN_DEPTH

    private val TAN = floatArrayOf(.55f, .45f, .36f)
    private const val TAN_DEPTH = 0.7f

    /** What the albedo of a place is multiplied by, for tone 3 and lighter and for tone 8 and darker. */
    enum class Region(val light: FloatArray, val dark: FloatArray) {
        FACE(floatArrayOf(.97f, .91f, .92f), floatArrayOf(.97f, .95f, .98f)),
        CHEEKS(floatArrayOf(.94f, .80f, .83f), floatArrayOf(.93f, .88f, .96f)),
        JOINTS(floatArrayOf(.85f, .77f, .82f), floatArrayOf(.63f, .65f, .77f)),
        PALMS(floatArrayOf(0.95f, 0.89f, 0.92f), floatArrayOf(1.35f, 1.40f, 1.48f)),
        SUN(floatArrayOf(.89f, .83f, .80f), floatArrayOf(.56f, .59f, .69f)),
        COVERED(floatArrayOf(1.04f, 1.06f, 1.09f), floatArrayOf(1.28f, 1.31f, 1.24f)),
        LIPS(floatArrayOf(.82f, .60f, .70f), floatArrayOf(1.15f, .92f, 1.05f)),
        AREOLA(floatArrayOf(.78f, .65f, .72f), floatArrayOf(.48f, .53f, .66f))
    }

    fun region(tone: Int, region: Region): FloatArray {
        val f = ((tone - 3) / 5f).coerceIn(0f, 1f)
        return FloatArray(3) { region.light[it] + (region.dark[it] - region.light[it]) * f }
    }
}

/** How much of the veins, the muscle fibres and the stretch marks a body shows. */
class SkinDefaults(val vascular: Float, val striation: Float, val marks: Float) {
    companion object {
        /** [height] in metres. */
        fun of(report: FatReport, height: Float, woman: Boolean, age: Int): SkinDefaults {
            val fat = report.shape.percent
            val index = (report.mass.body - report.mass.total) / (height * height)
            val lean = (((if (woman) 26f else 18f) - fat) / 12f).coerceIn(0f, 1f)
            val mass = ((index - if (woman) 15f else 18f) / 7f).coerceIn(0f, 1f)
            val vascular = (lean * (0.35f + 0.65f * mass) + 0.1f * ((age - 45) / 30f).coerceIn(0f, 1f) * lean).coerceIn(0f, 1f)
            val striation = (((if (woman) 17f else 9f) - fat) / 5f).coerceIn(0f, 1f)
            val marks = (maxOf(fat - 30f, (index - 27f) * 4f) / 20f).coerceIn(0f, 1f) * 0.6f
            return SkinDefaults(vascular, striation, marks)
        }
    }
}
