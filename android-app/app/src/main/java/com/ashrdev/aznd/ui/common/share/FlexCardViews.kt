@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.ashrdev.aznd.ui.common.share

import com.ashrdev.aznd.ui.common.TaperLineControls
import com.ashrdev.aznd.ui.theme.BorderKind
import android.net.Uri
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import androidx.compose.runtime.Stable
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Shadow
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.ashrdev.aznd.ui.common.AppDialog
import com.ashrdev.aznd.ui.common.AppDialogSize
import com.ashrdev.aznd.ui.theme.ThemeDef
import com.ashrdev.aznd.ui.theme.ThemeStore
import com.ashrdev.aznd.ui.common.BarPage
import com.ashrdev.aznd.ui.common.FillCopySource
import com.ashrdev.aznd.ui.common.FillEditDialog
import com.ashrdev.aznd.ui.common.FontPicker
import com.ashrdev.aznd.ui.common.ReorderableItem
import com.ashrdev.aznd.ui.common.ScreenScaffold
import com.ashrdev.aznd.ui.common.dragReorderHandle
import com.ashrdev.aznd.ui.common.dragReorderOnLongPress
import com.ashrdev.aznd.ui.common.rememberImagePicker
import com.ashrdev.aznd.ui.common.rememberReorderState
import com.ashrdev.aznd.ui.common.rememberSubPageBar
import com.ashrdev.aznd.ui.common.saveImageToDevice
import com.ashrdev.aznd.ui.components.Button
import com.ashrdev.aznd.ui.components.Card
import com.ashrdev.aznd.ui.components.OutlinedButton
import com.ashrdev.aznd.ui.components.OutlinedTextField
import com.ashrdev.aznd.ui.streaks.StreakViewModel
import com.ashrdev.aznd.ui.theme.ContrastShade
import com.ashrdev.aznd.ui.theme.FillBase
import com.ashrdev.aznd.ui.theme.FillStyle
import com.ashrdev.aznd.ui.theme.GradientKind
import com.ashrdev.aznd.ui.theme.GradientSpec
import com.ashrdev.aznd.ui.theme.LocalAzndStyle
import com.ashrdev.aznd.ui.theme.ResolvedFill
import com.ashrdev.aznd.ui.theme.Space
import com.ashrdev.aznd.ui.theme.ThemeColor
import com.ashrdev.aznd.ui.theme.ThemeKind
import com.ashrdev.aznd.ui.theme.ThemeLibrary
import com.ashrdev.aznd.ui.theme.azndFill
import com.ashrdev.aznd.ui.workout.WorkoutViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt


@Composable
private fun FillEditEntry(
    title: String,
    baseColor: Int,
    fill: FillStyle,
    onChange: (Int, FillStyle) -> Unit,
    copyFrom: List<FillCopySource>,
    chooseBase: Boolean = true
) {
    var editing by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md)
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .height(56.dp)
                .clip(shape)
                .azndFill(ResolvedFill(Color(baseColor), fill), shape, preview = true)
                .border(1.dp, MaterialTheme.colorScheme.outline, shape)
        )
        OutlinedButton(onClick = { editing = true }) { Text("Edit") }
    }
    if (editing) {
        FillEditDialog(
            title = title,
            baseColor = baseColor,
            fill = fill,
            onChange = onChange,
            onDismiss = { editing = false },
            chooseBase = chooseBase,
            copyFrom = copyFrom
        )
    }
}

/**
 * The card, drawn by the same painter that makes the exported image. Its shape glides when the size or the
 * content's height changes (Free size follows the content) instead of snapping. [canvasModifier] takes
 * gestures; [overlay] draws on top, given the scale from card pixels to canvas pixels.
 */
@Composable
fun FlexPreview(
    spec: FlexSpec,
    content: FlexContent,
    assets: FlexAssets,
    plan: FlexPlan,
    boxHeight: Dp,
    modifier: Modifier = Modifier,
    canvasModifier: Modifier = Modifier,
    overlay: (DrawScope.(scale: Float) -> Unit)? = null,
    /** Read while drawing (so changes redraw without recomposing): blocks being held or gliding. */
    poses: (() -> FlexPoses?)? = null,
    /**
     * The tiling is being worked out (see [FlexVeil]): the card blurs (and dims, which older Android versions without
     * blur still show), "aznding" pulses over it, and it snaps back sharp when the new tiling is in.
     */
    veiled: Boolean = false,
    /**
     * Something is being resized by hand: the card takes its new shape at once, as the tiles do (an eased shape would
     * trail behind the content and the finger). Otherwise it eases into it with the tiles' glide (see FlexViewPage).
     */
    instantShape: Boolean = false,
    /**
     * Composables laid over the card (buttons on its tiles), given the scale from card pixels to canvas pixels. They sit
     * above the canvas, so only the pixels they cover stop taking the canvas's gestures.
     */
    foreground: (@Composable BoxScope.(scale: Float) -> Unit)? = null
) {
    // The height is what changes (Free size follows its content), so the height is eased, on the tiles' timing: the
    // card's edge then moves in step with the tiles gliding inside it (easing the width / height ratio would not).
    // It is read while laying out (below), so the glide re-measures the card without recomposing this function.
    val tall = animateFloatAsState(
        targetValue = plan.height / plan.width,
        animationSpec = if (instantShape) snap() else flexGlide(FLEX_GLIDE_RATIO),
        label = "flexTall"
    )
    // Into the blur smoothly, out of it at a snap.
    val veil by animateFloatAsState(
        targetValue = if (veiled) 1f else 0f,
        animationSpec = tween(if (veiled) VEIL_IN_MS.toInt() else VEIL_OUT_MS),
        label = "flexVeil"
    )
    BoxWithConstraints(
        modifier = modifier.height(boxHeight),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier.layout { m, c ->
                val t = tall.value
                val w = minOf(c.maxWidth.toFloat(), boxHeight.roundToPx() / t).roundToInt()
                val h = (w * t).roundToInt()
                val p = m.measure(Constraints.fixed(w, h))
                layout(w, h) { p.place(0, 0) }
            },
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (veil > 0.01f) Modifier.blur(VEIL_BLUR * veil) else Modifier)
                    .then(canvasModifier)
            ) {
                val k = size.width / plan.width
                drawIntoCanvas { canvas ->
                    val native = canvas.nativeCanvas
                    native.save()
                    native.clipRect(0f, 0f, size.width, size.height)
                    FlexPainter.draw(native, size.width, spec, content, assets, plan, poses?.invoke())
                    native.restore()
                }
                overlay?.invoke(this, k)
                if (veil > 0.01f) drawRect(Color.Black.copy(alpha = 0.28f * veil))
            }
            if (foreground != null) {
                BoxWithConstraints(modifier = Modifier.matchParentSize()) {
                    foreground(this, constraints.maxWidth.toFloat() / plan.width)
                }
            }
            if (veil > 0.01f) AzndingLabel(Modifier.alpha(veil))
        }
    }
}

/** "aznding": what the card says while its tiling is being worked out, pulsing gently. */
@Composable
private fun AzndingLabel(modifier: Modifier = Modifier) {
    val pulse = rememberInfiniteTransition(label = "aznding")
    val glow by pulse.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(520), RepeatMode.Reverse),
        label = "azndingGlow"
    )
    Text(
        "aznding",
        style = MaterialTheme.typography.titleLarge.copy(
            color = Color.White,
            letterSpacing = 1.5.sp,
            shadow = Shadow(Color.Black.copy(alpha = 0.6f), blurRadius = 12f)
        ),
        modifier = modifier.alpha(glow)
    )
}

/**
 * The veil over the card preview while a tiling change is worked out (a fit, a mode switch): up while
 * any job holds it. A job that is quick never raises it until its change is ready; then it comes up, the change is
 * made under it, and it stays up at least [VEIL_MIN_MS] in all. A job that takes long raises it after [VEIL_SLOW_MS].
 */
@Stable
internal class FlexVeil {
    var up by mutableStateOf(false)
        private set
    private var holders = 0

    fun raise(): Long {
        holders++
        up = true
        return System.currentTimeMillis()
    }

    /** Lowers the veil raised at [since], once it has been up [VEIL_MIN_MS]. */
    suspend fun lower(since: Long) {
        val left = VEIL_MIN_MS - (System.currentTimeMillis() - since)
        try {
            if (left > 0) delay(left)
        } finally {
            holders = (holders - 1).coerceAtLeast(0)
            up = holders > 0
        }
    }

    /** One tiling job: started with the job, [finish]ed with its change (or none). Its coroutine scope is [scope]. */
    inner class Run(scope: CoroutineScope) {
        private var since = -1L
        private val early = scope.launch {
            delay(VEIL_SLOW_MS)
            since = raise()
        }

        /** The job is done. [change], if any, is made under the veil (brought up first, if it is not up yet). */
        suspend fun finish(change: (() -> Unit)?) {
            early.cancel()
            if (change != null) {
                if (since < 0) {
                    since = raise()
                    delay(VEIL_IN_MS)
                }
                change()
            }
            if (since >= 0) {
                val s = since
                since = -1
                lower(s)
            }
        }
    }
}

/** The veil: how long it takes to come in, the least it stays up, how quickly it snaps away, and how blurred. */
private const val VEIL_IN_MS = 140L
private const val VEIL_MIN_MS = 500L
private const val VEIL_SLOW_MS = 120L
private const val VEIL_OUT_MS = 110
private val VEIL_BLUR = 14.dp

// ---------------------------------------------------------------------------------------------
// Look tools: starter looks, colours, text, spacing, panels, card shape
// ---------------------------------------------------------------------------------------------

/**
 * The poster-style row of the Style tool: "Plain" and every poster style as chips (a style with a theme brings its colours too,
 * and its chip has a wheel for the base colour). The styles are loaded off the main thread when it opens. One change is one undo
 * step through [style].
 */
@Composable
internal fun LookPosterStyleRow(st: FlexStyle, style: ((FlexStyle) -> FlexStyle) -> Unit) {
    val context = LocalContext.current
    var posterStyles by remember { mutableStateOf<List<FlexPosterStyle>?>(null) }
    LaunchedEffect(Unit) {
        posterStyles = withContext(Dispatchers.IO) {
            runCatching {
                val posterStyleStore = FlexPosterStyleStore(context)
                posterStyleStore.ensureShipped()
                posterStyleStore.all()
            }.getOrNull()
        }
    }
    // The poster style the poster uses; one that was deleted counts as Plain.
    val loaded = posterStyles
    val shownId = if (loaded == null) st.posterStyleId else st.posterStyleId?.takeIf { id -> loaded.any { it.id == id } }
    // The style chip whose base colour wheel is open.
    var styleWheel by remember { mutableStateOf<LookWheelTarget?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Style", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            com.ashrdev.aznd.ui.common.InfoButton(
                "A style sets text, font and decorations. Styles with a theme (Terminal, HTML) also set the colours; the others keep the " +
                    "colours from the palette or theme above. Make or edit styles in Settings, under Flex.",
                title = "Style"
            )
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(Space.md)) {
            item(key = "plain") {
                FlexStyleChip("Plain", null, shownId == null, st) { style { it.withPosterStyle(null) } }
            }
            items(loaded.orEmpty(), key = { it.id }) { posterStyle ->
                // A style with a theme brings its colours too, with its base colour on (the wheel on its chip
                // opens the base colour popup); one without keeps the poster's. One undo step.
                val styleTheme = posterStyle.theme
                val target = LookWheelTarget({ it.withPosterStyle(posterStyle) }, styleTheme?.accent ?: st.accent)
                Box {
                    FlexStyleChip(posterStyle.name, posterStyle, shownId == posterStyle.id, st) {
                        style { target.applied(it, styleTheme != null) }
                    }
                    if (styleTheme != null) LookWheelBadge(modifier = Modifier.align(Alignment.TopEnd)) { styleWheel = target }
                }
            }
        }
        styleWheel?.let { target -> LookBasePopup(st, target, onDismiss = { styleWheel = null }, onStyle = style) }
    }
}

/**
 * The layout section of the poster's Layout tool: layout mode, poster size (aspect) and card (module) size with its Reset.
 * [onStyle] hands over a transform of the style (one undo step); [onMode] switches the layout mode (the caller re-flows the poster).
 * [initiallyOpen] says whether the fold starts open (it is flat in the editor's panel). In Tiles mode
 * [onAutoAlign] (when given) puts a Best fit button right under the layout mode ([aligning]: it is working).
 */
@Composable
internal fun LookLayoutSection(
    st: FlexStyle,
    onStyle: ((FlexStyle) -> FlexStyle) -> Unit,
    onMode: (FlexLayoutMode) -> Unit,
    initiallyOpen: Boolean = false,
    onAutoAlign: (() -> Unit)? = null,
    aligning: Boolean = false,
    /** A smaller poster size that fits the content better (see [FlexPainter.suggestedAspect]): marked by a dot in the size picker. */
    suggestedAspect: FlexAspect? = null
) {
    val base = (st.moduleScale * 100).roundToInt()
    FlexFoldSection("Layout", "${st.layoutMode.label} · ${st.aspect.label} · modules $base%", initiallyOpen = initiallyOpen) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Layout mode", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            com.ashrdev.aznd.ui.common.InfoButton(
                FlexLayoutMode.entries.joinToString("\n\n") { "${it.label}: ${it.note}" },
                title = "Layout mode"
            )
        }
        FlexSegmented(FlexLayoutMode.entries, st.layoutMode, { it.label }) { picked -> onMode(picked) }
        if (onAutoAlign != null) {
            // Best fit arranges tiles: in Free mode it stays, dimmed, with the reason under it.
            val tiles = st.layoutMode == FlexLayoutMode.SPLIT
            OutlinedButton(onClick = onAutoAlign, enabled = tiles && !aligning, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(20.dp))
                Text(if (aligning) "Fitting…" else "Best fit", modifier = Modifier.padding(start = Space.sm))
            }
            if (!tiles) Text("Free places cards by hand", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DropdownField("Poster size", FlexAspect.entries, st.aspect, { it.label }, suggested = suggestedAspect) { picked ->
            onStyle { it.copy(aspect = picked) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.weight(1f)) {
                LabeledSlider(
                    "Card size",
                    "$base%",
                    st.moduleScale,
                    FLEX_MODULE_MIN..FLEX_MODULE_MAX,
                    default = FLEX_MODULE_DEFAULT,
                    toField = ::flexPercentToField,
                    fromField = ::flexPercentFromField
                ) { v -> onStyle { it.copy(moduleScale = (v * 20f).roundToInt() / 20f, moduleScaleSet = true) } }
            }
            // Auto puts the slider back to the default size.
            if (st.moduleScaleSet) {
                TextButton(onClick = { onStyle { it.copy(moduleScale = FLEX_MODULE_DEFAULT, moduleScaleSet = false) } }) { Text("Reset") }
            }
        }
    }
}

/**
 * The text section: the font and the size of one kind of text ([type]; null is "All text", which moves every kind together and keeps their
 * ratios, its slider showing their mean). A size is a request: the cards give up room for it ([max] is the most the poster can take now,
 * marked on the track; [onSize] keeps the value at or under it).
 */
@Composable
internal fun LookTextSection(
    st: FlexStyle,
    onStyle: ((FlexStyle) -> FlexStyle) -> Unit,
    type: FlexTextType? = null,
    onType: (FlexTextType?) -> Unit = {},
    max: Float? = null,
    onSize: (FlexTextType?, Float) -> Unit = { _, _ -> }
) {
    val value = if (type == null) st.text.mean else st.text.of(type)
    FlexFoldSection("Text", "${st.font.label} · ${if (st.text.isDefault) "100%" else "sized"}") {
        FontPicker("Font", st.font, { picked -> if (picked != null) onStyle { it.copy(font = picked) } }, carousel = true)
        // Six kinds fit a row of chips (swipe for the rest): one tap picks what the one slider below sizes.
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            (listOf<FlexTextType?>(null) + FlexTextType.entries).forEach { t ->
                FlexChip(selected = t == type, onClick = { onType(t) }, label = t?.label ?: "All text")
            }
        }
        LabeledSlider(
            "Size",
            "${(value * 100).roundToInt()}%",
            value,
            FLEX_TEXT_MIN..FLEX_TEXT_MAX,
            onDoubleTap = { if (type == null) onStyle { it.copy(text = FlexTextScales()) } else onSize(type, 1f) },
            toField = ::flexPercentToField,
            fromField = ::flexPercentFromField,
            mark = max
        ) { v -> onSize(type, v) }
    }
}

/** The spacing section: one padding value, or margins, gap and panel padding set apart. */
@Composable
internal fun LookSpacingSection(st: FlexStyle, onStyle: ((FlexStyle) -> FlexStyle) -> Unit) {
    FlexFoldSection(
        "Spacing",
        if (st.marginsLinked) "Padding ${st.padding}"
        else "Margins ${st.padding} × ${st.paddingV} · gap ${st.spacing} · panels ${st.panelPadding}"
    ) {
        // One value by default: the edge margin, the gap between tiles and the panels' inner padding (the corner radius is not counted).
        if (st.marginsLinked) {
            LabeledSlider("Padding", "${st.padding}", st.padding.toFloat(), 8f..160f, 37, default = FLEX_PADDING_DEFAULT.toFloat()) { v ->
                onStyle { it.withPadding(grid4(v).roundToInt()) }
            }
        } else {
            // One slider at a time: the chips pick which spacing it sets (each chip shows its value).
            var part by rememberSaveable { mutableStateOf(0) }
            val parts = if (st.panel != FlexPanel.NONE) 4 else 3
            val chosen = part.coerceIn(0, parts - 1)
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                FlexChip(chosen == 0, { part = 0 }, "Sides ${st.padding}")
                FlexChip(chosen == 1, { part = 1 }, "Top and bottom ${st.paddingV}")
                FlexChip(chosen == 2, { part = 2 }, "Gap ${st.spacing}")
                if (parts == 4) FlexChip(chosen == 3, { part = 3 }, "Panels ${st.panelPadding}")
            }
            when (chosen) {
                0 -> LabeledSlider("Side margins", "${st.padding}", st.padding.toFloat(), 8f..160f, 37, default = FLEX_PADDING_DEFAULT.toFloat()) { v ->
                    onStyle { it.copy(padding = grid4(v).roundToInt()) }
                }
                1 -> LabeledSlider("Top and bottom margins", "${st.paddingV}", st.paddingV.toFloat(), 8f..160f, 37, default = FLEX_PADDING_DEFAULT.toFloat()) { v ->
                    onStyle { it.copy(paddingV = grid4(v).roundToInt()) }
                }
                2 -> LabeledSlider("Gap between tiles", "${st.spacing}", st.spacing.toFloat(), 0f..80f, 19, default = FLEX_PADDING_DEFAULT.toFloat()) { v ->
                    onStyle { it.copy(spacing = grid4(v).roundToInt()) }
                }
                else -> LabeledSlider("Panel padding", "${st.panelPadding}", st.panelPadding.toFloat(), 8f..80f, 17, default = FLEX_PADDING_DEFAULT.toFloat()) { v ->
                    onStyle { it.copy(panelPadding = grid4(v).roundToInt()) }
                }
            }
        }
        SwitchRow("Set margins separately", !st.marginsLinked) { on ->
            // Turning it off puts every spacing back to the one Padding value.
            onStyle { if (on) it.copy(marginsLinked = false) else it.withPadding(it.padding) }
        }
    }
}

/** The app theme's elements, for the Copy button of the fill dialogs (remembered for the current app theme). */
@Composable
internal fun rememberLookThemeSources(): List<FillCopySource> {
    val app = LocalAzndStyle.current
    return remember(app) {
        ThemeColor.entries.map { e ->
            val resolved = app.fill(e)
            FillCopySource(e.label, resolved.base.toArgb(), resolved.style)
        }
    }
}

/**
 * The starter chips of the Style tool: the system theme and the palettes in one row, then "App theme presets" and its row.
 * A tap on a chip applies the look through [onStyle] (one transform = one undo step). A look that has a
 * base colour (every palette, a style with a theme, an app theme that follows its base) is applied with it ON, the base
 * being the look's own accent, and its chip shows a colour wheel like the app's theme tiles: the wheel opens a small popup
 * to pick the base colour, the shade and whether greys are tinted. Reused by the style editor's Theme page.
 * [current] is the style being edited (its base, shade and tint start the popup, so a base the person chose follows them).
 */
@Composable
internal fun LookStarterRows(onStyle: ((FlexStyle) -> FlexStyle) -> Unit, current: FlexStyle) {
    val app = LocalAzndStyle.current
    val themes by ThemeLibrary.themes.collectAsState()
    val appSettings by ThemeStore.draft.collectAsState()
    // The look whose wheel is open: how it is applied to a style (without a base colour yet) and its own accent.
    var wheel by remember { mutableStateOf<LookWheelTarget?>(null) }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(Space.md)) {
        item {
            // The app's own theme: screen fill, card fill, borders, corners and colours carry over.
            val look = remember(app) { FlexStyle().withAppTheme(app).shown() }
            val followsBase = themes.firstOrNull { it.id == appSettings.themeId }?.followsBaseColour() == true
            val target = LookWheelTarget({ it.withAppTheme(app) }, look.accent)
            LookChip(
                "System theme", ResolvedFill(Color(look.bgA), look.backgroundFill()), look.accent,
                onClick = { onStyle { target.applied(it, followsBase) } },
                onWheel = if (followsBase) ({ wheel = target }) else null
            )
        }
        items(FlexPalettes.all) { p ->
            val look = remember(p) { FlexStyle().withPalette(p).shown() }
            val fill = ResolvedFill(
                Color(look.bgA),
                FillStyle.ofGradient(GradientSpec.of(GradientKind.LINEAR, 135, look.bgA, look.bgB))
            )
            val target = LookWheelTarget({ it.withPalette(p) }, p.accent)
            LookChip(p.label, fill, look.accent, onClick = { onStyle { target.applied(it, true) } }, onWheel = { wheel = target })
        }
    }
    Text("App theme presets", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(Space.md)) {
        items(themes.filter { it.kind != ThemeKind.WALLPAPER }) { def ->
            // The app's own rendering of the theme: the user's base colour and shade for it (read here so a change re-keys the
            // remember), in the app's light or dark.
            val themeBase = ThemeLibrary.baseOf(def.id)
            val themeShade = ThemeLibrary.shadeOf(def.id)
            val presetStyle = remember(def, app, themeBase, themeShade) { appStyleOfTheme(def, app) }
            val look = remember(presetStyle) { FlexStyle().withAppTheme(presetStyle).shown() }
            val followsBase = def.followsBaseColour()
            val target = LookWheelTarget({ it.withAppTheme(presetStyle) }, look.accent)
            LookChip(
                def.name, ResolvedFill(Color(look.bgA), look.backgroundFill()), look.accent,
                onClick = { onStyle { target.applied(it, followsBase) } },
                onWheel = if (followsBase) ({ wheel = target }) else null
            )
        }
    }
    wheel?.let { target ->
        LookBasePopup(current, target, onDismiss = { wheel = null }, onStyle = onStyle)
    }
}

/** True when the app theme follows a base colour the person picks (mono themes, and templates marked variable). */
private fun ThemeDef.followsBaseColour(): Boolean = kind == ThemeKind.MONO || (kind == ThemeKind.TEMPLATE && variable)

/**
 * One starter look as the wheel popup needs it: [apply] puts the look on a style, [accent] is its own accent (the colour
 * its base starts as). A look with a base is put on with the base ON, equal to the accent, so the wheel works at once.
 */
internal class LookWheelTarget(val apply: (FlexStyle) -> FlexStyle, val accent: Int) {
    /** [style] with the look on, its base colour on ([withBase]) when [hasBase] says the look has one, off otherwise. */
    fun applied(style: FlexStyle, hasBase: Boolean): FlexStyle {
        val look = apply(style.copy(baseColor = null))
        // A look that brings its own base colour (a style's theme) keeps it.
        return if (hasBase && look.baseColor == null) look.withBase(look.accent) else look
    }

    /** [style] with the look on and base colour [base] on, shaded the [shade] way, greys tinted or not. */
    fun appliedWith(style: FlexStyle, base: Int, shade: ContrastShade, tint: Boolean): FlexStyle {
        val look = applied(style, true)
        return look.copy(baseColor = base, baseShade = shade, baseTintGreys = tint)
    }
}

/**
 * The base colour popup of a starter chip (an [AppDialog] COMPACT): a colour picker, Shade (Tone / Opacity / Saturation)
 * and Tint greys. Done applies the look with that base; "No base" applies the look with none. The colour starts as the
 * base the person already has, else the look's own accent.
 */
@Composable
private fun LookBasePopup(
    current: FlexStyle,
    target: LookWheelTarget,
    onDismiss: () -> Unit,
    onStyle: ((FlexStyle) -> FlexStyle) -> Unit
) {
    val start = current.baseColor ?: target.accent
    val hsv = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(start, it) } }
    var hue by remember { mutableStateOf(hsv[0]) }
    var sat by remember { mutableStateOf(hsv[1]) }
    var value by remember { mutableStateOf(hsv[2]) }
    var shade by remember { mutableStateOf(current.baseShade) }
    var tint by remember { mutableStateOf(current.baseTintGreys) }
    val picked = android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, value))
    AppDialog(
        title = "Base colour",
        onDismiss = onDismiss,
        size = AppDialogSize.COMPACT,
        info = "Turns every colour of the look to one base colour, the way the app's themes follow theirs. " +
            "Tone keeps each colour's brightness, saturation and hue offset. Opacity uses the base at less opacity. " +
            "Saturation keeps the base hue and greys the colour out. Tint greys gives greys the base hue.",
        actions = {
            TextButton(onClick = {
                onStyle { target.applied(it, false) }
                onDismiss()
            }) { Text("No base") }
            Button(onClick = {
                onStyle { target.appliedWith(it, picked, shade, tint) }
                onDismiss()
            }) { Text("Done") }
        }
    ) {
        BaseColourSquare(hue, sat, value) { h, s, v ->
            hue = h
            sat = s
            value = v
        }
        FlexSegmented(ContrastShade.entries, shade, { it.label }) { shade = it }
        SwitchRow("Tint greys", tint) { tint = it }
    }
}

/** A saturation / brightness square with a hue bar under it, in a popup. [onChange] gets hue, saturation, brightness. */
@Composable
private fun BaseColourSquare(hue: Float, sat: Float, value: Float, onChange: (Float, Float, Float) -> Unit) {
    val hues = remember { List(7) { Color.hsv((it * 60f) % 360f, 1f, 1f) } }
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(144.dp)
            .clip(shape)
            .pointerInput(hue) {
                detectTapGestures { o ->
                    onChange(hue, (o.x / size.width).coerceIn(0f, 1f), 1f - (o.y / size.height).coerceIn(0f, 1f))
                }
            }
            .pointerInput(hue) {
                detectDragGestures { change, _ ->
                    change.consume()
                    val o = change.position
                    onChange(hue, (o.x / size.width).coerceIn(0f, 1f), 1f - (o.y / size.height).coerceIn(0f, 1f))
                }
            }
            .drawBehind {
                drawRect(Brush.horizontalGradient(listOf(Color.White, Color.hsv(hue, 1f, 1f))))
                drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                val c = androidx.compose.ui.geometry.Offset(sat * size.width, (1f - value) * size.height)
                drawCircle(Color.Black, 11.dp.toPx(), c, style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
                drawCircle(Color.White, 9.dp.toPx(), c, style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
            }
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(32.dp)
            .clip(shape)
            .pointerInput(sat, value) {
                detectTapGestures { o -> onChange((o.x / size.width).coerceIn(0f, 1f) * 360f, sat, value) }
            }
            .pointerInput(sat, value) {
                detectDragGestures { change, _ ->
                    change.consume()
                    onChange((change.position.x / size.width).coerceIn(0f, 1f) * 360f, sat, value)
                }
            }
            .drawBehind {
                drawRect(Brush.horizontalGradient(hues))
                val x = hue / 360f * size.width
                drawCircle(Color.Black, 13.dp.toPx(), androidx.compose.ui.geometry.Offset(x, size.height / 2f), style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
                drawCircle(Color.White, 11.dp.toPx(), androidx.compose.ui.geometry.Offset(x, size.height / 2f), style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
            }
    )
}

/**
 * The colour wheel badge of a look that has a base colour: the same round hue sweep as the app's theme tiles, in the
 * corner of a 48 dp touch target.
 */
@Composable
internal fun LookWheelBadge(modifier: Modifier = Modifier, onClick: () -> Unit) {
    val hues = remember { List(7) { Color.hsv((it * 60f) % 360f, 1f, 1f) } }
    Box(
        modifier = modifier
            .size(48.dp)
            .clickable(onClick = onClick)
            .semantics { contentDescription = "Base colour" },
        contentAlignment = Alignment.TopEnd
    ) {
        Canvas(modifier = Modifier.padding(Space.xs).size(20.dp)) {
            drawCircle(Brush.sweepGradient(hues))
            drawCircle(
                color = Color.White.copy(alpha = 0.8f),
                radius = size.minDimension / 2f - 0.5.dp.toPx(),
                style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx())
            )
        }
    }
}

/**
 * One round starter chip: a swatch of the fill with the accent dot on it, and its name. [onWheel] non-null: the look has
 * a base colour, and the colour wheel badge sits on the swatch's corner (tapping it calls [onWheel], the rest of the chip [onClick]).
 */
@Composable
internal fun LookChip(label: String, fillOf: ResolvedFill, accent: Int, onClick: () -> Unit, onWheel: (() -> Unit)? = null) {
    Box {
        Column(
            modifier = Modifier
                .clip(MaterialTheme.shapes.small)
                .clickable(onClick = onClick)
                .padding(Space.xs),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .azndFill(fillOf, CircleShape, preview = true)
                    .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(Color(accent))
                )
            }
            Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
        // The wheel sits in the chip's upper right corner; its 48 dp target takes the swatch's right half.
        if (onWheel != null) LookWheelBadge(modifier = Modifier.align(Alignment.TopEnd), onClick = onWheel)
    }
}

// ---------------------------------------------------------------------------------------------
// Reusable look sections (the editor's poster tool panels, and the style editor's Theme page). Each is one fold section card; [onStyle] takes
// a transform of the style (one call = one undo step).
// ---------------------------------------------------------------------------------------------

/**
 * The background section: solid / gradient / photo and the settings of the one picked. With [allowPhoto] false (a style's
 * theme has no photo) the photo choice is left out. [hasDefaultPhoto] and [onPickPhoto] matter only with a photo.
 */
@Composable
internal fun LookBackgroundSection(
    st: FlexStyle,
    onStyle: ((FlexStyle) -> FlexStyle) -> Unit,
    themeSources: List<FillCopySource>,
    allowPhoto: Boolean = true,
    hasDefaultPhoto: Boolean = false,
    onPickPhoto: () -> Unit = {}
) {
    FlexFoldSection("Background", st.bgMode.label) {
        FlexSegmented(if (allowPhoto) FlexBgMode.entries else FlexBgMode.entries.filter { it != FlexBgMode.PHOTO }, st.bgMode, { it.label }) { picked -> onStyle { it.copy(bgMode = picked) } }
        if (st.bgMode != FlexBgMode.PHOTO || !allowPhoto) {
            // Solid or gradient, with its patterns: edited right here. Solid / Gradient is the chips above.
            FillEditEntry(
                title = "Colour",
                baseColor = st.bgA,
                fill = st.backgroundFill(),
                chooseBase = false,
                onChange = { color, fill ->
                    onStyle { s ->
                        if (fill.base == FillBase.GRADIENT) {
                            val stops = fill.gradient.cleanStops()
                            s.copy(
                                bgA = stops.first().color,
                                bgB = stops.last().color,
                                gradientAngle = fill.gradient.angle,
                                bgGradient = fill.gradient,
                                bgPatterns = fill.patterns
                            )
                        } else {
                            s.copy(bgA = color, bgPatterns = fill.patterns)
                        }
                    }
                },
                copyFrom = themeSources
            )
        } else {
            val hasPhoto = st.photoUri != null || hasDefaultPhoto
            if (!hasPhoto) {
                Text("No photo yet. Choose one to use as the background.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = onPickPhoto) {
                    Icon(Icons.Default.PhotoCamera, contentDescription = null)
                    Spacer(modifier = Modifier.width(Space.sm))
                    Text("Choose photo")
                }
                if (st.photoUri != null) {
                    TextButton(onClick = { onStyle { it.copy(photoUri = null) } }) { Text("Clear") }
                }
            }
            if (hasPhoto) {
                FlexRotateBar(
                    turns = st.photoTurns,
                    straighten = st.photoStraighten,
                    flipH = st.photoFlipH,
                    onTurns = { d -> onStyle { it.withPhotoTurn(right = d > 0) } },
                    onStraighten = { v -> onStyle { it.copy(photoStraighten = v) } },
                    onFlip = { onStyle { it.copy(photoFlipH = !it.photoFlipH) } },
                    onReset = { onStyle { it.copy(photoTurns = 0, photoStraighten = 0f, photoFlipH = false) } }
                )
            }
            LabeledSlider("Blur", "${(st.photoBlur * 100).roundToInt()}%", st.photoBlur, 0f..1f, default = FlexStyle().photoBlur, toField = ::flexPercentToField, fromField = ::flexPercentFromField) { v ->
                onStyle { it.copy(photoBlur = v) }
            }
            LabeledSlider("Darken", "${(st.photoDim * 100).roundToInt()}%", st.photoDim, 0f..0.9f, default = FlexStyle().photoDim, toField = ::flexPercentToField, fromField = ::flexPercentFromField) { v ->
                onStyle { it.copy(photoDim = v) }
            }
        }
    }
}

/** The colours section: text, accent and panel colour. */
@Composable
internal fun LookColoursSection(st: FlexStyle, onStyle: ((FlexStyle) -> FlexStyle) -> Unit) {
    FlexFoldSection("Colours", "Text, accent and panels") {
        ColorRow("Text", st.textColor) { c -> onStyle { it.copy(textColor = c) } }
        ColorRow("Accent", st.accent) { c -> onStyle { it.copy(accent = c) } }
        ColorRow("Panels", st.panelColor) { c -> onStyle { it.copy(panelColor = c) } }
    }
}

/** The panels section: kind, opacity and colour, border, corner radius. */
@Composable
internal fun LookPanelsSection(
    st: FlexStyle,
    onStyle: ((FlexStyle) -> FlexStyle) -> Unit,
    themeSources: List<FillCopySource>
) {
    FlexFoldSection("Panels", st.panel.label) {
        FlexSegmented(FlexPanel.entries, st.panel, { it.label }) { picked -> onStyle { it.copy(panel = picked) } }
        if (st.panel == FlexPanel.FILLED) {
            // The slider stops at 60% for the see-through look; a themed panel can be fully opaque.
            LabeledSlider("Opacity", "${(st.panelAlpha * 100).roundToInt()}%", st.panelAlpha, 0.04f..1f, default = FlexStyle().panelAlpha, toField = ::flexPercentToField, fromField = ::flexPercentFromField) { v ->
                onStyle { it.copy(panelAlpha = v) }
            }
            FillEditEntry(
                title = "Panel colour",
                baseColor = st.panelColor,
                fill = st.panelFill,
                onChange = { color, fill -> onStyle { it.copy(panelColor = color, panelFill = fill) } },
                copyFrom = themeSources
            )
        }
        if (st.panel != FlexPanel.NONE) {
            Text("Panel border", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlexSegmented(BorderKind.entries, st.panelBorderKind, { it.label }) { picked -> onStyle { it.copy(panelBorderKind = picked) } }
        } else {
            SwitchRow("Separator lines between tiles", st.panelBorderKind == BorderKind.LINE) { on ->
                onStyle { it.copy(panelBorderKind = if (on) BorderKind.LINE else BorderKind.OUTLINE) }
            }
        }
        if (st.panel != FlexPanel.NONE || st.panelBorderKind == BorderKind.LINE) {
            val line = st.panelBorderKind == BorderKind.LINE
            LabeledSlider(
                if (line) "Line thickness" else "Border",
                if (st.panelBorderWidth == 0) "default" else "${st.panelBorderWidth}",
                st.panelBorderWidth.toFloat(), 0f..24f,
                default = 0f
            ) { v -> onStyle { it.copy(panelBorderWidth = v.roundToInt()) } }
            if (st.panelBorderWidth > 0 || line) {
                ColorRow(if (line) "Line colour" else "Panel border colour", st.panelBorderColor) { c -> onStyle { it.copy(panelBorderColor = c) } }
            }
            // Separator lines and outline strokes can be dashed; a filled panel's edge stays solid.
            if (line || st.panel == FlexPanel.OUTLINE) {
                FlexDashControls(st.panelBorderDash) { d -> onStyle { it.copy(panelBorderDash = d) } }
            }
        }
        if (st.panel != FlexPanel.NONE) {
            LabeledSlider("Corner radius", "${st.panelRadius}", st.panelRadius.toFloat(), 0f..80f, default = FlexStyle().panelRadius.toFloat()) { v ->
                onStyle { it.copy(panelRadius = v.roundToInt()) }
            }
        }
    }
}

/**
 * The poster section: corner radius and border, and (with [withWatermark]) the watermark switch, text and position.
 * A style's theme uses it with [withWatermark] false.
 */
@Composable
internal fun LookPosterSection(
    st: FlexStyle,
    onStyle: ((FlexStyle) -> FlexStyle) -> Unit,
    withWatermark: Boolean = true
) {
    FlexFoldSection(
        "Poster",
        if (withWatermark) "Corners ${st.cardRadius} · watermark ${if (st.watermark) st.watermarkAlign.label.lowercase() else "off"}"
        else "Corners ${st.cardRadius} · border ${if (st.borderWidth == 0) "off" else "${st.borderWidth}"}"
    ) {
        LabeledSlider("Corner radius", "${st.cardRadius}", st.cardRadius.toFloat(), 0f..160f, default = FlexStyle().cardRadius.toFloat()) { v ->
            onStyle { it.copy(cardRadius = v.roundToInt()) }
        }
        Text("Poster border", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlexSegmented(BorderKind.entries, st.borderKind, { it.label }) { picked -> onStyle { it.copy(borderKind = picked) } }
        val cardLine = st.borderKind == BorderKind.LINE
        LabeledSlider(if (cardLine) "Line thickness" else "Border", if (st.borderWidth == 0) "off" else "${st.borderWidth}", st.borderWidth.toFloat(), 0f..48f, default = 0f) { v ->
            onStyle { it.copy(borderWidth = v.roundToInt()) }
        }
        if (st.borderWidth > 0) {
            ColorRow(if (cardLine) "Line colour" else "Border colour", st.borderColor) { c -> onStyle { it.copy(borderColor = c) } }
        }
        if (withWatermark) {
            SwitchRow("Watermark", st.watermark) { on -> onStyle { it.copy(watermark = on) } }
            if (st.watermark) {
                OutlinedTextField(
                    value = st.watermarkText,
                    onValueChange = { text -> onStyle { it.copy(watermarkText = text.take(40)) } },
                    label = { Text("Watermark text") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Watermark position", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlexSegmented(FlexAlign.entries, st.watermarkAlign, { it.label }) { picked -> onStyle { it.copy(watermarkAlign = picked) } }
            }
        }
    }
}

/** The background photo turned a quarter on screen ([right] clockwise); a mirrored photo is stored as turning the other way (mirror comes after the turn). */
internal fun FlexStyle.withPhotoTurn(right: Boolean): FlexStyle {
    val stored = if (photoFlipH) !right else right
    return copy(photoTurns = Math.floorMod(photoTurns + if (stored) 1 else -1, 4))
}

/** True when a line border is in use (between tiles or across the poster), so [LookLineShapeSection] has something to shape. */
internal fun FlexStyle.usesLineShape(): Boolean =
    panelBorderKind == BorderKind.LINE || (borderKind == BorderKind.LINE && borderWidth > 0)

/** The line shape section (show it only when [usesLineShape]). */
@Composable
internal fun LookLineShapeSection(st: FlexStyle, onStyle: ((FlexStyle) -> FlexStyle) -> Unit) {
    FlexFoldSection("Line shape", "${st.lineTaper.shape.label} · ${st.lineTaper.region.label}") {
        TaperLineControls(st.lineTaper, MaterialTheme.colorScheme.onSurface) { t -> onStyle { it.copy(lineTaper = t) } }
    }
}
