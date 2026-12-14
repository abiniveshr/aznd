package com.ashrdev.aznd.ui.common.share

import com.ashrdev.aznd.ui.calendar.CalendarZoom
import com.ashrdev.aznd.platform.json.JSONArray
import com.ashrdev.aznd.platform.json.JSONObject

// ---------------------------------------------------------------------------------------------
// JSON of a card's data choices ([FlexBinding]) and of its windows and graph, shared by FlexBindings.kt (the remembered choices)
// and FlexStore.kt (the cards of a preset). No Android classes, so the JVM tests read old and new JSON through here.
// ---------------------------------------------------------------------------------------------

private inline fun <reified T : Enum<T>> enumNamed(name: String?, default: T): T =
    enumValues<T>().firstOrNull { it.name == name } ?: default

private fun JSONObject.str(name: String): String? = if (has(name) && !isNull(name)) getString(name) else null
private fun JSONObject.lng(name: String): Long? = if (has(name) && !isNull(name)) getLong(name) else null

internal fun timeToJson(t: FlexTime): JSONObject {
    val o = JSONObject()
        .put("len", t.span.length).put("unit", t.span.unit.name).put("cal", t.span.calendar).put("back", t.back)
    t.compare?.let { o.put("cmp", compareToJson(it)) }
    return o
}

internal fun compareToJson(c: FlexCompare): JSONObject =
    JSONObject().put("gl", c.gap.length).put("gu", c.gap.unit.name).put("linked", c.linked).put("back", c.back)

internal fun compareFromJson(o: JSONObject): FlexCompare = FlexCompare(
    gap = FlexGap(o.optInt("gl", 1).coerceIn(1, 120), enumNamed(o.optString("gu"), FlexTimeUnit.YEAR)),
    linked = o.optBoolean("linked", true),
    back = o.optInt("back", 0).coerceIn(0, 1000)
)

internal fun timeFromJson(o: JSONObject): FlexTime = FlexTime(
    span = FlexSpan(o.optInt("len", 3).coerceIn(0, 1000), enumNamed(o.optString("unit"), FlexTimeUnit.MONTH), o.optBoolean("cal", false)),
    back = o.optInt("back", 0).coerceIn(0, 1000),
    compare = o.optJSONObject("cmp")?.let { compareFromJson(it) }
)

internal fun graphToJson(g: FlexGraphConfig): JSONObject {
    val lines = JSONArray()
    g.lines.forEach { l -> lines.put(JSONObject().put("m", l.metric).also { o -> l.subject?.let { o.put("s", it) } }) }
    return JSONObject().put("lines", lines)
}

/** A graph config from "lines", else from the old "vars" (series ids; [keepSubjects] as in [FlexMetrics.fromLegacy]). */
internal fun graphFromJson(o: JSONObject, legacyKey: String, keepSubjects: Boolean): FlexGraphConfig {
    val lines = o.optJSONArray("lines")
    if (lines != null) {
        return FlexGraphConfig(List(lines.length()) { i ->
            val l = lines.getJSONObject(i)
            FlexGraphLine(l.optString("m"), l.str("s"))
        }.filter { it.metric.isNotBlank() }.take(2))
    }
    val vars = o.optJSONArray(legacyKey)?.let { a -> List(a.length()) { a.optString(it) }.filter { it.isNotBlank() } }.orEmpty()
    return FlexMetrics.fromLegacy(vars, keepSubjects)
}

internal fun bindingToJson(b: FlexBinding): JSONObject {
    val o = JSONObject()
    b.sessionId?.let { o.put("sessionId", it) }
    b.exerciseNames?.let { o.put("exerciseNames", JSONArray(it)) }
    b.beforeSessionId?.let { o.put("beforeSessionId", it) }
    b.workoutId?.let { o.put("workoutId", it) }
    b.streakIds?.let { ids -> o.put("streakIds", JSONArray().also { a -> ids.forEach { a.put(it) } }) }
    b.noteStreakId?.let { o.put("noteStreakId", it) }
    b.photoUri?.let { o.put("photoUri", it) }
    b.beforePhotoUri?.let { o.put("beforePhotoUri", it) }
    b.text?.let { o.put("text", it) }
    b.dateMs?.let { o.put("dateMs", it) }
    b.graph?.let { o.put("graph", graphToJson(it)) }
    b.time?.let { o.put("time", timeToJson(it)) }
    b.then?.let { o.put("then", compareToJson(it)) }
    b.measure?.let { o.put("measure", it.name) }
    b.focus?.let { o.put("focus", it.name) }
    b.cal?.let { c ->
        o.put(
            "cal",
            JSONObject().put("zoom", c.zoom.name).put("year", c.year).put("index", c.index)
                .put("source", c.source).put("week", c.weekStart).put("back", c.back)
        )
    }
    b.dayKey?.let { o.put("dayKey", it) }
    return o
}

internal fun bindingFromJson(o: JSONObject): FlexBinding {
    val names = o.optJSONArray("exerciseNames")?.let { a -> List(a.length()) { a.getString(it) } }
    val streakIds = o.optJSONArray("streakIds")?.let { a -> List(a.length()) { a.getLong(it) } }
    val g = o.optJSONObject("graph")
    // A person's own choice keeps the subject it had; the old "range" becomes the card's window.
    val graph = g?.let { graphFromJson(it, "vars", keepSubjects = true) }?.takeIf { it.lines.isNotEmpty() }
    val time = o.optJSONObject("time")?.let { timeFromJson(it) }
        ?: g?.takeIf { it.has("range") }?.let { FlexTime(span = enumNamed(it.optString("range"), FlexGraphRange.MONTHS_3).span) }
    val cal = o.optJSONObject("cal")?.let { c ->
        FlexCalendarSpec(
            zoom = enumNamed(c.optString("zoom"), CalendarZoom.MONTH),
            year = c.optInt("year", 0).coerceIn(0, 9999),
            index = c.optInt("index", 0).coerceIn(0, 12),
            source = c.optString("source", ""),
            weekStart = c.optInt("week", FLEX_WEEK_MONDAY).let { if (it == FLEX_WEEK_SUNDAY) FLEX_WEEK_SUNDAY else FLEX_WEEK_MONDAY },
            back = c.optInt("back", 0).coerceIn(0, 1000)
        )
    }
    return FlexBinding(
        sessionId = o.lng("sessionId"), beforeSessionId = o.lng("beforeSessionId"), exerciseNames = names, workoutId = o.lng("workoutId"), streakIds = streakIds,
        noteStreakId = o.lng("noteStreakId"), photoUri = o.str("photoUri"), beforePhotoUri = o.str("beforePhotoUri"), text = o.str("text"), dateMs = o.lng("dateMs"),
        graph = graph, time = time, then = o.optJSONObject("then")?.let { compareFromJson(it) },
        measure = FlexMeasure.entries.firstOrNull { it.name == o.str("measure") }, focus = FlexFocus.entries.firstOrNull { it.name == o.str("focus") },
        cal = cal, dayKey = o.str("dayKey")
    )
}
