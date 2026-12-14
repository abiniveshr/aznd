package com.ashrdev.aznd.ui.common.share

import com.ashrdev.aznd.platform.json.JSONArray
import com.ashrdev.aznd.platform.json.JSONObject

// ---------------------------------------------------------------------------------------------
// Keeping the built-in presets and styles on the phone up to date. They are copied into storage the first time (so the
// person can edit them), which means a later change in the code is not seen by itself. So storage also keeps, for each
// built-in, a record of what the code shipped when it was last copied. A record that differs from what the code ships
// now means the code changed that built-in. Nothing has to be numbered or bumped by hand.
// ---------------------------------------------------------------------------------------------

/** What the code shipped for one built-in: a stamp of its design, its name, and (presets) the screens it is flagged for. */
internal data class FlexShippedRecord(val design: String, val name: String, val menus: String = "")

/** The records stored as [text], by built-in key; empty when there are none (or they cannot be read). */
internal fun shippedRecordsFrom(text: String?): Map<String, FlexShippedRecord> {
    if (text == null) return emptyMap()
    return runCatching {
        val o = JSONObject(text)
        val out = LinkedHashMap<String, FlexShippedRecord>()
        val keys = o.keys()
        while (keys.hasNext()) {
            val key = keys.next().toString()
            val r = o.getJSONObject(key)
            out[key] = FlexShippedRecord(r.getString("design"), r.getString("name"), r.optString("menus", ""))
        }
        out
    }.getOrDefault(emptyMap<String, FlexShippedRecord>())
}

internal fun shippedRecordsText(records: Map<String, FlexShippedRecord>): String {
    val o = JSONObject()
    records.forEach { (key, r) -> o.put(key, JSONObject().put("design", r.design).put("name", r.name).put("menus", r.menus)) }
    return o.toString()
}

/** A short stamp of [json]: the same for the same values, whatever order its keys were put in. */
internal fun jsonStamp(json: JSONObject): String {
    val text = canonical(json)
    return "${text.length}:${text.hashCode()}"
}

private fun canonical(v: Any?): String = when (v) {
    is JSONObject -> {
        val keys = ArrayList<String>()
        val i = v.keys()
        while (i.hasNext()) keys.add(i.next().toString())
        keys.sorted().joinToString(",", "{", "}") { JSONObject.quote(it) + ":" + canonical(v.get(it)) }
    }
    is JSONArray -> (0 until v.length()).joinToString(",", "[", "]") { canonical(v.get(it)) }
    is String -> JSONObject.quote(v)
    else -> v.toString()
}
