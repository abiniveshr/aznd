package com.ashrdev.aznd.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.platform.json.JSONArray
import com.ashrdev.aznd.platform.json.JSONObject
import kotlin.math.max

// Per-element-family look: calendars and graphs each have their own colour / opacity / highlight settings, kept in the
// theme (see ThemeLook.elements). A colour left null is worked out from the theme's palette when drawn, so changing the
// theme's accent still recolours everything that has not been customised.

/** The calendars the app draws. Streak is the streak-detail calendar; the rest are the Zoom calendar's three zoom levels. */
enum class CalendarKind(val label: String) { YEAR("Year"), QUADRANT("Quarter"), MONTH("Month"), STREAK("Streak") }

/** The graph types the app draws. */
enum class GraphKind(val label: String) { LINE("Line"), BARS("Bars"), LAYERED("Layered"), STACKED("Stacked"), GAUGE("Gauge / ring") }

/** How a marked calendar day is shown. */
enum class CalendarHighlight(val label: String) {
    FILL("Fill"), RING("Ring"), DOT("Dot"), GRADIENT("Gradient"), HEAT("Heat scale")
}

/** How the selected point of a graph is shown. */
enum class GraphHighlight(val label: String) { DOT("Dot"), RING("Ring"), GUIDE("Guide line"), GLOW("Glow") }

/**
 * A calendar's look. Null colours follow the theme: [highlight] and [outline] the button colour, [today] the text colour
 * and [day] the card's text colour. [opacity] is how strongly a marked day shows its colour.
 */
data class CalendarLook(
    val day: Int? = null,
    val highlight: Int? = null,
    val today: Int? = null,
    val outline: Int? = null,
    val opacity: Float = 0.6f,
    val type: CalendarHighlight = CalendarHighlight.FILL,
    /** Heat scale: the levels run through a gradient made from the theme's palette instead of one colour's opacity steps. */
    val heatGradient: Boolean = false,
    /** Whether calendars that have a legend (the streak calendars) show it. */
    val legend: Boolean = true,
    /** The heat levels low -> high when [heatGradient] is on; worked out from the palette when the theme is applied. */
    val heatRamp: List<Int> = emptyList()
)

/**
 * A graph's look. Null colours follow the theme: [line] the button colour, [grid] the outline colour at half strength,
 * [axis] the card's secondary text. [series] replaces the multi-series palette when not empty. [fillOpacity] is the area
 * under a line / the filled part of a ring, [barOpacity] the bars that are not selected. For a gauge, [grid] is its track.
 */
data class GraphLook(
    val line: Int? = null,
    val series: List<Int> = emptyList(),
    val fillOpacity: Float = 0.16f,
    val barOpacity: Float = 0.7f,
    val grid: Int? = null,
    val axis: Int? = null,
    val highlight: GraphHighlight = GraphHighlight.DOT
)

/** The look of every calendar and graph. A kind with no entry has the default look. */
data class ElementStyles(
    val calendars: Map<CalendarKind, CalendarLook> = emptyMap(),
    val graphs: Map<GraphKind, GraphLook> = emptyMap()
) {
    fun calendar(kind: CalendarKind): CalendarLook = calendars[kind] ?: CalendarLook()
    fun graph(kind: GraphKind): GraphLook = graphs[kind] ?: GraphLook()

    /** Changes [kinds] with [transform] in one go (the editor's multi-select). */
    fun editCalendars(kinds: Collection<CalendarKind>, transform: (CalendarLook) -> CalendarLook): ElementStyles =
        copy(calendars = calendars + kinds.associateWith { transform(calendar(it)) })

    fun editGraphs(kinds: Collection<GraphKind>, transform: (GraphLook) -> GraphLook): ElementStyles =
        copy(graphs = graphs + kinds.associateWith { transform(graph(it)) })

    fun toJson(): JSONObject = JSONObject().apply {
        put("calendars", JSONObject().also { o -> calendars.forEach { (k, v) -> o.put(k.name, v.toJson()) } })
        put("graphs", JSONObject().also { o -> graphs.forEach { (k, v) -> o.put(k.name, v.toJson()) } })
    }

    companion object {
        fun fromJson(o: JSONObject?): ElementStyles {
            if (o == null) return ElementStyles()
            val cal = o.optJSONObject("calendars")
            val gr = o.optJSONObject("graphs")
            return ElementStyles(
                calendars = CalendarKind.entries.mapNotNull { k -> cal?.optJSONObject(k.name)?.let { k to calendarFromJson(it) } }.toMap(),
                graphs = GraphKind.entries.mapNotNull { k -> gr?.optJSONObject(k.name)?.let { k to graphFromJson(it) } }.toMap()
            )
        }
    }
}

private fun JSONObject.colorOrNull(key: String): Int? = if (has(key) && !isNull(key)) optInt(key) else null

private fun CalendarLook.toJson() = JSONObject().apply {
    day?.let { put("day", it) }; highlight?.let { put("highlight", it) }; today?.let { put("today", it) }; outline?.let { put("outline", it) }
    put("opacity", opacity.toDouble()); put("type", type.name)
    put("heatGradient", heatGradient); put("legend", legend)
    if (heatRamp.isNotEmpty()) put("heatRamp", JSONArray(heatRamp))
}

private fun calendarFromJson(o: JSONObject) = CalendarLook(
    day = o.colorOrNull("day"), highlight = o.colorOrNull("highlight"), today = o.colorOrNull("today"), outline = o.colorOrNull("outline"),
    opacity = o.optDouble("opacity", 0.6).toFloat().coerceIn(0f, 1f),
    type = CalendarHighlight.entries.firstOrNull { it.name == o.optString("type") } ?: CalendarHighlight.FILL,
    heatGradient = o.optBoolean("heatGradient", false),
    legend = o.optBoolean("legend", true),
    heatRamp = o.optJSONArray("heatRamp")?.let { a -> (0 until a.length()).map { a.optInt(it) } } ?: emptyList()
)

private fun GraphLook.toJson() = JSONObject().apply {
    line?.let { put("line", it) }; grid?.let { put("grid", it) }; axis?.let { put("axis", it) }
    put("series", JSONArray(series)); put("fillOpacity", fillOpacity.toDouble()); put("barOpacity", barOpacity.toDouble()); put("highlight", highlight.name)
}

private fun graphFromJson(o: JSONObject) = GraphLook(
    line = o.colorOrNull("line"), grid = o.colorOrNull("grid"), axis = o.colorOrNull("axis"),
    series = o.optJSONArray("series")?.let { a -> (0 until a.length()).map { a.optInt(it) } } ?: emptyList(),
    fillOpacity = o.optDouble("fillOpacity", 0.16).toFloat().coerceIn(0f, 1f),
    barOpacity = o.optDouble("barOpacity", 0.7).toFloat().coerceIn(0f, 1f),
    highlight = GraphHighlight.entries.firstOrNull { it.name == o.optString("highlight") } ?: GraphHighlight.DOT
)

// ---- Resolution: look + theme -> the colours that are drawn ----

/** A graph's colours with the theme's defaults filled in. */
class ResolvedGraph(
    val line: Color, val series: List<Color>, val grid: Color, val axis: Color,
    val fillOpacity: Float, val barOpacity: Float, val highlight: GraphHighlight
)

/** A calendar's colours with the theme's defaults filled in. */
class ResolvedCalendar(
    val day: Color, val highlight: Color, val today: Color, val outline: Color,
    val opacity: Float, val type: CalendarHighlight,
    val heat: List<Color> = emptyList(), val legend: Boolean = true
)

fun AzndStyle.calendarOf(kind: CalendarKind): ResolvedCalendar {
    val l = elements.calendar(kind)
    return ResolvedCalendar(
        day = l.day?.let(::Color) ?: onCard,
        highlight = l.highlight?.let(::Color) ?: button,
        today = l.today?.let(::Color) ?: onCard.copy(alpha = 0.6f),
        outline = l.outline?.let(::Color) ?: button,
        opacity = l.opacity, type = l.type,
        heat = if (l.heatGradient) l.heatRamp.map(::Color) else emptyList(), legend = l.legend
    )
}

fun AzndStyle.graphOf(kind: GraphKind): ResolvedGraph {
    val l = elements.graph(kind)
    val line = l.line?.let(::Color) ?: button
    return ResolvedGraph(
        line = line,
        series = if (l.series.isNotEmpty()) l.series.map(::Color) else derivedSeriesColors(line, onCard, card),
        grid = l.grid?.let(::Color) ?: outline.copy(alpha = 0.5f),
        axis = l.axis?.let(::Color) ?: onCard.copy(alpha = 0.75f),
        fillOpacity = l.fillOpacity, barOpacity = l.barOpacity, highlight = l.highlight
    )
}

/**
 * Eight series colours from the line colour: the line colour itself, then hues turned round the wheel (golden-angle steps)
 * at a lightness and chroma that keep >= 3:1 against [surface], so a theme never gets a series that vanishes.
 */
fun derivedSeriesColors(line: Color, @Suppress("UNUSED_PARAMETER") text: Color, surface: Color): List<Color> {
    val lch = ColorEngine.toOklch(line.toArgb())
    val chroma = max(0.11, lch[1]).coerceAtMost(0.17)
    val out = ArrayList<Color>()
    out += line
    for (i in 1 until 8) {
        val hue = (lch[2] + i * 137.5) % 360.0
        out += Color(ColorEngine.ensureContrast(ColorEngine.fromOklch(lch[0].coerceIn(0.55, 0.8), chroma, hue), surface.toArgb(), 3.0))
    }
    return out
}

// ---- Corner clearance ----

/**
 * Padding that keeps content clear of a rounded corner of [radius]: grows slowly with the radius. The geometric minimum to
 * clear a corner is about 0.29 x radius; this uses [basePad] + 0.3 x the radius beyond it, clamped to [maxPad].
 */
fun cornerPad(radius: Dp, basePad: Dp = 12.dp, maxPad: Dp = 28.dp): Dp {
    val extra = max(0f, radius.value - basePad.value)
    return (basePad.value + 0.3f * extra).coerceAtMost(max(basePad.value, maxPad.value)).dp
}

/** The extra padding (beyond the regular one) a container of corner [radius] needs; 0 for ordinary corners. */
fun cornerExtraPad(radius: Dp, basePad: Dp = 12.dp, maxPad: Dp = 28.dp): Dp = cornerPad(radius, basePad, maxPad) - basePad

/** Same as [cornerPad] for the app's card corner. */
fun AzndStyle.cornerPad(basePad: Dp = 12.dp): Dp = cornerPad(cardCorner.dp, basePad)

/** Extra horizontal room a bottom sheet's content needs for the rounding of its top corners (the large-shape radius). */
fun AzndStyle.sheetExtraPad(): Dp = cornerExtraPad((cardCorner * 2.33f).dp, basePad = 16.dp)
