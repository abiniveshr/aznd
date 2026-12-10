package com.ashrdev.aznd.ui.common.share

import android.content.Context
import android.content.res.AssetManager
import android.graphics.Typeface
import android.os.Build
import com.ashrdev.aznd.ui.theme.FillBase
import com.ashrdev.aznd.ui.theme.FillStyle
import com.ashrdev.aznd.ui.theme.GradientKind
import com.ashrdev.aznd.ui.theme.GradientSpec
import com.ashrdev.aznd.ui.theme.PatternSpec
import com.ashrdev.aznd.ui.theme.BorderKind
import com.ashrdev.aznd.ui.theme.ContrastShade
import com.ashrdev.aznd.ui.theme.TaperLine
import com.ashrdev.aznd.ui.common.tiling.TileKind
import com.ashrdev.aznd.ui.common.tiling.TileNode
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/*
 * Flex: the card / poster maker used by every "share" button in the app.
 *
 *  - FlexModel.kt      what a card is made of: [FlexStyle] (look), [FlexBlock]s (content), [FlexContent] (data)
 *  - FlexBuiltIns.kt   the share sources and the built-in presets
 *  - FlexPresets.kt    the route that opens Flex, and loaders that turn app data into [FlexContent]
 *  - FlexTileRules.kt  Flex's ruleset for the common tiling engine (ui/common/tiling: the tile layout, a tree of
 *                      splits like a tiling window manager, its editing, solving and auto align)
 *  - FlexPainter.kt    draws a card with android.graphics, so the same code makes the preview and the PNG
 *  - FlexExport.kt     PNG file, share sheet, save to gallery
 *  - FlexStore.kt      a card ([FlexSpec]) as JSON, to store it
 *  - FlexCardPresets.kt     the presets kept on the phone (FlexShipped.kt brings the built-in ones up to date)
 *  - FlexPosterStyle.kt     poster styles: text wrappers, fonts and decorations on top of a card's colours (FlexPosterStyleStore.kt, FlexPosterStylePaint.kt)
 *  - FlexScreen.kt     the editor
 */

/**
 * Every card is laid out (in card pixels) and exported with its shorter side this long: 1080 wide for the upright
 * and square sizes, 1080 tall for 16:9 (so 1920 × 1080). A Free size card is 1080 wide; one that comes out shorter
 * than that is exported scaled up so its height is 1080.
 */
const val FLEX_CARD_SHORT = 1080

/**
 * How big blocks' content is drawn as standard, on top of each block's own size: below 1 so more blocks fit on a
 * card before any has to shrink.
 */
const val FLEX_MODULE_SCALE = 0.8f

/** The range of the Module size slider ([FlexStyle.moduleScale]). */
const val FLEX_MODULE_MIN = 0.6f
const val FLEX_MODULE_MAX = 1.5f

/** The Module size a card starts with: while the slider is still here, best fit may choose a size of its own. */
const val FLEX_MODULE_DEFAULT = 1f

/**
 * Card sizes, in card pixels. How much a size holds is its content budget (see [FlexPainter.load]): every module
 * costs the room it needs at its least, and a module that would take the card past its budget is not added (the
 * editor says the card cannot fit any more content). [FREE] has no fixed height: the card grows or shrinks to fit
 * whatever is on it, up to a tallest card (its [height] is 0, the real height comes from the layout plan).
 */
enum class FlexAspect(val label: String, val width: Int, val height: Int) {
    SQUARE("Square 1:1", FLEX_CARD_SHORT, 1080),
    PORTRAIT("Post 4:5", FLEX_CARD_SHORT, 1350),
    STORY("Story 9:16", FLEX_CARD_SHORT, 1920),
    WIDE("Wide 16:9", 1920, FLEX_CARD_SHORT),
    FREE("Free size (fits content)", FLEX_CARD_SHORT, 0)
}

/** [FlexBlock.photoRatio] of a photo the person crops by hand (see [FlexCrop]); 0 is "fill its tile", -1 "original shape". */
const val FLEX_PHOTO_FREE = -2f

/** The photo shapes offered in a photo block's crop menu (those inside the card's [photoLimit]). */
enum class FlexPhotoRatio(val label: String, val ratio: Float) {
    AUTO("Fill its tile", 0f),
    ORIGINAL("Original shape", -1f),
    R1_1("1:1", 1f),
    R4_3("4:3", 4f / 3f),
    R3_4("3:4", 3f / 4f),
    R3_2("3:2", 3f / 2f),
    R2_3("2:3", 2f / 3f),
    R5_4("5:4", 5f / 4f),
    R4_5("4:5", 4f / 5f),
    R16_9("16:9", 16f / 9f),
    R9_16("9:16", 9f / 16f),
    R21_9("21:9", 21f / 9f),
    FREE("Free crop", FLEX_PHOTO_FREE);

    fun allowedOn(limit: FlexPhotoLimit): Boolean {
        // Free crop is always on offer: its shape is the person's, clamped into the limit when the card is laid out.
        if (this == AUTO || this == ORIGINAL || this == FREE) return true
        return ratio >= limit.range.start - 0.005f && ratio <= limit.range.endInclusive + 0.005f
    }
}

/** Under the footer line of the watermark, in card pixels. */
const val FLEX_FOOTER = 56f

/** The poster's spacing grid, in card pixels: every margin, gap and padding is a multiple of this. */
const val FLEX_GRID = 4f

/** [v] snapped to the poster's 4 px grid (see [FLEX_GRID]). */
fun grid4(v: Float): Float = (v / FLEX_GRID).roundToInt() * FLEX_GRID

/**
 * The one spacing value a poster starts from: the edge margin, the gap between tiles and the panels' inner padding are all this
 * (the corner radius is not counted in it). 36 keeps about the density of the old 72 / 28 / 30 margins: the smaller edge gives the
 * room back that the wider gaps and panel padding take, over a typical stack of tiles.
 */
const val FLEX_PADDING_DEFAULT = 36

/**
 * How big a photo may be: at most half of the card. Of the two halves (top or bottom; left or right) the one
 * whose shape is closer to a square is used (the top half when they tie), so a portrait card allows a wide
 * photo across half its height and a wide card one in half its width. [range] is the shapes (width / height)
 * that suit that half, from three quarters to four thirds of its own shape.
 */
class FlexPhotoLimit(val maxWidth: Float, val maxHeight: Float, val range: ClosedFloatingPointRange<Float>)

fun FlexStyle.photoLimit(): FlexPhotoLimit {
    val pad = padding.toFloat()
    val padV = paddingV.toFloat()
    val footer = if (watermark && watermarkText.isNotBlank()) FLEX_FOOTER else 0f
    val w = (aspect.width - 2 * pad).coerceAtLeast(100f)
    // Free size has no height of its own: judge it as a 4:5 post.
    val cardH = if (aspect.height > 0) aspect.height else FlexAspect.PORTRAIT.height
    val h = (cardH - 2 * padV - footer - flexPosterStyleInsets(posterStyleId)).coerceAtLeast(100f)
    val top = w / (h / 2f)
    val side = (w / 2f) / h
    val useTop = abs(ln(top)) <= abs(ln(side)) + 0.0001f
    val maxW = if (useTop) w else w / 2f
    val maxH = if (useTop) h / 2f else h
    val shape = maxW / maxH
    return FlexPhotoLimit(maxW, maxH, max(0.5f, shape * 0.75f)..min(2.4f, shape * 4f / 3f))
}

/**
 * What a "Fill its tile" photo may take: the whole content area of the card, in any shape from 1:2 to 18:5. A photo
 * is cropped to its tile, so it can use room no other block can, where a fixed or free shape keeps [photoLimit].
 */
fun FlexStyle.photoFillLimit(): FlexPhotoLimit {
    val footer = if (watermark && watermarkText.isNotBlank()) FLEX_FOOTER else 0f
    val w = (aspect.width - 2 * padding.toFloat()).coerceAtLeast(100f)
    val cardH = if (aspect.height > 0) aspect.height else FlexAspect.PORTRAIT.height
    val h = (cardH - 2 * paddingV.toFloat() - footer - flexPosterStyleInsets(posterStyleId)).coerceAtLeast(100f)
    return FlexPhotoLimit(w, h, 0.5f..3.6f)
}

/**
 * Text styles. The first six use the fonts Android ships with. The rest are open-source families (all SIL
 * Open Font License) bundled as files in assets/fonts/; if a file is missing the card falls back to Sans.
 * [boldAsset] is a separate bold file; [variable] means one variable font whose weight is set on load.
 */
enum class FlexFont(
    val label: String,
    val asset: String? = null,
    val boldAsset: String? = null,
    val variable: Boolean = false
) {
    SANS("Sans"),
    CONDENSED("Condensed"),
    SERIF("Serif"),
    MONO("Mono"),
    HEAVY("Heavy"),
    LIGHT("Light"),
    BEBAS("Bebas Neue", asset = "fonts/BebasNeue-Regular.ttf"),
    ANTON("Anton", asset = "fonts/Anton-Regular.ttf"),
    ARCHIVO_BLACK("Archivo Black", asset = "fonts/ArchivoBlack-Regular.ttf"),
    SPACE_MONO("Space Mono", asset = "fonts/SpaceMono-Regular.ttf", boldAsset = "fonts/SpaceMono-Bold.ttf"),
    PLAYFAIR("Playfair Display", asset = "fonts/PlayfairDisplay-Variable.ttf", variable = true),
    DM_SERIF("DM Serif Display", asset = "fonts/DMSerifDisplay-Regular.ttf");

    fun face(bold: Boolean): Typeface = when (this) {
        SANS -> Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
        CONDENSED -> Typeface.create("sans-serif-condensed", if (bold) Typeface.BOLD else Typeface.NORMAL)
        SERIF -> Typeface.create("serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
        MONO -> Typeface.create("monospace", if (bold) Typeface.BOLD else Typeface.NORMAL)
        HEAVY -> Typeface.create(if (bold) "sans-serif-black" else "sans-serif-medium", Typeface.NORMAL)
        LIGHT -> Typeface.create(if (bold) "sans-serif-medium" else "sans-serif-light", Typeface.NORMAL)
        else -> FlexFonts.load(this, bold) ?: SANS.face(bold)
    }
}

/** Loads and caches the bundled fonts. [attach] is called once with any context before a card is drawn. */
/** The least and the most a kind of text may be drawn at, as a share of its design size. */
const val FLEX_TEXT_MIN = 0.6f
const val FLEX_TEXT_MAX = 1.5f

/**
 * The kinds of text the person sizes (Look > Text), each one or more of the poster's text roles ([FlexTextRole]): [Title] the poster's
 * heading and subtitle, [Numbers] the big figures, [Body] running text and list entries, [Labels] the small captions that name things
 * (kickers, stat and chart labels), [Captions] the finest print (dates and list details).
 */
enum class FlexTextType(val label: String, val roles: List<FlexTextRole>) {
    TITLE("Title", listOf(FlexTextRole.TITLE, FlexTextRole.SUBTITLE)),
    NUMBERS("Numbers", listOf(FlexTextRole.STAT_VALUE)),
    BODY("Body", listOf(FlexTextRole.BODY, FlexTextRole.LIST_TITLE)),
    LABELS("Labels", listOf(FlexTextRole.KICKER, FlexTextRole.STAT_LABEL, FlexTextRole.CHART_LABEL, FlexTextRole.CALENDAR_LABEL)),
    CAPTIONS("Captions", listOf(FlexTextRole.DATE, FlexTextRole.LIST_DETAIL));

    companion object {
        /** The kind a text role belongs to; text without a role is body text. */
        fun of(role: FlexTextRole?): FlexTextType = entries.firstOrNull { role in it.roles } ?: BODY
    }
}

/** How big each kind of text is drawn, as a share of its design size (1 = the design, a missing value in a stored poster). */
data class FlexTextScales(
    val title: Float = 1f,
    val numbers: Float = 1f,
    val body: Float = 1f,
    val labels: Float = 1f,
    val captions: Float = 1f
) {
    val isDefault: Boolean get() = this == FlexTextScales()

    fun of(type: FlexTextType): Float = when (type) {
        FlexTextType.TITLE -> title
        FlexTextType.NUMBERS -> numbers
        FlexTextType.BODY -> body
        FlexTextType.LABELS -> labels
        FlexTextType.CAPTIONS -> captions
    }

    fun of(role: FlexTextRole?): Float = of(FlexTextType.of(role))

    fun sized(type: FlexTextType, v: Float): FlexTextScales = when (type) {
        FlexTextType.TITLE -> copy(title = v)
        FlexTextType.NUMBERS -> copy(numbers = v)
        FlexTextType.BODY -> copy(body = v)
        FlexTextType.LABELS -> copy(labels = v)
        FlexTextType.CAPTIONS -> copy(captions = v)
    }

    /** Every kind times [f] (each kept within its range): "All text" moves the kinds together and keeps their ratios. */
    fun times(f: Float): FlexTextScales = FlexTextType.entries.fold(this) { t, k -> t.sized(k, (t.of(k) * f).coerceIn(FLEX_TEXT_MIN, FLEX_TEXT_MAX)) }

    /** The mean of the five: what the "All text" slider shows. */
    val mean: Float get() = FlexTextType.entries.sumOf { of(it).toDouble() }.toFloat() / FlexTextType.entries.size
}

object FlexFonts {
    @Volatile
    private var assets: AssetManager? = null
    private val cache = ConcurrentHashMap<String, Typeface>()
    private val system = ConcurrentHashMap<Int, Typeface>()

    /** The application context of the last [attach]: lets the content loader reach the app's data without a screen handing it over. */
    @Volatile
    internal var appContext: Context? = null
        private set

    fun attach(context: Context) {
        appContext = context.applicationContext
        if (assets == null) assets = context.applicationContext.assets
    }

    /** [FlexFont.face] with the system faces kept too, so a draw does not build them again. */
    internal fun face(font: FlexFont, bold: Boolean): Typeface {
        if (font.asset == null) return system.getOrPut(font.ordinal * 2 + (if (bold) 1 else 0)) { font.face(bold) }
        return load(font, bold) ?: face(FlexFont.SANS, bold)
    }

    internal fun load(font: FlexFont, bold: Boolean): Typeface? {
        val am = assets ?: return null
        val path = (if (bold) font.boldAsset else null) ?: font.asset ?: return null
        val key = "$path|$bold"
        cache[key]?.let { return it }
        val face = runCatching {
            if (font.variable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Typeface.Builder(am, path)
                    .setFontVariationSettings(if (bold) "'wght' 700" else "'wght' 400")
                    .build()
            } else {
                Typeface.createFromAsset(am, path)
            }
        }.getOrNull() ?: return null
        cache[key] = face
        return face
    }
}

enum class FlexBgMode(val label: String) { SOLID("Solid"), GRADIENT("Gradient"), PHOTO("Photo") }
enum class FlexAlign(val label: String) { START("Left"), CENTER("Centre"), END("Right") }
enum class FlexVAlign(val label: String) { TOP("Top"), CENTER("Middle"), BOTTOM("Bottom") }
/**
 * How a card's entries (exercises, sets, plan rows, stat rows, streaks) share its tile. PACKED: one after another at the
 * natural gap. EVEN: the same gap between all entries, spread over the tile's height; columns inside an entry (set number,
 * load × reps, RPE) line up across entries at equal gaps.
 */
/**
 * Where a card sits on the poster's height when it is not stretched to fill: AUTO follows the layout (today's behaviour);
 * TOP / MIDDLE / BOTTOM keep the card at its natural height and stick it (with the cards next to it that share the anchor)
 * to the top edge, the middle or the bottom edge of the content area, leaving the room between groups empty.
 */
enum class FlexPin(val label: String) { AUTO("Auto"), TOP("Top"), MIDDLE("Middle"), BOTTOM("Bottom") }

/** The PHOTO variant that makes the photo the poster's backdrop (full bleed, under every other card). */
const val FLEX_PHOTO_BACKGROUND_VARIANT = 3

/** How the two sides of a before / after card sit: AUTO lets the layout engine pick per poster. */
enum class FlexPairLink(val label: String) { AUTO("Auto"), SIDE_BY_SIDE("Side by side"), STACKED("Stacked") }

/** The time grouping each side of a before / after card shows its data in. */
enum class FlexPer(val label: String) { SESSION("Session"), WEEK("Week"), MONTH("Month") }

/** What each side of a before / after card is broken down by. */
enum class FlexPerItem(val label: String) { TOTAL("Total"), EXERCISE("Exercise"), MUSCLE("Muscle group") }

/**
 * A before / after housing: the card shows its own content twice inside one tile, the "before" side for the earlier window
 * and the "after" side for the main window of the card's [FlexBlock.time] (its `compare` gives the gap between them and
 * whether they move together), with the change between them. [link] says how the sides sit; [per] and [item] how each side
 * groups its data. Data: [FlexContent.forBlock] (after) and [FlexContent.beforeFor] (before).
 */
data class FlexPair(
    val link: FlexPairLink = FlexPairLink.AUTO,
    val per: FlexPer = FlexPer.SESSION,
    val item: FlexPerItem = FlexPerItem.TOTAL,
    /** The two sides' labels ("Before" / "After", "Then" / "Now", "2025" / "2026" …). With [autoLabels] on they are worked out from the container's time instead (see [flexAutoLabels]); these then hold the last custom ones. */
    val beforeLabel: String = "Before",
    val afterLabel: String = "After",
    /** The labels follow the container's time ("Last month" / "This month", "Then" / "Now", "1 year ago" / "Now"). Picking a pair of labels or typing your own turns it off. */
    val autoLabels: Boolean = true,
    /** Show the change chip under each inside card that has a number to compare. The one switch for it: the container's own `flag` is not read. */
    val showChange: Boolean = true,
    /** Graphs inside draw all the windows on one chart across the full width instead of one chart per side. */
    val overlayGraphs: Boolean = true,
    /**
     * How many points in time the container shows, [FLEX_POINTS_MIN]..[FLEX_POINTS_MAX]: 2 is Before / after, more is a timeline. The points are evenly spaced
     * by the container's gap: point 0 is the main window (AFTER, now), point k the window k gaps earlier. They are drawn oldest first.
     */
    val points: Int = FLEX_POINTS_MIN
)

/** The fewest and most points in time a Before / after container shows (see [FlexPair.points]). */
const val FLEX_POINTS_MIN = 2
const val FLEX_POINTS_MAX = 4

enum class FlexSpacing(val label: String) { PACKED("Packed"), EVEN("Even") }

enum class FlexPanel(val label: String) { NONE("None"), FILLED("Filled"), OUTLINE("Outline"), GLASS("Glass") }

enum class FlexLayoutMode(val label: String, val note: String) {
    SPLIT("Tiles", "Drop a block between rows for a row of its own, or on a side of a tile to share its space. Titles, statistics and text keep their sizes and a full card steps them all down together; spare room goes to a photo. Drag a tile's bar to size a tile yourself."),
    FREE("Free", "Place and size every block anywhere, like a slide. Blocks can overlap; later ones sit on top.")
}

/** A colour set. Applying one replaces the background, text, accent and panel colours of a card. */
data class FlexPalette(
    val id: String,
    val label: String,
    val bgA: Int,
    val bgB: Int,
    val text: Int,
    val accent: Int,
    val panel: Int
)

/**
 * The colour sets. The dark ones are near-solid, low-chroma backgrounds (the two gradient ends only a few percent apart) with
 * one calm accent; Paper and Mono light are the light pair. Every gradient end keeps the text and the accent at 4.5 : 1 or more
 * (the WCAG limit for small text), and so does the panel a preset lays over it (the text colour at 5 %), so a small label stays
 * readable on either end of the background and on a panel.
 */
object FlexPalettes {
    val Midnight = FlexPalette("midnight", "Midnight", 0xFF12151C.toInt(), 0xFF171B24.toInt(), 0xFFF2F4F8.toInt(), 0xFF8FA8D8.toInt(), 0xFFFFFFFF.toInt())
    val Ember = FlexPalette("ember", "Ember", 0xFF1A1311.toInt(), 0xFF201614.toInt(), 0xFFF6EDE8.toInt(), 0xFFD98E6A.toInt(), 0xFFFFFFFF.toInt())
    val Forest = FlexPalette("forest", "Forest", 0xFF101712.toInt(), 0xFF151E18.toInt(), 0xFFEDF3EE.toInt(), 0xFF8DBF9B.toInt(), 0xFFFFFFFF.toInt())
    val Violet = FlexPalette("violet", "Violet", 0xFF16131C.toInt(), 0xFF1C1823.toInt(), 0xFFF1EDF6.toInt(), 0xFFB9A0D6.toInt(), 0xFFFFFFFF.toInt())
    val Ocean = FlexPalette("ocean", "Ocean", 0xFF0F171C.toInt(), 0xFF141E25.toInt(), 0xFFEAF2F5.toInt(), 0xFF7FB3C4.toInt(), 0xFFFFFFFF.toInt())
    val Sunset = FlexPalette("sunset", "Sunset", 0xFF1D1514.toInt(), 0xFF241918.toInt(), 0xFFF7EEE6.toInt(), 0xFFE0A458.toInt(), 0xFFFFFFFF.toInt())
    val Paper = FlexPalette("paper", "Paper", 0xFFF7F3EA.toInt(), 0xFFEFE9DB.toInt(), 0xFF1F1B16.toInt(), 0xFFA53808.toInt(), 0xFF000000.toInt())
    val MonoDark = FlexPalette("mono_dark", "Mono dark", 0xFF0A0A0A.toInt(), 0xFF141414.toInt(), 0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt())
    val MonoLight = FlexPalette("mono_light", "Mono light", 0xFFFFFFFF.toInt(), 0xFFF2F2F2.toInt(), 0xFF000000.toInt(), 0xFF000000.toInt(), 0xFF000000.toInt())

    val all = listOf(Midnight, Ember, Forest, Violet, Ocean, Sunset, Paper, MonoDark, MonoLight)
}

/** Everything about how a card looks, nothing about what it says. All sizes are in card pixels (see [FLEX_CARD_SHORT]). */
data class FlexStyle(
    val aspect: FlexAspect = FlexAspect.PORTRAIT,
    val bgMode: FlexBgMode = FlexBgMode.GRADIENT,
    val bgA: Int = FlexPalettes.Midnight.bgA,
    val bgB: Int = FlexPalettes.Midnight.bgB,
    val gradientAngle: Int = 135,
    /** An advanced gradient (any number of colours, linear / radial / sweep). Null = the two-colour one from [bgA], [bgB] and [gradientAngle]. */
    val bgGradient: GradientSpec? = null,
    /** Patterns (noise, brushed ...) over a solid or gradient background, first = lowest. */
    val bgPatterns: List<PatternSpec> = emptyList(),
    /** A photo the person picked. For [FlexBgMode.PHOTO] it wins over the share's own photo (e.g. the workout photo). */
    val photoUri: String? = null,
    val photoBlur: Float = 0.5f,
    val photoDim: Float = 0.5f,
    /** The background photo turned this many quarter turns clockwise (0..3), before [photoStraighten]. */
    val photoTurns: Int = 0,
    /** The background photo tilted this many degrees clockwise (-45..45) and zoomed just enough that no corner shows. */
    val photoStraighten: Float = 0f,
    /** The background photo mirrored left to right. */
    val photoFlipH: Boolean = false,
    /** The background photo's light, colour and effects (see [FlexPhotoAdjust]); neutral = as it is. */
    val backgroundAdjust: FlexPhotoAdjust = FlexPhotoAdjust(),
    val textColor: Int = FlexPalettes.Midnight.text,
    val accent: Int = FlexPalettes.Midnight.accent,
    val font: FlexFont = FlexFont.SANS,
    /** How big each kind of text is drawn, the person's (see [FlexTextScales]); every kind at 1 is the design. */
    val text: FlexTextScales = FlexTextScales(),
    /** The master spacing: the side margins, and (while [marginsLinked]) the top and bottom margins, the gap between tiles and [panelPadding] too. */
    val padding: Int = FLEX_PADDING_DEFAULT,
    val paddingV: Int = FLEX_PADDING_DEFAULT,
    val spacing: Int = FLEX_PADDING_DEFAULT,
    /** The padding inside every panel (0 is drawn when there are no panels). */
    val panelPadding: Int = FLEX_PADDING_DEFAULT,
    /** True: [paddingV], [spacing] and [panelPadding] follow [padding] (the Spacing tool shows one Padding slider); false: each is set on its own. */
    val marginsLinked: Boolean = true,
    val panel: FlexPanel = FlexPanel.FILLED,
    val panelColor: Int = FlexPalettes.Midnight.panel,
    val panelAlpha: Float = 0.12f,
    val panelRadius: Int = 36,
    /** Gradient / pattern for Filled panels; [panelColor] is the solid colour under it. Plain = just [panelColor]. */
    val panelFill: FillStyle = FillStyle.Plain,
    /** Border around every panel in card pixels; 0 keeps each panel type's own look (none, 3 px outline, 2 px glass edge). */
    val panelBorderWidth: Int = 0,
    val panelBorderColor: Int = FlexPalettes.Midnight.accent,
    val panelBorderKind: BorderKind = BorderKind.OUTLINE,
    /** Panel outlines and separator lines drawn dashed with dashes (and gaps) this long in card pixels; 0 is a solid line. */
    val panelBorderDash: Int = 0,
    val cardRadius: Int = 0,
    val borderWidth: Int = 0,
    val borderColor: Int = FlexPalettes.Midnight.accent,
    val borderKind: BorderKind = BorderKind.OUTLINE,
    val lineTaper: TaperLine = TaperLine(),
    val watermark: Boolean = true,
    val watermarkText: String = "aznd",
    /** Where the watermark sits along the bottom of the card. */
    val watermarkAlign: FlexAlign = FlexAlign.START,
    /** Module size, the person's: every block's content is drawn at this on top of [FLEX_MODULE_SCALE] and its own size. */
    val moduleScale: Float = FLEX_MODULE_DEFAULT,
    /**
     * The person moved the Module size slider. Sizes follow roles, so best fit never changes [moduleScale]; this only
     * says whether the slider is at the default (false) or was moved, and the Auto button next to the slider clears it.
     */
    val moduleScaleSet: Boolean = false,
    val layoutMode: FlexLayoutMode = FlexLayoutMode.SPLIT,
    /** The poster style (see FlexPosterStyle.kt) that styles the text and adds decorations; null is Plain (none). An id nobody knows is Plain too. */
    val posterStyleId: String? = null,
    /**
     * The look's base colour, as the app's themes have one: null shows the colours as they are (the design). Set, every
     * colour of the look (background, gradients and pattern tints, text, accent, panels, borders) is shown recoloured
     * from [baseRef] to this base in the [baseShade] way (ColorEngine.recolor / shadeOf), greys tinted when [baseTintGreys].
     * The stored colours stay the design; see [shown].
     */
    val baseColor: Int? = null,
    /** The colour of the design the base replaces (set when a base is first picked: the accent at that moment). */
    val baseRef: Int = FlexPalettes.Midnight.accent,
    val baseShade: ContrastShade = ContrastShade.TONE,
    val baseTintGreys: Boolean = true,
    /** How strong the scrim under text laid on a photo is (0..1; the darkest part of the gradient, ~0.45 by default). */
    val scrim: Float = 0.45f
) {
    /**
     * The air a title keeps above it when it is the first tile at the top edge: about half the card padding,
     * at least 24 px. It counts in the title's tile height, and gives way before the title would shrink below 0.92.
     */
    val titleInset: Float get() = grid4(max(24f, paddingV / 2f))

    /** This style with every margin, the gap and the panel padding set to [v] (linked margins). */
    fun withPadding(v: Int): FlexStyle = copy(padding = v, paddingV = v, spacing = v, panelPadding = v)

    /**
     * This style in the colours of the starter look [p]. A palette's colours are only readable on the look they were
     * picked for (a two-colour gradient, see-through filled panels, no borders), so everything a theme or another look
     * may have changed about that is put back: nothing of the old look can end up behind the new text. Layout, size,
     * font, margins, corners, watermark, photo and poster style stay.
     */
    fun withPalette(p: FlexPalette): FlexStyle {
        val plain = FlexStyle()
        return copy(
            bgMode = plain.bgMode, bgA = p.bgA, bgB = p.bgB, gradientAngle = plain.gradientAngle,
            bgGradient = null, bgPatterns = emptyList(),
            textColor = p.text, accent = p.accent,
            panel = plain.panel, panelColor = p.panel, panelAlpha = plain.panelAlpha, panelFill = FillStyle.Plain,
            panelBorderWidth = 0, panelBorderColor = p.accent, panelBorderKind = plain.panelBorderKind, panelBorderDash = 0, baseColor = null,
            borderWidth = 0, borderColor = p.accent, borderKind = plain.borderKind
        )
    }

    /** The background as a fill (for Solid and Gradient modes; a photo is drawn separately). */
    fun backgroundFill(): FillStyle = FillStyle(
        base = if (bgMode == FlexBgMode.GRADIENT) FillBase.GRADIENT else FillBase.SOLID,
        gradient = bgGradient ?: GradientSpec.of(GradientKind.LINEAR, gradientAngle, bgA, bgB),
        patterns = bgPatterns
    )
}

fun flexStyleOf(palette: FlexPalette, aspect: FlexAspect = FlexAspect.PORTRAIT): FlexStyle =
    FlexStyle(aspect = aspect).withPalette(palette)

/**
 * This style with the look of [theme] (a style's own theme, see [FlexPosterStyle.theme]): background (mode, colours, gradient,
 * patterns), text colour, accent, panels (kind, colour, opacity, fill, radius, border) and the card's corners, border and
 * line shape. Everything else (layout, size, font, text size, margins, watermark, photo, poster style) stays as it is.
 */
fun FlexStyle.withThemeOf(theme: FlexStyle): FlexStyle = copy(
    bgMode = theme.bgMode,
    bgA = theme.bgA,
    bgB = theme.bgB,
    gradientAngle = theme.gradientAngle,
    bgGradient = theme.bgGradient,
    bgPatterns = theme.bgPatterns,
    textColor = theme.textColor,
    accent = theme.accent,
    panel = theme.panel,
    panelColor = theme.panelColor,
    panelAlpha = theme.panelAlpha,
    panelFill = theme.panelFill,
    panelRadius = theme.panelRadius,
    panelBorderWidth = theme.panelBorderWidth,
    panelBorderColor = theme.panelBorderColor,
    panelBorderKind = theme.panelBorderKind,
    panelBorderDash = theme.panelBorderDash,
    cardRadius = theme.cardRadius,
    borderWidth = theme.borderWidth,
    borderColor = theme.borderColor,
    borderKind = theme.borderKind,
    lineTaper = theme.lineTaper,
    baseColor = theme.baseColor,
    baseRef = theme.baseRef,
    baseShade = theme.baseShade,
    baseTintGreys = theme.baseTintGreys
)

/**
 * This style set to use [posterStyle] (null: Plain), taking the poster style's own theme when it has one ([withThemeOf]); a poster style
 * without a theme, and Plain, keep the poster's colours. One call is one undo step when used inside a style edit.
 */
fun FlexStyle.withPosterStyle(posterStyle: FlexPosterStyle?): FlexStyle {
    val picked = copy(posterStyleId = posterStyle?.id)
    val theme = posterStyle?.theme
    return if (theme != null) picked.withThemeOf(theme) else picked
}

/**
 * How a block takes its tile: the rules it is measured, scaled, fitted and priced by ([kind], under [FlexTileRules]).
 * The painter's plan and the auto aligner both go through [FlexFit] with one function per kind, so the two never disagree.
 *
 *  - [TITLE]      read first; never shrunk if it can help it, wraps only when it must; at the top edge of the card
 *                 it keeps a little air above it (see [FlexStyle.titleInset]).
 *  - [DRAWABLE]   a picture of some kind: a photo the person added, a graph, a calendar, a snapshot of the 3D body
 *                 model. No text scale; it has a shape (a range of aspect ratios), min / max sizes and a least size at
 *                 which it still reads as a picture ([FlexPainter.VISIBLE_AREA]). It fills its cell edge to edge within
 *                 them, hugs the cell's sides when it nearly reaches them, and sits in the middle when it does not.
 *  - [STATISTIC]  numbers with units and labels: nothing ever wraps; the block scales as one unit (one scale for
 *                 every number in it) and reflows its columns (3 → 2 → 1) before it shrinks by more than a little.
 *  - [TEXT]       running text: wraps on whole words only (never mid-word, never an ellipsis), and when the cell is
 *                 narrower than its longest word it scales down until that word fits.
 */
enum class FlexBlockClass(val kind: TileKind) {
    TITLE(TileKind.TITLE),
    DRAWABLE(TileKind.DRAWABLE),
    STATISTIC(TileKind.STATISTIC),
    TEXT(TileKind.TEXT)
}

/** What a block shows. Each type reads its own part of [FlexContent]; [blockClass] says how its tile behaves. */
enum class FlexBlockType(
    val label: String,
    val variants: List<String>,
    /** Label of the block's on/off detail switch, null when it has none. */
    val flagLabel: String?,
    /** True for blocks that show a list of items (so "max items" and item picking make sense). */
    val listy: Boolean,
    val blockClass: FlexBlockClass
) {
    HEADER("Title", listOf("Standard", "Huge", "Compact"), "Show date", false, FlexBlockClass.TITLE),
    STREAKS("Streaks", listOf("Cards", "Grid", "Hero number"), "Show longest run", true, FlexBlockClass.STATISTIC),
    // WORKOUT_STATS shows a top set, a one rep max or the session's totals, chosen by [FlexBlock.stat]; its variants and
    // detail switch depend on that choice, so use [FlexBlock.variantLabels] and [FlexBlock.flagText] for what to offer.
    WORKOUT_STATS("Workout stats", listOf("Hero", "Rows", "Tiles"), "Show details", true, FlexBlockClass.STATISTIC),
    // Lists of names: they wrap like text (on whole words).
    EXERCISES("Exercises", listOf("Detailed", "Compact", "Best set only"), "Show RPE", true, FlexBlockClass.TEXT),
    WORKOUT_PLAN("Workout plan", listOf("Detailed", "Compact"), "Show targets", true, FlexBlockClass.TEXT),
    GRAPH("Graph", listOf("Standard"), "Show axis labels", false, FlexBlockClass.DRAWABLE),
    DAY_NOTE("Day note", listOf("Quote", "Plain"), "Show date", false, FlexBlockClass.TEXT),
    PHOTO("Photo", listOf("Rounded", "Circle", "Full width", "Background"), null, false, FlexBlockClass.DRAWABLE),
    TEXT("Text", listOf("Plain", "Quote", "Big"), null, false, FlexBlockClass.TEXT),
    CALENDAR("Calendar", listOf("Numbers", "Dots"), "Show weekdays", false, FlexBlockClass.DRAWABLE),
    MODEL("3D model", listOf("Plain", "On a panel"), null, false, FlexBlockClass.DRAWABLE),
    /**
     * Before / after: a container card. The cards inside it ([FlexBlock.parent] = its id) are drawn twice in its one tile,
     * for the before and the after window of its own [FlexBlock.time] / [FlexBlock.pair] rules, never as tiles of their own.
     */
    COMPARE("Before / after", listOf("Standard"), "Show change", false, FlexBlockClass.STATISTIC)
}

/** The groups the Add screen lists card types under, in this order; a group with no types is hidden. */
enum class FlexCategory(val label: String) {
    COMPARE("Compare"), GENERAL("General"), NUTRITION("Nutrition"), WORKOUT("Workout"),
    BODY("Body"), DRAWABLES("Drawables"), STREAKS("Streaks")
}

val FlexBlockType.category: FlexCategory
    get() = when (this) {
        FlexBlockType.HEADER, FlexBlockType.TEXT, FlexBlockType.DAY_NOTE -> FlexCategory.GENERAL
        FlexBlockType.WORKOUT_STATS, FlexBlockType.EXERCISES, FlexBlockType.WORKOUT_PLAN -> FlexCategory.WORKOUT
        FlexBlockType.GRAPH, FlexBlockType.CALENDAR, FlexBlockType.PHOTO, FlexBlockType.MODEL -> FlexCategory.DRAWABLES
        FlexBlockType.STREAKS -> FlexCategory.STREAKS
        FlexBlockType.COMPARE -> FlexCategory.COMPARE
    }

/**
 * What a WORKOUT_STATS card shows. Each one keeps what the old Top set, 1 rep max and Workout stats cards had:
 * their variants, detail switch and whether they list items ([FlexBlock.keys] / [FlexBlock.limit]).
 */
enum class FlexWorkoutStat(val label: String) {
    TOP_SET("Top set"), ONE_RM("One rep max"), SESSION("Session stats"),
    /** Totals over a window (sessions, volume, sets, time), with the change against an earlier window; see FlexSeriesMath.kt. */
    PERIOD("Period totals"),
    /** One metric's value now, in an earlier window, and the change between them; see [FlexBlock.focus]. */
    METRIC("Metric change")
}

/** Which number of a Metric change card leads (comes first, and is the hero in the Hero look). */
enum class FlexFocus(val label: String) { NOW("Now"), THEN("Earlier"), CHANGE("Change") }

/** The variant names of a [FlexWorkoutStat] (index = [FlexBlock.variant]). */
val FlexWorkoutStat.variants: List<String>
    get() = when (this) {
        FlexWorkoutStat.TOP_SET -> listOf("Hero", "Rows")
        FlexWorkoutStat.ONE_RM -> listOf("Hero", "Rows", "Tiles")
        FlexWorkoutStat.SESSION -> listOf("Tiles", "One line", "Rows")
        FlexWorkoutStat.PERIOD, FlexWorkoutStat.METRIC -> listOf("Tiles", "One line", "Hero")
    }

/** The label of the detail switch of a [FlexWorkoutStat]; null when it has none. */
val FlexWorkoutStat.flagLabel: String?
    get() = when (this) {
        FlexWorkoutStat.TOP_SET -> "Show RPE and date"
        FlexWorkoutStat.ONE_RM -> "Show \"calculated from\""
        FlexWorkoutStat.SESSION -> "Show session & date"
        FlexWorkoutStat.PERIOD, FlexWorkoutStat.METRIC -> "Show what & when"
    }

/** True when the stat lists items to pick between (the lifts), so "max items" and item picking make sense. */
val FlexWorkoutStat.listy: Boolean get() = this == FlexWorkoutStat.TOP_SET || this == FlexWorkoutStat.ONE_RM

/** The variant names to offer for this card: its stat's for a WORKOUT_STATS card, else its type's. */
val FlexBlock.variantLabels: List<String>
    get() = if (type == FlexBlockType.WORKOUT_STATS) stat.variants else type.variants

/** The label of this card's detail switch, null when it has none (a WORKOUT_STATS card asks its stat). */
val FlexBlock.flagText: String?
    get() = if (type == FlexBlockType.WORKOUT_STATS) stat.flagLabel else type.flagLabel

/** Whether this card lists items (see [FlexBlockType.listy]; a WORKOUT_STATS card asks its stat). */
val FlexBlock.isListy: Boolean
    get() = if (type == FlexBlockType.WORKOUT_STATS) stat.listy else type.listy

/**
 * One piece of a card. A block is generic on purpose (every field is a plain value), so a card can be
 * saved as JSON and a preset can be rebuilt from it.
 */
data class FlexBlock(
    val id: Int,
    val type: FlexBlockType,
    val enabled: Boolean = true,
    val variant: Int = 0,
    /** Chosen items (see [FlexContent.choices]); null means "automatic": the first [limit] items. */
    val keys: List<String>? = null,
    val limit: Int = 3,
    /** TEXT: the text. HEADER: replaces the title when not blank. */
    val text: String = "",
    /** The block's detail switch, see [FlexBlockType.flagLabel]. */
    val flag: Boolean = true,
    /** Where the content sits inside the block's tile, across and down. Every tile has its own. */
    val hAlign: FlexAlign = FlexAlign.START,
    val vAlign: FlexVAlign = FlexVAlign.TOP,
    val photoRatio: Float = 0f,
    /** PHOTO: zoom into the picture, 1 to 3. */
    val photoZoom: Float = 1f,
    /** PHOTO: where the crop sits, 0 to 1 from left to right and from top to bottom (0.5 = centre). */
    val photoX: Float = 0.5f,
    val photoY: Float = 0.5f,
    /**
     * PHOTO with [photoRatio] [FLEX_PHOTO_FREE]: the part of the photo that is shown, as fractions of its width and
     * height (left, top, right, bottom; 0 to 1). Zoom and move do not apply then.
     */
    val cropL: Float = 0f,
    val cropT: Float = 0f,
    val cropR: Float = 1f,
    val cropB: Float = 1f,
    /**
     * PHOTO: the picture turned this many quarter turns clockwise (0..3), then mirrored ([photoFlipH]), then tilted
     * [photoStraighten] degrees clockwise (-45..45) and zoomed just enough that no corner shows. Crop, zoom and move apply
     * to the picture as it looks after these (its turned size: a quarter turn swaps its width and height).
     */
    val photoTurns: Int = 0,
    val photoStraighten: Float = 0f,
    val photoFlipH: Boolean = false,
    /** PHOTO: the picture's light, colour and effects (see [FlexPhotoAdjust]); neutral = as it is. */
    val photoAdjust: FlexPhotoAdjust = FlexPhotoAdjust(),
    /**
     * Free mode ([FlexLayoutMode.FREE]): the block's box on the card, in card pixels from the card's top left corner.
     * [freeW] 0 or less: not placed yet (it is put below the others).
     */
    val freeX: Float = 0f,
    val freeY: Float = 0f,
    val freeW: Float = 0f,
    val freeH: Float = 0f,
    /** CALENDAR: the period it shows, where its highlights come from and how its weeks run. */
    val cal: FlexCalendarSpec = FlexCalendarSpec(),
    /** WORKOUT_STATS: what it shows (its [variant] and [flag] mean what that stat's did as a card of its own). */
    val stat: FlexWorkoutStat = FlexWorkoutStat.TOP_SET,
    /** GRAPH and Metric change: what it plots (the kind of metric, and its subject once asked). */
    val graph: FlexGraphConfig = FlexGraphConfig(),
    /** The card's windows: a graph's range, the span of Period totals and Metric change, and the earlier window of a comparison (see FlexTime.kt). */
    val time: FlexTime = FlexTime(),
    /** Metric change: which number leads. */
    val focus: FlexFocus = FlexFocus.CHANGE,
    /** Metric change of an exercise's 1RM or best set: how it is compared (see FlexMeasure.kt); [FlexBlock.withMeasure] keeps the card's metric in step. */
    val measure: FlexMeasure = FlexMeasure.ONE_RM,
    /**
     * A session card (Session stats, Exercises) that shows the session of the same workout nearest to the date of the
     * card's partner group, [FlexCompare.gap] earlier: "Then" of Then vs now. Null = the person picks the session.
     */
    val then: FlexCompare? = null,
    /**
     * Cards with the same group, other than 0, hold one piece of data together (a session's stats and its exercises,
     * say): on a tiled poster they are always neighbours in one row or one column, whichever the tiling engine picks
     * (see TileLock), and they show the same session. Free mode places every card by hand and ignores it.
     */
    val group: Int = 0,
    /** List and statistic cards: how their entries share the tile (see [FlexSpacing]). */
    val spacing: FlexSpacing = FlexSpacing.PACKED,
    /** Where the card sits on the poster's height (see [FlexPin]). */
    val pin: FlexPin = FlexPin.AUTO,
    /**
     * True: this card is laid on top of its photo ([hostId], else the nearest PHOTO card before it in the card order; inside that photo's tile,
     * stacked at the photo's bottom unless [pin] says TOP or MIDDLE), with a scrim behind it for legibility. Ignored when
     * there is no photo card before it, or that photo is the poster backdrop (then every card is on it anyway).
     */
    val overlay: Boolean = false,
    /**
     * With [overlay] on: the id of the photo card this card lies on, so reordering the cards never moves it to another photo; 0: the
     * nearest photo before it in the card order (also used when this photo is gone or not shown). Saved only when set.
     */
    val hostId: Int = 0,
    /**
     * True: the card is locked on the poster. It cannot be selected or moved there (a tap goes to what lies beneath it), but the
     * engine lays it out as always and the Cards list can still open it. Saved only when true.
     */
    val locked: Boolean = false,
    /**
     * COMPARE: its rules (sides, grouping, labels). On other cards it is internal: set only by the engine / loaders for a card
     * inside a Before / after container (they copy the container's rules); never set by the person.
     */
    val pair: FlexPair? = null,
    /** 0: a card of the poster. Otherwise the id of the Before / after (COMPARE) card this card sits inside. */
    val parent: Int = 0,
    /**
     * Where a card smaller than its cell sits in it, as the fraction of the free room above it (0 top .. 1 bottom), set from
     * where the person dropped it; below 0: not dropped yet (the engine decides). The card keeps its natural height when the
     * cell is much taller than it needs instead of stretching to fill.
     */
    val cellY: Float = -1f,
    /**
     * [FlexPlacement.FREE_FLOAT]: in Tiles / Flow the card is not part of the tiling: it sits in its own box ([freeX], [freeY], [freeW], [freeH], card
     * pixels, as in Free mode) above the other cards, which are tiled in the room it leaves. Free mode places every card by hand and ignores it.
     */
    val placement: FlexPlacement = FlexPlacement.RULED
) {
    /** Free mode: whether the block has a box of its own yet. */
    val placed: Boolean get() = freeW > 0f && freeH > 0f

    /** A card of the poster that floats (see [placement]); a card inside a Before / after container never does. */
    val floats: Boolean get() = placement == FlexPlacement.FREE_FLOAT && parent == 0

    /** Whether the card can be set to float: a card of the poster, not the backdrop photo (which is the poster itself). */
    fun canFloat(): Boolean = parent == 0 && !(type == FlexBlockType.PHOTO && variant == FLEX_PHOTO_BACKGROUND_VARIANT)
}

/** How a card is placed in Tiles / Flow: [RULED] is part of the tiling (as before); [FREE_FLOAT] is moved freely and the other cards make room (see [FlexBlock.placement]). */
enum class FlexPlacement(val label: String) { RULED("In the layout"), FREE_FLOAT("Free placement") }

/** The locked groups among [blocks] (two cards or more each), as card ids in list order: what [FlexBlock.group] ties together. */
fun flexGroups(blocks: List<FlexBlock>): List<List<Int>> =
    blocks.filter { it.group != 0 }.groupBy { it.group }.values.map { g -> g.map { it.id } }.filter { it.size > 1 }

/** [blocks] with the cards of every group next to each other: each group follows its first card, in the order it had. */
fun flexKeptTogether(blocks: List<FlexBlock>): List<FlexBlock> {
    if (blocks.all { it.group == 0 }) return blocks
    val out = ArrayList<FlexBlock>(blocks.size)
    val done = HashSet<Int>()
    for (b in blocks) {
        if (b.group == 0) out += b
        else if (done.add(b.group)) out.addAll(blocks.filter { it.group == b.group })
    }
    return out
}

/**
 * The card list with the card at [from] moved to [to]. A grouped card moved within its group changes places there;
 * moved outside it, the whole group goes along. A card moved into the middle of another group goes past all of it.
 */
fun flexMovedBlocks(blocks: List<FlexBlock>, from: Int, to: Int): List<FlexBlock> {
    if (from !in blocks.indices || to !in blocks.indices || from == to) return blocks
    val list = flexKeptTogether(blocks)
    val at = list.indexOf(blocks[from])
    val moved = list[at]
    val target = list[to]
    if (moved.group != 0 && moved.group == target.group) return list.toMutableList().also { it.add(to, it.removeAt(at)) }
    // The list as units: each group is one, every other card is its own.
    val units = ArrayList<MutableList<FlexBlock>>()
    for (b in list) {
        val last = units.lastOrNull()
        if (b.group != 0 && last != null && last[0].group == b.group) last += b else units += mutableListOf(b)
    }
    val a = units.indexOfFirst { moved in it }
    val z = units.indexOfFirst { target in it }
    if (a == z) return list
    units.add(z, units.removeAt(a))
    return units.flatten()
}

/**
 * The key of a photo card that has no picture yet: [FlexBlock.keys] = `listOf(FLEX_NO_PHOTO)`. Null keys mean "the screen's
 * own photo", so an empty card needs a marker of its own. It is blank, so it never names a real picture.
 */
const val FLEX_NO_PHOTO = ""

/** True for a photo card that has no picture yet (see [FLEX_NO_PHOTO]); a card turned off is still empty. */
fun FlexBlock.isEmptyPhoto(): Boolean = type == FlexBlockType.PHOTO && keys?.firstOrNull() == FLEX_NO_PHOTO

/**
 * A card: its look, its blocks and how the blocks are tiled on it. [layout] is the tiling (see ui/common/tiling/TileTree.kt);
 * null means automatic (the blocks one under the other, in list order).
 */
data class FlexSpec(val style: FlexStyle, val blocks: List<FlexBlock>, val layout: TileNode? = null) {
    fun nextBlockId(): Int = (blocks.maxOfOrNull { it.id } ?: 0) + 1
}

// ---------------------------------------------------------------------------------------------
// Content: the data a card can show. Screens do not build this; the preset loaders do.
// ---------------------------------------------------------------------------------------------

data class FlexStreakItem(
    val id: Long,
    val name: String,
    val days: Int,
    val longest: Int,
    val logoUri: String? = null
)

/** A heaviest-set style fact: one set and the 1RM estimated from it. */
data class FlexLiftItem(
    val name: String,
    val weightKg: Double,
    val reps: Int,
    val rpe: Double?,
    val e1rm: Double,
    val dateMs: Long
)

data class FlexSetLine(
    val weightKg: Double = 0.0,
    val reps: Int = 0,
    val seconds: Int = 0,
    val rpe: Double? = null
) {
    fun text(showRpe: Boolean): String {
        val main = when {
            seconds > 0 -> "$seconds s"
            // Non-breaking spaces: the weight and the reps never part across lines.
            weightKg > 0.0 -> "${flexWeight(weightKg)}\u00A0kg\u00A0×\u00A0$reps"
            else -> "$reps reps"
        }
        val withWeight = if (seconds > 0 && weightKg > 0.0) "$main @ ${flexWeight(weightKg)} kg" else main
        return if (showRpe && rpe != null) "$withWeight · RPE ${flexWeight(rpe)}" else withWeight
    }
}

data class FlexExerciseItem(val name: String, val sets: List<FlexSetLine>, val bestIndex: Int = 0)

data class FlexWorkoutPlanItem(val name: String, val sets: Int, val target: String?, val tag: String? = null)

/** One statistic: a [label] and its [value]; [note] is a small line under them (a comparison: "+3,400 vs last month"), empty for none. */
data class FlexStat(val label: String, val value: String, val note: String = "")

data class FlexChartPoint(val timeMs: Long, val value: Double)

/**
 * One plottable variable. [group] is the heading it is listed under in the picker ("Nutrition", "Body", "Workout",
 * "Exercise 1RM", "Streaks"). [bars] draws it as bars rather than a line; [startAtZero] false lets a line hover in
 * its own band (bodyweight, 1RM).
 */
data class FlexGraphSeries(
    val id: String,
    val label: String,
    val unit: String,
    val bars: Boolean,
    val group: String,
    val points: List<FlexChartPoint>,
    val startAtZero: Boolean = true,
    /** The [FlexMetric] id and the subject this series is of ([FlexMetrics.parse] of [id]; "" / null for a metric without one); [subjectName] is how the subject is listed. */
    val metric: String = "",
    val subject: String? = null,
    val subjectName: String = ""
)

/** A picture a screen offers a card besides its own photo: [label] says where it is from (a workout and day, a saved day). */
data class FlexPhoto(val uri: String, val label: String)

data class FlexContent(
    /** Small accent line above the title, e.g. "SESSION". */
    val kicker: String = "",
    val title: String = "",
    val subtitle: String = "",
    val dateText: String = "",
    val streaks: List<FlexStreakItem> = emptyList(),
    /** Best set per exercise, strongest first. Feeds the Top set and 1 rep max blocks. */
    val lifts: List<FlexLiftItem> = emptyList(),
    val exercises: List<FlexExerciseItem> = emptyList(),
    val workoutPlan: List<FlexWorkoutPlanItem> = emptyList(),
    val stats: List<FlexStat> = emptyList(),
    /** Everything a Graph card can plot (see [FlexGraphSeries]); a card picks up to two by id. */
    val graphs: List<FlexGraphSeries> = emptyList(),
    val dayNote: String = "",
    /** The share's own photo (workout photo, saved-day photo). */
    val photoUri: String? = null,
    /**
     * What the Calendar blocks can show: the days of a streak that were kept, the days trained. Each Calendar block
     * picks one by key and shows one period of it.
     */
    val calendars: List<FlexCalendarSource> = emptyList(),
    /** The day the screen is about (a day key, "" for none) and today: a Calendar block that has no period of its own shows the month of the first, else of today. */
    val calendarDay: String = "",
    val calendarToday: String = "",
    /** The date windows end on, a day key: the shared item's (session, streak day); "" = today (see [anchor]). */
    val anchorDay: String = "",
    /**
     * Pictures the screen can put on the card as photo blocks besides [photoUri] (which an ordinary photo block shows
     * by itself): the other days' photos of a streak, the photos of recent workouts. Those that fit are on the card by
     * default; the rest can be added from the block list.
     */
    val photos: List<FlexPhoto> = emptyList(),
    /** A snapshot of the 3D body model, as an image uri (the 3D model block). */
    val modelUri: String? = null,
    /**
     * What one card shows when it differs from the rest, by [FlexBlock.id] (two cards showing two different workouts). A part
     * is a whole content of its own, read for that card alone; its own parts are ignored. Empty: every card reads this content.
     */
    val parts: Map<Int, FlexContent> = emptyMap(),
    /** A Metric change card in the Session measure: the exercise's sets then and now (see FlexMeasure.kt). Only in the part of that card. */
    val setsCompare: FlexSetsCompare? = null
) {
    /** The content the card with this id reads: its own part, else this content. */
    fun forBlock(id: Int): FlexContent = parts[id] ?: this

    /**
     * The "before" side of before / after card [id] ([FlexBlock.pair]): kept in [parts] under the negative id. Null when the
     * loader has not filled it (the card then draws its before side empty).
     */
    fun beforeFor(id: Int): FlexContent? = parts[-id]

    /**
     * Point [k] (0 = the newest, the after side; 1 = the before side; 2 and more the earlier points of a timeline) of container or card [id]: the keys
     * of [flexPointKey]. Null when the loader has not filled it.
     */
    fun pointFor(id: Int, k: Int): FlexContent? = parts[flexPointKey(id, k)]

    /** True when a block of [type] has something to show here. */
    fun has(type: FlexBlockType): Boolean = when (type) {
        FlexBlockType.HEADER, FlexBlockType.TEXT, FlexBlockType.PHOTO -> true
        FlexBlockType.STREAKS -> streaks.isNotEmpty()
        FlexBlockType.WORKOUT_STATS -> lifts.isNotEmpty() || stats.isNotEmpty() || setsCompare != null
        FlexBlockType.EXERCISES -> exercises.isNotEmpty()
        FlexBlockType.WORKOUT_PLAN -> workoutPlan.isNotEmpty()
        FlexBlockType.GRAPH -> graphs.isNotEmpty()
        FlexBlockType.DAY_NOTE -> dayNote.isNotBlank()
        FlexBlockType.CALENDAR -> calendars.isNotEmpty()
        FlexBlockType.MODEL -> modelUri != null
        // A container shows whatever its inside cards show; the painter asks them.
        FlexBlockType.COMPARE -> true
    }

    /** The items a person can pick between for [type], as (key, label). Empty when the block is not pickable. */
    fun choices(type: FlexBlockType): List<Pair<String, String>> = when (type) {
        FlexBlockType.STREAKS -> streaks.map { streakKey(it) to it.name }
        FlexBlockType.WORKOUT_STATS -> lifts.map { it.name to it.name }
        FlexBlockType.EXERCISES -> exercises.map { it.name to it.name }
        else -> emptyList()
    }

    companion object {
        fun streakKey(s: FlexStreakItem) = "s${s.id}"
    }
}
