package com.ashrdev.aznd.ui.common.share

import com.ashrdev.aznd.ui.theme.borderKindOf
import com.ashrdev.aznd.ui.theme.taperLineFromJson
import com.ashrdev.aznd.ui.theme.fillStyleFromJson
import com.ashrdev.aznd.ui.theme.gradientFromJson
import com.ashrdev.aznd.ui.theme.patternsFromJson
import com.ashrdev.aznd.ui.theme.toJson
import com.ashrdev.aznd.ui.theme.toJsonArray
import com.ashrdev.aznd.ui.common.tiling.TileGroup
import com.ashrdev.aznd.ui.common.tiling.TileLeaf
import com.ashrdev.aznd.ui.common.tiling.TileNode
import com.ashrdev.aznd.ui.common.tiling.TileTreeJson
import com.ashrdev.aznd.ui.common.tiling.TileTree
import com.ashrdev.aznd.ui.calendar.CalendarZoom
import java.util.Calendar
import org.json.JSONArray
import org.json.JSONObject

private inline fun <reified T : Enum<T>> enumOr(name: String?, default: T): T =
    enumValues<T>().firstOrNull { it.name == name } ?: default

private fun JSONObject.stringOrNull(name: String): String? =
    if (has(name) && !isNull(name)) getString(name) else null

/** A style as JSON (the style part of a spec; also a poster style's own theme). A draft poster style id ("~...") is never written. */
internal fun styleToJson(s: FlexStyle): JSONObject =
    JSONObject()
        .put("aspect", s.aspect.name)
        .put("bgMode", s.bgMode.name)
        .put("bgA", s.bgA)
        .put("bgB", s.bgB)
        .put("gradientAngle", s.gradientAngle)
        .put("bgGradient", s.bgGradient?.toJson() ?: JSONObject.NULL)
        .put("bgPatterns", s.bgPatterns.toJsonArray())
        .put("photoUri", s.photoUri ?: JSONObject.NULL)
        .put("photoBlur", s.photoBlur.toDouble())
        .put("photoDim", s.photoDim.toDouble())
        .put("textColor", s.textColor)
        .put("accent", s.accent)
        .put("font", s.font.name)
        .put("textScale", s.textScale.toDouble())
        .put("padding", s.padding)
        .put("paddingV", s.paddingV)
        .put("spacing", s.spacing)
        .put("panelPadding", s.panelPadding)
        .put("marginsLinked", s.marginsLinked)
        .put("panel", s.panel.name)
        .put("panelColor", s.panelColor)
        .put("panelAlpha", s.panelAlpha.toDouble())
        .put("panelRadius", s.panelRadius)
        .put("panelFill", s.panelFill.toJson())
        .put("panelBorderWidth", s.panelBorderWidth)
        .put("panelBorderColor", s.panelBorderColor)
        .put("panelBorderKind", s.panelBorderKind.name)
        .put("cardRadius", s.cardRadius)
        .put("borderWidth", s.borderWidth)
        .put("borderColor", s.borderColor)
        .put("borderKind", s.borderKind.name)
        .put("lineTaper", s.lineTaper.toJson())
        .put("watermark", s.watermark)
        .put("watermarkText", s.watermarkText)
        .put("watermarkAlign", s.watermarkAlign.name)
        .put("moduleScale", s.moduleScale.toDouble())
        .put("moduleScaleSet", s.moduleScaleSet)
        .put("layoutMode", s.layoutMode.name)
        .put("posterStyleId", s.posterStyleId?.takeUnless { it.startsWith("~") } ?: JSONObject.NULL)

internal fun specToJson(spec: FlexSpec): JSONObject {
    val style = styleToJson(spec.style)
    val blocks = JSONArray()
    spec.blocks.forEach { b ->
        blocks.put(
            JSONObject()
                .put("id", b.id)
                .put("type", b.type.name)
                .put("enabled", b.enabled)
                .put("variant", b.variant)
                .put("keys", b.keys?.let { JSONArray(it) } ?: JSONObject.NULL)
                .put("limit", b.limit)
                .put("text", b.text)
                .put("flag", b.flag)
                .put("size", b.size.toDouble())
                .put("hAlign", b.hAlign.name)
                .put("vAlign", b.vAlign.name)
                .put("photoRatio", b.photoRatio.toDouble())
                .put("photoZoom", b.photoZoom.toDouble())
                .put("photoX", b.photoX.toDouble())
                .put("photoY", b.photoY.toDouble())
                .put("cropL", b.cropL.toDouble())
                .put("cropT", b.cropT.toDouble())
                .put("cropR", b.cropR.toDouble())
                .put("cropB", b.cropB.toDouble())
                .put("freeX", b.freeX.toDouble())
                .put("freeY", b.freeY.toDouble())
                .put("freeW", b.freeW.toDouble())
                .put("freeH", b.freeH.toDouble())
                .put("calZoom", b.cal.zoom.name)
                .put("calYear", b.cal.year)
                .put("calIndex", b.cal.index)
                .put("calSource", b.cal.source)
                .put("calWeek", b.cal.weekStart)
                .put("calBack", b.cal.back)
                .put("stat", b.stat.name)
                .put("graph", graphToJson(b.graph))
                .put("time", timeToJson(b.time))
                .put("focus", b.focus.name)
                .put("measure", b.measure.name)
                .also { o -> b.then?.let { o.put("then", compareToJson(it)) } }
                // Written only when set, so a card without a group is stored as it always was.
                .also { if (b.group != 0) it.put("group", b.group) }
        )
    }
    val out = JSONObject().put("v", STORE_VERSION).put("style", style).put("blocks", blocks)
    spec.layout?.let { out.put("layout", nodeToJson(it)) }
    return out
}

private fun nodeToJson(n: TileNode): JSONObject = TileTreeJson.encode(n)

private fun nodeFromJson(o: JSONObject): TileNode? = TileTreeJson.decode(o)

/**
 * Cards saved before tiling placed blocks in rows ("place" beside or below the one before, and a "width" share).
 * Turns such a card's rows into a tiling; null when every block simply sat under the previous one.
 */
private fun legacyLayout(arr: JSONArray, blocks: List<FlexBlock>): TileNode? {
    val rows = ArrayList<MutableList<Pair<Int, Float>>>()
    val enabled = blocks.filter { it.enabled }.map { it.id }.toSet()
    for (i in 0 until arr.length()) {
        val b = arr.getJSONObject(i)
        val id = b.optInt("id", i + 1)
        if (id !in enabled) continue
        val width = b.optDouble("width", 1.0).toFloat().coerceIn(0.05f, 20f)
        if (b.optString("place") == "BESIDE" && rows.isNotEmpty() && rows.last().size < 3) {
            rows.last().add(id to width)
        } else {
            rows.add(mutableListOf(id to width))
        }
    }
    if (rows.none { it.size > 1 }) return null
    val tiles: List<TileNode> = rows.map { row ->
        if (row.size == 1) TileLeaf(row[0].first)
        else TileGroup(false, row.map { TileLeaf(it.first) }, row.map { it.second })
    }
    return if (tiles.size == 1) tiles[0] else TileGroup(true, tiles, tiles.map { 0f })
}

private const val STORE_VERSION = 2

private fun distinctLeaves(n: TileNode?, seen: MutableSet<Int> = HashSet()): TileNode? = when (n) {
    null -> null
    is TileLeaf -> if (seen.add(n.id)) n else null
    is TileGroup -> {
        val kids = ArrayList<TileNode>()
        val ws = ArrayList<Float>()
        n.children.forEachIndexed { i, c ->
            distinctLeaves(c, seen)?.let {
                kids += it
                ws += n.weights.getOrElse(i) { 0f }
            }
        }
        when (kids.size) {
            0 -> null
            1 -> kids[0]
            else -> TileGroup(n.vertical, kids, ws)
        }
    }
}

/** The style of a JSON written by [styleToJson]; a missing or unknown field takes its default. */
internal fun styleFromJson(s: JSONObject): FlexStyle {
    val d = FlexStyle()
    // A style saved before the linked margins has its own separate numbers (and a 32 px panel padding, the old 30 on the grid): keep it unlinked.
    val linked = if (s.has("marginsLinked")) s.optBoolean("marginsLinked", true) else !s.has("padding")
    val padding = s.optInt("padding", d.padding)
    return FlexStyle(
        aspect = enumOr(s.optString("aspect"), d.aspect),
        bgMode = enumOr(s.optString("bgMode"), d.bgMode),
        bgA = s.optInt("bgA", d.bgA),
        bgB = s.optInt("bgB", d.bgB),
        gradientAngle = s.optInt("gradientAngle", d.gradientAngle),
        bgGradient = s.optJSONObject("bgGradient")?.let { gradientFromJson(it) },
        bgPatterns = patternsFromJson(s, "bgPatterns", "bgPattern"),
        photoUri = s.stringOrNull("photoUri"),
        photoBlur = s.optDouble("photoBlur", d.photoBlur.toDouble()).toFloat(),
        photoDim = s.optDouble("photoDim", d.photoDim.toDouble()).toFloat(),
        textColor = s.optInt("textColor", d.textColor),
        accent = s.optInt("accent", d.accent),
        font = enumOr(s.optString("font"), d.font),
        textScale = s.optDouble("textScale", d.textScale.toDouble()).toFloat(),
        padding = padding,
        paddingV = if (linked) padding else s.optInt("paddingV", s.optInt("padding", d.paddingV)),
        spacing = if (linked) padding else s.optInt("spacing", d.spacing),
        panelPadding = if (linked) padding else s.optInt("panelPadding", if (s.has("padding")) 32 else d.panelPadding),
        marginsLinked = linked,
        panel = enumOr(s.optString("panel"), d.panel),
        panelColor = s.optInt("panelColor", d.panelColor),
        panelAlpha = s.optDouble("panelAlpha", d.panelAlpha.toDouble()).toFloat(),
        panelRadius = s.optInt("panelRadius", d.panelRadius),
        panelFill = fillStyleFromJson(s.optJSONObject("panelFill")),
        panelBorderWidth = s.optInt("panelBorderWidth", d.panelBorderWidth),
        panelBorderColor = s.optInt("panelBorderColor", d.panelBorderColor),
        panelBorderKind = borderKindOf(s.optString("panelBorderKind"), d.panelBorderKind),
        cardRadius = s.optInt("cardRadius", d.cardRadius),
        borderWidth = s.optInt("borderWidth", d.borderWidth),
        borderColor = s.optInt("borderColor", d.borderColor),
        borderKind = borderKindOf(s.optString("borderKind"), d.borderKind),
        lineTaper = taperLineFromJson(s.optJSONObject("lineTaper")),
        watermark = s.optBoolean("watermark", d.watermark),
        watermarkText = s.optString("watermarkText", d.watermarkText),
        watermarkAlign = enumOr(s.optString("watermarkAlign"), d.watermarkAlign),
        moduleScale = s.optDouble("moduleScale", d.moduleScale.toDouble()).toFloat().coerceIn(FLEX_MODULE_MIN, FLEX_MODULE_MAX),
        moduleScaleSet = s.optBoolean("moduleScaleSet", d.moduleScaleSet),
        layoutMode = enumOr(s.optString("layoutMode"), d.layoutMode),
        posterStyleId = s.stringOrNull("posterStyleId")?.takeIf { it.isNotBlank() }
    )
}

internal fun specFromJson(o: JSONObject): FlexSpec {
    val legacy = o.optInt("v", 1) < STORE_VERSION
    val s = o.getJSONObject("style")
    val style = styleFromJson(s)
    // Before alignment belonged to each block it was one setting for the whole card: carry it over.
    val oldAlign = enumOr(s.optString("align"), FlexAlign.START)
    val oldVAlign = enumOr(s.optString("vAlign"), FlexVAlign.TOP)
    val arr = o.getJSONArray("blocks")
    val blocks = ArrayList<FlexBlock>()
    for (i in 0 until arr.length()) {
        val b = arr.getJSONObject(i)
        val type = FlexBlockType.entries.firstOrNull { it.name == b.optString("type") } ?: continue
        val graph = b.optJSONObject("graph")?.let { graphFromJson(it, "vars", keepSubjects = false) }
            ?: FlexMetrics.fromLegacy(b.optJSONArray("graphVars")?.let { a -> List(a.length()) { idx -> a.optString(idx) }.filter { it.isNotBlank() } }.orEmpty(), keepSubjects = false)
        val keys = if (b.has("keys") && !b.isNull("keys")) {
            val k = b.getJSONArray("keys")
            List(k.length()) { idx -> k.getString(idx) }
        } else null
        val crop = FlexCrop.normalise(
            b.optDouble("cropL", 0.0).toFloat(), b.optDouble("cropT", 0.0).toFloat(),
            b.optDouble("cropR", 1.0).toFloat(), b.optDouble("cropB", 1.0).toFloat()
        )
        blocks += FlexBlock(
            id = b.optInt("id", i + 1),
            type = type,
            enabled = b.optBoolean("enabled", true),
            variant = b.optInt("variant", 0).coerceIn(0, type.variants.size - 1),
            keys = keys,
            limit = b.optInt("limit", 3),
            text = b.optString("text", ""),
            flag = b.optBoolean("flag", true),
            size = b.optDouble("size", 1.0).toFloat().coerceIn(0.5f, 2f),
            hAlign = enumOr(b.optString("hAlign"), oldAlign),
            vAlign = enumOr(b.optString("vAlign"), oldVAlign),
            photoRatio = if (legacy) 0f else b.optDouble("photoRatio", 0.0).toFloat().let { if (it.isNaN()) 0f else if (it == FLEX_PHOTO_FREE) FLEX_PHOTO_FREE else if (it < 0f) -1f else it.coerceAtMost(4f) },
            photoZoom = b.optDouble("photoZoom", 1.0).toFloat().coerceIn(1f, 3f),
            photoX = b.optDouble("photoX", 0.5).toFloat().coerceIn(0f, 1f),
            photoY = b.optDouble("photoY", 0.5).toFloat().coerceIn(0f, 1f),
            cropL = crop.l,
            cropT = crop.t,
            cropR = crop.r,
            cropB = crop.b,
            freeX = b.optDouble("freeX", 0.0).toFloat(),
            freeY = b.optDouble("freeY", 0.0).toFloat(),
            freeW = b.optDouble("freeW", 0.0).toFloat().coerceAtLeast(0f),
            freeH = b.optDouble("freeH", 0.0).toFloat().coerceAtLeast(0f),
            // A calendar saved before periods could be picked has none of these: it shows the screen's own month,
            // from the first source, with its weeks starting on Monday as they did.
            cal = FlexCalendarSpec(
                zoom = enumOr(b.optString("calZoom"), CalendarZoom.MONTH),
                year = b.optInt("calYear", 0).coerceIn(0, 9999),
                index = b.optInt("calIndex", 0).coerceIn(0, 12),
                source = b.optString("calSource", ""),
                weekStart = b.optInt("calWeek", Calendar.MONDAY).let { if (it == Calendar.SUNDAY) Calendar.SUNDAY else Calendar.MONDAY },
                back = b.optInt("calBack", 0).coerceIn(0, 1000)
            ),
            stat = enumOr(b.optString("stat"), FlexWorkoutStat.TOP_SET),
            // A card saved with "graphVars" and "graphRange" keeps its kind of metric (the subject is asked from now on) and its range as a window.
            graph = graph,
            time = b.optJSONObject("time")?.let { timeFromJson(it) }
                ?: FlexTime(span = enumOr(b.optString("graphRange"), FlexGraphRange.MONTHS_3).span),
            focus = enumOr(b.optString("focus"), FlexFocus.CHANGE),
            // A card saved before the Compare choice compares by the metric it had (1RM or best set).
            measure = FlexMeasure.entries.firstOrNull { it.name == b.optString("measure") }
                ?: graph.lines.firstOrNull()?.kind?.measureOf() ?: FlexMeasure.ONE_RM,
            then = b.optJSONObject("then")?.let { compareFromJson(it) },
            group = b.optInt("group", 0).coerceAtLeast(0)
        )
    }
    val layout = distinctLeaves(o.optJSONObject("layout")?.let { nodeFromJson(it) } ?: legacyLayout(arr, blocks))
    return FlexSpec(style, blocks, if (legacy) TileTree.relaxed(layout) else layout)
}
