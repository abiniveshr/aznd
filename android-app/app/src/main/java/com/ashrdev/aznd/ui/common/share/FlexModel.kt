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
 * The colour sets. Every gradient end keeps the text and the accent at 4.5 : 1 or more (the WCAG limit for small text), so a small
 * label stays readable on either end of the background: the bright ends of Ocean and Sunset were darkened to meet it.
 */
object FlexPalettes {
    val Midnight = FlexPalette("midnight", "Midnight", 0xFF0F1220.toInt(), 0xFF1B2140.toInt(), 0xFFF4F6FF.toInt(), 0xFF7C9CFF.toInt(), 0xFFFFFFFF.toInt())
    val Ember = FlexPalette("ember", "Ember", 0xFF1A0B08.toInt(), 0xFF5A1E0F.toInt(), 0xFFFFF3EA.toInt(), 0xFFFF8A4C.toInt(), 0xFFFFFFFF.toInt())
    val Forest = FlexPalette("forest", "Forest", 0xFF07140E.toInt(), 0xFF14442C.toInt(), 0xFFEFFAF3.toInt(), 0xFF5CE0A0.toInt(), 0xFFFFFFFF.toInt())
    val Violet = FlexPalette("violet", "Violet", 0xFF140A24.toInt(), 0xFF4A1F7A.toInt(), 0xFFF6EEFF.toInt(), 0xFFC58CFF.toInt(), 0xFFFFFFFF.toInt())
    val Ocean = FlexPalette("ocean", "Ocean", 0xFF031B34.toInt(), 0xFF074D63.toInt(), 0xFFEAF9FF.toInt(), 0xFF3DD6D0.toInt(), 0xFFFFFFFF.toInt())
    val Sunset = FlexPalette("sunset", "Sunset", 0xFF2B0F3A.toInt(), 0xFF97321E.toInt(), 0xFFFFF7EE.toInt(), 0xFFFFD166.toInt(), 0xFFFFFFFF.toInt())
    val Paper = FlexPalette("paper", "Paper", 0xFFFAF7F0.toInt(), 0xFFEDE6D6.toInt(), 0xFF1F1B16.toInt(), 0xFFC2410C.toInt(), 0xFF000000.toInt())
    val MonoDark = FlexPalette("mono_dark", "Mono dark", 0xFF000000.toInt(), 0xFF1A1A1A.toInt(), 0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt())
    val MonoLight = FlexPalette("mono_light", "Mono light", 0xFFFFFFFF.toInt(), 0xFFE9E9E9.toInt(), 0xFF000000.toInt(), 0xFF000000.toInt(), 0xFF000000.toInt())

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
    val textColor: Int = FlexPalettes.Midnight.text,
    val accent: Int = FlexPalettes.Midnight.accent,
    val font: FlexFont = FlexFont.SANS,
    val textScale: Float = 1f,
    /** The master spacing: the side margins, and (while [marginsLinked]) the top and bottom margins, the gap between tiles and [panelPadding] too. */
    val padding: Int = FLEX_PADDING_DEFAULT,
    val paddingV: Int = FLEX_PADDING_DEFAULT,
    val spacing: Int = FLEX_PADDING_DEFAULT,
    /** The padding inside every panel (0 is drawn when there are no panels). */
    val panelPadding: Int = FLEX_PADDING_DEFAULT,
    /** True: [paddingV], [spacing] and [panelPadding] follow [padding] (the Look page shows one Padding slider); false: each is set on its own. */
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
    val posterStyleId: String? = null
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
            panelBorderWidth = 0, panelBorderColor = p.accent, panelBorderKind = plain.panelBorderKind,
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
    cardRadius = theme.cardRadius,
    borderWidth = theme.borderWidth,
    borderColor = theme.borderColor,
    borderKind = theme.borderKind,
    lineTaper = theme.lineTaper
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
    PHOTO("Photo", listOf("Rounded", "Circle", "Full width"), null, false, FlexBlockClass.DRAWABLE),
    TEXT("Text", listOf("Plain", "Quote", "Big"), null, false, FlexBlockClass.TEXT),
    CALENDAR("Calendar", listOf("Numbers", "Dots"), "Show weekdays", false, FlexBlockClass.DRAWABLE),
    MODEL("3D model", listOf("Plain", "On a panel"), null, false, FlexBlockClass.DRAWABLE)
}

/** The groups the Add screen lists card types under, in this order; a group with no types is hidden. */
enum class FlexCategory(val label: String) {
    GENERAL("General"), NUTRITION("Nutrition"), WORKOUT("Workout"),
    BODY("Body"), DRAWABLES("Drawables"), STREAKS("Streaks")
}

val FlexBlockType.category: FlexCategory
    get() = when (this) {
        FlexBlockType.HEADER, FlexBlockType.TEXT, FlexBlockType.DAY_NOTE -> FlexCategory.GENERAL
        FlexBlockType.WORKOUT_STATS, FlexBlockType.EXERCISES, FlexBlockType.WORKOUT_PLAN -> FlexCategory.WORKOUT
        FlexBlockType.GRAPH, FlexBlockType.CALENDAR, FlexBlockType.PHOTO, FlexBlockType.MODEL -> FlexCategory.DRAWABLES
        FlexBlockType.STREAKS -> FlexCategory.STREAKS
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
    /** How big the block's content is drawn next to the others: 1 = natural, 0.5 to 2 (with the module size). */
    val size: Float = 1f,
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
    val group: Int = 0
) {
    /** Free mode: whether the block has a box of its own yet. */
    val placed: Boolean get() = freeW > 0f && freeH > 0f
}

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
