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
import com.ashrdev.aznd.platform.json.JSONArray
import com.ashrdev.aznd.platform.json.JSONObject

private inline fun <reified T : Enum<T>> enumOr(name: String?, default: T): T =
    enumValues<T>().firstOrNull { it.name == name } ?: default

private fun JSONObject.stringOrNull(name: String): String? =
    if (has(name) && !isNull(name)) getString(name) else null

/** A photo's adjustments as JSON: only the numbers that are not at their neutral value (the shape numbers of an effect only while it is on). */
private fun textScalesToJson(t: FlexTextScales): JSONObject = JSONObject().also { o ->
    FlexTextType.entries.forEach { if (t.of(it) != 1f) o.put(it.name, t.of(it).toDouble()) }
}

/** The stored text sizes; a kind that is missing (or the whole object) is 1, one out of range is brought into it. */
private fun textScalesFromJson(o: JSONObject?): FlexTextScales {
    var t = FlexTextScales()
    if (o == null) return t
    FlexTextType.entries.forEach { k ->
        val v = o.optDouble(k.name, 1.0).toFloat()
        if (!v.isNaN()) t = t.sized(k, v.coerceIn(FLEX_TEXT_MIN, FLEX_TEXT_MAX))
    }
    return t
}

private fun adjustToJson(a: FlexPhotoAdjust): JSONObject {
    val d = FlexPhotoAdjust()
    val o = JSONObject()
    fun put(name: String, v: Float, neutral: Float) { if (v != neutral) o.put(name, v.toDouble()) }
    put("brightness", a.brightness, d.brightness); put("contrast", a.contrast, d.contrast); put("saturation", a.saturation, d.saturation)
    put("warmth", a.warmth, d.warmth); put("tint", a.tint, d.tint); put("fade", a.fade, d.fade)
    put("highlights", a.highlights, d.highlights); put("shadows", a.shadows, d.shadows)
    put("grain", a.grain, d.grain)
    if (a.hasGrain) { put("grainSize", a.grainSize, d.grainSize); put("grainRough", a.grainRough, d.grainRough) }
    put("vignette", a.vignette, d.vignette)
    if (a.hasVignette) {
        put("vignetteSize", a.vignetteSize, d.vignetteSize); put("vignetteRound", a.vignetteRound, d.vignetteRound)
        put("vignetteFeather", a.vignetteFeather, d.vignetteFeather); put("vignetteProtect", a.vignetteProtect, d.vignetteProtect)
    }
    if (a.filter.isNotEmpty()) { o.put("filter", a.filter); put("filterAmount", a.filterAmount, d.filterAmount) }
    return o
}

/** The adjustments saved by [adjustToJson]; missing = neutral (a poster saved before photo adjustments has none). */
private fun adjustFromJson(o: JSONObject?): FlexPhotoAdjust {
    if (o == null) return FlexPhotoAdjust()
    val d = FlexPhotoAdjust()
    fun num(name: String, default: Float, lo: Float, hi: Float): Float =
        o.optDouble(name, default.toDouble()).toFloat().let { if (it.isNaN()) default else it.coerceIn(lo, hi) }
    return FlexPhotoAdjust(
        brightness = num("brightness", d.brightness, -1f, 1f), contrast = num("contrast", d.contrast, -1f, 1f),
        saturation = num("saturation", d.saturation, -1f, 1f), warmth = num("warmth", d.warmth, -1f, 1f),
        tint = num("tint", d.tint, -1f, 1f), fade = num("fade", d.fade, 0f, 1f),
        highlights = num("highlights", d.highlights, -1f, 1f), shadows = num("shadows", d.shadows, -1f, 1f),
        grain = num("grain", d.grain, 0f, 1f), grainSize = num("grainSize", d.grainSize, 0f, 1f), grainRough = num("grainRough", d.grainRough, 0f, 1f),
        vignette = num("vignette", d.vignette, -1f, 1f), vignetteSize = num("vignetteSize", d.vignetteSize, 0f, 1f),
        vignetteRound = num("vignetteRound", d.vignetteRound, -1f, 1f), vignetteFeather = num("vignetteFeather", d.vignetteFeather, 0f, 1f),
        vignetteProtect = num("vignetteProtect", d.vignetteProtect, 0f, 1f),
        filter = o.optString("filter", ""), filterAmount = num("filterAmount", d.filterAmount, 0f, 1f)
    )
}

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
        .put("photoTurns", s.photoTurns)
        .put("photoStraighten", s.photoStraighten.toDouble())
        .put("photoFlipH", s.photoFlipH)
        .also { if (!s.backgroundAdjust.isNeutral || s.backgroundAdjust.filter.isNotEmpty()) it.put("backgroundAdjust", adjustToJson(s.backgroundAdjust)) }
        .put("textColor", s.textColor)
        .put("accent", s.accent)
        .put("font", s.font.name)
        .also { if (!s.text.isDefault) it.put("text", textScalesToJson(s.text)) }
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
        .put("panelBorderDash", s.panelBorderDash)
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
        .put("baseColor", s.baseColor ?: JSONObject.NULL)
        .put("baseRef", s.baseRef)
        .put("baseShade", s.baseShade.name)
        .put("baseTintGreys", s.baseTintGreys)
        .put("scrim", s.scrim.toDouble())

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
                .put("photoTurns", b.photoTurns)
                .put("photoStraighten", b.photoStraighten.toDouble())
                .put("photoFlipH", b.photoFlipH)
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
                .also { if (b.spacing != FlexSpacing.PACKED) it.put("spacing", b.spacing.name) }
                .also { if (b.pin != FlexPin.AUTO) it.put("pin", b.pin.name) }
                .also { if (b.overlay) it.put("overlay", true) }
                .also { if (b.overlay && b.hostId != 0) it.put("hostId", b.hostId) }
                .also { if (b.locked) it.put("locked", true) }
                .also { if (b.placement != FlexPlacement.RULED) it.put("placement", b.placement.name) }
                .also { if (!b.photoAdjust.isNeutral || b.photoAdjust.filter.isNotEmpty()) it.put("photoAdjust", adjustToJson(b.photoAdjust)) }
                .also { b.pair?.let { p -> it.put("pair", JSONObject().put("link", p.link.name).put("per", p.per.name).put("item", p.item.name)
                    .put("beforeLabel", p.beforeLabel).put("afterLabel", p.afterLabel).put("autoLabels", p.autoLabels).put("showChange", p.showChange).put("overlayGraphs", p.overlayGraphs)
                    // Written only when it is a timeline, so a Before / after container is stored as it always was.
                    .also { o -> if (p.points != FLEX_POINTS_MIN) o.put("points", p.points) }) } }
                .also { if (b.parent != 0) it.put("parent", b.parent) }
                .also { if (b.cellY >= 0f) it.put("cellY", b.cellY.toDouble()) }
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
        photoTurns = s.optInt("photoTurns", 0).mod(4),
        photoStraighten = s.optDouble("photoStraighten", 0.0).toFloat().let { if (it.isNaN()) 0f else it.coerceIn(-45f, 45f) },
        photoFlipH = s.optBoolean("photoFlipH", false),
        backgroundAdjust = adjustFromJson(s.optJSONObject("backgroundAdjust")),
        textColor = s.optInt("textColor", d.textColor),
        accent = s.optInt("accent", d.accent),
        font = enumOr(s.optString("font"), d.font),
        text = textScalesFromJson(s.optJSONObject("text")),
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
        panelBorderDash = s.optInt("panelBorderDash", 0).coerceIn(0, 64),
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
        posterStyleId = s.stringOrNull("posterStyleId")?.takeIf { it.isNotBlank() },
        baseColor = if (s.has("baseColor") && !s.isNull("baseColor")) s.optInt("baseColor") else null,
        baseRef = s.optInt("baseRef", d.baseRef),
        baseShade = enumOr(s.optString("baseShade"), d.baseShade),
        baseTintGreys = s.optBoolean("baseTintGreys", d.baseTintGreys),
        scrim = s.optDouble("scrim", d.scrim.toDouble()).toFloat().let { if (it.isNaN()) d.scrim else it.coerceIn(0f, 1f) }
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
            photoTurns = b.optInt("photoTurns", 0).mod(4),
            photoStraighten = b.optDouble("photoStraighten", 0.0).toFloat().let { if (it.isNaN()) 0f else it.coerceIn(-45f, 45f) },
            photoFlipH = b.optBoolean("photoFlipH", false),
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
                weekStart = b.optInt("calWeek", FLEX_WEEK_MONDAY).let { if (it == FLEX_WEEK_SUNDAY) FLEX_WEEK_SUNDAY else FLEX_WEEK_MONDAY },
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
            group = b.optInt("group", 0).coerceAtLeast(0),
            spacing = enumOr(b.optString("spacing"), FlexSpacing.PACKED),
            pin = enumOr(b.optString("pin"), FlexPin.AUTO),
            overlay = b.optBoolean("overlay", false),
            hostId = b.optInt("hostId", 0).coerceAtLeast(0),
            locked = b.optBoolean("locked", false),
            placement = enumOr(b.optString("placement"), FlexPlacement.RULED),
            photoAdjust = adjustFromJson(b.optJSONObject("photoAdjust")),
            pair = b.optJSONObject("pair")?.let { p ->
                FlexPair(
                    link = enumOr(p.optString("link"), FlexPairLink.AUTO),
                    per = enumOr(p.optString("per"), FlexPer.SESSION),
                    item = enumOr(p.optString("item"), FlexPerItem.TOTAL),
                    beforeLabel = p.optString("beforeLabel", "Before"),
                    afterLabel = p.optString("afterLabel", "After"),
                    autoLabels = p.optBoolean("autoLabels", true),
                    showChange = p.optBoolean("showChange", true),
                    overlayGraphs = p.optBoolean("overlayGraphs", true),
                    points = p.optInt("points", FLEX_POINTS_MIN).coerceIn(FLEX_POINTS_MIN, FLEX_POINTS_MAX)
                )
            },
            parent = b.optInt("parent", 0).coerceAtLeast(0),
            cellY = b.optDouble("cellY", -1.0).toFloat().let { if (it.isNaN() || it < 0f) -1f else it.coerceAtMost(1f) }
        )
    }
    val layout = distinctLeaves(o.optJSONObject("layout")?.let { nodeFromJson(it) } ?: legacyLayout(arr, blocks))
    // Cards saved with their own before / after rules (before the Before / after card existed) move into a container.
    return FlexSpec(style, blocks, if (legacy) TileTree.relaxed(layout) else layout).withCompareContainers()
}
