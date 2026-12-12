package com.ashrdev.aznd.ui.common.share

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/**
 * Keeps the [FlexPosterStyle]s: the built-in ones (added by [ensureShipped]) and the person's own. Plain SharedPreferences
 * with one JSON array string, like [FlexPresetStore]. Every change tells the painter to forget what it loaded
 * for that poster style, so a poster shows a saved poster style the next time it is planned or drawn.
 */
class FlexPosterStyleStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** Every poster style: the built-in ones first (in the order they ship), then the person's, most recently updated first. */
    fun all(): List<FlexPosterStyle> = synchronized(LOCK) {
        val order = FlexPosterStyles.shipped.map { it.shippedKey }
        val (builtIn, own) = read().partition { it.shippedKey != null }
        builtIn.sortedBy { order.indexOf(it.shippedKey) } + own.sortedByDescending { it.updatedAt }
    }

    fun get(id: String): FlexPosterStyle? = synchronized(LOCK) { read().firstOrNull { it.id == id } }

    /**
     * Brings the built-in poster styles on the phone in line with the ones the code ships, as
     * [FlexPresetStore.ensureShipped] does for presets: a style the code changed gets its new design, with the old one
     * on its history. Writes nothing when there is nothing to do.
     */
    fun ensureShipped() {
        synchronized(LOCK) {
            val before = read()
            val records = shippedRecordsFrom(prefs.getString(KEY_SHIPPED, null))
            val (after, now) = syncShippedStyles(before, records, FlexPosterStyles.shipped, System.currentTimeMillis())
            if (after != before) {
                write(after)
                val kept = after.associateBy { it.id }
                before.filter { it.id !in kept }.forEach { FlexPosterStyleFiles.deleteAll(appContext, it.id) }
                (before.map { it.id } + kept.keys).distinct().forEach { id ->
                    if (before.firstOrNull { it.id == id } != kept[id]) FlexPosterStyleRuntime.invalidate(id)
                }
            }
            if (now != records) prefs.edit().putString(KEY_SHIPPED, shippedRecordsText(now)).apply()
        }
    }

    /**
     * Stores [posterStyle] (replacing the one with its id; a blank id gets a new one) and returns what was stored:
     * [FlexPosterStyle.updatedAt] is set to now. When the design changes, the one it replaces goes on the history (newest
     * first, at most [FLEX_POSTER_STYLE_HISTORY]); the history and [FlexPosterStyle.shippedKey] of the stored poster style are kept,
     * whatever [posterStyle] carries. Pictures no version of the poster style uses any more are deleted.
     */
    fun save(posterStyle: FlexPosterStyle): FlexPosterStyle = synchronized(LOCK) {
        val list = read().toMutableList()
        val id = posterStyle.id.ifBlank { FlexPosterStyles.newId() }
        val at = list.indexOfFirst { it.id == id }
        val old = list.getOrNull(at)
        val clean = posterStyle.copy(
            id = id,
            insetTop = posterStyle.insetTop.coerceIn(0, FLEX_POSTER_STYLE_MAX_INSET),
            insetBottom = posterStyle.insetBottom.coerceIn(0, FLEX_POSTER_STYLE_MAX_INSET),
            elements = posterStyle.elements.take(FLEX_POSTER_STYLE_MAX_ELEMENTS)
        )
        val history = when {
            old == null -> clean.history.take(FLEX_POSTER_STYLE_HISTORY).map { it.copy(history = emptyList()) }
            !old.sameDesign(clean) -> (listOf(old.copy(history = emptyList())) + old.history).take(FLEX_POSTER_STYLE_HISTORY)
            else -> old.history
        }
        val stored = clean.copy(
            updatedAt = System.currentTimeMillis(), history = history,
            shippedKey = if (old != null) old.shippedKey else clean.shippedKey
        )
        if (at >= 0) list[at] = stored else list += stored
        write(list)
        FlexPosterStyleFiles.prune(appContext, stored)
        FlexPosterStyleRuntime.invalidate(id)
        stored
    }

    /** A copy of [id] named "<name> copy" with a new id, its pictures copied (never built-in); null when [id] is not stored. */
    fun duplicate(id: String): FlexPosterStyle? {
        val source = get(id) ?: return null
        val copyId = FlexPosterStyles.newId()
        FlexPosterStyleFiles.copyAll(appContext, id, copyId)
        return save(source.copy(id = copyId, name = "${source.name} copy", shippedKey = null, history = emptyList()))
    }

    /** Deletes the person's poster style [id] and its pictures; a built-in (or unknown id) is left alone. True when deleted. */
    fun delete(id: String): Boolean = synchronized(LOCK) {
        val list = read()
        val target = list.firstOrNull { it.id == id }
        if (target == null || target.shippedKey != null) return@synchronized false
        write(list.filter { it.id != id })
        FlexPosterStyleFiles.deleteAll(appContext, id)
        FlexPosterStyleRuntime.invalidate(id)
        true
    }

    /** Puts the poster style back to the design before its last save (taken off its history). Null when there is none. */
    fun undo(id: String): FlexPosterStyle? = synchronized(LOCK) {
        val list = read().toMutableList()
        val at = list.indexOfFirst { it.id == id }
        val old = list.getOrNull(at) ?: return@synchronized null
        val previous = old.history.firstOrNull() ?: return@synchronized null
        val stored = previous.copy(
            id = old.id, shippedKey = old.shippedKey, history = old.history.drop(1), updatedAt = System.currentTimeMillis()
        )
        list[at] = stored
        write(list)
        FlexPosterStyleFiles.prune(appContext, stored)
        FlexPosterStyleRuntime.invalidate(id)
        stored
    }

    /** Puts a built-in poster style back to the design it ships with (its history is cleared). Null when [id] is not a built-in one. */
    fun reset(id: String): FlexPosterStyle? = synchronized(LOCK) {
        val list = read().toMutableList()
        val at = list.indexOfFirst { it.id == id }
        val old = list.getOrNull(at) ?: return@synchronized null
        val original = old.shippedKey?.let { FlexPosterStyles.shippedByKey(it) } ?: return@synchronized null
        val stored = original.copy(id = old.id, updatedAt = System.currentTimeMillis(), history = emptyList())
        list[at] = stored
        write(list)
        FlexPosterStyleFiles.prune(appContext, stored)
        FlexPosterStyleRuntime.invalidate(id)
        stored
    }

    /** "Style N": the first number not used by a name already saved. */
    fun nextDefaultName(): String {
        val names = all().map { it.name }.toSet()
        var n = names.size + 1
        while ("Style $n" in names) n++
        return "Style $n"
    }

    /**
     * Cleans up after an editor that is closed without saving: for a poster style that is stored its pictures that no saved
     * version uses are deleted, for one that was never stored its whole folder is.
     */
    fun discardUnsaved(id: String) {
        val stored = get(id)
        if (stored == null) FlexPosterStyleFiles.deleteAll(appContext, id) else FlexPosterStyleFiles.prune(appContext, stored)
    }

    private fun read(): List<FlexPosterStyle> {
        val text = prefs.getString(KEY_STYLES, null) ?: return emptyList()
        val list = runCatching {
            val arr = JSONArray(text)
            buildList {
                for (i in 0 until arr.length()) {
                    // One broken entry is skipped, not the whole list.
                    runCatching { posterStyleFromJson(arr.getJSONObject(i), withHistory = true) }.getOrNull()?.let { add(it) }
                }
            }
        }.getOrDefault(emptyList())
        // Old elements that Decor draws as well move over once (see FlexElementMigration); the result is stored, so it happens once.
        val moved = list.toMutableList()
        if (!runCatching { FlexElementMigration.run(appContext, moved) }.getOrDefault(false)) return list
        write(moved)
        moved.forEachIndexed { i, st -> if (st != list[i]) FlexPosterStyleRuntime.invalidate(st.id) }
        return moved
    }

    private fun write(list: List<FlexPosterStyle>) {
        val arr = JSONArray()
        list.forEach { arr.put(posterStyleToJson(it, withHistory = true)) }
        prefs.edit().putString(KEY_STYLES, arr.toString()).apply()
    }

    private companion object {
        const val FILE = "flex_styles"
        const val KEY_STYLES = "styles"
        const val KEY_SHIPPED = "shipped_records"
        val LOCK = Any()
    }
}

/** What the code ships for [style] now, see [FlexShippedRecord]. */
private fun recordOf(style: FlexPosterStyle) = FlexShippedRecord(designStamp(style), style.name)

/** A stamp of what a poster style looks like (not its id, name, time or history). */
private fun designStamp(style: FlexPosterStyle): String = jsonStamp(
    posterStyleToJson(style.copy(id = "", name = "", shippedKey = null, updatedAt = 0L, history = emptyList()), withHistory = false)
)

/** The poster styles [stored] on the phone brought in line with the built-ins the code ships, and the new records. */
internal fun syncShippedStyles(
    stored: List<FlexPosterStyle>,
    records: Map<String, FlexShippedRecord>,
    shipped: List<FlexPosterStyle>,
    time: Long
): Pair<List<FlexPosterStyle>, Map<String, FlexShippedRecord>> {
    val code = shipped.associateBy { it.shippedKey }
    val next = LinkedHashMap<String, FlexShippedRecord>()
    val out = ArrayList<FlexPosterStyle>()
    for (s in stored) {
        val key = s.shippedKey
        if (key == null) {
            out += s
            continue
        }
        val was = records[key]
        val built = code[key]
        if (built == null) {
            // The code no longer has it: gone when it is still as it shipped, else kept as one of the person's own.
            val untouched = was != null && s.name == was.name && designStamp(s) == was.design
            if (!untouched) out += s.copy(shippedKey = null)
            continue
        }
        val now = recordOf(built)
        next[key] = now
        var q = s
        if (was?.design != now.design && designStamp(s) != now.design) {
            q = built.copy(
                id = s.id, name = s.name, updatedAt = time,
                history = (listOf(s.copy(history = emptyList())) + s.history).take(FLEX_POSTER_STYLE_HISTORY)
            )
        }
        if (was == null || was.name != now.name && s.name == was.name) q = q.copy(name = built.name)
        out += q
    }
    for (built in shipped) {
        val key = built.shippedKey ?: continue
        if (stored.any { it.shippedKey == key }) continue
        out += built.copy(updatedAt = time)
        next[key] = recordOf(built)
    }
    return out to next
}

/**
 * The pictures (PNGs) of poster styles, kept in app storage under `filesDir/flex_styles/<posterStyleId>/`. A
 * [FlexElement.Image] holds just the file name. All of these read or write files: call them off the main thread.
 */
object FlexPosterStyleFiles {
    /** The longer side a stored picture is brought down to, in pixels. */
    const val MAX_SIDE = 1080

    private fun root(context: Context) = File(context.applicationContext.filesDir, "flex_styles")

    /** The folder of poster style [posterStyleId] (it may not exist yet). */
    fun dir(context: Context, posterStyleId: String): File = File(root(context), safe(posterStyleId))

    /** The file [name] of poster style [posterStyleId], null when [name] is not a plain file name. */
    fun file(context: Context, posterStyleId: String, name: String): File? {
        if (name.isBlank() || name.contains('/') || name.contains('\\') || name.startsWith(".")) return null
        return File(dir(context, posterStyleId), name)
    }

    private fun safe(id: String): String = id.filter { it.isLetterOrDigit() || it == '_' || it == '-' }.ifEmpty { "_" }

    /**
     * Reads the picture at [uri], keeps its transparency, brings its longer side down to [MAX_SIDE] and writes it
     * as a PNG into the folder of poster style [posterStyleId] (which may be a poster style that is not stored yet). Returns the file
     * name to put in [FlexElement.Image.path], or null when the picture cannot be read.
     */
    fun importPng(context: Context, posterStyleId: String, uri: Uri): String? = runCatching {
        val resolver = context.applicationContext.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return@runCatching null
        val longer = maxOf(decoded.width, decoded.height)
        val bmp = if (longer > MAX_SIDE) {
            val k = MAX_SIDE.toFloat() / longer
            Bitmap.createScaledBitmap(decoded, (decoded.width * k).toInt().coerceAtLeast(1), (decoded.height * k).toInt().coerceAtLeast(1), true)
        } else decoded
        val folder = dir(context, posterStyleId)
        if (!folder.exists() && !folder.mkdirs()) return@runCatching null
        val name = "img_${System.currentTimeMillis().toString(36)}_${(Math.random() * 1296).toInt().toString(36)}.png"
        FileOutputStream(File(folder, name)).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        if (bmp !== decoded) decoded.recycle()
        name
    }.getOrNull()

    private class Cached(val bitmap: Bitmap?, val stamp: Long)

    private val bitmaps = object : LruCache<String, Cached>(24) {}

    /**
     * The picture [name] of poster style [posterStyleId], decoded once and kept (null when it is missing or unreadable). Cheap
     * after the first call; the first call decodes the file, so draw once off the main thread first if that matters.
     */
    fun bitmap(posterStyleId: String, name: String): Bitmap? {
        val context = FlexFonts.appContext ?: return null
        val f = file(context, posterStyleId, name) ?: return null
        val key = "$posterStyleId/$name"
        val stamp = f.lastModified() * 31L + f.length()
        synchronized(bitmaps) {
            val hit = bitmaps.get(key)
            if (hit != null && hit.stamp == stamp) return hit.bitmap
        }
        val bmp = if (f.exists()) runCatching { BitmapFactory.decodeFile(f.path) }.getOrNull() else null
        synchronized(bitmaps) { bitmaps.put(key, Cached(bmp, stamp)) }
        return bmp
    }

    /** Copies every picture of poster style [fromId] into the folder of [toId]. */
    fun copyAll(context: Context, fromId: String, toId: String) {
        runCatching {
            val src = dir(context, fromId)
            val files = src.listFiles() ?: return
            val dst = dir(context, toId)
            dst.mkdirs()
            files.forEach { if (it.isFile) it.copyTo(File(dst, it.name), overwrite = true) }
        }
    }

    /** Deletes the folder of poster style [posterStyleId] with its pictures. */
    fun deleteAll(context: Context, posterStyleId: String) {
        runCatching { dir(context, posterStyleId).deleteRecursively() }
        synchronized(bitmaps) { bitmaps.evictAll() }
    }

    /** Deletes the pictures in the folder of [posterStyle] that neither it nor its history uses. */
    fun prune(context: Context, posterStyle: FlexPosterStyle) {
        runCatching {
            val used = HashSet<String>()
            fun collect(f: FlexPosterStyle) {
                f.elements.forEach { if (it is FlexElement.Image) used += it.path }
            }
            collect(posterStyle)
            posterStyle.history.forEach { collect(it) }
            dir(context, posterStyle.id).listFiles()?.forEach { if (it.isFile && it.name !in used) it.delete() }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// JSON
// ---------------------------------------------------------------------------------------------

private inline fun <reified T : Enum<T>> enumNamed(name: String?, default: T): T =
    enumValues<T>().firstOrNull { it.name == name } ?: default

private fun JSONObject.optStr(name: String): String? = if (has(name) && !isNull(name)) getString(name) else null

private fun ruleToJson(r: FlexColorRule?): Any = when (r) {
    null -> JSONObject.NULL
    is FlexColorRule.Theme -> JSONObject().put("t", "theme").put("which", r.which.name).put("alpha", r.alpha.toDouble())
    is FlexColorRule.Fixed -> JSONObject().put("t", "fixed").put("argb", r.argb)
    is FlexColorRule.PickTwo -> JSONObject().put("t", "pick2").put("a", r.a).put("b", r.b)
    is FlexColorRule.Range -> JSONObject().put("t", "range").put("hue", r.hue.toDouble()).put("sat", r.sat.toDouble())
        .put("lightMin", r.lightMin.toDouble()).put("lightMax", r.lightMax.toDouble())
}

private fun ruleFromJson(o: JSONObject?): FlexColorRule? {
    if (o == null) return null
    return when (o.optString("t")) {
        "theme" -> FlexColorRule.Theme(enumNamed(o.optString("which"), FlexThemeColor.TEXT), o.optDouble("alpha", 1.0).toFloat().coerceIn(0f, 1f))
        "fixed" -> FlexColorRule.Fixed(o.optInt("argb", 0xFF000000.toInt()))
        "pick2" -> FlexColorRule.PickTwo(o.optInt("a", 0xFFFFFFFF.toInt()), o.optInt("b", 0xFF000000.toInt()))
        "range" -> FlexColorRule.Range(
            o.optDouble("hue", 0.0).toFloat(), o.optDouble("sat", 0.5).toFloat().coerceIn(0f, 1f),
            o.optDouble("lightMin", 0.3).toFloat().coerceIn(0f, 1f), o.optDouble("lightMax", 0.7).toFloat().coerceIn(0f, 1f)
        )
        else -> null
    }
}

private fun roleToJson(s: FlexRoleStyle): JSONObject = JSONObject()
    .put("template", s.template)
    .put("case", s.case.name)
    .put("font", s.font?.name ?: JSONObject.NULL)
    .put("textColor", ruleToJson(s.textColor))
    .put("tagColor", ruleToJson(s.tagColor))
    .also { o ->
        // Only written when set, so a style saved without them reads the same as before.
        if (s.tagPlacement != FlexTagPlacement.INLINE) o.put("tagPlacement", s.tagPlacement.name)
        if (s.tagSize != 1f) o.put("tagSize", s.tagSize.toDouble())
    }

private fun roleFromJson(o: JSONObject): FlexRoleStyle = FlexRoleStyle(
    template = o.optString("template", FLEX_TEXT_TOKEN),
    case = enumNamed(o.optString("case"), FlexCase.AS_IS),
    font = o.optStr("font")?.let { n -> FlexFont.entries.firstOrNull { it.name == n } },
    textColor = ruleFromJson(o.optJSONObject("textColor")),
    tagColor = ruleFromJson(o.optJSONObject("tagColor")),
    tagPlacement = enumNamed(o.optString("tagPlacement"), FlexTagPlacement.INLINE),
    tagSize = o.optDouble("tagSize", 1.0).toFloat().coerceIn(0.1f, 1f)
)

private fun rolesToJson(m: Map<FlexTextRole, FlexRoleStyle>): JSONObject {
    val o = JSONObject()
    m.forEach { (role, style) -> o.put(role.name, roleToJson(style)) }
    return o
}

private fun rolesFromJson(o: JSONObject?): Map<FlexTextRole, FlexRoleStyle> {
    if (o == null) return emptyMap()
    val out = LinkedHashMap<FlexTextRole, FlexRoleStyle>()
    for (role in FlexTextRole.entries) {
        val r = o.optJSONObject(role.name) ?: continue
        runCatching { roleFromJson(r) }.getOrNull()?.let { out[role] = it }
    }
    return out
}

private fun anchorToJson(a: FlexAnchor): String = when (a) {
    FlexAnchor.Poster -> "poster"
    is FlexAnchor.Tile -> "tile:" + a.type.name
}

private fun anchorFromJson(s: String?): FlexAnchor {
    if (s != null && s.startsWith("tile:")) {
        val t = FlexBlockType.entries.firstOrNull { it.name == s.removePrefix("tile:") }
        if (t != null) return FlexAnchor.Tile(t)
    }
    return FlexAnchor.Poster
}

private fun elementToJson(e: FlexElement): JSONObject {
    val o = JSONObject()
        .put("id", e.id)
        .put("anchor", anchorToJson(e.anchor))
        .put("x", e.x.toDouble()).put("y", e.y.toDouble()).put("w", e.w.toDouble()).put("h", e.h.toDouble())
        .put("rotation", e.rotation.toDouble())
        .put("opacity", e.opacity.toDouble())
        .put("layer", e.layer.name)
        .put("flipH", e.flipH)
        .put("xUnit", e.xUnit.name)
        .put("yUnit", e.yUnit.name)
        .put("pinBottom", e.pinBottom)
        .put("reserve", e.reserve)
    when (e) {
        is FlexElement.Image -> o.put("kind", "image").put("path", e.path)
        is FlexElement.Text -> o.put("kind", "text")
            .put("text", e.text)
            .put("font", e.font?.name ?: JSONObject.NULL)
            .put("sizePx", e.sizePx.toDouble())
            .put("bold", e.bold)
            .put("align", e.align.name)
            .put("letterSpacing", e.letterSpacing.toDouble())
            .put("color", ruleToJson(e.color))
        is FlexElement.Shape -> o.put("kind", "shape")
            .put("shape", e.kind.name)
            .put("fill", ruleToJson(e.fill))
            .put("stroke", ruleToJson(e.stroke))
            .put("strokeWidth", e.strokeWidth.toDouble())
            .put("corner", e.corner.toDouble())
    }
    return o
}

private fun elementFromJson(o: JSONObject): FlexElement? {
    val id = o.optString("id", "").ifBlank { newFlexElementId() }
    val anchor = anchorFromJson(o.optStr("anchor"))
    val x = o.optDouble("x", 0.0).toFloat()
    val y = o.optDouble("y", 0.0).toFloat()
    val w = o.optDouble("w", 0.2).toFloat()
    val h = o.optDouble("h", 0.2).toFloat()
    val rotation = o.optDouble("rotation", 0.0).toFloat()
    val opacity = o.optDouble("opacity", 1.0).toFloat().coerceIn(0f, 1f)
    val layer = enumNamed(o.optString("layer"), FlexLayer.ABOVE_TILES)
    val flipH = o.optBoolean("flipH", false)
    val xUnit = enumNamed(o.optString("xUnit"), FlexUnit.FRACTION)
    val yUnit = enumNamed(o.optString("yUnit"), FlexUnit.FRACTION)
    val pinBottom = o.optBoolean("pinBottom", false)
    val reserve = o.optBoolean("reserve", false)
    return when (o.optString("kind")) {
        "image" -> FlexElement.Image(
            id = id, path = o.optString("path", ""), anchor = anchor, x = x, y = y, w = w, h = h, rotation = rotation,
            opacity = opacity, layer = layer, flipH = flipH, xUnit = xUnit, yUnit = yUnit, pinBottom = pinBottom, reserve = reserve
        )
        "text" -> FlexElement.Text(
            id = id, text = o.optString("text", ""),
            font = o.optStr("font")?.let { n -> FlexFont.entries.firstOrNull { it.name == n } },
            sizePx = o.optDouble("sizePx", 32.0).toFloat().coerceIn(4f, 600f),
            bold = o.optBoolean("bold", false),
            align = enumNamed(o.optString("align"), FlexAlign.START),
            letterSpacing = o.optDouble("letterSpacing", 0.0).toFloat(),
            color = ruleFromJson(o.optJSONObject("color")) ?: FlexColorRule.Theme(FlexThemeColor.TEXT),
            anchor = anchor, x = x, y = y, w = w, h = h, rotation = rotation, opacity = opacity, layer = layer,
            flipH = flipH, xUnit = xUnit, yUnit = yUnit, pinBottom = pinBottom, reserve = reserve
        )
        "shape" -> FlexElement.Shape(
            id = id, kind = enumNamed(o.optString("shape"), FlexShapeKind.RECT),
            fill = ruleFromJson(o.optJSONObject("fill")), stroke = ruleFromJson(o.optJSONObject("stroke")),
            strokeWidth = o.optDouble("strokeWidth", 4.0).toFloat().coerceAtLeast(0f),
            corner = o.optDouble("corner", 24.0).toFloat().coerceAtLeast(0f),
            anchor = anchor, x = x, y = y, w = w, h = h, rotation = rotation, opacity = opacity, layer = layer,
            flipH = flipH, xUnit = xUnit, yUnit = yUnit, pinBottom = pinBottom, reserve = reserve
        )
        else -> null
    }
}

internal fun posterStyleToJson(f: FlexPosterStyle, withHistory: Boolean): JSONObject {
    val tiles = JSONObject()
    f.tileRoles.forEach { (tile, roles) -> if (roles.isNotEmpty()) tiles.put(tile.name, rolesToJson(roles)) }
    val elements = JSONArray()
    f.elements.forEach { elements.put(elementToJson(it)) }
    val out = JSONObject()
        .put("id", f.id)
        .put("name", f.name)
        .put("shippedKey", f.shippedKey ?: JSONObject.NULL)
        .put("font", f.font?.name ?: JSONObject.NULL)
        .put("roles", rolesToJson(f.roles))
        .put("tileRoles", tiles)
        .put("elements", elements)
        .put("insetTop", f.insetTop)
        .put("insetBottom", f.insetBottom)
        .put("updatedAt", f.updatedAt)
        .put("theme", f.theme?.let { styleToJson(it.copy(posterStyleId = null)) } ?: JSONObject.NULL)
        .put("decorId", f.decorId ?: JSONObject.NULL)
    if (withHistory) {
        val history = JSONArray()
        f.history.forEach { history.put(posterStyleToJson(it, withHistory = false)) }
        out.put("history", history)
    }
    return out
}

/** Decodes a poster style; unknown roles, elements and enum names are dropped or defaulted, so old or foreign JSON never crashes. */
internal fun posterStyleFromJson(o: JSONObject, withHistory: Boolean): FlexPosterStyle {
    val tiles = LinkedHashMap<FlexBlockType, Map<FlexTextRole, FlexRoleStyle>>()
    val tr = o.optJSONObject("tileRoles")
    if (tr != null) for (tile in FlexBlockType.entries) {
        val m = rolesFromJson(tr.optJSONObject(tile.name))
        if (m.isNotEmpty()) tiles[tile] = m
    }
    val elements = ArrayList<FlexElement>()
    val arr = o.optJSONArray("elements")
    if (arr != null) for (i in 0 until arr.length()) {
        val e = arr.optJSONObject(i) ?: continue
        runCatching { elementFromJson(e) }.getOrNull()?.let { elements += it }
    }
    val history = ArrayList<FlexPosterStyle>()
    if (withHistory) {
        val h = o.optJSONArray("history")
        if (h != null) for (i in 0 until h.length()) {
            val e = h.optJSONObject(i) ?: continue
            runCatching { posterStyleFromJson(e, withHistory = false) }.getOrNull()?.let { history += it }
        }
    }
    return FlexPosterStyle(
        id = o.getString("id"),
        name = o.optString("name", ""),
        shippedKey = o.optStr("shippedKey")?.takeIf { it.isNotEmpty() },
        font = o.optStr("font")?.let { n -> FlexFont.entries.firstOrNull { it.name == n } },
        roles = rolesFromJson(o.optJSONObject("roles")),
        elements = elements.take(FLEX_POSTER_STYLE_MAX_ELEMENTS),
        insetTop = o.optInt("insetTop", 0).coerceIn(0, FLEX_POSTER_STYLE_MAX_INSET),
        insetBottom = o.optInt("insetBottom", 0).coerceIn(0, FLEX_POSTER_STYLE_MAX_INSET),
        updatedAt = o.optLong("updatedAt", 0L),
        tileRoles = tiles,
        history = history.take(FLEX_POSTER_STYLE_HISTORY),
        theme = o.optJSONObject("theme")?.let { t -> runCatching { styleFromJson(t) }.getOrNull() },
        decorId = o.optStr("decorId")?.takeIf { it.isNotEmpty() }
    )
}
