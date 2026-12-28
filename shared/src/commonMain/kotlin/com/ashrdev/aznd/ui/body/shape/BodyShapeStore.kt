package com.ashrdev.aznd.ui.body.shape

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ashrdev.aznd.data.body.BodyMeasurement
import com.ashrdev.aznd.domain.body.MeasurementSite
import com.ashrdev.aznd.domain.nutrition.Sex
import com.ashrdev.aznd.platform.SettingsFactory
import com.ashrdev.aznd.platform.json.JSONArray
import com.ashrdev.aznd.platform.json.JSONObject
import com.ashrdev.aznd.platform.nowMillis
import com.ashrdev.aznd.ui.body3d.BodyHair
import com.ashrdev.aznd.ui.body3d.BodyReference
import com.ashrdev.aznd.ui.body3d.BodyShape
import com.ashrdev.aznd.ui.body3d.EyeColour
import com.ashrdev.aznd.ui.body3d.FaceLook
import com.ashrdev.aznd.ui.body3d.FatShape
import com.ashrdev.aznd.ui.body3d.Finish
import com.ashrdev.aznd.ui.body3d.FreckleArea
import com.ashrdev.aznd.ui.body3d.Hair
import com.ashrdev.aznd.ui.body3d.HairColour
import com.ashrdev.aznd.ui.body3d.HairStyle
import com.ashrdev.aznd.ui.body3d.HairType
import com.ashrdev.aznd.ui.body3d.RenderStyle
import com.ashrdev.aznd.ui.body3d.SkinChoice
import com.ashrdev.aznd.ui.body3d.SkinStudio
import com.ashrdev.aznd.ui.body3d.SkinTone
import com.ashrdev.aznd.ui.body3d.Undertone
import com.ashrdev.aznd.ui.body3d.VeinType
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
    private const val KEY_FAT = "show_fat"
    private const val KEY_CLEAR = "clear_fat"
    private const val KEY_SKIN = "skin"
    private const val KEY_SKIN_ON = "show_skin"
    private const val MOST_STEPS = 40
    private const val ONE_STEP_MS = 700L

    private var prefs: Settings? = null
    private var unwritten = false

    /** Earlier states, the newest last; [before] is the one the edits since the last [commit] started from. */
    private val past = mutableStateListOf<BodyCustom>()
    private var before: BodyCustom? = null
    private var lastStep = 0L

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
    var showFat by mutableStateOf(false)
        private set

    /** Whether the muscles show through the fat on its own page. */
    var clearFat by mutableStateOf(false)
        private set
    var skin by mutableStateOf(SkinChoice())
        private set
    var skinOn by mutableStateOf(true)
        private set
    private var logged by mutableStateOf(emptyMap<MeasurementSite, TapeValue>())
    private var loggedFat by mutableStateOf<Double?>(null)

    /** The body as measured, without anything set by hand. */
    val measuredShape: BodyShape by derivedStateOf {
        BodyCustom().let { it.shape(sex, tape(it), fatLogged()) }
    }

    val measuredFat: FatShape by derivedStateOf { coverOf(BodyCustom()).fat }

    val shape: BodyShape by derivedStateOf { shapeOf(custom) }

    /** The body with [settings] instead of the ones it has. */
    fun shapeOf(settings: BodyCustom): BodyShape = settings.shape(sex, tape(settings), fatLogged())

    /** The fat of the body and what it does to the tapes. */
    val cover: FatCover by derivedStateOf { coverOf(custom) }

    fun coverOf(settings: BodyCustom): FatCover = settings.cover(sex, tape(settings), fatLogged())

    private fun fatLogged(): Double? = if (PerformanceStore.matchMeasurements) loggedFat else null

    fun init(settings: SettingsFactory) {
        if (prefs != null) return
        val p = settings.open(PREFS)
        prefs = p
        custom = runCatching { p.getStringOrNull(KEY_CUSTOM)?.let { BodyCustom.fromJson(JSONObject(it)) } }.getOrNull() ?: BodyCustom()
        SkinStudio.face = custom.face
        saved = runCatching {
            val list = JSONArray(p.getStringOrNull(KEY_SAVED) ?: "[]")
            List(list.length()) { i -> list.getJSONObject(i).let { SavedShape(it.getString("name"), BodyCustom.fromJson(it.getJSONObject("shape"))) } }
        }.getOrNull().orEmpty()
        dial = p.getBoolean(KEY_DIAL, true)
        showMuscles = p.getBoolean(KEY_MUSCLES, true)
        showBones = p.getBoolean(KEY_BONES, true)
        showFat = p.getBoolean(KEY_FAT, false)
        clearFat = p.getBoolean(KEY_CLEAR, false)
        skin = runCatching { p.getStringOrNull(KEY_SKIN)?.let { skinOf(JSONObject(it)) } }.getOrNull() ?: SkinChoice()
        skinOn = p.getBoolean(KEY_SKIN_ON, true)
        SkinStudio.choice = skin.takeIf { skinOn }
    }

    /** The measurements of the log, in any order; the newest of each site counts. */
    fun setMeasurements(all: List<BodyMeasurement>) {
        val newest = HashMap<MeasurementSite, TapeValue>()
        var fat: Double? = null
        var fatAt = Long.MIN_VALUE
        for (e in all) {
            val site = MeasurementSite.fromName(e.site) ?: continue
            if (site == MeasurementSite.BODY_FAT) {
                if (e.measuredAt > fatAt) { fatAt = e.measuredAt; fat = e.valueCm }
                continue
            }
            if ((newest[site]?.at ?: Long.MIN_VALUE) < e.measuredAt) newest[site] = TapeValue(e.valueCm, e.measuredAt)
        }
        logged = newest
        loggedFat = fat
    }

    private fun logged(site: MeasurementSite): TapeValue? = if (PerformanceStore.matchMeasurements) logged[site] else null

    /** Whether the value of [site] was set by hand and no newer one has been logged. */
    fun isSet(site: MeasurementSite, settings: BodyCustom = custom): Boolean {
        val own = settings.sizes[site] ?: return false
        return own.at >= (logged(site)?.at ?: Long.MIN_VALUE)
    }

    /** Whether [site] has a value, set by hand or logged. The tape of any other follows its muscles. */
    fun isKnown(site: MeasurementSite, settings: BodyCustom = custom): Boolean = isSet(site, settings) || logged(site) != null

    /** What the tape of [site] says with the fat the body has here, or the usual value. */
    fun cm(site: MeasurementSite, settings: BodyCustom = custom): Double =
        (if (settings === custom) cover else coverOf(settings)).let { taken(site, settings) + if (isKnown(site, settings)) it.shift(site) else it.over(site) }

    /** What has to be kept for the tape of [site] to say [cm]. */
    fun tapeOf(site: MeasurementSite, cm: Double, at: Long, settings: BodyCustom = custom): TapeValue =
        TapeValue(cm - (if (settings === custom) cover else coverOf(settings)).shift(site), at)

    /** The tape value of [site] as it was measured or set. */
    private fun taken(site: MeasurementSite, settings: BodyCustom = custom): Double =
        if (isSet(site, settings)) settings.sizes.getValue(site).cm else logged(site)?.cm ?: BodyReference.cm(site, if (sex == Sex.FEMALE) 1f else 0f)

    private fun tape(settings: BodyCustom): Map<MeasurementSite, Double> {
        val out = HashMap<MeasurementSite, Double>()
        for (site in MeasurementSite.entries) if (isKnown(site, settings)) out[site] = taken(site, settings)
        return out
    }

    fun edit(value: BodyCustom) {
        if (before == null) before = custom
        custom = value
        SkinStudio.face = value.face
        unwritten = true
    }

    /** Writes the edits down as one step that [undo] takes back. Steps that follow each other quickly, as with a held button, count as one. */
    fun commit() {
        val from = before
        before = null
        val now = nowMillis()
        if (from != null && from != custom) {
            if (past.isEmpty() || now - lastStep > ONE_STEP_MS) {
                past.add(from)
                if (past.size > MOST_STEPS) past.removeAt(0)
            }
            lastStep = now
        }
        write()
    }

    val canUndo: Boolean get() = past.isNotEmpty()

    fun undo() {
        val last = past.removeLastOrNull() ?: return
        before = null
        lastStep = 0L
        custom = last
        SkinStudio.face = last.face
        unwritten = true
        write()
    }

    private fun write() {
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
        lastStep = 0L
        edit(shape.custom.copy(sizes = shape.custom.sizes.mapValues { it.value.copy(at = now) }))
        commit()
    }

    fun rename(shape: SavedShape, name: String) {
        saved = saved.map { if (it == shape) it.copy(name = name) else it }
        writeSaved()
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

    fun chooseFat(on: Boolean) {
        showFat = on
        prefs?.putBoolean(KEY_FAT, on)
    }

    fun chooseClearFat(on: Boolean) {
        clearFat = on
        prefs?.putBoolean(KEY_CLEAR, on)
    }

    fun chooseSkinOn(on: Boolean) {
        skinOn = on
        SkinStudio.choice = skin.takeIf { on }
        prefs?.putBoolean(KEY_SKIN_ON, on)
    }

    /** Shows [value] at once; [writeSkin] keeps it. */
    fun chooseSkin(value: SkinChoice) {
        skin = value
        SkinStudio.choice = value.takeIf { skinOn }
    }

    fun writeSkin() {
        val c = skin
        val o = JSONObject()
        o.put("tone", c.tone).put("under", c.under.name).put("finish", c.finish.name).put("eyes", c.eyeColour.name)
        o.put("hair", c.hair.name).put("hairColour", c.hairColour.name).put("brows", c.brows.toDouble()).put("stubble", c.stubble.toDouble())
        o.put("hairType", c.hairType.name).put("hairLength", c.hairLength.toDouble()).put("hairStyle", c.hairStyle.name).put("hairFade", c.hairFade.toDouble()).put("hairDensity", c.hairDensity.toDouble()).put("beardLength", c.beardLength.toDouble()).put("render", c.render.name)
        c.bodyHair.let { h -> o.put("chestHair", h.chest.toDouble()).put("bellyHair", h.belly.toDouble()).put("armHair", h.arms.toDouble()).put("legHair", h.legs.toDouble()).put("pitHair", h.armpits.toDouble()).put("bodyHairLength", h.length.toDouble()) }
        o.put("look", c.look.toJson())
        o.put("freckles", c.freckles.toDouble()).put("freckleArea", c.freckleArea.name).put("moles", c.moles)
        o.put("tanLine", c.tanLine.toDouble()).put("pore", c.pore.toDouble()).put("areola", c.areolaSize.toDouble()).put("stage", c.stageLights)
        c.vascular?.let { o.put("veins", it.toDouble()) }
        o.put("veinType", c.veinType.name).put("veinWidth", c.veinWidth.toDouble()).put("veinBranches", c.veinBranches.toDouble()).put("veinPattern", c.veinPattern)
        c.striation?.let { o.put("fibres", it.toDouble()) }
        c.marks?.let { o.put("marks", it.toDouble()) }
        prefs?.putString(KEY_SKIN, o.toString())
    }

    private fun skinOf(o: JSONObject): SkinChoice {
        val d = SkinChoice()
        fun share(key: String): Float? = if (o.has(key)) o.getDouble(key).toFloat().coerceIn(0f, 1f) else null
        fun <T : Enum<T>> one(all: List<T>, key: String, other: T): T = if (o.has(key)) all.firstOrNull { it.name == o.getString(key) } ?: other else other
        return SkinChoice(
            tone = if (o.has("tone")) o.getInt("tone").coerceIn(1, SkinTone.TONES) else d.tone,
            under = one(Undertone.entries, "under", d.under), finish = one(Finish.entries, "finish", d.finish), eyeColour = one(EyeColour.entries, "eyes", d.eyeColour),
            hair = one(Hair.entries, "hair", d.hair), hairColour = one(HairColour.entries, "hairColour", d.hairColour), brows = share("brows") ?: d.brows, stubble = share("stubble") ?: d.stubble,
            hairType = one(HairType.entries, "hairType", d.hairType), hairLength = share("hairLength") ?: d.hairLength, hairStyle = one(HairStyle.entries, "hairStyle", d.hairStyle), hairFade = share("hairFade") ?: d.hairFade, hairDensity = share("hairDensity") ?: d.hairDensity,
            beardLength = share("beardLength") ?: d.beardLength, render = one(RenderStyle.offered, "render", d.render),
            bodyHair = d.bodyHair.let { h -> BodyHair(share("chestHair") ?: h.chest, share("bellyHair") ?: h.belly, share("armHair") ?: h.arms, share("legHair") ?: h.legs, share("pitHair") ?: h.armpits, share("bodyHairLength") ?: h.length) }, look = o.optJSONObject("look")?.let(FaceLook::fromJson) ?: d.look,
            freckles = share("freckles") ?: d.freckles, freckleArea = one(FreckleArea.entries, "freckleArea", d.freckleArea),
            moles = if (o.has("moles")) o.getInt("moles").coerceIn(0, 30) else d.moles, tanLine = share("tanLine") ?: d.tanLine, pore = share("pore") ?: d.pore,
            areolaSize = if (o.has("areola")) o.getDouble("areola").toFloat().coerceIn(8f, 22f) else d.areolaSize,
            stageLights = o.has("stage") && o.getBoolean("stage"), vascular = share("veins"),
            veinType = one(VeinType.entries, "veinType", d.veinType), veinWidth = share("veinWidth") ?: d.veinWidth, veinBranches = share("veinBranches") ?: d.veinBranches,
            veinPattern = if (o.has("veinPattern")) o.getInt("veinPattern").coerceIn(1, SkinChoice.VEIN_PATTERNS) else d.veinPattern,
            striation = share("fibres"), marks = share("marks")
        )
    }
}
