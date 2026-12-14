package com.ashrdev.aznd.ui.common.share

import com.ashrdev.aznd.platform.formatUs
import com.ashrdev.aznd.platform.nowMillis
import com.ashrdev.aznd.ui.theme.BorderKind
import com.ashrdev.aznd.platform.randomHexId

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
    constructor(st: FlexStyle) : this(st.shown().textColor, st.shown().accent, st.shown().panelColor)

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
    is FlexColorRule.Fixed -> formatUs("Fixed #%06X", argb and 0xFFFFFF)
    is FlexColorRule.PickTwo -> formatUs("Pick of 2: #%06X / #%06X", a and 0xFFFFFF, b and 0xFFFFFF)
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
    // The container's own text: the two side labels and their dates (the cards inside it draw their own roles).
    FlexBlockType.COMPARE -> listOf(FlexTextRole.KICKER, FlexTextRole.DATE)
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

    /**
     * True: the tiles keep clear of this element (chrome such as a window bar, a masthead rule or a footer line) instead of
     * being drawn under it. Only the vertical extent counts and only a pixel ([yUnit] [FlexUnit.PIXELS]) element can
     * reserve: a Poster element adds its bottom (or, with [pinBottom], its distance up from the bottom) to the poster's top
     * (bottom) margin; a Tile element adds the same to that tile's top (bottom) padding, so the tile is measured with it
     * and its content starts below it. See [FlexPosterStyle.reservedTop].
     */
    val reserve: Boolean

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
        override val pinBottom: Boolean = false,
        override val reserve: Boolean = false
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
        override val pinBottom: Boolean = false,
        override val reserve: Boolean = false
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
        override val pinBottom: Boolean = false,
        override val reserve: Boolean = false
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
    pinBottom: Boolean = this.pinBottom,
    reserve: Boolean = this.reserve
): FlexElement = when (this) {
    is FlexElement.Image -> copy(anchor = anchor, x = x, y = y, w = w, h = h, rotation = rotation, opacity = opacity, layer = layer, flipH = flipH, xUnit = xUnit, yUnit = yUnit, pinBottom = pinBottom, reserve = reserve)
    is FlexElement.Text -> copy(anchor = anchor, x = x, y = y, w = w, h = h, rotation = rotation, opacity = opacity, layer = layer, flipH = flipH, xUnit = xUnit, yUnit = yUnit, pinBottom = pinBottom, reserve = reserve)
    is FlexElement.Shape -> copy(anchor = anchor, x = x, y = y, w = w, h = h, rotation = rotation, opacity = opacity, layer = layer, flipH = flipH, xUnit = xUnit, yUnit = yUnit, pinBottom = pinBottom, reserve = reserve)
}

/** A new random element id, unique within any poster style. */
fun newFlexElementId(): String = "e" + randomHexId(10)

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
    val theme: FlexStyle? = null,
    /** The shared Decor ([com.ashrdev.aznd.ui.decor.Decor]) drawn on posters of this style, by id; null: none. */
    val decorId: String? = null
) {
    /** True for a built-in poster style (not deletable, resettable). */
    val isShipped: Boolean get() = shippedKey != null

    /** The style of [role] on a card of type [tile] (null: the poster style-wide one): the tile's override, else the role's, else null (Plain text). */
    fun roleStyle(role: FlexTextRole, tile: FlexBlockType? = null): FlexRoleStyle? =
        (if (tile != null) tileRoles[tile]?.get(role) else null) ?: roles[role]

    /**
     * The card pixels the reserving elements ([FlexElement.reserve]) of [anchor] keep clear at the top of their box: the
     * lowest bottom edge of those that are not pinned to the bottom (0 when there are none). [bottomOf] is the same up from
     * the bottom edge for the pinned ones. A Poster anchor adds these to [insetTop] / [insetBottom].
     */
    fun reservedTop(anchor: FlexAnchor): Float = elements
        .filter { it.reserve && it.anchor == anchor && it.yUnit == FlexUnit.PIXELS && !it.pinBottom }
        .maxOfOrNull { it.y + it.h } ?: 0f

    fun reservedBottom(anchor: FlexAnchor): Float = elements
        .filter { it.reserve && it.anchor == anchor && it.yUnit == FlexUnit.PIXELS && it.pinBottom }
        .maxOfOrNull { it.y + it.h } ?: 0f

    /** True when [other] is this poster style apart from its [updatedAt] and [history]. */
    fun sameDesign(other: FlexPosterStyle): Boolean =
        copy(updatedAt = 0L, history = emptyList()) == other.copy(updatedAt = 0L, history = emptyList())
}

/** The built-in poster styles and the blank one. */
object FlexPosterStyles {
    private val tagBlue = FlexColorRule.PickTwo(0xFF8DB4FF.toInt(), 0xFF1D4ED8.toInt())
    private val promptGreen = FlexColorRule.Range(hue = 135f, sat = 0.62f, lightMin = 0.30f, lightMax = 0.62f)

    private val ink = FlexColorRule.Theme(FlexThemeColor.TEXT)
    private val accentRule = FlexColorRule.Theme(FlexThemeColor.ACCENT)

    /**
     * The content's side margin as a share of the card width and the width between the two margins: the margins the built-in
     * looks use (40 px on a 1080 px card), so a rule or a line of text under the title sits exactly on the tiles' edges.
     */
    private const val MARGIN_X = 0.037f
    private const val MARGIN_W = 0.926f

    /**
     * Editorial: a printed page. Paper (#F4EFE6) and ink (#1B1A17, 15.2:1), one oxblood accent (#9E1B1B, 7.0:1); no panels, the
     * tiles are told apart by 2 px warm grey rules (#CFC6B6, decoration only) between them.
     */
    private val editorialTheme = FlexStyle(
        bgMode = FlexBgMode.SOLID, bgA = 0xFFF4EFE6.toInt(), bgB = 0xFFF4EFE6.toInt(), bgGradient = null, bgPatterns = emptyList(),
        textColor = 0xFF1B1A17.toInt(), accent = 0xFF9E1B1B.toInt(),
        panel = FlexPanel.NONE, panelColor = 0xFF1B1A17.toInt(), panelAlpha = 0.05f, panelRadius = 0,
        panelBorderWidth = 2, panelBorderColor = 0xFFCFC6B6.toInt(), panelBorderKind = BorderKind.LINE, panelBorderDash = 0,
        cardRadius = 0, borderWidth = 0, borderColor = 0xFF9E1B1B.toInt()
    )

    /**
     * Swiss grid: a flat off-white sheet (#FAFAF7), black text (18.1:1), one red accent (#D7261E, 4.8:1) and tiles drawn as
     * square boxes with a 3 px black frame.
     */
    private val swissTheme = FlexStyle(
        bgMode = FlexBgMode.SOLID, bgA = 0xFFFAFAF7.toInt(), bgB = 0xFFFAFAF7.toInt(), bgGradient = null, bgPatterns = emptyList(),
        textColor = 0xFF111111.toInt(), accent = 0xFFD7261E.toInt(),
        panel = FlexPanel.OUTLINE, panelColor = 0xFF111111.toInt(), panelAlpha = 0.05f, panelRadius = 0,
        panelBorderWidth = 3, panelBorderColor = 0xFF111111.toInt(), panelBorderKind = BorderKind.OUTLINE, panelBorderDash = 0,
        cardRadius = 0, borderWidth = 0, borderColor = 0xFFD7261E.toInt()
    )

    /**
     * Receipt: thermal paper (#F7F5F0) and dark ink (#222222, 14.6:1, also the accent); no panels, the tiles are told apart by
     * dashed 2 px lines (#9A968C, decoration only) like the tear lines of a till slip. Square corners.
     */
    private val receiptTheme = FlexStyle(
        bgMode = FlexBgMode.SOLID, bgA = 0xFFF7F5F0.toInt(), bgB = 0xFFF7F5F0.toInt(), bgGradient = null, bgPatterns = emptyList(),
        textColor = 0xFF222222.toInt(), accent = 0xFF222222.toInt(),
        panel = FlexPanel.NONE, panelColor = 0xFF222222.toInt(), panelAlpha = 0.05f, panelRadius = 0,
        panelBorderWidth = 2, panelBorderColor = 0xFF9A968C.toInt(), panelBorderKind = BorderKind.LINE, panelBorderDash = 8,
        cardRadius = 0, borderWidth = 0, borderColor = 0xFF222222.toInt()
    )

    /**
     * Scoreboard: a flat black screen (#121212) with filled tiles (#1E1E1E, 8 px corners, a 2 px #2C2C2C frame), near-white text
     * (15.3:1 on a tile) and one amber accent (#FFB81C, 9.6:1 on a tile).
     */
    private val scoreboardTheme = FlexStyle(
        bgMode = FlexBgMode.SOLID, bgA = 0xFF121212.toInt(), bgB = 0xFF121212.toInt(), bgGradient = null, bgPatterns = emptyList(),
        textColor = 0xFFF5F5F5.toInt(), accent = 0xFFFFB81C.toInt(),
        panel = FlexPanel.FILLED, panelColor = 0xFF1E1E1E.toInt(), panelAlpha = 1f, panelRadius = 8,
        panelBorderWidth = 2, panelBorderColor = 0xFF2C2C2C.toInt(), panelBorderKind = BorderKind.OUTLINE, panelBorderDash = 0,
        cardRadius = 0, borderWidth = 0, borderColor = 0xFFFFB81C.toInt()
    )

    /**
     * The Terminal theme: a near-black solid screen, light grey text (13.4:1 on it), a green accent (11:1), and every tile drawn as
     * an outlined box: a 2 px dim green frame (#2E5A3C, 2.4:1 on the screen, so the boxes read as boxes without competing with the
     * text), 6 px corners, no fill. The panel colour stays white (the window bar is a 16% panel-colour shape).
     */
    private val terminalTheme = FlexStyle(
        bgMode = FlexBgMode.SOLID, bgA = 0xFF0C100C.toInt(), bgB = 0xFF0C100C.toInt(), bgGradient = null, bgPatterns = emptyList(),
        textColor = 0xFFD4D9D4.toInt(), accent = 0xFF4ADE80.toInt(),
        panel = FlexPanel.OUTLINE, panelColor = 0xFFFFFFFF.toInt(), panelAlpha = 0.08f, panelRadius = 6,
        panelBorderWidth = 2, panelBorderColor = 0xFF2E5A3C.toInt(), panelBorderKind = BorderKind.OUTLINE, panelBorderDash = 0,
        cardRadius = 0, borderWidth = 0, borderColor = 0xFF4ADE80.toInt()
    )

    /**
     * The HTML theme: a code-editor dark grey screen (#1E1E1E), lighter filled panels (#2D2D30) with a thin grey border, light
     * grey text (9.3:1 on the panels) and a blue accent (5.8:1 on the panels); the card border colour is the editor's orange (unused until a border width is set).
     */
    private val htmlTheme = FlexStyle(
        bgMode = FlexBgMode.SOLID, bgA = 0xFF1E1E1E.toInt(), bgB = 0xFF1E1E1E.toInt(), bgGradient = null, bgPatterns = emptyList(),
        textColor = 0xFFD4D4D4.toInt(), accent = 0xFF61AFEF.toInt(),
        panel = FlexPanel.FILLED, panelColor = 0xFF2D2D30.toInt(), panelAlpha = 1f, panelRadius = 14,
        panelBorderWidth = 2, panelBorderColor = 0xFF3E3E42.toInt(), panelBorderKind = BorderKind.OUTLINE, panelBorderDash = 0,
        cardRadius = 0, borderWidth = 0, borderColor = 0xFFCE9178.toInt()
    )

    /** The id of the built-in poster style with this key. */
    fun shippedId(key: String): String = "builtin_$key"

    /** A new, empty poster style (Plain look: no wrappers, no elements) with a fresh id; it is not stored until [FlexPosterStyleStore.save]. */
    fun blank(): FlexPosterStyle = FlexPosterStyle(
        id = newId(), name = "New style", shippedKey = null, font = null,
        roles = emptyMap(), elements = emptyList(), updatedAt = nowMillis()
    )

    /** A fresh poster style id. */
    fun newId(): String = "style_" + randomHexId(12)

    /** A rule or bar across the content: a filled rectangle [h] px tall, [y] px from the top, over the content's width. */
    private fun bar(id: String, y: Float, h: Float, color: FlexColorRule, pinBottom: Boolean = false, reserve: Boolean = true) = FlexElement.Shape(
        id = id, kind = FlexShapeKind.RECT, fill = color, stroke = null,
        x = MARGIN_X, y = y, w = MARGIN_W, h = h, xUnit = FlexUnit.FRACTION, yUnit = FlexUnit.PIXELS,
        pinBottom = pinBottom, reserve = reserve, layer = FlexLayer.BELOW_TILES
    )

    /** A line of text across the content, [y] px from the top (or the bottom), [h] px tall. */
    private fun line(
        id: String, text: String, y: Float, h: Float, sizePx: Float, align: FlexAlign, font: FlexFont? = null,
        bold: Boolean = false, color: FlexColorRule = ink, pinBottom: Boolean = false, letterSpacing: Float = 0f
    ) = FlexElement.Text(
        id = id, text = text, font = font, sizePx = sizePx, bold = bold, align = align, letterSpacing = letterSpacing, color = color,
        x = MARGIN_X, y = y, w = MARGIN_W, h = h, xUnit = FlexUnit.FRACTION, yUnit = FlexUnit.PIXELS,
        pinBottom = pinBottom, reserve = true, layer = FlexLayer.BELOW_TILES
    )

    /**
     * Editorial: SANS text; the title and the statistics' numbers in DM Serif, the subtitle in Serif; kickers (in the accent), stat
     * labels, dates and the watermark in capitals. A masthead of two ink rules (6 px, then 2 px) at the top keeps the tiles clear.
     */
    private fun editorial(): FlexPosterStyle {
        val upper = FlexRoleStyle(case = FlexCase.UPPER)
        return FlexPosterStyle(
            id = shippedId("editorial"), name = "Editorial", shippedKey = "editorial", font = FlexFont.SANS,
            roles = mapOf(
                FlexTextRole.KICKER to FlexRoleStyle(case = FlexCase.UPPER, textColor = accentRule),
                FlexTextRole.TITLE to FlexRoleStyle(font = FlexFont.DM_SERIF),
                FlexTextRole.SUBTITLE to FlexRoleStyle(font = FlexFont.SERIF),
                FlexTextRole.DATE to upper,
                FlexTextRole.STAT_LABEL to upper,
                FlexTextRole.STAT_VALUE to FlexRoleStyle(font = FlexFont.DM_SERIF),
                FlexTextRole.WATERMARK to upper
            ),
            elements = listOf(
                bar("masthead_thick", y = 32f, h = 6f, color = ink),
                bar("masthead_thin", y = 44f, h = 2f, color = ink)
            ),
            theme = editorialTheme
        )
    }

    /**
     * Swiss grid: SANS text, the title and the numbers in Heavy; kickers, stat labels and dates in capitals. A 32 px accent square
     * at the top left of the content with the date, small, on its right.
     */
    private fun swiss(): FlexPosterStyle {
        val upper = FlexRoleStyle(case = FlexCase.UPPER)
        return FlexPosterStyle(
            id = shippedId("swiss"), name = "Swiss grid", shippedKey = "swiss", font = FlexFont.SANS,
            roles = mapOf(
                FlexTextRole.KICKER to upper,
                FlexTextRole.TITLE to FlexRoleStyle(font = FlexFont.HEAVY),
                FlexTextRole.DATE to upper,
                FlexTextRole.STAT_LABEL to upper,
                FlexTextRole.STAT_VALUE to FlexRoleStyle(font = FlexFont.HEAVY)
            ),
            elements = listOf(
                FlexElement.Shape(
                    id = "square", kind = FlexShapeKind.RECT, fill = accentRule, stroke = null,
                    x = 40f, y = 20f, w = 32f, h = 32f, xUnit = FlexUnit.PIXELS, yUnit = FlexUnit.PIXELS,
                    reserve = true, layer = FlexLayer.BELOW_TILES
                ),
                line("date", "{date}", y = 20f, h = 32f, sizePx = 24f, align = FlexAlign.END, bold = true)
            ),
            theme = swissTheme
        )
    }

    /**
     * Receipt: Space Mono everywhere. Kickers read `*** KICKER ***`, titles, stat labels and list items are capitals, dates read
     * `DATE ...`. A centred RECEIPT with a dashed line under it at the top, THANK YOU FOR LIFTING at the foot.
     */
    private fun receipt(): FlexPosterStyle {
        val inkTag = FlexColorRule.Theme(FlexThemeColor.TEXT)
        return FlexPosterStyle(
            id = shippedId("receipt"), name = "Receipt", shippedKey = "receipt", font = FlexFont.SPACE_MONO,
            roles = mapOf(
                FlexTextRole.KICKER to FlexRoleStyle("*** {text} ***", FlexCase.UPPER, tagColor = inkTag),
                FlexTextRole.TITLE to FlexRoleStyle(case = FlexCase.UPPER),
                FlexTextRole.DATE to FlexRoleStyle("DATE {text}", tagColor = inkTag),
                FlexTextRole.STAT_LABEL to FlexRoleStyle(case = FlexCase.UPPER),
                FlexTextRole.LIST_TITLE to FlexRoleStyle(case = FlexCase.UPPER)
            ),
            elements = listOf(
                line("receipt", "RECEIPT", y = 16f, h = 32f, sizePx = 28f, align = FlexAlign.CENTER, bold = true),
                // A dashed look made of dashes: the shape line is solid, and this one stays a dashed line on every card width.
                line(
                    "tear_top", "- - - - - - - - - - - - - - - - - - - - - - - - - - - - - - -", y = 44f, h = 20f, sizePx = 20f,
                    align = FlexAlign.CENTER, color = FlexColorRule.Fixed(0xFF6B675E.toInt())
                ),
                line("thanks", "THANK YOU FOR LIFTING", y = 12f, h = 28f, sizePx = 22f, align = FlexAlign.CENTER, pinBottom = true)
            ),
            theme = receiptTheme
        )
    }

    /**
     * Scoreboard: Condensed text; the title in Anton capitals, the numbers in Anton; kickers (accent), stat labels and list titles in
     * capitals. An 8 px accent band across the very top edge.
     */
    private fun scoreboard(): FlexPosterStyle {
        val upper = FlexRoleStyle(case = FlexCase.UPPER)
        return FlexPosterStyle(
            id = shippedId("scoreboard"), name = "Scoreboard", shippedKey = "scoreboard", font = FlexFont.CONDENSED,
            roles = mapOf(
                FlexTextRole.KICKER to FlexRoleStyle(case = FlexCase.UPPER, textColor = accentRule),
                FlexTextRole.TITLE to FlexRoleStyle(case = FlexCase.UPPER, font = FlexFont.ANTON),
                FlexTextRole.STAT_LABEL to upper,
                FlexTextRole.STAT_VALUE to FlexRoleStyle(font = FlexFont.ANTON),
                FlexTextRole.LIST_TITLE to upper
            ),
            elements = listOf(
                FlexElement.Shape(
                    id = "band", kind = FlexShapeKind.RECT, fill = accentRule, stroke = null,
                    x = 0f, y = 0f, w = 1f, h = 8f, xUnit = FlexUnit.FRACTION, yUnit = FlexUnit.PIXELS,
                    reserve = true, layer = FlexLayer.BELOW_TILES
                )
            ),
            theme = scoreboardTheme
        )
    }

    private fun html(): FlexPosterStyle {
        // A tag part: [size] is the tags' share of the text's size, [corners] puts the opening tag over the text (left) and the closing one under it (right).
        fun tag(template: String, case: FlexCase = FlexCase.AS_IS, size: Float = 0.5f, corners: Boolean = false) = FlexRoleStyle(
            template, case, tagColor = tagBlue, tagSize = size,
            tagPlacement = if (corners) FlexTagPlacement.CORNERS else FlexTagPlacement.INLINE
        )
        return FlexPosterStyle(
            id = shippedId("html"), name = "HTML", shippedKey = "html", font = FlexFont.SPACE_MONO,
            roles = mapOf(
                FlexTextRole.KICKER to tag("<!-- {text} -->", FlexCase.LOWER),
                FlexTextRole.TITLE to tag("<title>{text}</title>", size = 0.3f),
                FlexTextRole.SUBTITLE to tag("<h2>{text}</h2>", size = 0.5f),
                FlexTextRole.DATE to tag("<time>{text}</time>"),
                FlexTextRole.STAT_LABEL to FlexRoleStyle(case = FlexCase.LOWER),
                FlexTextRole.STAT_VALUE to FlexRoleStyle(textColor = FlexColorRule.Theme(FlexThemeColor.ACCENT)),
                FlexTextRole.LIST_TITLE to tag("<li>{text}", size = 0.5f),
                FlexTextRole.LIST_DETAIL to FlexRoleStyle(),
                FlexTextRole.BODY to tag("<p>{text}</p>", size = 0.4f, corners = true),
                FlexTextRole.CHART_LABEL to FlexRoleStyle(case = FlexCase.LOWER),
                FlexTextRole.CALENDAR_LABEL to FlexRoleStyle(case = FlexCase.LOWER),
                FlexTextRole.WATERMARK to tag("<{text}>", size = 1f)
            ),
            elements = listOf(
                // <!DOCTYPE html> on the first line, </html> on the last (right-aligned; the watermark sits at the bottom left); both keep the tiles clear.
                line("doctype", "<!DOCTYPE html>", y = 16f, h = 32f, sizePx = 22f, align = FlexAlign.START, color = tagBlue),
                line("html_end", "</html>", y = 12f, h = 32f, sizePx = 22f, align = FlexAlign.END, color = tagBlue, pinBottom = true)
            ),
            theme = htmlTheme
        )
    }

    /**
     * Christmas: a deep green sheet (#0F2A1D), cream text (#F6F1E7, 13:1) and a gold accent (#F2C14E, 9.5:1), tiles as filled
     * evergreen panels (#17402C) with a thin gold frame. Serif title and numbers, kickers and dates in capitals. The decorations
     * (string lights, snow on the tiles, flakes, a tree and a star) are the shared Christmas Decor, so editing that decor changes this.
     */
    private fun christmas(): FlexPosterStyle {
        val upper = FlexRoleStyle(case = FlexCase.UPPER)
        val theme = FlexStyle(
            bgMode = FlexBgMode.SOLID, bgA = 0xFF0F2A1D.toInt(), bgB = 0xFF0F2A1D.toInt(), bgGradient = null, bgPatterns = emptyList(),
            textColor = 0xFFF6F1E7.toInt(), accent = 0xFFF2C14E.toInt(),
            panel = FlexPanel.FILLED, panelColor = 0xFF17402C.toInt(), panelAlpha = 1f, panelRadius = 30,
            panelBorderWidth = 2, panelBorderColor = 0xFFB8892B.toInt(), panelBorderKind = BorderKind.OUTLINE, panelBorderDash = 0,
            cardRadius = 0, borderWidth = 0, borderColor = 0xFFF2C14E.toInt()
        )
        return FlexPosterStyle(
            id = shippedId("christmas"), name = "Christmas", shippedKey = "christmas", font = FlexFont.SANS,
            roles = mapOf(
                FlexTextRole.KICKER to FlexRoleStyle(case = FlexCase.UPPER, textColor = accentRule),
                FlexTextRole.TITLE to FlexRoleStyle(font = FlexFont.DM_SERIF),
                FlexTextRole.DATE to upper,
                FlexTextRole.STAT_LABEL to upper,
                FlexTextRole.STAT_VALUE to FlexRoleStyle(font = FlexFont.DM_SERIF, textColor = accentRule)
            ),
            elements = emptyList(), insetTop = 56, insetBottom = 110,
            theme = theme, decorId = com.ashrdev.aznd.ui.decor.DecorBuiltIns.CHRISTMAS_ID
        )
    }

    private fun terminal(): FlexPosterStyle {
        fun prompt(template: String, case: FlexCase = FlexCase.AS_IS) = FlexRoleStyle(template, case, tagColor = promptGreen)
        val red = 0xFFFF5F57.toInt()
        val yellow = 0xFFFEBC2E.toInt()
        val green = 0xFF28C840.toInt()
        // The bar is 40 px tall at y 16 (its middle is y 36), so a 20 px light at y 26 sits exactly on the middle.
        fun light(id: String, x: Float, color: Int) = FlexElement.Shape(
            id = id, kind = FlexShapeKind.CIRCLE, fill = FlexColorRule.Fixed(color), stroke = null,
            x = x, y = 26f, w = 20f, h = 20f, xUnit = FlexUnit.PIXELS, yUnit = FlexUnit.PIXELS, layer = FlexLayer.ABOVE_TILES
        )
        return FlexPosterStyle(
            id = shippedId("terminal"), name = "Terminal", shippedKey = "terminal", font = FlexFont.SPACE_MONO,
            roles = mapOf(
                FlexTextRole.KICKER to prompt("# {text}", FlexCase.LOWER),
                FlexTextRole.TITLE to prompt("$ {text}"),
                FlexTextRole.SUBTITLE to prompt("> {text}"),
                FlexTextRole.DATE to prompt("[{text}]"),
                FlexTextRole.STAT_LABEL to FlexRoleStyle(case = FlexCase.LOWER),
                FlexTextRole.STAT_VALUE to FlexRoleStyle(),
                FlexTextRole.LIST_TITLE to prompt("> {text}"),
                FlexTextRole.LIST_DETAIL to FlexRoleStyle(),
                FlexTextRole.BODY to prompt("\" {text}"),
                FlexTextRole.CHART_LABEL to prompt("# {text}", FlexCase.LOWER),
                FlexTextRole.CALENDAR_LABEL to prompt("$ cal {text}", FlexCase.LOWER),
                FlexTextRole.WATERMARK to prompt("{text}@flex:~$ ▌")
            ),
            elements = listOf(
                // The window bar keeps the tiles clear: they start under it. The lights and the title sit on it.
                FlexElement.Shape(
                    id = "bar", kind = FlexShapeKind.ROUND_RECT, fill = FlexColorRule.Theme(FlexThemeColor.PANEL, 0.16f), stroke = null,
                    corner = 12f, x = MARGIN_X, y = 16f, w = MARGIN_W, h = 40f, xUnit = FlexUnit.FRACTION, yUnit = FlexUnit.PIXELS,
                    reserve = true, layer = FlexLayer.ABOVE_TILES
                ),
                light("light_red", 60f, red),
                light("light_yellow", 92f, yellow),
                light("light_green", 124f, green),
                FlexElement.Text(
                    id = "bar_title", text = "aznd — bash", sizePx = 22f,
                    color = FlexColorRule.Theme(FlexThemeColor.TEXT, 0.65f), align = FlexAlign.CENTER,
                    x = MARGIN_X, y = 16f, w = MARGIN_W, h = 40f, xUnit = FlexUnit.FRACTION, yUnit = FlexUnit.PIXELS,
                    layer = FlexLayer.ABOVE_TILES
                )
            ),
            theme = terminalTheme
        )
    }

    /** The built-in poster styles, in the order they are listed. */
    val shipped: List<FlexPosterStyle> by lazy { listOf(editorial(), swiss(), receipt(), scoreboard(), terminal(), html(), christmas()) }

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
