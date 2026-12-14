package com.ashrdev.aznd.ui.common.share

import com.ashrdev.aznd.platform.AppServices
import com.ashrdev.aznd.platform.nowMillis
import com.ashrdev.aznd.platform.json.JSONArray
import com.ashrdev.aznd.platform.json.JSONObject
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized

/**
 * A saved, named card design (a template). Its [spec] is a whole poster laid out on sample data; the real data it
 * shows when used comes from the person's choices ([FlexBindings]), not from the preset.
 * [id] 0 or less means "not stored yet". [shippedKey] is the stable key of the built-in preset ([FlexComparisonPreset.key]) this
 * one is, null for the person's own presets; built-in ones cannot be deleted and can be reset to the spec they ship with.
 * [history] holds the specs the preset had before its last updates, newest first, at most [FLEX_PRESET_HISTORY].
 *
 * [menus] are the screens the preset is assigned to (never HOME): sharing from such a screen lists the preset. [defaultFor] is
 * the old "default for this screen" mark: no longer used, only kept in the stored JSON so older data stays readable.
 */
data class FlexCardPreset(
    val id: Long,
    val name: String,
    val spec: FlexSpec,
    val updatedAt: Long,
    val shippedKey: String? = null,
    val history: List<FlexSpec> = emptyList(),
    val menus: Set<FlexPreset> = emptySet(),
    val defaultFor: Set<FlexPreset> = emptySet()
) {
    /** True for a built-in preset (not deletable, resettable). */
    val isShipped: Boolean get() = shippedKey != null
}

/** The sections the preset lists are split into, in the order they are shown. */
enum class FlexPresetGroup(val label: String) {
    COMPARISONS("Comparisons"), SCREEN_SHARES("Screen shares"), SUMMARIES("Summaries")
}

/**
 * The section of this preset. A preset that fits several goes in the first that applies of: Screen shares (assigned to at least one screen,
 * [menus] not empty), Comparisons (a Before / after container that is on, or the "Lift vs lift" preset, which compares two lifts without one),
 * Summaries (the rest).
 */
val FlexCardPreset.group: FlexPresetGroup
    get() = when {
        menus.isNotEmpty() -> FlexPresetGroup.SCREEN_SHARES
        shippedKey == "lift_vs_lift" || spec.blocks.any { it.enabled && it.type == FlexBlockType.COMPARE } -> FlexPresetGroup.COMPARISONS
        else -> FlexPresetGroup.SUMMARIES
    }

/** [this] split into the sections of [FlexPresetGroup] (in their order, a section with no preset left out), each keeping the list's order. */
fun List<FlexCardPreset>.inGroups(): List<Pair<FlexPresetGroup, List<FlexCardPreset>>> =
    FlexPresetGroup.entries.mapNotNull { g -> filter { it.group == g }.takeIf { it.isNotEmpty() }?.let { g to it } }

/** How many earlier versions of a preset are kept for undo. */
const val FLEX_PRESET_HISTORY = 3

/**
 * Keeps the [FlexCardPreset]s: the built-in ones (the comparison presets and one "<Screen> share" per menu screen, added by
 * [ensureShipped]) and the person's own. Plain SharedPreferences with one JSON array string, written with the spec encoding of [specToJson].
 */
class FlexPresetStore(private val services: AppServices) {
    private val prefs = services.settings.open(FILE)

    /** Every preset: the built-in ones first (in the order of [flexShippedPresets]), then the person's, most recently updated first. */
    fun all(): List<FlexCardPreset> = synchronized(LOCK) { ordered(read()) }

    /** The presets assigned to [screen], in list order (built-in first). */
    fun flaggedFor(screen: FlexPreset): List<FlexCardPreset> = all().filter { screen in it.menus }

    /**
     * Assigns preset [id] to [menus] (HOME is ignored). A screen it gains has its photo cards put into
     * blueprint form ([asMenuBlueprint]; the old spec goes on the history). Null when [id] is not stored.
     */
    fun setMenus(id: Long, menus: Set<FlexPreset>): FlexCardPreset? = synchronized(LOCK) {
        val list = read().toMutableList()
        val at = list.indexOfFirst { it.id == id }
        val old = list.getOrNull(at) ?: return@synchronized null
        val flagged = menus.filter { it != FlexPreset.HOME }.toSet()
        var spec = old.spec
        var history = old.history
        if ((flagged - old.menus).isNotEmpty()) {
            val next = spec.asMenuBlueprint()
            if (next != spec) {
                history = (listOf(spec) + history).take(FLEX_PRESET_HISTORY)
                spec = next
            }
        }
        list[at] = old.copy(spec = spec, history = history, menus = flagged, updatedAt = nowMillis())
        write(list)
        read().firstOrNull { it.id == id }
    }

    fun get(id: Long): FlexCardPreset? = synchronized(LOCK) { read().firstOrNull { it.id == id } }

    /**
     * Brings the built-in presets and styles on the phone in line with the ones the code ships: adds new ones, gives one
     * the code changed its new design (the design it had goes on its history, so Undo brings it back) and takes out one
     * the code no longer has. A built-in the code did not change stays as the person has it. Writes nothing when there is
     * nothing to do. It stays a suspend function for its callers.
     */
    suspend fun ensureShipped() {
        FlexPosterStyleStore(services).ensureShipped()
        val all = flexShippedPresets()
        synchronized(LOCK) {
            val before = read()
            val records = shippedRecordsFrom(prefs.getStringOrNull(KEY_SHIPPED))
            val (after, now) = syncShippedPresets(before, records, all, nowMillis()) { nextId(it) }
            if (after != before) write(after)
            if (now != records) prefs.putString(KEY_SHIPPED, shippedRecordsText(now))
        }
    }

    /**
     * Stores [preset] (replacing the one with its id) and returns what was stored. An id of 0 or less gets a new id;
     * [FlexCardPreset.updatedAt] is always set to now. When the stored preset's spec changes, the spec it had goes on
     * its history (newest first, at most [FLEX_PRESET_HISTORY]); the history, [FlexCardPreset.shippedKey], [FlexCardPreset.menus] and
     * [FlexCardPreset.defaultFor] of the stored preset are kept, whatever [preset] carries (assign screens with [setMenus]).
     * A new preset takes its screens from [preset] (none unless the caller says so).
     */
    fun save(preset: FlexCardPreset): FlexCardPreset = synchronized(LOCK) {
        val list = read().toMutableList()
        val id = if (preset.id > 0) preset.id else nextId(list)
        val at = list.indexOfFirst { it.id == id }
        val old = list.getOrNull(at)
        val history = when {
            old == null -> preset.history.take(FLEX_PRESET_HISTORY)
            old.spec != preset.spec -> (listOf(old.spec) + old.history).take(FLEX_PRESET_HISTORY)
            else -> old.history
        }
        val stored = preset.copy(
            id = id, updatedAt = nowMillis(), history = history,
            shippedKey = if (old != null) old.shippedKey else preset.shippedKey,
            menus = if (old != null) old.menus else preset.menus,
            defaultFor = if (old != null) old.defaultFor else preset.defaultFor
        )
        if (at >= 0) list[at] = stored else list += stored
        write(list)
        stored
    }

    /** Deletes the person's preset [id]; a built-in preset (or an unknown id) is left alone. True when it was deleted. */
    fun delete(id: Long): Boolean = synchronized(LOCK) {
        val list = read()
        val target = list.firstOrNull { it.id == id }
        if (target == null || target.shippedKey != null) return@synchronized false
        write(list.filter { it.id != id })
        true
    }

    /** Puts the preset back to the spec before its last update (taken off its history). Null when there is none. */
    fun undo(id: Long): FlexCardPreset? = synchronized(LOCK) {
        val list = read().toMutableList()
        val at = list.indexOfFirst { it.id == id }
        val old = list.getOrNull(at) ?: return@synchronized null
        val previous = old.history.firstOrNull() ?: return@synchronized null
        val stored = old.copy(spec = previous, history = old.history.drop(1), updatedAt = nowMillis())
        list[at] = stored
        write(list)
        stored
    }

    /** Puts a built-in preset back to the spec (and screens) it ships with (its history is cleared). Null when [id] is not a built-in one. */
    suspend fun resetShipped(id: Long): FlexCardPreset? {
        val key = get(id)?.shippedKey ?: return null
        val original = flexShippedPresets().firstOrNull { it.key == key } ?: return null
        return synchronized(LOCK) {
            val list = read().toMutableList()
            val at = list.indexOfFirst { it.id == id }
            val old = list.getOrNull(at) ?: return@synchronized null
            val stored = old.copy(spec = original.spec, history = emptyList(), menus = original.menus, updatedAt = nowMillis())
            list[at] = stored
            write(list)
            read().firstOrNull { it.id == id }
        }
    }

    /**
     * A copy of the person's or a built-in preset named "<name> copy" with a new id (never built-in), null when [id] is not stored.
     * The copy is assigned to the same screens.
     */
    fun duplicate(id: Long): FlexCardPreset? {
        val source = get(id) ?: return null
        return save(source.copy(id = 0, name = "${source.name} copy", shippedKey = null, history = emptyList()))
    }

    /** "Preset N": the first number not used by a name already saved. */
    fun nextDefaultName(): String {
        val names = all().map { it.name }.toSet()
        var n = names.size + 1
        while ("Preset $n" in names) n++
        return "Preset $n"
    }

    private fun nextId(list: List<FlexCardPreset>): Long {
        val next = maxOf(prefs.getLong(KEY_NEXT_ID, 1L), (list.maxOfOrNull { it.id } ?: 0L) + 1L)
        prefs.putLong(KEY_NEXT_ID, next + 1L)
        return next
    }

    private fun read(): List<FlexCardPreset> {
        val text = prefs.getStringOrNull(KEY_PRESETS) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(text)
            buildList {
                for (i in 0 until arr.length()) {
                    // One broken entry is skipped, not the whole list.
                    runCatching {
                        val o = arr.getJSONObject(i)
                        // The old per-source built-in presets (the app is unreleased) are dropped; the comparison presets replace them.
                        if (o.optString("shipped", "").isNotEmpty()) return@runCatching
                        add(
                            FlexCardPreset(
                                id = o.getLong("id"),
                                name = o.optString("name", ""),
                                spec = specFromJson(o.getJSONObject("spec")),
                                updatedAt = o.optLong("updatedAt", 0L),
                                shippedKey = o.optString("shippedKey", "").takeIf { it.isNotEmpty() },
                                history = buildList {
                                    val h = o.optJSONArray("history")
                                    if (h != null) for (k in 0 until h.length()) {
                                        runCatching { add(specFromJson(h.getJSONObject(k))) }
                                    }
                                }.take(FLEX_PRESET_HISTORY),
                                menus = screensOf(o.optJSONArray("menus")),
                                defaultFor = screensOf(o.optJSONArray("defaultFor"))
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    /** The menu screens named in [arr] (unknown ids and Home are left out; missing = none). */
    private fun screensOf(arr: JSONArray?): Set<FlexPreset> {
        if (arr == null) return emptySet()
        val out = LinkedHashSet<FlexPreset>()
        for (i in 0 until arr.length()) {
            val id = arr.optString(i, "")
            FLEX_MENU_SCREENS.firstOrNull { it.id == id }?.let { out += it }
        }
        return out
    }

    /** The built-in presets first (in the order of [flexShippedPresets]), then the person's, most recently updated first. */
    private fun ordered(list: List<FlexCardPreset>): List<FlexCardPreset> {
        val order = flexShippedPresets().map { it.key }
        val (builtIn, own) = list.partition { it.shippedKey != null }
        return builtIn.sortedBy { order.indexOf(it.shippedKey) } + own.sortedByDescending { it.updatedAt }
    }

    /** [list] with the menu rules applied: screens only for menu screens (never Home). */
    private fun normalised(list: List<FlexCardPreset>): List<FlexCardPreset> = list.map { p ->
        val menus = p.menus.filter { it in FLEX_MENU_SCREENS }.toSet()
        if (menus == p.menus) p else p.copy(menus = menus)
    }

    private fun write(stored: List<FlexCardPreset>) {
        val list = normalised(stored)
        val arr = JSONArray()
        list.forEach { p ->
            val history = JSONArray()
            p.history.forEach { history.put(specToJson(it)) }
            arr.put(
                JSONObject()
                    .put("id", p.id)
                    .put("name", p.name)
                    .put("updatedAt", p.updatedAt)
                    .put("spec", specToJson(p.spec))
                    .put("history", history)
                    .put("shippedKey", p.shippedKey ?: "")
                    .put("menus", JSONArray(p.menus.map { it.id }))
                    .put("defaultFor", JSONArray(p.defaultFor.map { it.id }))
            )
        }
        prefs.putString(KEY_PRESETS, arr.toString())
    }

    private companion object {
        const val FILE = "flex_card_presets"
        const val KEY_PRESETS = "presets"
        const val KEY_NEXT_ID = "next_id"
        const val KEY_SHIPPED = "shipped_records"
        val LOCK = SynchronizedObject()
    }
}

/** What the code ships for [preset] now, see [FlexShippedRecord]. */
private fun recordOf(preset: FlexComparisonPreset) = FlexShippedRecord(
    jsonStamp(specToJson(preset.spec)), preset.name, preset.menus.map { it.id }.sorted().joinToString(",")
)

/**
 * The presets [stored] on the phone brought in line with the built-ins the code ships ([shipped]), and the new records;
 * see [FlexPresetStore.ensureShipped]. [records] is what the code shipped when each was last brought in line.
 */
internal fun syncShippedPresets(
    stored: List<FlexCardPreset>,
    records: Map<String, FlexShippedRecord>,
    shipped: List<FlexComparisonPreset>,
    time: Long,
    newId: (List<FlexCardPreset>) -> Long
): Pair<List<FlexCardPreset>, Map<String, FlexShippedRecord>> {
    val code = shipped.associateBy { it.key }
    val next = LinkedHashMap<String, FlexShippedRecord>()
    val out = ArrayList<FlexCardPreset>()
    for (p in stored) {
        val key = p.shippedKey
        if (key == null) {
            out += p
            continue
        }
        val was = records[key]
        val built = code[key]
        if (built == null) {
            // The code no longer has it: gone when it is still as it shipped, else kept as one of the person's own.
            val untouched = was != null && p.name == was.name && jsonStamp(specToJson(p.spec)) == was.design
            if (!untouched) out += p.copy(shippedKey = null)
            continue
        }
        val now = recordOf(built)
        next[key] = now
        var q = p
        if (was?.design != now.design && p.spec != built.spec) {
            q = q.copy(spec = built.spec, history = (listOf(p.spec) + p.history).take(FLEX_PRESET_HISTORY), updatedAt = time)
        }
        // A new name from the code is taken unless the person gave the preset a name of their own.
        if (was == null || was.name != now.name && p.name == was.name) q = q.copy(name = built.name)
        if (was == null || was.menus != now.menus) q = q.copy(menus = built.menus, defaultFor = q.defaultFor.filter { it in built.menus }.toSet())
        out += q
    }
    for (built in shipped) {
        if (stored.any { it.shippedKey == built.key }) continue
        out += FlexCardPreset(
            id = newId(out), name = built.name, spec = built.spec, updatedAt = time, shippedKey = built.key,
            menus = built.menus, defaultFor = built.menus
        )
        next[built.key] = recordOf(built)
    }
    return out to next
}
