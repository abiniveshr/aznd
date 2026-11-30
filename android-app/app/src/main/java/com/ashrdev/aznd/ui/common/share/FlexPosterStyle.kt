package com.ashrdev.aznd.ui.common.share

import java.util.UUID

/*
 * Flex poster styles: what a poster says and how its text and decorations look, on top of its colours.
 *
 *  - FlexPosterStyle.kt        the model (this file): [FlexPosterStyle], the text roles, colour rules, elements, the built-ins
 *  - FlexPosterStyleStore.kt   [FlexPosterStyleStore] (the saved poster styles), the JSON encoding, the PNG files of a poster style
 *  - FlexPosterStylePaint.kt   what the painter needs: the resolved poster style ([FlexPosterStyleRuntime]), formatted text, the
 *                         background estimate that colour rules read ([FlexBackdrop]), element geometry
 *
 * A poster style changes text (a wrapper such as `<title>{text}</title>` per kind of text), the font, and adds decorations
 * (PNGs, texts, shapes). It never moves or resizes tiles; the one exception is [FlexPosterStyle.insetTop] and
 * [FlexPosterStyle.insetBottom], which reserve a little extra room for chrome such as a window bar. A poster refers to its
 * poster style by [FlexStyle.posterStyleId]; null is Plain (no poster style), and an id nobody knows is Plain too.
 */

/** How the original text is cased inside its wrapper ([FlexRoleStyle.case]). Tags are never recased. */
enum class FlexCase(val label: String) {
    AS_IS("As is"), UPPER("UPPER"), LOWER("lower"), TITLE("Title Case");

    fun applyTo(s: String): String = when (this) {
        AS_IS -> s
        UPPER -> s.uppercase()
        LOWER -> s.lowercase()
        TITLE -> titleCase(s)
    }
}

private fun titleCase(s: String): String {
    val sb = StringBuilder(s.length)
    var start = true
    for (ch in s) {
        if (ch.isLetter()) {
            sb.append(if (start) ch.uppercaseChar() else ch.lowercaseChar())
            start = false
        } else {
            sb.append(ch)
            start = ch.isWhitespace() || ch == '-' || ch == '/'
        }
    }
    return sb.toString()
}

/** The three colours of the poster a [FlexColorRule.Theme] can take. */
enum class FlexThemeColor(val label: String) { TEXT("Text"), ACCENT("Accent"), PANEL("Panel") }

/** The poster's colours colour rules read (see [FlexColorRule.resolve]): [FlexStyle.textColor], [FlexStyle.accent], [FlexStyle.panelColor]. */
class FlexThemeColors(val text: Int, val accent: Int, val panel: Int) {
    constructor(st: FlexStyle) : this(st.textColor, st.accent, st.panelColor)

    fun of(which: FlexThemeColor): Int = when (which) {
        FlexThemeColor.TEXT -> text
        FlexThemeColor.ACCENT -> accent
        FlexThemeColor.PANEL -> panel
    }
}

/**
 * How a colour is chosen. Every rule resolves to one ARGB colour for a given background ([resolve]); the painter
 * estimates the background behind each text or shape (see [FlexBackdrop]), so a rule that reads it (PickTwo, Range)
 * stays legible on dark and light looks alike. Contrast is the WCAG relative-luminance ratio.
 */
sealed interface FlexColorRule {
    /** One of the poster's own colours, at [alpha] (0..1) of its strength. */
    data class Theme(val which: FlexThemeColor, val alpha: Float = 1f) : FlexColorRule

    /** A colour that never changes ([argb] includes its alpha). */
    data class Fixed(val argb: Int) : FlexColorRule

    /** Whichever of [a] and [b] has more contrast against the background behind it. */
    data class PickTwo(val a: Int, val b: Int) : FlexColorRule

    /**
     * A colour of [hue] (0..360) and [sat] (0..1) whose HSL lightness lies in [lightMin]..[lightMax] (0..1): of the
     * lightnesses in that range the one closest to the middle that reaches 4.5:1 against the background, else the one
     * with the most contrast.
     */
    data class Range(val hue: Float, val sat: Float, val lightMin: Float, val lightMax: Float) : FlexColorRule
}

/** [rule] as an ARGB colour on [background] (an opaque colour); [theme] supplies the Theme rules' colours. */
fun FlexColorRule.resolve(theme: FlexThemeColors, background: Int): Int = FlexColors.resolve(this, theme, background)

/** The WCAG contrast ratio (1..21) between two opaque colours. */
fun flexContrast(a: Int, b: Int): Float = FlexColors.contrast(a, b)

/** A short readable summary of a rule for the editor ("Theme: accent", "Pick of 2", "Range: hue 135"). */
fun FlexColorRule.summary(): String = when (this) {
    is FlexColorRule.Theme -> "Theme: ${which.label.lowercase()}" + if (alpha < 0.995f) " ${(alpha * 100f).toInt()}%" else ""
    is FlexColorRule.Fixed -> "Fixed #%06X".format(argb and 0xFFFFFF)
    is FlexColorRule.PickTwo -> "Pick of 2: #%06X / #%06X".format(a and 0xFFFFFF, b and 0xFFFFFF)
    is FlexColorRule.Range -> "Range: hue ${hue.toInt()}, light ${(lightMin * 100f).toInt()}-${(lightMax * 100f).toInt()}%"
}

/**
 * Every piece of text the painter draws, by what it is. A poster style styles each role ([FlexRoleStyle]); [example] is what
 * the editor shows for it. [blocks] says which card types draw it (empty: not on a card
 * of its own, the watermark).
 */
enum class FlexTextRole(val label: String, val example: String) {
    KICKER("Kicker", "Kicker"),
    TITLE("Title", "Title"),
    SUBTITLE("Subtitle", "Subtitle"),
    DATE("Date", "Date"),
    STAT_LABEL("Stat label", "Label"),
    STAT_VALUE("Stat value", "Value"),
    LIST_TITLE("List item", "List item"),
    LIST_DETAIL("List detail", "Detail"),
    BODY("Body text", "Body text"),
    CHART_LABEL("Chart label", "Label"),
    CALENDAR_LABEL("Calendar label", "Label"),
    WATERMARK("Watermark", "aznd");

    /** The card types that draw this role: where a per-tile override of it makes sense. */
    val blocks: List<FlexBlockType>
        get() = FlexBlockType.entries.filter { this in it.textRoles() }
}

/** The text roles a card of this type draws (the watermark is the poster's, not a card's). */
fun FlexBlockType.textRoles(): List<FlexTextRole> = when (this) {
    FlexBlockType.HEADER -> listOf(FlexTextRole.KICKER, FlexTextRole.TITLE, FlexTextRole.SUBTITLE, FlexTextRole.DATE)
    FlexBlockType.STREAKS -> listOf(FlexTextRole.KICKER, FlexTextRole.LIST_TITLE, FlexTextRole.LIST_DETAIL, FlexTextRole.STAT_LABEL)
    FlexBlockType.WORKOUT_STATS -> listOf(
        FlexTextRole.KICKER, FlexTextRole.LIST_TITLE, FlexTextRole.LIST_DETAIL, FlexTextRole.STAT_VALUE, FlexTextRole.STAT_LABEL
    )
    FlexBlockType.EXERCISES -> listOf(FlexTextRole.LIST_TITLE, FlexTextRole.LIST_DETAIL)
    FlexBlockType.WORKOUT_PLAN -> listOf(FlexTextRole.LIST_TITLE, FlexTextRole.LIST_DETAIL)
    FlexBlockType.GRAPH -> listOf(FlexTextRole.CHART_LABEL)
    FlexBlockType.DAY_NOTE -> listOf(FlexTextRole.BODY, FlexTextRole.DATE)
    FlexBlockType.TEXT -> listOf(FlexTextRole.BODY)
    FlexBlockType.CALENDAR -> listOf(FlexTextRole.CALENDAR_LABEL)
    FlexBlockType.PHOTO, FlexBlockType.MODEL -> emptyList()
}

/** The template that leaves a text as it is. */
const val FLEX_TEXT_TOKEN = "{text}"

/**
 * Where the tag text of a template goes ([FlexRoleStyle.tagPlacement]). INLINE: around the text, on its lines. CORNERS: what
 * comes before the token is a small line above the text (at the left), what comes after it a small line below (at the right).
 */
enum class FlexTagPlacement(val label: String) { INLINE("Inline"), CORNERS("Corners") }

/**
 * How one role's text is drawn. [template] holds [FLEX_TEXT_TOKEN] where the original text goes; everything else in
 * it is "tag" text, drawn with [tagColor] (null: the text's colour, dimmed). A template without the token shows no
 * original text (the editor warns). [case] recases the original text only. [font] replaces the poster style's font for this
 * role; [textColor] colours the original text (null: the card's own colour for it). [tagPlacement] says where the tag
 * text goes and [tagSize] how big it is as a share of the text (1: as big as the text; the painter keeps it between the
 * least text size and the body size). Corners suits text that wraps (title, subtitle, notes); one line labels stay inline.
 */
data class FlexRoleStyle(
    val template: String = FLEX_TEXT_TOKEN,
    val case: FlexCase = FlexCase.AS_IS,
    val font: FlexFont? = null,
    val textColor: FlexColorRule? = null,
    val tagColor: FlexColorRule? = null,
    val tagPlacement: FlexTagPlacement = FlexTagPlacement.INLINE,
    val tagSize: Float = 1f
) {
    /** True when this style changes nothing but possibly the font and case (the text is drawn as it is). */
    val isPlainText: Boolean get() = template == FLEX_TEXT_TOKEN && textColor == null
}

/** Where an element goes: on the whole poster, or on every shown card of one type (its box is that card's tile). */
sealed interface FlexAnchor {
    data object Poster : FlexAnchor
    data class Tile(val type: FlexBlockType) : FlexAnchor
}

/** Whether an element is drawn under the tiles (after the background) or over them (after the border). */
enum class FlexLayer(val label: String) { BELOW_TILES("Below tiles"), ABOVE_TILES("Above tiles") }

/** What an element's numbers mean along one axis: fractions of its anchor box, or card pixels. */
enum class FlexUnit(val label: String) { FRACTION("% of box"), PIXELS("Pixels") }

enum class FlexShapeKind(val label: String) { RECT("Rectangle"), ROUND_RECT("Rounded"), CIRCLE("Circle"), LINE("Line") }

/**
 * A decoration of a poster style. The box is [x], [y], [w], [h] inside the anchor's box: top left corner and size, in
 * fractions of that box (default) or, with [xUnit] / [yUnit] [FlexUnit.PIXELS], card pixels ([xUnit] governs x and w,
 * [yUnit] governs y and h; a pixel size keeps its shape on every card size, a fraction follows the box). With
 * [pinBottom] y is the distance from the box's bottom edge up to the element's bottom edge (so footer chrome stays at
 * the foot of any card height). [rotation] is degrees clockwise around the box's centre; [flipH] mirrors it. [opacity] is 0..1.
 */
sealed interface FlexElement {
    val id: String
    val anchor: FlexAnchor
    val x: Float
    val y: Float
    val w: Float
    val h: Float
    val rotation: Float
    val opacity: Float
    val layer: FlexLayer
    val flipH: Boolean
    val xUnit: FlexUnit
    val yUnit: FlexUnit
    val pinBottom: Boolean

    /** A PNG kept with the poster style: [path] is the file name inside the poster style's folder (see [FlexPosterStyleFiles]). Drawn whole, centred in its box. */
    data class Image(
        override val id: String,
        val path: String,
        override val anchor: FlexAnchor = FlexAnchor.Poster,
        override val x: Float = 0.3f,
        override val y: Float = 0.3f,
        override val w: Float = 0.4f,
        override val h: Float = 0.4f,
        override val rotation: Float = 0f,
        override val opacity: Float = 1f,
        override val layer: FlexLayer = FlexLayer.ABOVE_TILES,
        override val flipH: Boolean = false,
        override val xUnit: FlexUnit = FlexUnit.FRACTION,
        override val yUnit: FlexUnit = FlexUnit.FRACTION,
        override val pinBottom: Boolean = false
    ) : FlexElement

    /**
     * Text in the box ([align] across it, centred down it). [text] may hold the tokens {title}, {date} and
     * {watermark} (a Tile anchor reads that card's own title and date). [sizePx] is in card pixels and ignores the
     * poster's text size; [letterSpacing] is in em. [color] is chosen against the background behind the element.
     */
    data class Text(
        override val id: String,
        val text: String,
        val font: FlexFont? = null,
        val sizePx: Float = 32f,
        val bold: Boolean = false,
        val align: FlexAlign = FlexAlign.START,
        val letterSpacing: Float = 0f,
        val color: FlexColorRule = FlexColorRule.Theme(FlexThemeColor.TEXT),
        override val anchor: FlexAnchor = FlexAnchor.Poster,
        override val x: Float = 0.1f,
        override val y: Float = 0.45f,
        override val w: Float = 0.8f,
        override val h: Float = 0.1f,
        override val rotation: Float = 0f,
        override val opacity: Float = 1f,
        override val layer: FlexLayer = FlexLayer.ABOVE_TILES,
        override val flipH: Boolean = false,
        override val xUnit: FlexUnit = FlexUnit.FRACTION,
        override val yUnit: FlexUnit = FlexUnit.FRACTION,
        override val pinBottom: Boolean = false
    ) : FlexElement

    /**
     * A shape filling the box ([FlexShapeKind.LINE]: a horizontal line through its middle, as long as the box is
     * wide). [fill] and [stroke] are optional; [strokeWidth] and [corner] (ROUND_RECT's radius) are card pixels.
     */
    data class Shape(
        override val id: String,
        val kind: FlexShapeKind = FlexShapeKind.RECT,
        val fill: FlexColorRule? = FlexColorRule.Theme(FlexThemeColor.TEXT, 0.2f),
        val stroke: FlexColorRule? = null,
        val strokeWidth: Float = 4f,
        val corner: Float = 24f,
        override val anchor: FlexAnchor = FlexAnchor.Poster,
        override val x: Float = 0.3f,
        override val y: Float = 0.4f,
        override val w: Float = 0.4f,
        override val h: Float = 0.2f,
        override val rotation: Float = 0f,
        override val opacity: Float = 1f,
        override val layer: FlexLayer = FlexLayer.ABOVE_TILES,
        override val flipH: Boolean = false,
        override val xUnit: FlexUnit = FlexUnit.FRACTION,
        override val yUnit: FlexUnit = FlexUnit.FRACTION,
        override val pinBottom: Boolean = false
    ) : FlexElement
}

/** A copy of this element with the generic fields changed (the kind's own fields stay). */
fun FlexElement.withBase(
    anchor: FlexAnchor = this.anchor,
    x: Float = this.x,
    y: Float = this.y,
    w: Float = this.w,
    h: Float = this.h,
    rotation: Float = this.rotation,
    opacity: Float = this.opacity,
    layer: FlexLayer = this.layer,
    flipH: Boolean = this.flipH,
    xUnit: FlexUnit = this.xUnit,
    yUnit: FlexUnit = this.yUnit,
    pinBottom: Boolean = this.pinBottom
): FlexElement = when (this) {
    is FlexElement.Image -> copy(anchor = anchor, x = x, y = y, w = w, h = h, rotation = rotation, opacity = opacity, layer = layer, flipH = flipH, xUnit = xUnit, yUnit = yUnit, pinBottom = pinBottom)
    is FlexElement.Text -> copy(anchor = anchor, x = x, y = y, w = w, h = h, rotation = rotation, opacity = opacity, layer = layer, flipH = flipH, xUnit = xUnit, yUnit = yUnit, pinBottom = pinBottom)
    is FlexElement.Shape -> copy(anchor = anchor, x = x, y = y, w = w, h = h, rotation = rotation, opacity = opacity, layer = layer, flipH = flipH, xUnit = xUnit, yUnit = yUnit, pinBottom = pinBottom)
}

/** A new random element id, unique within any poster style. */
fun newFlexElementId(): String = "e" + UUID.randomUUID().toString().replace("-", "").take(10)

/** The most elements one poster style may have (the editor refuses more). */
const val FLEX_POSTER_STYLE_MAX_ELEMENTS = 40

/** The most pixels a reserved inset can be. */
const val FLEX_POSTER_STYLE_MAX_INSET = 160

/** How many earlier versions of a poster style are kept for undo. */
const val FLEX_POSTER_STYLE_HISTORY = 3

/**
 * A saved, named poster style. [id] is a stable string (a built-in's is "builtin_<shippedKey>"); [shippedKey] is the key of
 * the built-in this one is, null for the person's own (built-ins cannot be deleted and can be reset). [font] replaces
 * the poster's font for all text (null: keep it); [roles] styles each text role and [tileRoles] overrides a role for
 * one card type only. [elements] are drawn in list order within their layer. [insetTop] and [insetBottom] add to the
 * poster's top and bottom margins (card pixels, 0..[FLEX_POSTER_STYLE_MAX_INSET]). [history] holds the earlier versions
 * (newest first, at most [FLEX_POSTER_STYLE_HISTORY]; their own histories are empty). [theme] is the style's own look: when it
 * is set, choosing this style on a poster also takes these colours ([withThemeOf]); null keeps the poster's colours. Only the
 * look fields of [theme] mean anything (background, text colour, accent, panels, card corners and border, line shape).
 */
data class FlexPosterStyle(
    val id: String,
    val name: String,
    val shippedKey: String?,
    val font: FlexFont?,
    val roles: Map<FlexTextRole, FlexRoleStyle>,
    val elements: List<FlexElement>,
    val insetTop: Int = 0,
    val insetBottom: Int = 0,
    val updatedAt: Long = 0L,
    val tileRoles: Map<FlexBlockType, Map<FlexTextRole, FlexRoleStyle>> = emptyMap(),
    val history: List<FlexPosterStyle> = emptyList(),
    val theme: FlexStyle? = null
) {
    /** True for a built-in poster style (not deletable, resettable). */
    val isShipped: Boolean get() = shippedKey != null

    /** The style of [role] on a card of type [tile] (null: the poster style-wide one): the tile's override, else the role's, else null (Plain text). */
    fun roleStyle(role: FlexTextRole, tile: FlexBlockType? = null): FlexRoleStyle? =
        (if (tile != null) tileRoles[tile]?.get(role) else null) ?: roles[role]

    /** True when [other] is this poster style apart from its [updatedAt] and [history]. */
    fun sameDesign(other: FlexPosterStyle): Boolean =
        copy(updatedAt = 0L, history = emptyList()) == other.copy(updatedAt = 0L, history = emptyList())
}

/** The built-in poster styles and the blank one. */
object FlexPosterStyles {
    private val tagBlue = FlexColorRule.PickTwo(0xFF8DB4FF.toInt(), 0xFF1D4ED8.toInt())
    private val promptGreen = FlexColorRule.Range(hue = 135f, sat = 0.62f, lightMin = 0.30f, lightMax = 0.62f)

    /**
     * The Terminal theme: a near-black solid screen, light grey text (13:1 on it), a green accent (10:1), and tiles drawn as
     * outlined boxes: a thin dim green frame (2.4:1 on the screen, so the boxes read as boxes without competing with the text),
     * no fill. The panel colour stays white and is not used for the frame (the border colour is), so the window bar (a 16%
     * panel-colour shape) still reads as a lighter strip.
     */
    private val terminalTheme = FlexStyle(
        bgMode = FlexBgMode.SOLID, bgA = 0xFF0C100C.toInt(), bgB = 0xFF0C100C.toInt(), bgGradient = null, bgPatterns = emptyList(),
        textColor = 0xFFD4D9D4.toInt(), accent = 0xFF4ADE80.toInt(),
        panel = FlexPanel.OUTLINE, panelColor = 0xFFFFFFFF.toInt(), panelAlpha = 0.08f, panelRadius = 10,
        panelBorderWidth = 2, panelBorderColor = 0xFF2E5A3C.toInt(),
        cardRadius = 0, borderWidth = 0, borderColor = 0xFF4ADE80.toInt()
    )

    /**
     * The HTML theme: a code-editor dark grey screen (#1E1E1E), lighter filled panels (#2D2D30) with a thin grey border, light
     * grey text (9:1 on the panels) and a blue accent (5.8:1 on the panels); the card border colour is the editor's orange (unused until a border width is set).
     */
    private val htmlTheme = FlexStyle(
        bgMode = FlexBgMode.SOLID, bgA = 0xFF1E1E1E.toInt(), bgB = 0xFF1E1E1E.toInt(), bgGradient = null, bgPatterns = emptyList(),
        textColor = 0xFFD4D4D4.toInt(), accent = 0xFF61AFEF.toInt(),
        panel = FlexPanel.FILLED, panelColor = 0xFF2D2D30.toInt(), panelAlpha = 1f, panelRadius = 14,
        panelBorderWidth = 2, panelBorderColor = 0xFF3E3E42.toInt(),
        cardRadius = 0, borderWidth = 0, borderColor = 0xFFCE9178.toInt()
    )

    /** The id of the built-in poster style with this key. */
    fun shippedId(key: String): String = "builtin_$key"

    /** A new, empty poster style (Plain look: no wrappers, no elements) with a fresh id; it is not stored until [FlexPosterStyleStore.save]. */
    fun blank(): FlexPosterStyle = FlexPosterStyle(
        id = newId(), name = "New style", shippedKey = null, font = null,
        roles = emptyMap(), elements = emptyList(), updatedAt = System.currentTimeMillis()
    )

    /** A fresh poster style id. */
    fun newId(): String = "style_" + UUID.randomUUID().toString().replace("-", "").take(12)

    private fun html(): FlexPosterStyle {
        // A tag part: [size] is the tags' share of the text's size, [corners] puts the opening tag over the text (left) and the closing one under it (right).
        fun tag(template: String, case: FlexCase = FlexCase.AS_IS, size: Float = 0.7f, corners: Boolean = false) = FlexRoleStyle(
            template, case, tagColor = tagBlue, tagSize = size,
            tagPlacement = if (corners) FlexTagPlacement.CORNERS else FlexTagPlacement.INLINE
        )
        return FlexPosterStyle(
            id = shippedId("html"), name = "HTML", shippedKey = "html", font = FlexFont.SPACE_MONO,
            roles = mapOf(
                FlexTextRole.KICKER to tag("<!-- {text} -->", FlexCase.LOWER),
                FlexTextRole.TITLE to tag("<title>{text}</title>", size = 0.35f, corners = true),
                FlexTextRole.SUBTITLE to tag("<h2>{text}</h2>", size = 0.75f, corners = true),
                FlexTextRole.DATE to tag("<time>{text}</time>"),
                FlexTextRole.STAT_LABEL to tag("<th>{text}</th>", FlexCase.LOWER),
                FlexTextRole.STAT_VALUE to tag("<td>{text}</td>", size = 0.35f),
                FlexTextRole.LIST_TITLE to tag("<li>{text}</li>"),
                FlexTextRole.LIST_DETAIL to tag("<span>{text}</span>"),
                FlexTextRole.BODY to tag("<p>{text}</p>", size = 0.75f, corners = true),
                FlexTextRole.CHART_LABEL to tag("<figcaption>{text}</figcaption>", FlexCase.LOWER),
                FlexTextRole.CALENDAR_LABEL to tag("<caption>{text}</caption>"),
                FlexTextRole.WATERMARK to tag("<{text}>", size = 1f)
            ),
            elements = listOf(
                // Small, at the poster's margins: <!DOCTYPE html> top left, </html> bottom right (the watermark sits at the bottom left).
                FlexElement.Text(
                    id = "doctype", text = "<!DOCTYPE html>", sizePx = 24f, color = tagBlue,
                    anchor = FlexAnchor.Poster, x = 0.0333f, y = 24f, w = 0.4f, h = 36f,
                    xUnit = FlexUnit.FRACTION, yUnit = FlexUnit.PIXELS, align = FlexAlign.START,
                    opacity = 0.8f, layer = FlexLayer.ABOVE_TILES
                ),
                FlexElement.Text(
                    id = "html_end", text = "</html>", sizePx = 24f, color = tagBlue,
                    anchor = FlexAnchor.Poster, x = 0.5667f, y = 24f, w = 0.4f, h = 36f,
                    xUnit = FlexUnit.FRACTION, yUnit = FlexUnit.PIXELS, align = FlexAlign.END, pinBottom = true,
                    opacity = 0.8f, layer = FlexLayer.ABOVE_TILES
                )
            ),
            insetTop = 20,
            insetBottom = 20,
            theme = htmlTheme
        )
    }

    private fun terminal(): FlexPosterStyle {
        fun prompt(template: String, case: FlexCase = FlexCase.AS_IS) = FlexRoleStyle(template, case, tagColor = promptGreen)
        val red = 0xFFFF5F57.toInt()
        val yellow = 0xFFFEBC2E.toInt()
        val green = 0xFF28C840.toInt()
        fun light(id: String, x: Float, color: Int) = FlexElement.Shape(
            id = id, kind = FlexShapeKind.CIRCLE, fill = FlexColorRule.Fixed(color), stroke = null,
            x = x, y = 38f, w = 20f, h = 20f, xUnit = FlexUnit.PIXELS, yUnit = FlexUnit.PIXELS, layer = FlexLayer.ABOVE_TILES
        )
        return FlexPosterStyle(
            id = shippedId("terminal"), name = "Terminal", shippedKey = "terminal", font = FlexFont.SPACE_MONO,
            roles = mapOf(
                FlexTextRole.KICKER to prompt("# {text}", FlexCase.LOWER),
                FlexTextRole.TITLE to prompt("$ {text}"),
                FlexTextRole.SUBTITLE to prompt("> {text}"),
                FlexTextRole.DATE to prompt("[{text}]"),
                FlexTextRole.STAT_LABEL to prompt("{text}:", FlexCase.LOWER),
                FlexTextRole.STAT_VALUE to FlexRoleStyle(),
                FlexTextRole.LIST_TITLE to prompt("> {text}"),
                FlexTextRole.LIST_DETAIL to prompt("- {text}"),
                FlexTextRole.BODY to prompt("\" {text}"),
                FlexTextRole.CHART_LABEL to prompt("# {text}", FlexCase.LOWER),
                FlexTextRole.CALENDAR_LABEL to prompt("$ cal {text}", FlexCase.LOWER),
                FlexTextRole.WATERMARK to prompt("{text}@flex:~$ ▌")
            ),
            elements = listOf(
                FlexElement.Shape(
                    id = "bar", kind = FlexShapeKind.ROUND_RECT, fill = FlexColorRule.Theme(FlexThemeColor.PANEL, 0.16f), stroke = null,
                    corner = 14f, x = 0.0333f, y = 24f, w = 0.9333f, h = 48f, xUnit = FlexUnit.FRACTION, yUnit = FlexUnit.PIXELS,
                    layer = FlexLayer.ABOVE_TILES
                ),
                light("light_red", 56f, red),
                light("light_yellow", 88f, yellow),
                light("light_green", 120f, green),
                FlexElement.Text(
                    id = "bar_title", text = "aznd — bash", sizePx = 24f,
                    color = FlexColorRule.Theme(FlexThemeColor.TEXT, 0.65f), align = FlexAlign.CENTER,
                    x = 0.0333f, y = 24f, w = 0.9333f, h = 48f, xUnit = FlexUnit.FRACTION, yUnit = FlexUnit.PIXELS,
                    layer = FlexLayer.ABOVE_TILES
                )
            ),
            insetTop = 36,
            theme = terminalTheme
        )
    }

    /** The built-in poster styles, in the order they are listed. */
    val shipped: List<FlexPosterStyle> by lazy { listOf(terminal(), html()) }

    /** The built-in with this [shippedKey] as it ships. */
    fun shippedByKey(key: String): FlexPosterStyle? = shipped.firstOrNull { it.shippedKey == key }

    /** The built-in with this [id] as it ships. */
    fun shippedById(id: String): FlexPosterStyle? = shipped.firstOrNull { it.id == id }

    /**
     * [spec] set to draw with [posterStyle] even though it is not stored (the style editor's live preview): the spec
     * returned refers to a short-lived copy of the poster style, so [FlexPainter.plan], [FlexPainter.draw] and
     * [FlexPainter.elementBoxes] on it show the unsaved poster style. A different poster style (or the same one edited) gives a
     * different spec, so a plan or bitmap cached by spec never goes stale. Null [posterStyle] gives [spec] unchanged.
     */
    fun preview(spec: FlexSpec, posterStyle: FlexPosterStyle?): FlexSpec =
        if (posterStyle == null) spec else spec.copy(style = spec.style.copy(posterStyleId = FlexPosterStyleRuntime.draft(posterStyle)))

    /** The same as [preview] for a style alone. */
    fun preview(style: FlexStyle, posterStyle: FlexPosterStyle?): FlexStyle =
        if (posterStyle == null) style else style.copy(posterStyleId = FlexPosterStyleRuntime.draft(posterStyle))

    /**
     * A number that changes whenever the stored poster style [posterStyleId] (or a draft) changes, 0 for Plain or an unknown id:
     * put it in the key of anything cached by spec (thumbnails), because the spec only holds the id.
     */
    fun stamp(posterStyleId: String?): Long = FlexPosterStyleRuntime.of(posterStyleId)?.stamp ?: 0L
}
