package com.ashrdev.aznd.ui.body.shape

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ashrdev.aznd.data.body.BodyMeasurement
import com.ashrdev.aznd.domain.body.MeasurementSite
import com.ashrdev.aznd.domain.nutrition.Sex
import com.ashrdev.aznd.platform.SettingsFactory
import com.ashrdev.aznd.platform.json.JSONArray
import com.ashrdev.aznd.platform.json.JSONObject
import com.ashrdev.aznd.ui.body3d.BodyReference
import com.ashrdev.aznd.ui.body3d.BodyShape
import com.ashrdev.aznd.ui.settings.PerformanceStore
import com.russhwolf.settings.Settings

/** A shape kept under a name. */
data class SavedShape(val name: String, val custom: BodyCustom)

/**
 * The body of the user: the logged tape values, what was set by hand on the Body screen, and the shapes saved there. [shape] is what every body model in the
 * app shows. [edit] changes it at once and [commit] writes it down, so that a slider can move without a write for every step.
 */
object BodyShapeStore {
    private const val PREFS = "aznd_body_shape"
    private const val KEY_CUSTOM = "custom"
    private const val KEY_SAVED = "saved"
    private const val KEY_DIAL = "dial"
    private const val KEY_MUSCLES = "show_muscles"
    private const val KEY_BONES = "show_bones"

    private var prefs: Settings? = null
    private var unwritten = false

    var custom by mutableStateOf(BodyCustom())
        private set
    var saved by mutableStateOf(emptyList<SavedShape>())
        private set
    var sex by mutableStateOf<Sex?>(null)
    var dial by mutableStateOf(true)
        private set
    var showMuscles by mutableStateOf(true)
        private set
    var showBones by mutableStateOf(true)
        private set
    private var logged by mutableStateOf(emptyMap<MeasurementSite, TapeValue>())

    /** The body as measured, without anything set by hand. */
    val measuredShape: BodyShape by derivedStateOf {
        BodyShape.fromMeasurements(sex, if (PerformanceStore.matchMeasurements) logged.mapValues { it.value.cm } else emptyMap())
    }

    val shape: BodyShape by derivedStateOf { custom.shape(sex, tape()) }

    fun init(settings: SettingsFactory) {
        if (prefs != null) return
        val p = settings.open(PREFS)
        prefs = p
        custom = runCatching { p.getStringOrNull(KEY_CUSTOM)?.let { BodyCustom.fromJson(JSONObject(it)) } }.getOrNull() ?: BodyCustom()
        saved = runCatching {
            val list = JSONArray(p.getStringOrNull(KEY_SAVED) ?: "[]")
            List(list.length()) { i -> list.getJSONObject(i).let { SavedShape(it.getString("name"), BodyCustom.fromJson(it.getJSONObject("shape"))) } }
        }.getOrNull().orEmpty()
        dial = p.getBoolean(KEY_DIAL, true)
        showMuscles = p.getBoolean(KEY_MUSCLES, true)
        showBones = p.getBoolean(KEY_BONES, true)
    }

    /** The measurements of the log, in any order; the newest of each site counts. */
    fun setMeasurements(all: List<BodyMeasurement>) {
        val newest = HashMap<MeasurementSite, TapeValue>()
        for (e in all) {
            val site = MeasurementSite.fromName(e.site) ?: continue
            if (site == MeasurementSite.BODY_FAT) continue
            if ((newest[site]?.at ?: Long.MIN_VALUE) < e.measuredAt) newest[site] = TapeValue(e.valueCm, e.measuredAt)
        }
        logged = newest
    }

    private fun logged(site: MeasurementSite): TapeValue? = if (PerformanceStore.matchMeasurements) logged[site] else null

    /** Whether the value of [site] was set by hand and no newer one has been logged. */
    fun isSet(site: MeasurementSite): Boolean {
        val own = custom.sizes[site] ?: return false
        return own.at >= (logged(site)?.at ?: Long.MIN_VALUE)
    }

    /** The tape value of [site] the model has now. */
    fun cm(site: MeasurementSite): Double =
        if (isSet(site)) custom.sizes.getValue(site).cm else logged(site)?.cm ?: BodyReference.cm(site, if (sex == Sex.FEMALE) 1f else 0f)

    private fun tape(): Map<MeasurementSite, Double> {
        val out = HashMap<MeasurementSite, Double>()
        for (site in MeasurementSite.entries) if (isSet(site) || logged(site) != null) out[site] = cm(site)
        return out
    }

    fun edit(value: BodyCustom) {
        custom = value
        unwritten = true
    }

    fun commit() {
        if (!unwritten) return
        unwritten = false
        prefs?.putString(KEY_CUSTOM, custom.toJson().toString())
    }

    /** Keeps the shape under [name]; a shape of that name is replaced. */
    fun save(name: String) {
        saved = saved.filter { it.name != name } + SavedShape(name, custom)
        writeSaved()
    }

    /** Puts a saved shape on. Its sizes count from [now], so that older measurements do not hide them. */
    fun load(shape: SavedShape, now: Long) {
        edit(shape.custom.copy(sizes = shape.custom.sizes.mapValues { it.value.copy(at = now) }))
        commit()
    }

    fun delete(shape: SavedShape) {
        saved = saved - shape
        writeSaved()
    }

    private fun writeSaved() {
        val list = JSONArray()
        saved.forEach { list.put(JSONObject().put("name", it.name).put("shape", it.custom.toJson())) }
        prefs?.putString(KEY_SAVED, list.toString())
    }

    fun chooseDial(on: Boolean) {
        dial = on
        prefs?.putBoolean(KEY_DIAL, on)
    }

    fun chooseMuscles(on: Boolean) {
        showMuscles = on
        prefs?.putBoolean(KEY_MUSCLES, on)
    }

    fun chooseBones(on: Boolean) {
        showBones = on
        prefs?.putBoolean(KEY_BONES, on)
    }
}
