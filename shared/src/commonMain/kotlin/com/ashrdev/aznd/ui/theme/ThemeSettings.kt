package com.ashrdev.aznd.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.ashrdev.aznd.platform.formatUs
import com.ashrdev.aznd.platform.MainThread
import com.ashrdev.aznd.platform.SerialExecutor
import com.ashrdev.aznd.platform.SettingsFactory
import com.russhwolf.settings.Settings
import com.ashrdev.aznd.ui.common.share.FlexFont
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.ashrdev.aznd.platform.json.JSONObject
import com.ashrdev.aznd.platform.parseColorArgb

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/**
 * The elements of a palette. [fillable] ones can also be a gradient or carry a pattern (see [FillStyle]);
 * their palette colour is then the solid colour / the colour under the pattern.
 */
enum class ThemeColor(val label: String, val fillable: Boolean) {
    BACKGROUND("Background", true),
    CARD("Cards, menus, dialogs", true),
    TOP_BAR("Top bar", true),
    BOTTOM_BAR("Bottom bar", true),
    TEXT("Text", false),
    BUTTON("Buttons and accents", true),
    HIGHLIGHT("Highlight cards", true),
    OUTLINE("Outlines and borders", false)
}

data class Palette(
    val background: Color,
    val card: Color,
    val topBar: Color,
    val text: Color,
    val button: Color,
    val highlight: Color,
    val outline: Color,
    /** [Color.Unspecified] = the bottom bar follows the cards (colour and fill), as it always did. */
    val bottomBar: Color = Color.Unspecified,
    /** Gradient / pattern per element. An element without an entry is its plain colour. */
    val fills: Map<ThemeColor, FillStyle> = emptyMap()
)

fun Palette.colorOf(element: ThemeColor): Color = when (element) {
    ThemeColor.BACKGROUND -> background
    ThemeColor.CARD -> card
    ThemeColor.TOP_BAR -> topBar
    ThemeColor.BOTTOM_BAR -> if (bottomBar == Color.Unspecified) card else bottomBar
    ThemeColor.TEXT -> text
    ThemeColor.BUTTON -> button
    ThemeColor.HIGHLIGHT -> highlight
    ThemeColor.OUTLINE -> outline
}

fun Palette.withColor(element: ThemeColor, color: Color): Palette = when (element) {
    ThemeColor.BACKGROUND -> copy(background = color)
    ThemeColor.CARD -> copy(card = color)
    ThemeColor.TOP_BAR -> copy(topBar = color)
    ThemeColor.BOTTOM_BAR -> copy(bottomBar = color)
    ThemeColor.TEXT -> copy(text = color)
    ThemeColor.BUTTON -> copy(button = color)
    ThemeColor.HIGHLIGHT -> copy(highlight = color)
    ThemeColor.OUTLINE -> copy(outline = color)
}

/** True while the bottom bar has neither its own colour nor its own fill. */
fun Palette.bottomBarFollowsCards(): Boolean =
    bottomBar == Color.Unspecified && !fills.containsKey(ThemeColor.BOTTOM_BAR)

fun Palette.fillOf(element: ThemeColor): FillStyle {
    if (!element.fillable) return FillStyle.Plain
    fills[element]?.let { return it }
    return if (element == ThemeColor.BOTTOM_BAR && bottomBar == Color.Unspecified) fills[ThemeColor.CARD] ?: FillStyle.Plain
    else FillStyle.Plain
}

fun Palette.withFill(element: ThemeColor, fill: FillStyle): Palette {
    if (!element.fillable) return this
    // The bottom bar keeps an explicit plain fill, otherwise it would fall back to following the cards.
    val keep = element == ThemeColor.BOTTOM_BAR || !fill.isPlain
    return copy(fills = if (keep) fills + (element to fill) else fills - element)
}

/** The palette with every worked-out pattern colour made from the colour of the element it sits on. */
fun Palette.withDerivedTints(): Palette {
    if (fills.values.none { f -> f.patterns.any { it.tintMode != PatternTintMode.CUSTOM } }) return this
    return copy(fills = fills.mapValues { (e, f) -> f.withDerivedTints(colorOf(e).toArgb()) })
}

fun Palette.resolved(element: ThemeColor): ResolvedFill = ResolvedFill(colorOf(element), fillOf(element))

/**
 * The palette as flat colours: where an element is a gradient its colour becomes the gradient's average.
 * That is what text contrast, dialogs, menus and Material's own colour roles are worked out from.
 */
fun Palette.effective(): Palette {
    fun flat(e: ThemeColor): Color = resolved(e).representative()
    return copy(
        background = flat(ThemeColor.BACKGROUND),
        card = flat(ThemeColor.CARD),
        topBar = flat(ThemeColor.TOP_BAR),
        bottomBar = flat(ThemeColor.BOTTOM_BAR),
        button = flat(ThemeColor.BUTTON),
        highlight = flat(ThemeColor.HIGHLIGHT)
    )
}

val DefaultLightPalette = Palette(
    background = Color(0xFFFFFBFE),
    card = Color(0xFFEDE7F3),
    topBar = Color(0xFFF7F2FA),
    text = Color(0xFF1C1B1F),
    button = Color(0xFF6650A4),
    highlight = Color(0xFFD9CCF5),
    outline = Color(0xFF79747E)
)

val DefaultDarkPalette = Palette(
    background = Color(0xFF141218),
    card = Color(0xFF2B2930),
    topBar = Color(0xFF1D1B20),
    text = Color(0xFFE6E1E5),
    button = Color(0xFFD0BCFF),
    highlight = Color(0xFF4A4458),
    outline = Color(0xFF938F99)
)

/**
 * How a theme makes its shades (cards, bars, highlight, outlines, gradient and pattern colours) from its base colour.
 * Mono uses [ALPHA] or [SATURATION] (see [HighContrast]); themes that follow a base colour use any of the three
 * (see [ColorEngine.shadeOf]), [TONE] being how they always worked.
 */
enum class ContrastShade(val label: String) {
    /** The base colour at less and less opacity over black (or over white, for shades lighter than it). */
    ALPHA("Opacity"),
    /** The base colour with less and less saturation: greyer the further a shade's brightness is from the base's. */
    SATURATION("Saturation"),
    /** Each designed colour keeps its brightness and its own saturation and hue offset, turned to the base hue. */
    TONE("Tone");

    companion object {
        /** The ones Mono can use. */
        val mono: List<ContrastShade> get() = listOf(ALPHA, SATURATION)
    }
}

/** Largest border width the Appearance sliders offer, in dp. */
const val MAX_BORDER_DP = 8f

const val MIN_TEXT_SCALE = 0.85f
const val MAX_TEXT_SCALE = 1.3f

/** The range of the app-wide UI scale (Appearance, Global): wide enough to matter, narrow enough that no screen breaks. */
const val MIN_UI_SCALE = 0.85f
const val MAX_UI_SCALE = 1.3f

data class ThemeSettings(
    val mode: ThemeMode = ThemeMode.SYSTEM,
    val useDynamicColor: Boolean = false,
    val cardCorner: Int = 12,
    val buttonCorner: Int = 50,
    /** Border widths in dp; 0 = no border. All of them are drawn in the palette's outline colour. */
    val cardBorder: Float = 0f,
    val topBarBorder: Float = 0f,
    val bottomBarBorder: Float = 0f,
    val fieldBorder: Float = 1f,
    val outlinedButtonBorder: Float = 1f,
    val filledButtonBorder: Float = 0f,
    val cardBorderLine: Boolean = false,
    val topBarBorderLine: Boolean = false,
    val bottomBarBorderLine: Boolean = false,
    val fieldBorderLine: Boolean = false,
    val outlinedButtonBorderLine: Boolean = false,
    val filledButtonBorderLine: Boolean = false,
    val borderTaper: TaperLine = TaperLine(),
    /** Cards inside cards (the workout's set tiles): see [InnerCardStyle]. */
    val innerCard: InnerCardStyle = InnerCardStyle(),
    /** Calendar and graph looks. */
    val elements: ElementStyles = ElementStyles(),
    /** Per-element shape settings that differ from the theme-wide ones. */
    val shapes: ShapeOverrides = emptyMap(),
    /** How a theme that follows a base colour makes its shades from it (Mono uses [shade]). */
    val templateShade: ContrastShade = ContrastShade.TONE,
    val light: Palette = DefaultLightPalette,
    val dark: Palette = DefaultDarkPalette,
    val themeId: String = "carbon",
    val baseColor: Int? = null,
    val shade: ContrastShade = ContrastShade.ALPHA,
    val textScale: Float = 1f,
    /** The font of the whole app: one of Flex's fonts, or null for the system default. */
    val appFont: FlexFont? = null,
    val density: UiDensity = UiDensity.REGULAR,
    /** App-wide UI scale (dp and text together), the same for every theme. */
    val uiScale: Float = 1f
)

fun Color.toHexString(): String = formatUs("#%06X", 0xFFFFFF and toArgb())

private fun hex(argb: Int): String = formatUs("#%06X", 0xFFFFFF and argb)

private fun parseHex(hex: String?, fallback: Color): Color {
    if (hex == null) return fallback
    return runCatching { Color(parseColorArgb(hex)) }.getOrDefault(fallback)
}


private fun JSONObject.str(key: String): String? = if (has(key)) optString(key) else null

internal fun Palette.toJson(): JSONObject = JSONObject().apply {
    put("background", background.toHexString())
    put("card", card.toHexString())
    put("topBar", topBar.toHexString())
    put("text", text.toHexString())
    put("button", button.toHexString())
    put("highlight", highlight.toHexString())
    put("outline", outline.toHexString())
    if (bottomBar != Color.Unspecified) put("bottomBar", bottomBar.toHexString())
    if (fills.isNotEmpty()) {
        put("fills", JSONObject().also { o ->
            fills.forEach { (element, fill) -> o.put(element.name, fill.toJson()) }
        })
    }
}

internal fun paletteFrom(o: JSONObject?, fb: Palette): Palette {
    if (o == null) return fb
    val fills = HashMap<ThemeColor, FillStyle>()
    o.optJSONObject("fills")?.let { f ->
        ThemeColor.entries.filter { it.fillable }.forEach { element ->
            f.optJSONObject(element.name)?.let { fills[element] = fillStyleFromJson(it) }
        }
    }
    return Palette(
        background = parseHex(o.str("background"), fb.background),
        card = parseHex(o.str("card"), fb.card),
        topBar = parseHex(o.str("topBar"), fb.topBar),
        text = parseHex(o.str("text"), fb.text),
        button = parseHex(o.str("button"), fb.button),
        highlight = parseHex(o.str("highlight"), fb.highlight),
        outline = parseHex(o.str("outline"), fb.outline),
        bottomBar = parseHex(o.str("bottomBar"), Color.Unspecified),
        fills = fills
    )
}

fun ThemeSettings.toJson(): String = JSONObject().apply {
    put("format", "aznd-theme")
    put("version", 2)
    put("mode", mode.name)
    put("useDynamicColor", useDynamicColor)
    put("cardCorner", cardCorner)
    put("buttonCorner", buttonCorner)
    put("cardBorder", cardBorder.toDouble())
    put("topBarBorder", topBarBorder.toDouble())
    put("bottomBarBorder", bottomBarBorder.toDouble())
    put("fieldBorder", fieldBorder.toDouble())
    put("outlinedButtonBorder", outlinedButtonBorder.toDouble())
    put("filledButtonBorder", filledButtonBorder.toDouble())
    put("cardBorderLine", cardBorderLine)
    put("topBarBorderLine", topBarBorderLine)
    put("bottomBarBorderLine", bottomBarBorderLine)
    put("fieldBorderLine", fieldBorderLine)
    put("outlinedButtonBorderLine", outlinedButtonBorderLine)
    put("filledButtonBorderLine", filledButtonBorderLine)
    put("borderTaper", borderTaper.toJson())
    put("innerCard", innerCard.toJson())
    put("elements", elements.toJson())
    put("shapes", shapes.toJson())
    put("templateShade", templateShade.name)
    put("light", light.toJson())
    put("dark", dark.toJson())
    appFont?.let { put("appFont", it.name) }
    put("density", density.name)
    put("uiScale", uiScale.toDouble())
    put("themeId", themeId)
    baseColor?.let { put("baseColor", hex(it)) }
    put("shade", shade.name)
    put("textScale", textScale.toDouble())
}.toString(2)

/** Reads a border width: the new key if there is one, else the old on/off switch (on = 1 dp). */
private fun JSONObject.border(key: String, oldSwitch: String, fallback: Float): Float {
    val width = when {
        has(key) -> optDouble(key, fallback.toDouble()).toFloat()
        has(oldSwitch) -> if (optBoolean(oldSwitch)) 1f else 0f
        else -> fallback
    }
    return width.coerceIn(0f, MAX_BORDER_DP)
}

fun themeFromJson(text: String): ThemeSettings {
    val o = JSONObject(text)
    require(o.optString("format") == "aznd-theme") { "Not an aznd theme file" }
    val d = ThemeSettings()
    val cardBorder = o.border("cardBorder", "cardOutline", d.cardBorder)
    return ThemeSettings(
        mode = runCatching { ThemeMode.valueOf(o.optString("mode")) }.getOrDefault(d.mode),
        useDynamicColor = o.optBoolean("useDynamicColor", d.useDynamicColor),
        cardCorner = o.optInt("cardCorner", d.cardCorner).coerceIn(0, 32),
        buttonCorner = o.optInt("buttonCorner", d.buttonCorner).coerceIn(0, 50),
        cardBorder = cardBorder,
        topBarBorder = o.border("topBarBorder", "topBarOutline", d.topBarBorder),
        // Files from before the bottom bar had its own width drew its outline with the cards' switch.
        bottomBarBorder = if (o.has("bottomBarBorder")) o.border("bottomBarBorder", "", d.bottomBarBorder) else cardBorder,
        fieldBorder = o.border("fieldBorder", "fieldOutline", d.fieldBorder),
        outlinedButtonBorder = o.border("outlinedButtonBorder", "outlinedButtonOutline", d.outlinedButtonBorder),
        filledButtonBorder = o.border("filledButtonBorder", "filledButtonOutline", d.filledButtonBorder),
        cardBorderLine = o.optBoolean("cardBorderLine", d.cardBorderLine),
        topBarBorderLine = o.optBoolean("topBarBorderLine", d.topBarBorderLine),
        bottomBarBorderLine = o.optBoolean("bottomBarBorderLine", d.bottomBarBorderLine),
        fieldBorderLine = o.optBoolean("fieldBorderLine", d.fieldBorderLine),
        outlinedButtonBorderLine = o.optBoolean("outlinedButtonBorderLine", d.outlinedButtonBorderLine),
        filledButtonBorderLine = o.optBoolean("filledButtonBorderLine", d.filledButtonBorderLine),
        borderTaper = taperLineFromJson(o.optJSONObject("borderTaper")),
        innerCard = innerCardFromJson(o.optJSONObject("innerCard")),
        elements = ElementStyles.fromJson(o.optJSONObject("elements")),
        shapes = shapeOverridesFromJson(o.optJSONObject("shapes")),
        templateShade = ContrastShade.entries.firstOrNull { it.name == o.optString("templateShade") } ?: d.templateShade,
        light = paletteFrom(o.optJSONObject("light"), d.light),
        dark = paletteFrom(o.optJSONObject("dark"), d.dark),
        appFont = FlexFont.entries.firstOrNull { it.name == o.optString("appFont") },
        density = UiDensity.entries.firstOrNull { it.name == o.optString("density") } ?: d.density,
        uiScale = o.optDouble("uiScale", d.uiScale.toDouble()).toFloat().coerceIn(MIN_UI_SCALE, MAX_UI_SCALE),
        themeId = o.optString("themeId", d.themeId).ifEmpty { d.themeId },
        baseColor = if (o.has("baseColor")) parseHex(o.str("baseColor"), Color.Unspecified).takeIf { it != Color.Unspecified }?.toArgb() else null,
        shade = ContrastShade.entries.firstOrNull { it.name == o.optString("shade") } ?: d.shade,
        textScale = o.optDouble("textScale", d.textScale.toDouble()).toFloat().coerceIn(MIN_TEXT_SCALE, MAX_TEXT_SCALE)
    )
}

object ThemeStore {
    private const val PREFS = "aznd_theme"
    private const val KEY = "settings"

    /** The app follows the draft at most this often while a control is dragged (a throttle, so it updates live). */
    private const val COMMIT_DELAY_MS = 50L

    private val _settings = MutableStateFlow(ThemeSettings())

    /** The committed theme: what the whole app draws with. */
    val settings: StateFlow<ThemeSettings> = _settings.asStateFlow()

    private val _draft = MutableStateFlow(ThemeSettings())

    /** The theme as it is being edited: changes on every edit, and is committed to [settings] a moment after the last one, once the patterns it uses are baked. */
    val draft: StateFlow<ThemeSettings> = _draft.asStateFlow()

    private var prefs: Settings? = null

    internal var startupJson: JSONObject? = null
    private var cancelCommit: (() -> Unit)? = null
    private var commitScheduled = false
    private var waited = 0
    // Commits when the patterns the draft needs are baked; if they are not yet, looks again shortly (and gives up waiting after ~2 s,
    // the Applying screen covers what is left) so an edit is never left unapplied.
    private fun commitTask() {
        commitScheduled = false
        if (bakes.readyFor(_draft.value) || waited >= 20) { waited = 0; commitNow() }
        else { waited++; commitScheduled = true; cancelCommit = MainThread.postDelayed(100L) { commitTask() } }
    }

    private val _pending = MutableStateFlow(false)

    val pending: StateFlow<Boolean> = _pending.asStateFlow()

    // One thread, so the saves land in the order they were committed.
    private val saver = SerialExecutor()

    private var _bakes: ThemeBakes? = null

    /** The pattern / screen bakes given to [init]. */
    internal val bakes: ThemeBakes get() = _bakes ?: error("ThemeStore.init has not run")

    /** [initDecor] runs where the decor store used to be started (it needs the platform's context, so the caller supplies it). */
    fun init(settings: SettingsFactory, bakes: ThemeBakes, initDecor: () -> Unit) {
        if (prefs != null) return
        val p = settings.open(PREFS)
        prefs = p
        _bakes = bakes
        bakes.init()
        val saved = p.getStringOrNull(KEY)
        if (saved != null) {
            runCatching { themeFromJson(saved) }.getOrNull()?.let {
                _settings.value = it
                _draft.value = it
                startupJson = runCatching { JSONObject(saved) }.getOrNull()
            }
        }
        ThemeLibrary.init(settings)
        initDecor()
        startupJson = null
        publishDensity(_settings.value)
        val startDark = when (_settings.value.mode) {
            ThemeMode.LIGHT -> false
            ThemeMode.DARK -> true
            ThemeMode.SYSTEM -> bakes.systemDark()
        }
        bakes.setThemeRequired(bakes.themeSets(_settings.value, startDark))
        bakes.prewarm(_settings.value)
    }

    /** Hands the committed density to the spacing tokens, on the main thread. */
    private fun publishDensity(committed: ThemeSettings) {
        if (MainThread.isCurrent()) applyUiDensity(committed.density)
        else MainThread.post { applyUiDensity(committed.density) }
    }

    /** Changes the draft now and commits it within [COMMIT_DELAY_MS] (throttled, so the app follows a drag live). */
    fun update(transform: (ThemeSettings) -> ThemeSettings) {
        _draft.value = transform(_draft.value)
        _pending.value = _draft.value != _settings.value
        if (!commitScheduled) { commitScheduled = true; cancelCommit = MainThread.postDelayed(COMMIT_DELAY_MS) { commitTask() } }
    }

    /** Publishes the draft as the committed theme and saves it; the Applying screen (see [ThemeHost]) covers any baking it needs. */
    fun commitNow() {
        cancelCommit?.invoke(); cancelCommit = null; commitScheduled = false
        val next = _draft.value
        _pending.value = false
        if (next == _settings.value) return
        _settings.value = next
        val p = prefs
        saver.execute {
            if (p != null) p.putString(KEY, next.toJson())
            bakes.afterCommit(next)
        }
    }

    fun replace(next: ThemeSettings) {
        _draft.value = next
        commitNow()
    }

    internal fun adopt(next: ThemeSettings) {
        _draft.value = next
        _settings.value = next
        _pending.value = false
        val p = prefs
        saver.execute { p?.putString(KEY, next.toJson()) }
    }

    fun reset() {
        ThemeLibrary.select(ThemeLibrary.ID_CARBON)
        val def = ThemeLibrary.working.value
        replace(ThemeDerive.apply(ThemeSettings(), def, ThemeLibrary.baseOf(def.id), ThemeLibrary.shadeOf(def.id)))
    }
}
