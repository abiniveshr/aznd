package com.ashrdev.aznd.ui.body.shape

import com.ashrdev.aznd.domain.body.MeasurementSite
import com.ashrdev.aznd.domain.nutrition.Sex
import com.ashrdev.aznd.platform.json.JSONArray
import com.ashrdev.aznd.platform.json.JSONObject
import com.ashrdev.aznd.ui.body3d.AbShape
import com.ashrdev.aznd.ui.body3d.BodyShape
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
}

/**
 * Everything set by hand on the Body screen. What is missing follows the logged measurements and the model. [growth] holds the amounts of
 * [BodyShape.muscleGrowth]; [sizes] are tape values that count until a newer one is logged.
 */
data class BodyCustom(
    val sizes: Map<MeasurementSite, TapeValue> = emptyMap(),
    val growth: Map<String, Float> = emptyMap(),
    val forms: MuscleFormShape = MuscleFormShape(),
    val skeleton: SkeletonShape = SkeletonShape(),
    val abs: AbChoice? = null
) {
    val isEmpty: Boolean get() = sizes.isEmpty() && growth.isEmpty() && forms.isNeutral && skeleton.isNeutral && abs == null

    /** The body with the tape values [tape] (centimetres) and these settings. */
    fun shape(sex: Sex?, tape: Map<MeasurementSite, Double>): BodyShape =
        BodyShape.fromMeasurements(sex, tape, skeleton).copy(muscleGrowth = growth, forms = forms, abs = abs?.shape() ?: AbShape())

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
        return out
    }

    companion object {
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
                }
            )
        }
    }
}
