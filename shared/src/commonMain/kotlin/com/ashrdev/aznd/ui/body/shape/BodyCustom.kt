package com.ashrdev.aznd.ui.body.shape

import com.ashrdev.aznd.domain.body.MeasurementSite
import com.ashrdev.aznd.domain.nutrition.Sex
import com.ashrdev.aznd.platform.json.JSONArray
import com.ashrdev.aznd.platform.json.JSONObject
import com.ashrdev.aznd.ui.body3d.AbShape
import com.ashrdev.aznd.ui.body3d.BodyProportions
import com.ashrdev.aznd.ui.body3d.BodyReference
import com.ashrdev.aznd.ui.body3d.BodyShape
import com.ashrdev.aznd.ui.body3d.FaceControl
import com.ashrdev.aznd.ui.body3d.FaceForm
import com.ashrdev.aznd.ui.body3d.FaceShape
import com.ashrdev.aznd.ui.body3d.FatArea
import com.ashrdev.aznd.ui.body3d.FatEstimate
import com.ashrdev.aznd.ui.body3d.FatForm
import com.ashrdev.aznd.ui.body3d.FatModel
import com.ashrdev.aznd.ui.body3d.FatShape
import com.ashrdev.aznd.ui.body3d.FatSite
import com.ashrdev.aznd.ui.body3d.MuscleForm
import com.ashrdev.aznd.ui.body3d.MuscleFormShape
import com.ashrdev.aznd.ui.body3d.SkeletalAxis
import com.ashrdev.aznd.ui.body3d.SkeletonShape

/** A tape value in centimetres and when it was measured or set. */
data class TapeValue(val cm: Double, val at: Long)

/** The lines across the abs as the user picks them; see [AbShape.of]. */
data class AbChoice(
    val count: Int = 3,
    val placement: List<Float> = emptyList(),
    val gap: Float = 0.0038f,
    val offset: Float = 0f,
    val definition: Float = 1f
) {
    fun shape(): AbShape = AbShape.of(count, placement, gap, offset, definition)

    /** The same choice without places that are only written down as unmoved. */
    fun settled(): AbChoice = if (placement.all { it == 0f }) copy(placement = emptyList()) else this
}

/**
 * The fat as set by hand. Without a [percent] it is estimated from the measurements. [keepSizes] is for a percentage that was measured: the tapes stay and the muscles
 * take up the difference. Otherwise the muscles stay as they are and the body gets wider or slimmer round them.
 */
data class FatChoice(val percent: Float? = null, val amounts: Map<FatArea, Float> = emptyMap(), val inside: Float = 0f, val bust: Float = 0f, val forms: Map<FatForm, Float> = emptyMap(), val keepSizes: Boolean = false) {
    fun settled(): FatChoice = copy(amounts = amounts.filterValues { it != 0f }, forms = forms.filterValues { it != 0f })
}

/** What the fat of a body adds to its tapes, in centimetres. The sizes of the model are the ones of a body with the usual amount of fat, which [usual] stands for. */
class FatCover(sex: Sex?, val estimate: FatEstimate, choice: FatChoice) {
    private val s = if (sex == Sex.FEMALE) 1f else 0f

    val fat = FatShape(choice.percent ?: estimate.percent, choice.amounts, choice.inside, choice.bust, choice.forms)

    /** The fat the tapes were taken with. */
    private val taken = if (choice.keepSizes || choice.percent == null && choice.settled() == FatChoice(keepSizes = choice.keepSizes)) fat else FatShape(estimate.percent)
    private val usual = FatShape(FatModel.median(s))
    private val now = FatModel.girths(s, fat)
    private val then = if (taken == fat) now else FatModel.girths(s, taken)
    private val norm = FatModel.girths(s, usual)

    /** From a tape as it was taken to what it says with the fat the body has here. */
    fun shift(site: MeasurementSite): Float = (now[site] ?: 0f) - (then[site] ?: 0f)

    /** From a tape of the model to the one round the fat. */
    fun over(site: MeasurementSite): Float = (now[site] ?: 0f) - (norm[site] ?: 0f)

    /**
     * The tapes of the model for the ones that were taken; [unit] is what each says on the model as it is. What is not fat counts against what is not fat there:
     * a lean arm of the same size has more muscle in it.
     */
    fun model(tape: Map<MeasurementSite, Double>, unit: (MeasurementSite) -> Float): Map<MeasurementSite, Double> = tape.mapValues { (site, cm) ->
        val usual = norm[site] ?: return@mapValues cm
        val whole = unit(site)
        ((cm - (then[site] ?: 0f)) * whole / (whole - usual)).coerceAtLeast(cm * 0.3)
    }

    /** What the tape round the fat says where the model has [ratio] times its own; [unit] as in [model]. */
    fun outside(site: MeasurementSite, ratio: Float, unit: Float): Float = ratio * (unit - (norm[site] ?: 0f)) + (now[site] ?: 0f)

    /** Room the layer needs between the arms and the trunk, and between the thighs, beyond what the model has there. In metres. */
    fun room(): Pair<Float, Float> = FatModel.thickness(s, fat).let { t ->
        ((t[FatSite.FLANK.ordinal] * 0.6f + t[FatSite.SIDE_CHEST.ordinal] * 0.4f + t[FatSite.BICEPS.ordinal]) / 1000f - ARM_GAP).coerceAtLeast(0f) to
            (t[FatSite.INNER_THIGH.ordinal] / 1000f - LEG_GAP).coerceAtLeast(0f)
    }

    private companion object {
        const val ARM_GAP = 0.026f
        const val LEG_GAP = 0.018f
    }
}

/**
 * Everything set by hand on the Body screen. What is missing follows the logged measurements and the model. [growth] holds the amounts of
 * [BodyShape.muscleGrowth]; [sizes] are tape values that count until a newer one is logged. With [keepProportions] height changes nothing but the size.
 */
data class BodyCustom(
    val sizes: Map<MeasurementSite, TapeValue> = emptyMap(),
    val growth: Map<String, Float> = emptyMap(),
    val forms: MuscleFormShape = MuscleFormShape(),
    val skeleton: SkeletonShape = SkeletonShape(),
    val abs: AbChoice? = null,
    val keepProportions: Boolean = false,
    val fat: FatChoice = FatChoice(),
    val face: FaceShape = FaceShape()
) {
    val isEmpty: Boolean get() = face == FaceShape() && fat.settled() == FatChoice() && sizes.isEmpty() && growth.isEmpty() && forms.isNeutral && skeleton.isNeutral && abs == null && !keepProportions

    /** Whether [other] is the same shape, whenever its sizes were set. */
    fun sameAs(other: BodyCustom): Boolean = copy(sizes = emptyMap()) == other.copy(sizes = emptyMap()) && sizes.mapValues { it.value.cm } == other.sizes.mapValues { it.value.cm }

    /** The fat for the tape values [tape] (centimetres) and the body fat [percent] that was logged. */
    fun cover(sex: Sex?, tape: Map<MeasurementSite, Double>, percent: Double?): FatCover = FatCover(sex, FatEstimate.of(sex, tape, percent), fat)

    /** The body with the tape values [tape] (centimetres), the logged body fat [percent] and these settings. */
    fun shape(sex: Sex?, tape: Map<MeasurementSite, Double>, percent: Double? = null): BodyShape {
        val cover = cover(sex, tape, percent)
        val (arms, legs) = cover.room()
        val s = if (sex == Sex.FEMALE) 1f else 0f
        val height = (tape[MeasurementSite.HEIGHT] ?: BodyReference.cm(MeasurementSite.HEIGHT, s)).toFloat()
        val asked = BodyShape.fromMeasurements(sex, cover.model(tape) { BodyReference.unit(it, s, height, skeleton, keepProportions) }, skeleton, keepProportions)
        return BodyProportions.carry(BodyProportions.together(asked), cover.fat.percent, asked.free)
            .copy(muscleGrowth = growth.mapValues { it.value.coerceAtMost(LARGEST_MUSCLE) }, forms = forms, abs = abs?.shape() ?: AbShape(), armRoom = arms, legRoom = legs)
    }

    fun toJson(): JSONObject {
        fun <K> numbers(map: Map<K, Float>, name: (K) -> String) = JSONObject().also { o -> map.forEach { (k, v) -> o.put(name(k), v.toDouble()) } }
        val out = JSONObject()
        if (sizes.isNotEmpty()) {
            out.put("sizes", JSONObject().also { o -> sizes.forEach { (k, v) -> o.put(k.name, JSONObject().put("cm", v.cm).put("at", v.at)) } })
        }
        if (growth.isNotEmpty()) out.put("growth", numbers(growth) { it })
        if (!forms.isNeutral) {
            out.put("forms", JSONObject().put("both", numbers(forms.values) { it.name }).put("left", numbers(forms.left) { it.name }).put("right", numbers(forms.right) { it.name }))
        }
        if (!skeleton.isNeutral) {
            out.put("bones", JSONObject().put("both", numbers(skeleton.values) { it.name }).put("left", numbers(skeleton.left) { it.name }).put("right", numbers(skeleton.right) { it.name }))
        }
        abs?.let { a ->
            val places = JSONArray()
            a.placement.forEach { places.put(it.toDouble()) }
            out.put("abs", JSONObject().put("count", a.count).put("placement", places).put("gap", a.gap.toDouble()).put("offset", a.offset.toDouble()).put("definition", a.definition.toDouble()))
        }
        if (fat != FatChoice()) {
            val f = JSONObject().put("where", numbers(fat.settled().amounts) { it.name }).put("inside", fat.inside.toDouble()).put("bust", fat.bust.toDouble()).put("forms", numbers(fat.settled().forms) { it.name }).put("keep_sizes", fat.keepSizes)
            fat.percent?.let { f.put("percent", it.toDouble()) }
            out.put("fat", f)
        }
        if (keepProportions) out.put("keepProportions", true)
        if (face != FaceShape()) {
            val mix = JSONArray()
            face.mix.forEach { mix.put(it.toDouble()) }
            out.put("face", JSONObject().put("age", face.age.toDouble()).put("mix", mix).put("sliders", numbers(face.sliders) { it.name }).put("slidersLeft", numbers(face.leftSliders) { it.name })
                .put("slidersRight", numbers(face.rightSliders) { it.name }).put("forms", numbers(face.forms) { it.name }).put("formsLeft", numbers(face.leftForms) { it.name })
                .put("formsRight", numbers(face.rightForms) { it.name }).put("development", face.development.toDouble()))
        }
        return out
    }

    companion object {
        /** The most of [BodyShape.muscleGrowth] a single muscle can be given. */
        const val LARGEST_MUSCLE = 2.2f

        /** Reads what [toJson] wrote. Names that no longer exist are left out. */
        fun fromJson(o: JSONObject): BodyCustom {
            fun <K> numbers(from: JSONObject?, key: (String) -> K?): Map<K, Float> {
                val out = LinkedHashMap<K, Float>()
                from?.keys()?.forEach { name ->
                    val v = from.optDouble(name).toFloat()
                    val k = key(name)
                    if (k != null && !v.isNaN()) out[k] = v
                }
                return out
            }
            fun form(n: String) = MuscleForm.entries.firstOrNull { it.name == n }
            fun axis(n: String) = SkeletalAxis.entries.firstOrNull { it.name == n }
            val sizes = LinkedHashMap<MeasurementSite, TapeValue>()
            o.optJSONObject("sizes")?.let { s ->
                s.keys().forEach { n ->
                    val e = s.optJSONObject(n)
                    val site = MeasurementSite.fromName(n)
                    val cm = e?.optDouble("cm") ?: Double.NaN
                    if (e != null && site != null && !cm.isNaN()) sizes[site] = TapeValue(cm, e.optLong("at"))
                }
            }
            val f = o.optJSONObject("forms")
            val b = o.optJSONObject("bones")
            val a = o.optJSONObject("abs")
            val w = o.optJSONObject("fat")
            return BodyCustom(
                sizes = sizes,
                growth = numbers(o.optJSONObject("growth")) { it },
                forms = MuscleFormShape(numbers(f?.optJSONObject("both"), ::form), numbers(f?.optJSONObject("left"), ::form), numbers(f?.optJSONObject("right"), ::form)),
                skeleton = SkeletonShape(numbers(b?.optJSONObject("both"), ::axis), numbers(b?.optJSONObject("left"), ::axis), numbers(b?.optJSONObject("right"), ::axis)),
                abs = a?.let {
                    val p = it.optJSONArray("placement")
                    AbChoice(
                        count = it.optInt("count", 3),
                        placement = List(p?.length() ?: 0) { i -> p!!.optDouble(i, 0.0).toFloat() },
                        gap = it.optDouble("gap", 0.0038).toFloat(),
                        offset = it.optDouble("offset", 0.0).toFloat(),
                        definition = it.optDouble("definition", 1.0).toFloat()
                    )
                },
                keepProportions = o.optBoolean("keepProportions", false),
                fat = w?.let {
                    FatChoice(
                        percent = it.optDouble("percent").toFloat().takeUnless { v -> v.isNaN() },
                        amounts = numbers(it.optJSONObject("where")) { n -> FatArea.entries.firstOrNull { a -> a.name == n } },
                        inside = it.optDouble("inside", 0.0).toFloat(), bust = it.optDouble("bust", 0.0).toFloat(),
                        forms = numbers(it.optJSONObject("forms")) { n -> FatForm.entries.firstOrNull { a -> a.name == n } }, keepSizes = it.optBoolean("keep_sizes", false)
                    )
                } ?: FatChoice(),
                face = o.optJSONObject("face")?.let {
                    val m = it.optJSONArray("mix")
                    val usual = FaceShape()
                    fun sliders(name: String) = numbers(it.optJSONObject(name)) { n -> FaceControl.entries.firstOrNull { c -> c.name == n } }
                    fun forms(name: String) = numbers(it.optJSONObject(name)) { n -> FaceForm.entries.firstOrNull { c -> c.name == n } }
                    FaceShape(
                        age = it.optDouble("age", usual.age.toDouble()).toFloat().coerceIn(FaceShape.YOUNGEST, FaceShape.OLDEST),
                        mix = if (m?.length() == usual.mix.size) List(m.length()) { i -> m.optDouble(i, 1.0).toFloat().coerceIn(0f, 1f) } else usual.mix,
                        sliders = sliders("sliders"), leftSliders = sliders("slidersLeft"), rightSliders = sliders("slidersRight"),
                        forms = forms("forms"), leftForms = forms("formsLeft"), rightForms = forms("formsRight"),
                        development = it.optDouble("development", 0.0).toFloat().coerceIn(-1f, 1f)
                    )
                } ?: FaceShape()
            )
        }
    }
}
