package com.ashrdev.aznd.ui.body3d

import com.ashrdev.aznd.domain.body.MeasurementSite
import com.ashrdev.aznd.domain.nutrition.Sex
import kotlin.math.PI
import kotlin.math.asinh
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sinh
import kotlin.math.sqrt

/**
 * The places the thickness of the fat under the skin is given for. [man] and [woman] are millimetres at the usual [FatModel.reference] amount of fat before the whole
 * is made to add up, the second number of each says how fast the place gains against the average: above 1 it takes a growing share.
 *
 * Fitted to thickness measured by ultrasound, MRI, CT and callipers and to the fat of arms, legs and trunk in the DXA scans of NHANES 1999-2004 (13 000 adults).
 * Cheek, chin, breast bone, hip, knee and shin have no measurements of their own and are estimates. Body fat is on the scale of the scan.
 * [share] is the part of the surface of the body that goes by it, in percent, and [round] the usual radius of the body there in millimetres.
 */
enum class FatSite(val share: Float, val round: Float, vararg numbers: Float) {
    CHEEK(1.1f, 70f, 3.25f, 0.35f, 3.55f, 0.35f),
    CHIN(0.6f, 60f, 4.03f, 1.0f, 4.53f, 0.9f),
    HEAD(6.9f, 80f, 1.35f, 0.2f, 1.45f, 0.2f),
    NECK(1.8f, 58f, 2.34f, 1.15f, 2.78f, 0.68f),
    NAPE(1.5f, 58f, 5.03f, 1.02f, 5.43f, 0.835f),
    CHEST(2.9f, 140f, 4.45f, 1.304f, 6.67f, 1.132f),
    STERNUM(1.2f, 140f, 2.08f, 0.859f, 3.34f, 0.83f),
    SIDE_CHEST(4.1f, 140f, 4.83f, 1.256f, 7.12f, 1.129f),
    UPPER_ABDOMEN(2.3f, 140f, 7.21f, 1.266f, 10.46f, 1.238f),
    LOWER_ABDOMEN(2.9f, 140f, 9.97f, 1.246f, 15.81f, 1.24f),
    UPPER_BACK(5.0f, 140f, 5.31f, 1.216f, 7.05f, 1.197f),
    FLANK(3.9f, 140f, 7.98f, 1.14f, 9.46f, 1.085f),
    LUMBAR(2.9f, 140f, 7.29f, 1.141f, 13.03f, 1.133f),
    SHOULDER(4.7f, 55f, 3.34f, 1.062f, 4.8f, 0.932f),
    TRICEPS(2.6f, 45f, 5.03f, 1.071f, 10.36f, 0.898f),
    BICEPS(3.8f, 45f, 3.31f, 1.057f, 5.13f, 1.076f),
    FOREARM(6.3f, 36f, 2.65f, 0.877f, 3.95f, 0.823f),
    HAND(4.5f, 15f, 0.38f, 0.201f, 0.48f, 0.2f),
    BUTTOCK(2.9f, 90f, 16.52f, 0.659f, 21.78f, 0.602f),
    HIP(3.6f, 110f, 8.34f, 0.755f, 18.58f, 0.651f),
    FRONT_THIGH(5.3f, 80f, 5.44f, 0.861f, 13.61f, 0.571f),
    INNER_THIGH(3.3f, 80f, 7.84f, 0.801f, 15.52f, 0.598f),
    BACK_THIGH(4.2f, 80f, 4.82f, 0.785f, 10.95f, 0.599f),
    KNEE(5.9f, 58f, 4.18f, 0.653f, 7.53f, 0.651f),
    CALF(5.0f, 55f, 3.87f, 0.638f, 7.29f, 0.601f),
    SHIN(4.1f, 50f, 1.3f, 0.25f, 2.08f, 0.35f),
    FOOT(6.7f, 25f, 0.46f, 0.202f, 0.58f, 0.2f);

    private val man = numbers[0]
    private val manGain = numbers[1]
    private val woman = numbers[2]
    private val womanGain = numbers[3]

    internal fun usual(sex: Float): Float = man + (woman - man) * sex

    internal fun gain(sex: Float): Float = manGain + (womanGain - manGain) * sex
}

/**
 * What can be set by hand: where the fat of a body sits. An amount of 0 is the usual share for that body fat and sex, 1 the share one in six people goes beyond.
 * [spread] is how much thicker that is, as a logarithm, one for a man and one for a woman; [sites] says how far each place goes along. [lead] is the place whose thickness stands for the area.
 */
enum class FatArea(val lead: FatSite, private val man: Float, private val woman: Float, val sites: Map<FatSite, Float>) {
    BELLY(FatSite.LOWER_ABDOMEN, 0.20f, 0.42f, mapOf(FatSite.UPPER_ABDOMEN to 1f, FatSite.LOWER_ABDOMEN to 1f)),
    FLANKS(FatSite.FLANK, 0.27f, 0.31f, mapOf(FatSite.FLANK to 1f, FatSite.LUMBAR to 0.6f)),
    CHEST(FatSite.CHEST, 0.20f, 0.44f, mapOf(FatSite.CHEST to 1f, FatSite.STERNUM to 0.5f, FatSite.SIDE_CHEST to 0.5f)),
    UPPER_BACK(FatSite.UPPER_BACK, 0.30f, 0.35f, mapOf(FatSite.UPPER_BACK to 1f, FatSite.NAPE to 0.7f, FatSite.SIDE_CHEST to 0.3f)),
    ARMS(FatSite.TRICEPS, 0.32f, 0.24f, mapOf(FatSite.TRICEPS to 1f, FatSite.BICEPS to 1f, FatSite.SHOULDER to 0.7f, FatSite.FOREARM to 0.5f)),
    BUTTOCKS(FatSite.BUTTOCK, 0.20f, 0.20f, mapOf(FatSite.BUTTOCK to 1f, FatSite.HIP to 0.3f)),
    HIPS(FatSite.HIP, 0.20f, 0.20f, mapOf(FatSite.HIP to 1f)),
    THIGHS(FatSite.FRONT_THIGH, 0.20f, 0.20f, mapOf(FatSite.FRONT_THIGH to 1f, FatSite.INNER_THIGH to 1f, FatSite.BACK_THIGH to 1f, FatSite.KNEE to 0.5f)),
    LOWER_LEGS(FatSite.CALF, 0.25f, 0.35f, mapOf(FatSite.CALF to 1f, FatSite.SHIN to 0.5f, FatSite.KNEE to 0.3f)),
    FACE(FatSite.CHIN, 0.22f, 0.22f, mapOf(FatSite.CHEEK to 1f, FatSite.CHIN to 1f, FatSite.NECK to 0.6f));

    /** [sex] 0 a man, 1 a woman. */
    fun spread(sex: Float): Float = man + (woman - man) * sex

    companion object {
        /** How far an amount goes to either side. */
        const val MOST = 3f
    }
}

/** A place on the resting skin, for both sides: its middle and how far it reaches, in metres (out from the middle of the body, back, up). */
internal class FatSpot(val x: Float, val y: Float, val z: Float, val wide: Float, val deep: Float, val high: Float, val less: Float, val more: Float, val arm: Boolean = false, val all: Boolean = false)

/**
 * Finer differences between bodies than [FatArea] tells apart, from -1 to 1 for most people. They change how thick the layer is at their [spots] by the share the
 * spot has for -1 and for 1; the fat as a whole stays the same, and with more of it they show more. The first are the ones people ask for most.
 * There are no measured spreads for them, the shares are estimates that keep a believable form.
 */
enum class FatForm(internal vararg val spots: FatSpot) {
    HIP_DIPS(
        FatSpot(0.155f, 0.005f, 0.890f, 0.040f, 0.065f, 0.026f, -0.55f, 0.28f), FatSpot(0.145f, 0.005f, 0.965f, 0.040f, 0.070f, 0.026f, 0.35f, 0f),
        FatSpot(0.158f, 0.005f, 0.785f, 0.035f, 0.060f, 0.042f, 0.30f, -0.05f)
    ),
    BELLY_SHAPE(FatSpot(0f, -0.105f, 0.945f, 0.085f, 0.060f, 0.040f, -0.30f, 0.35f), FatSpot(0f, -0.115f, 1.100f, 0.085f, 0.060f, 0.050f, 0.25f, -0.25f)),
    OUTER_THIGHS(FatSpot(0.158f, 0.010f, 0.755f, 0.030f, 0.050f, 0.045f, -0.25f, 0.45f)),
    WAIST_CURVE(FatSpot(0.150f, 0f, 1.060f, 0.045f, 0.090f, 0.035f, 0.30f, -0.40f)),
    HIP_HEIGHT(FatSpot(0.150f, 0.010f, 0.945f, 0.035f, 0.060f, 0.030f, -0.25f, 0.25f), FatSpot(0.158f, 0.005f, 0.785f, 0.035f, 0.060f, 0.040f, 0.25f, -0.25f)),
    SEAT_HEIGHT(FatSpot(0.075f, 0.105f, 0.945f, 0.045f, 0.045f, 0.035f, -0.30f, 0.35f), FatSpot(0.080f, 0.105f, 0.835f, 0.050f, 0.045f, 0.030f, 0.25f, -0.25f)),
    SEAT_WIDTH(FatSpot(0.130f, 0.075f, 0.870f, 0.028f, 0.040f, 0.045f, -0.35f, 0.35f)),
    INNER_THIGHS(FatSpot(0.020f, 0.010f, 0.735f, 0.022f, 0.050f, 0.050f, -0.40f, 0.35f)),
    ARM_BACKS(FatSpot(0.225f, 0.080f, 1.215f, 0.030f, 0.030f, 0.050f, -0.20f, 0.23f, arm = true)),
    KNEES(FatSpot(0.045f, -0.005f, 0.485f, 0.030f, 0.045f, 0.035f, -0.23f, 0.36f), FatSpot(0.085f, -0.040f, 0.500f, 0.035f, 0.025f, 0.022f, -0.18f, 0.27f)),
    BACK_ROLL(FatSpot(0.060f, 0.110f, 1.150f, 0.090f, 0.060f, 0.018f, 0f, 0.35f), FatSpot(0.060f, 0.110f, 1.185f, 0.090f, 0.060f, 0.010f, 0f, -0.30f)),

    /**
     * Where the bust sits on the chest, how wide its base is, where it is fullest, how far it has come down, how the two sides differ, whether it is round or tapers,
     * where it faces, and how firmly the bra holds it; these are no spots of the layer.
     */
    BUST_HEIGHT, BUST_DISTANCE, BUST_WIDTH, BUST_FULLNESS, BUST_DROP, BUST_SIDES, BUST_TAPER, BUST_TURN, BUST_SUPPORT;

    val isBust: Boolean get() = ordinal >= BUST_HEIGHT.ordinal

    companion object {
        /** The line of the hip in the average woman, faintly hollow above the thigh; a man has half of it. */
        internal val usual = listOf(
            FatSpot(0.155f, 0.005f, 0.900f, 0.035f, 0.060f, 0.026f, 0f, -0.18f), FatSpot(0.158f, 0.010f, 0.755f, 0.030f, 0.050f, 0.045f, 0f, 0.27f),
            // there is little over the acromion and where the deltoid ends
            FatSpot(0.196f, 0.045f, 1.478f, 0.034f, 0.036f, 0.022f, 0f, -0.55f, all = true), FatSpot(0.268f, 0.040f, 1.268f, 0.030f, 0.050f, 0.045f, 0f, -0.25f, all = true)
        )
        const val MOST = 1.6f
    }
}

/** The fat of a body: [percent] of its weight, and where it sits as [amounts] of [FatArea]. [inside] moves the share that lies between the organs and [bust] the size of a woman's, as amounts too; [forms] are the finer differences. */
data class FatShape(val percent: Float, val amounts: Map<FatArea, Float> = emptyMap(), val inside: Float = 0f, val bust: Float = 0f, val forms: Map<FatForm, Float> = emptyMap())

/** The layer of fat over the model: [clear] lets the muscles show through it. */
data class BodyFatLayer(val fat: FatShape, val clear: Boolean = false)

/** A body fat percentage worked out from something else, and how far off it may be for two people in three. */
data class FatEstimate(val percent: Float, val error: Float, val from: Source) {
    enum class Source { LOGGED, WAIST, AVERAGE }

    companion object {
        /**
         * From what is known in centimetres. The formula for height and waist is a fit to the DXA scans of 6331 men and 6277 women in NHANES 1999-2004, and [error]
         * is what it misses there. Without a waist it is the median of adults from 20 to 39 in the same scans.
         */
        fun of(sex: Sex?, tape: Map<MeasurementSite, Double>, logged: Double? = null): FatEstimate {
            val woman = sex == Sex.FEMALE
            if (logged != null) return FatEstimate(logged.toFloat().coerceIn(FatModel.LEAST, FatModel.MOST), 0f, Source.LOGGED)
            val waist = tape[MeasurementSite.WAIST] ?: return FatEstimate(FatModel.median(if (woman) 1f else 0f), if (woman) 7f else 6f, Source.AVERAGE)
            val height = tape[MeasurementSite.HEIGHT] ?: BodyReference.cm(MeasurementSite.HEIGHT, if (woman) 1f else 0f)
            val slim = (height / waist).toFloat()
            val percent = if (woman) 73.0f - 18.5f * slim else 65.0f - 20.5f * slim
            return FatEstimate(percent.coerceIn(if (woman) 10f else 4f, 60f), if (woman) 4f else 3f, Source.WAIST)
        }
    }
}

/** Kilograms of fat: under the skin, between the organs, and what every body has in its organs, marrow and muscles; [lean] is all that is no fat. */
class FatMass(val lean: Float, val underSkin: Float, val organs: Float, val within: Float) {
    val total: Float get() = underSkin + organs + within
    val body: Float get() = lean + total
}

/** From a body fat percentage to millimetres under the skin of every place and to what that adds to a tape. */
object FatModel {
    const val LEAST = 3f
    const val MOST = 65f

    /** Weight of a litre of fatty tissue and how much of that is fat itself. */
    const val TISSUE_KG = 0.92f
    const val PURE = 0.8f

    /** Weight of a litre of the body without its fat, the air in it included. */
    const val LEAN_KG = 1.06f

    /** How much more there is between the organs for each step of [FatShape.inside], as a logarithm. */
    const val ORGAN_SPREAD = 0.45f

    private const val THINNEST = 0.3f
    private const val LEANEST_WOMAN = 12f
    private const val ORGAN_CM = 1.6f

    private fun mix(sex: Float, man: Float, woman: Float) = man + (woman - man) * sex

    /** The amount of fat the numbers of [FatSite] are for. */
    fun reference(sex: Float): Float = mix(sex, 18f, 28f)

    /** The usual amount of an adult from 20 to 39. */
    fun median(sex: Float): Float = mix(sex, 26f, 38f)

    /** How the fat of a body of [lean] kilograms without fat is split up. */
    fun mass(sex: Float, lean: Float, fat: FatShape): FatMass {
        val part = (fat.percent / 100f).coerceIn(LEAST / 100f, 0.8f)
        val total = lean * part / (1f - part)
        val body = lean + total
        // what cannot be lost, 3 % of a man and 6 % of a woman
        val needed = minOf(mix(sex, 0.03f, 0.06f) * body, total)
        val free = total - needed
        val skin = (mix(sex, 0.76f, 0.87f) - 0.004f * max(0f, fat.percent - reference(sex))).coerceAtLeast(0.6f)
        val inner = free * (1f - skin)
        val organs = inner * 0.55f * exp(ORGAN_SPREAD * fat.inside)
        val rest = inner * 0.45f
        return FatMass(lean, (free - organs - rest).coerceAtLeast(0f), organs, needed + rest)
    }

    private fun factor(site: FatSite, sex: Float, fat: FatShape): Float {
        var sum = 0f
        for ((area, amount) in fat.amounts) sum += area.spread(sex) * amount * (area.sites[site] ?: continue)
        return exp(sum)
    }

    /** Millimetres of every [FatSite] when the whole is at [level], 1 being the [reference]. */
    internal fun at(level: Float, sex: Float, fat: FatShape): FloatArray =
        FloatArray(FatSite.entries.size) { i -> FatSite.entries[i].let { max(THINNEST, it.usual(sex) * level.pow(it.gain(sex))) * factor(it, sex, fat) } }

    /** The usual lean weight of an adult; what the numbers of [ring] go by. */
    private fun usualLean(sex: Float) = mix(sex, 58f, 42f)

    private fun usualSurface(sex: Float) = mix(sex, 1.69f, 1.49f)

    /** Millimetres of fat of every [FatSite] for a body of average build. A woman is not read below [LEANEST_WOMAN], where hardly any is left under the skin. */
    fun thickness(sex: Float, asked: FatShape): FloatArray {
        val fat = asked.copy(percent = max(asked.percent, mix(sex, LEAST, LEANEST_WOMAN)))
        val litres = mass(sex, usualLean(sex), fat).underSkin / PURE / TISSUE_KG
        val wanted = litres / usualSurface(sex)
        var level = 1f
        repeat(40) {
            val t = at(level, sex, fat)
            var sum = 0f
            FatSite.entries.forEachIndexed { i, s -> sum += s.share / 100f * t[i] * (1f + t[i] / 2f / s.round) }
            level *= (wanted / sum).pow(0.7f)
        }
        return at(level, sex, fat)
    }

    private val rings: Map<MeasurementSite, Map<FatSite, Float>> = run {
        val arm = mapOf(FatSite.TRICEPS to 0.45f, FatSite.BICEPS to 0.55f)
        val thigh = mapOf(FatSite.FRONT_THIGH to 0.4f, FatSite.INNER_THIGH to 0.25f, FatSite.BACK_THIGH to 0.35f)
        val calf = mapOf(FatSite.CALF to 0.65f, FatSite.SHIN to 0.35f)
        val forearm = mapOf(FatSite.FOREARM to 1f)
        mapOf(
            MeasurementSite.NECK to mapOf(FatSite.NECK to 0.7f, FatSite.NAPE to 0.3f),
            MeasurementSite.CHEST to mapOf(FatSite.CHEST to 0.4f, FatSite.SIDE_CHEST to 0.25f, FatSite.UPPER_BACK to 0.4f),
            MeasurementSite.WAIST to mapOf(FatSite.LOWER_ABDOMEN to 0.4f, FatSite.UPPER_ABDOMEN to 0.1f, FatSite.FLANK to 0.4f, FatSite.LUMBAR to 0.25f),
            MeasurementSite.HIPS to mapOf(FatSite.BUTTOCK to 0.35f, FatSite.HIP to 0.35f, FatSite.LOWER_ABDOMEN to 0.15f, FatSite.FRONT_THIGH to 0.15f),
            MeasurementSite.BICEP_LEFT to arm, MeasurementSite.BICEP_RIGHT to arm, MeasurementSite.FOREARM_LEFT to forearm, MeasurementSite.FOREARM_RIGHT to forearm,
            MeasurementSite.THIGH_LEFT to thigh, MeasurementSite.THIGH_RIGHT to thigh, MeasurementSite.CALF_LEFT to calf, MeasurementSite.CALF_RIGHT to calf
        )
    }

    /** Centimetres [fat] adds to every tape: the layer all around, and at the waist what the fat between the organs pushes out. */
    fun girths(sex: Float, fat: FatShape): Map<MeasurementSite, Float> {
        val t = thickness(sex, fat)
        return rings.mapValues { (site, parts) ->
            val layer = 2f * PI.toFloat() / 10f * parts.entries.sumOf { (s, w) -> (t[s.ordinal] * w).toDouble() }.toFloat()
            if (site == MeasurementSite.WAIST) layer + mass(sex, usualLean(sex), fat).organs / PURE / TISSUE_KG * ORGAN_CM else if (site == MeasurementSite.CHEST && sex > 0f) layer + sex * bustGirth(bust(fat), BodyPresets.female.height) else layer
        }
    }

    /** Centimetres the tape round the chest is longer for [litres] on each side in a sports bra, on a body [height] metres tall. */
    fun bustGirth(litres: Float, height: Float): Float = if (litres <= 0f) 0f else 19.5f * litres.pow(0.66f) * (BodyPresets.female.height / height)

    /** Litres of each side: about twice what is called very large. */
    const val BUST_LARGEST = 3f

    /** How much of the bust is fat. */
    const val BUST_FAT = 0.6f

    /** How much larger the bust is for an amount of it, as a logarithm: gentle in the middle, far at the ends. */
    private fun bustSpread(amount: Float): Float = BUST_STEP * amount + BUST_BEND * amount * amount * amount
    private const val BUST_STEP = 0.45f
    private const val BUST_BEND = 0.07f

    /** The amount that makes the bust [ratio] times as large as [amount] does. */
    fun bustAmount(amount: Float, ratio: Float): Float {
        val p = BUST_STEP / BUST_BEND
        val of = (bustSpread(amount) + ln(ratio.coerceAtLeast(1e-4f))) / BUST_BEND
        return 2f * sqrt(p / 3f) * sinh(asinh(1.5f * of / p * sqrt(3f / p)) / 3f)
    }

    /** Litres of each side. 0.48 is the mean of 110 women of 41 (BMI 23.7); it goes up about twice from normal weight to obesity. */
    fun bust(fat: FatShape): Float = (0.44f * exp(0.04f * (fat.percent - median(1f))) * exp(bustSpread(fat.bust))).coerceIn(0.03f, BUST_LARGEST)
}
