@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.ashrdev.aznd.ui.common.share

import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import com.ashrdev.aznd.ui.common.TaperLineControls
import com.ashrdev.aznd.ui.theme.BorderKind
import android.net.Uri
import androidx.activity.compose.BackHandler
import com.ashrdev.aznd.ui.components.AlertDialog
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Palette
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.ashrdev.aznd.ui.common.BackStep
import com.ashrdev.aznd.ui.common.FillCopySource
import com.ashrdev.aznd.ui.common.FillEditor
import com.ashrdev.aznd.ui.common.ReorderableItem
import com.ashrdev.aznd.ui.common.BarPage
import com.ashrdev.aznd.ui.common.ScreenScaffold
import com.ashrdev.aznd.ui.common.isRailLayout
import com.ashrdev.aznd.ui.common.tiling.TileTree
import com.ashrdev.aznd.ui.common.rememberSubPageBar
import com.ashrdev.aznd.ui.common.dragReorderHandle
import com.ashrdev.aznd.ui.common.dragReorderOnLongPress
import com.ashrdev.aznd.ui.common.rememberImagePicker
import com.ashrdev.aznd.ui.common.rememberReorderState
import com.ashrdev.aznd.ui.common.saveImageToDevice
import com.ashrdev.aznd.ui.components.Button
import com.ashrdev.aznd.ui.components.Card
import com.ashrdev.aznd.ui.components.OutlinedButton
import com.ashrdev.aznd.ui.components.OutlinedTextField
import com.ashrdev.aznd.ui.streaks.StreakViewModel
import com.ashrdev.aznd.ui.theme.FillBase
import com.ashrdev.aznd.ui.theme.FillStyle
import com.ashrdev.aznd.ui.theme.GradientKind
import com.ashrdev.aznd.ui.theme.GradientSpec
import com.ashrdev.aznd.ui.theme.LocalAzndStyle
import com.ashrdev.aznd.ui.theme.ResolvedFill
import com.ashrdev.aznd.ui.theme.Space
import com.ashrdev.aznd.ui.theme.ThemeColor
import com.ashrdev.aznd.ui.theme.ThemePresets
import com.ashrdev.aznd.ui.theme.azndFill
import com.ashrdev.aznd.ui.theme.azndStyleOf
import com.ashrdev.aznd.ui.workout.WorkoutViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt


/** Left to right: how the poster looks, the poster itself, its list of cards. Opens on the middle one. */
private const val FIT_DELAY_MS = 600L

/** How often an engine fix looks whether the finger has lifted. */
private const val FINGER_POLL_MS = 50L

/** The longest an engine fix waits for a finger to lift. */
private const val FINGER_WAIT_MAX_MS = 5000L

/** Text sizes (a slider) that come this close together are one change: the plan, the room and the arranging wait for the pause. */
private const val TEXT_IDLE_MS = 150L

/** A plan waits this long for a newer change (a slider's tick) before it is made; the plan on screen stays meanwhile. */
private const val PLAN_PAUSE_MS = 30L

/** The editor's pages, left to right; it opens on the Poster. */
private val FlexEditorPages = listOf(
    BarPage("Look", Icons.Default.Palette),
    BarPage("Poster", Icons.Default.Dashboard),
    BarPage("Cards", Icons.Default.Widgets)
)
private const val PAGE_LOOK = 0
private const val PAGE_POSTER = 1
private const val PAGE_CARDS = 2

/**
 * The block as far as the layout fit cares: zoom, move and the box in free mode do not change a tile's shape, so they
 * are left out. A free crop does change it (the tile takes the crop's shape), so its crop counts while the block is in
 * free crop mode and is left out (reset to the whole photo) in every other mode, where it has no effect.
 */
private fun fitBlockOf(b: FlexBlock): FlexBlock {
    val plain = b.copy(photoZoom = 1f, photoX = 0.5f, photoY = 0.5f, freeX = 0f, freeY = 0f, freeW = 0f, freeH = 0f)
    return if (b.photoRatio == FLEX_PHOTO_FREE) plain else plain.copy(cropL = 0f, cropT = 0f, cropR = 1f, cropB = 1f)
}

private fun fitKeyOf(spec: FlexSpec): Any {
    val st = spec.style
    val blocks = spec.blocks.sortedBy { it.id }.map { fitBlockOf(it) }
    return listOf(
        blocks, st.aspect, st.moduleScale, st.text, st.font, st.padding, st.paddingV, st.spacing, st.panelPadding, st.panel,
        st.watermark && st.watermarkText.isNotBlank(), st.posterStyleId, FlexPosterStyles.stamp(st.posterStyleId)
    )
}

/**
 * [fitKeyOf] without the sizes a slider sets (the text sizes and the Card size): a slider never sets off the automatic re-tiling after a
 * pause. The text sizes are arranged for by their own fit (see the Text effect in [FlexPresetEditor]), the Card size by the plan itself.
 */
private fun rescueKeyOf(spec: FlexSpec): Any =
    fitKeyOf(spec.copy(style = spec.style.copy(moduleScale = FLEX_MODULE_DEFAULT, text = FlexTextScales())))

/** A plan with what it was made for: [shape] is the layout shape ([layoutShapeOf]) of [spec], which the plan is of. */
private class PlanFor(val shape: FlexSpec, val spec: FlexSpec, val plan: FlexPlan)

/** [sp] with the text size of [type] (null: every kind, keeping their ratios, so that they average [v]) set to [v]. */
private fun withTextSize(sp: FlexSpec, type: FlexTextType?, v: Float): FlexSpec {
    val t = sp.style.text
    val next = if (type == null) t.times(v / t.mean.coerceAtLeast(0.01f)) else t.sized(type, v)
    return sp.copy(style = sp.style.copy(text = next))
}

/**
 * [sp] with the fields that only colour or fade the poster set to their defaults: two specs with the same result lay out
 * the same, so the plan of one is the plan of the other. Everything that can change a size, a wrap or a position stays.
 */
private fun layoutShapeOf(sp: FlexSpec): FlexSpec {
    val d = FlexStyle()
    return sp.copy(
        style = sp.style.copy(
            bgA = d.bgA, bgB = d.bgB, gradientAngle = d.gradientAngle, bgGradient = d.bgGradient, bgPatterns = d.bgPatterns,
            photoBlur = d.photoBlur, photoDim = d.photoDim, textColor = d.textColor, accent = d.accent,
            panelColor = d.panelColor, panelAlpha = d.panelAlpha, panelFill = d.panelFill,
            panelBorderColor = d.panelBorderColor, borderColor = d.borderColor, watermarkAlign = d.watermarkAlign
        )
    )
}

/** What the editor is for: [EDIT] changes a preset on sample data; [USE] shows a preset with the person's real data. */
internal enum class FlexEditorMode { EDIT, USE }

/** What decides the data the poster needs: the cards, their kind, count and choices. Layout and look changes are not in it. */
private fun contentKeyOf(spec: FlexSpec): Any =
    spec.blocks.map { listOf(it.id, it.type, it.enabled, it.limit, it.stat, it.keys, it.graph, it.time, it.focus, it.measure, it.cal) }

/**
 * The preset editor: the poster maker for one [FlexCardPreset]. At the top the bar has Undo and Redo, and (editing) Discard and Save,
 * or (Use screen) Share and More; a tap on the title renames the preset. Three pages swipe sideways (the bottom bar's tabs follow
 * them, Poster first): Look, Poster, Cards.
 * Look: the poster shown on top (pinch to zoom, nothing else) and under it the poster tool strip (Style, Colours, Layout, Text,
 * Spacing); a tool opens one small panel between the poster and the strip (a header with the tool's name, a reset arrow that puts
 * only that tool's style fields back to the defaults, and Done), opening at a peek, its handle pulled to half or the whole area and
 * pulled down it closes.
 * Poster: the live poster (tap, drag and pinch it; a double tap on a Title or Text card opens its text) with one round floating
 * button (Best fit, or Tile it in a Free poster); on the selected card a pill with Duplicate and Delete (Delete is at once, with an
 * Undo bar) and the strip of that card's tools (Data, Inside, Content, Dates, Style, Layout, whichever it has, and Nudge, the move
 * and resize pads), led by a chip with the card's name (and "In Before / after" to go up to the container), with the same one panel.
 * With no card selected there is no strip. Selecting a card opens no panel; another card keeps the open tool if it has it.
 * Cards: Add at the head over the list of the poster's cards (see [FlexCardsPage]); Add opens the Add view in place, and picking a
 * card or adding one goes to the Poster page with it selected.
 * The pages swipe except on the Poster page while a card is selected on a Free poster, while a card or a resize is being dragged,
 * and while a panel's handle is held. It works on sample content, so every card shows something. Save stores the preset (a new one
 * asks for its name first); leaving with unsaved changes asks first. Back goes one step: the open panel, the Add view, the selected
 * card (a card inside a container goes to the container), a side page back to Poster, the screen.
 * [initial] is null for a new preset (it starts from the blank card), else the preset to edit; one with an id of 0 or
 * less is not stored yet.
 *
 * In [FlexEditorMode.USE] (the Use screen) the same editor shows the real data: [initialBindings] are the person's
 * choices (see [FlexBindings]) and the poster's content comes from [loadBoundContent]. The editor holds two specs:
 * the preset's own (layout edits apply to it, it is what "Update preset to current" stores) and the one drawn, which
 * is the first with the choices applied ([bound]). A card that needs data and has none yet is an empty slot: it is drawn as an
 * empty photo card with a + (opens [FlexFillDialog] to choose its data) and a delete button (takes the card off this poster; the
 * stored preset changes only with Update preset to current). Share opens the share sheet, after asking what to do with empty
 * cards; Update preset to current stores the layout, look and card options (not the choices) as the preset's new spec
 * ([onSaved] gets it, the screen stays); a card's choices are changed in its Data tool while it is selected. Only this
 * mode has Share. Leaving with layout changes asks first. [onKept] says an export was added to the Saved page.
 *
 * With [quick] the Use screen opens as the quick-share screen ([FlexQuickPage]): the poster large and not editable, the size chips, the
 * [templates] carousel of a screen share and one Share button; the top bar has More and an "Edit & share" button under Share switches this same editor to the full one (keeping
 * every change and the undo history). Back from the full editor returns to it, back from it leaves ([onClose]) without asking,
 * unless the full editor was opened. When Share finds empty cards the dialog offers to share without them (a copy for the share sheet;
 * the poster is not changed), to remove them, or to go back. A Story poster can show its safe zone guides (More > Story safe zones).
 */
@Composable
internal fun FlexPresetEditor(
    initial: FlexCardPreset?,
    onSaved: (FlexCardPreset) -> Unit,
    onClose: () -> Unit,
    onHome: () -> Unit,
    onOpenSettings: () -> Unit,
    mode: FlexEditorMode = FlexEditorMode.EDIT,
    library: FlexLibrary? = null,
    initialBindings: FlexBindings = emptyMap(),
    workoutViewModel: WorkoutViewModel? = null,
    streakViewModel: StreakViewModel? = null,
    onKept: () -> Unit = {},
    /** Screen share only: the preset's spec as stored (before the share turned off the text cards that have no text). */
    blueprint: FlexSpec? = null,
    /**
     * Screen share only: where the share started (a [initial] that is an assigned preset filled with the item). Fills the cards
     * turned on or added here with what the screen supplies, and gives "Save layout to <preset name>" on the Use screen.
     */
    share: FlexShareContext? = null,
    /**
     * Use screen only: opens on the quick-share screen ([FlexQuickPage]) instead of the full editor. The "Edit & share" button
     * switches this same editor to the full one (all changes and the undo history are kept); back from the full editor returns to
     * the quick screen, back from the quick screen leaves ([onClose]).
     */
    quick: Boolean = false,
    /** Screen share only: the presets assigned to the screen, shown as the quick screen's template carousel when there are two or more. */
    templates: List<FlexCardPreset> = emptyList(),
    /** Quick screen: a template of the carousel was picked (or swiped to); gets the poster's current size so it carries over. */
    onSwitchTemplate: (FlexCardPreset, FlexAspect) -> Unit = { _, _ -> },
    /** Quick screen: "All presets…", the carousel's last tile, opens the full list; null shows no such tile. */
    onAllPresets: (() -> Unit)? = null,
    /**
     * Screen share only: the start worked out ahead ([flexPrepareStart]; [initial] and [initialBindings] are its spec and bindings). The editor
     * takes its content as loaded, treats the spec as already fitted (no fit on opening, so there are no unsaved changes) and the quick
     * screen shows its picture until the poster's own pictures are loaded.
     */
    prepared: FlexPrepared? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val presetStore = remember { FlexPresetStore(context) }
    val use = mode == FlexEditorMode.USE && initial != null && library != null &&
        workoutViewModel != null && streakViewModel != null
    /** The Use screen of a share started on a screen: what the screen supplies is filled in, "Save layout to <preset name>". */
    val screenFlow = use && share != null
    /**
     * The screens the poster is assigned to: a share from a screen has that one, an assigned preset the ones it is assigned to.
     * They decide how a Photo card (a slot for the item's picture) and a Graph card (this exercise's 1RM) are made; none = a
     * preset for no screen in particular.
     */
    val menuScreens: Set<FlexPreset> = if (share != null && screenFlow) setOf(share.source) else initial?.menus.orEmpty()
    /** Editing an assigned preset: its photo cards are slots for the shared item's pictures, there is nothing to pick. */
    val slotEdit = !use && menuScreens.isNotEmpty()

    // On the Use screen the preset's spec is there from the start (the data is real, there is no sample to wait for).
    var spec by remember { mutableStateOf<FlexSpec?>(if (use) initial?.spec?.reconciled() else null) }
    /** The card the editor started from: what "reset" goes back to and what "unsaved changes" is measured against. */
    var startSpec by remember { mutableStateOf<FlexSpec?>(spec) }
    /** The person's data choices (Use screen only). */
    var bindings by remember { mutableStateOf(initialBindings) }
    val contentKey = spec?.let { contentKeyOf(it) }
    val content by produceState<FlexContent?>(prepared?.content, use, contentKey, bindings) {
        // A prepared start already has its content: it is loaded again only once the spec or the choices are not the starting ones.
        if (prepared != null && value === prepared.content && spec == startSpec && bindings === initialBindings) return@produceState
        value = if (use) {
            val sp = spec
            if (sp == null) null else runCatching {
                loadBoundContent(context, sp, bindings, library!!, workoutViewModel!!, streakViewModel!!, shareDay = share?.anchorDay())
            }.getOrNull() ?: value
        } else {
            // The sample's title matches the screen the preset is assigned to, when it is one (else no subject: blank kicker).
            FlexSampleContent.forSubject(FlexSampleContent.load(context), menuScreens.singleOrNull())
        }
    }
    /** The poster as drawn: the preset's spec with the data choices applied. Equal to [spec] in the editor. */
    val shown = remember(spec, bindings, use) { spec?.let { if (use) it.bound(bindings) else it } }
    fun view(sp: FlexSpec): FlexSpec = if (use) sp.bound(bindings) else sp
    /** Use screen: the cards that need data and have none yet; [shown] draws them as empty photo cards. */
    val emptyIds = remember(spec, bindings, use) { if (use) spec?.emptyCards(bindings).orEmpty() else emptyList() }
    LaunchedEffect(content) {
        val c = content ?: return@LaunchedEffect
        if (spec == null) {
            val first = initial?.spec?.reconciled() ?: FlexSampleContent.blankSpec(c)
            startSpec = first
            spec = first
        }
    }
    val startName = initial?.name.orEmpty()
    var name by remember { mutableStateOf(startName) }
    /** True from opening until the card's first automatic fit is done: that fit is part of the starting card, not an edit. */
    var settling by remember { mutableStateOf(prepared == null) }

    val assets = rememberFlexAssets(shown, content)
    // The layout of the card as it is right now: its height, shrink, block positions, what is hidden or cut off.
    val layoutShape = remember(shown) { shown?.let { layoutShapeOf(it) } }
    // The plan is made off the main thread; the one on screen stays until the next is ready, and what is drawn is the poster that plan is of.
    val planned = produceState<PlanFor?>(null, layoutShape, content, assets) {
        val sp = shown
        val ct = content
        val shape = layoutShape
        if (sp == null || ct == null || shape == null) {
            value = null
            return@produceState
        }
        if (value != null) delay(PLAN_PAUSE_MS)
        value = PlanFor(shape, sp, withContext(Dispatchers.Default) { FlexPainter.plan(sp, ct, assets) })
    }.value
    val plan = planned?.plan
    /** The poster to draw with [plan]: the current one when only colours changed since the plan, else the one the plan was made for. */
    val drawnSpec = planned?.let { if (it.shape == layoutShape) shown else it.spec }
    /** The card selected on the poster (its settings are open under the poster while one is). */
    var selectedBlock by remember { mutableStateOf<Int?>(null) }
    /** The tool whose panel is open above the strip (a poster tool, or a tool of the selected card); null = no panel. */
    var openTool by remember { mutableStateOf<FlexTool?>(null) }
    /** How far the panel is open (a peek, half, the whole area). */
    var sheetLevel by remember { mutableStateOf(FlexSheetLevel.PEEK) }
    /** Look page: the poster tool whose panel is open (null: none) and how far it is open. */
    var lookTool by remember { mutableStateOf<FlexTool?>(null) }
    var lookLevel by remember { mutableStateOf(FlexSheetLevel.PEEK) }
    /** Cards page: the Add view is showing in place of the list. */
    var adding by remember { mutableStateOf(false) }
    /** The photo card a card added from the Add view goes on (the photo card's "Add on this photo"); null = an ordinary add. */
    var addOnPhoto by remember { mutableStateOf<Int?>(null) }
    /** A card, a resize or a panel handle is being dragged: the pages do not swipe meanwhile. */
    var pagerBusy by remember { mutableStateOf(false) }
    val pagerState = rememberPagerState(initialPage = PAGE_POSTER, pageCount = { FlexEditorPages.size })
    val bar = rememberSubPageBar(pagerState, FlexEditorPages)
    /** A Title or Text card that was double-tapped on the poster: its text opens (and takes the keyboard) once it is selected. */
    var pendingEdit by remember { mutableStateOf<Int?>(null) }
    /** The open Content panel puts the keyboard in the card's text field (the double tap). */
    var focusText by remember { mutableStateOf(false) }
    // The poster is held on an empty area: the strip and the panel step aside so it shows at full size until the finger lifts.
    var peek by remember { mutableStateOf(false) }
    // A Title or Text card's text field has the focus: the font, colour and size row docks above the keyboard.
    var textFocused by remember { mutableStateOf(false) }
    /** Which deletion the "Card deleted" bar is for (null: no bar); a new deletion starts the bar again. */
    var deletedToken by remember { mutableStateOf<Long?>(null) }
    /** The share sheet is open (Use screen). */
    var sharing by remember { mutableStateOf(false) }
    /** Share was tapped while a card on the poster is empty: the dialog that offers to remove them is open. */
    var askEmpty by remember { mutableStateOf(false) }
    /** The empty card the + on the poster was tapped for: its data is being chosen ([FlexFillDialog]). */
    var fillFor by remember { mutableStateOf<Int?>(null) }
    var moreMenu by remember { mutableStateOf(false) }
    /** Use screen: the quick-share screen is showing (see [quick]); "Edit & share" turns it off, back from the full editor turns it on. */
    var quickMode by rememberSaveable { mutableStateOf(quick) }
    val quickNow = use && quickMode
    /** True once the full editor was opened from the quick screen: leaving then asks about unsaved changes like any Use screen. */
    var openedFull by remember { mutableStateOf(false) }
    /** Use screen: draws the Story safe zone guides over a Story poster (only on the screen, never in the export). */
    var safeZones by rememberSaveable { mutableStateOf(true) }
    /** Share was chosen with "Share without them": the poster as drawn without its empty cards, what is stored with the picture and its choices. */
    var shareCopy by remember { mutableStateOf<ShareCopy?>(null) }
    /**
     * Selects a card (the strip shows its tools; no panel opens by itself); an empty card has no settings yet, so its data is
     * asked instead. A full panel gives the poster back so the card can be seen.
     */
    fun select(id: Int?) {
        if (id != null && id in emptyIds) {
            fillFor = id
        } else {
            if (id != null && sheetLevel == FlexSheetLevel.FULL) sheetLevel = FlexSheetLevel.HALF
            selectedBlock = id
            focusText = false
            // A card picked on another page is shown on the Poster page.
            if (id != null && pagerState.currentPage != PAGE_POSTER) scope.launch { pagerState.animateScrollToPage(PAGE_POSTER) }
        }
    }

    // Everything done to the card on this screen can be undone and redone (from the drop-down over the card).
    val history = remember { UndoStack<FlexSpec>() }
    // The poster's content budget: a change that would take the poster past what it can hold (a card added or turned on,
    // more items, a bigger size, a smaller poster ...) is not made, and the person is told it cannot fit any more.
    var full by remember { mutableStateOf(false) }
    // A slider or a dragged handle that runs into the budget gives one short buzz, not the dialog: it stays at the last value that fitted.
    val haptic = LocalHapticFeedback.current
    val lastRefusedAt = remember { LongArray(1) }
    /**
     * [continuous] changes (sliders, dragged handles) that do not fit are refused with a buzz instead of the dialog.
     * [join]: the engine's own fix after a change (best fit, a re-fit): its own undo step, never merged into the change that set it off. [force]:
     * not held to the content budget (fits, which never add content, and putting the preset's card back).
     */
    // The fit key of the last spec checked, so a slider tick works out one key (the one before is the last tick's).
    val lastKey = remember { arrayOfNulls<Any>(3) }
    /** True when [after] (the drawn form of [next]) has a different fit key from the drawn form of the spec [before]. */
    fun keyChanged(before: FlexSpec, next: FlexSpec, after: FlexSpec): Boolean {
        val was = if (lastKey[0] === before && lastKey[1] === bindings && lastKey[2] != null) lastKey[2] else fitKeyOf(view(before))
        val now = fitKeyOf(after)
        lastKey[0] = next
        lastKey[1] = bindings
        lastKey[2] = now
        return was != now
    }
    fun tryCommit(next: FlexSpec, continuous: Boolean = false, join: Boolean = false, force: Boolean = false): Boolean {
        val before = spec
        val ct = content
        var next = next
        val viewNext = if (!force && before != null && ct != null) view(next) else null
        if (viewNext != null && before != null && ct != null && keyChanged(before, next, viewNext) &&
            FlexPainter.refuses(view(before), viewNext, ct, assets)
        ) {
            // A card that is added (a new block id: Add screen, Duplicate, "Add another") and does not fit is added turned
            // off instead: a card that is off costs the poster nothing. Any other change that does not fit is refused.
            val known = before.blocks.map { it.id }.toSet()
            val added = next.blocks.filter { it.id !in known && it.enabled }.map { it.id }.toSet()
            val off = if (added.isEmpty()) null else next.copy(blocks = next.blocks.map { if (it.id in added) it.copy(enabled = false) else it })
            if (off == null || FlexPainter.refuses(view(before), view(off), ct, assets)) {
                if (continuous) {
                    // One buzz per refused run: the refusals of one drag follow each other closely, a new drag after a pause buzzes again.
                    val now = System.currentTimeMillis()
                    if (now - lastRefusedAt[0] > REFUSED_RUN_GAP_MS) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    lastRefusedAt[0] = now
                } else {
                    full = true
                }
                return false
            }
            next = off
            Toast.makeText(context, "The poster is full, so the card was added turned off", Toast.LENGTH_LONG).show()
        }
        if (settling && force) {
            startSpec = next
            spec = next
            return true
        }
        // [continuous] changes of one gesture (see UndoStack) make one undo step.
        if (before != null && before != next) history.push(before, continuous && !join)
        spec = next
        return true
    }
    fun commit(next: FlexSpec, continuous: Boolean = false, join: Boolean = false, force: Boolean = false) {
        tryCommit(next, continuous, join, force)
    }
    /** [continuous]: changes that follow each other closely (a slider, a dragged handle) are one undo step. */
    fun update(continuous: Boolean = false, transform: (FlexSpec) -> FlexSpec) {
        spec?.let { commit(transform(it), continuous) }
    }
    fun updateStyle(transform: (FlexStyle) -> FlexStyle) = update(continuous = true) { it.copy(style = transform(it.style)) }
    /** Use screen: takes the empty cards [ids] off this poster (one undo step); the stored preset changes only with "Update preset to current". */
    fun removeEmpty(ids: Set<Int>): Boolean {
        val sp = spec ?: return false
        if (!tryCommit(sp.withoutCards(ids))) return false
        bindings = bindings - ids
        selectedBlock = selectedBlock?.takeUnless { it in ids }
        return true
    }
    /** The card Duplicate on the poster just made: selected once the poster has it, as the card's settings do for their Duplicate. */
    var duplicated by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(duplicated) {
        val id = duplicated ?: return@LaunchedEffect
        duplicated = null
        select(id)
    }
    /** Duplicate on the poster: the same as Duplicate in the card's settings (FlexCardConfig), a copy right after the card. */
    fun duplicateCard(id: Int) {
        val sp = spec ?: return
        val newId = sp.nextBlockId()
        if (tryCommit(sp.withDuplicate(id, newId))) duplicated = newId
    }
    /**
     * Delete, from the pill on the poster, the Cards list and a container's Inside rows: at once, with a bar that offers Undo for a few
     * seconds (the editor's own undo).
     */
    fun deleteCard(id: Int) {
        // A card inside a container goes back to the container's tools.
        val container = spec?.blocks?.firstOrNull { it.id == id }?.parent?.takeIf { it != 0 }
        update { it.withoutBlock(id) }
        select(container)
        deletedToken = System.nanoTime()
    }

    // A prepared start is already fitted: its fit key is the fitted one, so nothing is fitted again on opening.
    var fittedKey by remember {
        mutableStateOf<Any?>(if (prepared != null) spec?.let { rescueKeyOf(it.bound(initialBindings)) } else null)
    }
    fun markFitted(sp: FlexSpec?) {
        if (sp != null) fittedKey = rescueKeyOf(view(sp))
    }
    // Look > Text. The kind of text the slider sizes (null: all text); the most the poster takes of a kind (worked out when the sizes pause);
    // the poster the text sizes are held against (the one when they last paused: a size is never drawn smaller than there); and whether the
    // next change is an undo or redo, which brings its own arrangement and is not fitted again.
    var textType by remember { mutableStateOf<FlexTextType?>(null) }
    var textMax by remember { mutableStateOf<Pair<FlexTextType?, Float>?>(null) }
    /** Waits (at most FINGER_WAIT_MAX_MS, in case a lift was never seen) until no finger is down: an engine fix never lands in the middle of a drag. */
    suspend fun awaitFingerUp() {
        var waited = 0L
        while (history.fingerDown && waited < FINGER_WAIT_MAX_MS) {
            delay(FINGER_POLL_MS)
            waited += FINGER_POLL_MS
        }
    }
    var textBase by remember { mutableStateOf<FlexSpec?>(null) }
    val skipTextFit = remember { BooleanArray(1) }
    fun undo() {
        val now = spec ?: return
        history.undo(now)?.let {
            skipTextFit[0] = true
            spec = it
            markFitted(it)
        }
    }
    fun redo() {
        val now = spec ?: return
        history.redo(now)?.let {
            skipTextFit[0] = true
            spec = it
            markFitted(it)
        }
    }

    var aligning by remember { mutableStateOf(false) }
    var fitAgain by remember { mutableStateOf(false) }
    val veil = remember { FlexVeil() }

    fun rescue(join: Boolean) {
        val sp = spec ?: return
        val ct = content ?: return
        if (sp.style.layoutMode != FlexLayoutMode.SPLIT) return
        if (aligning) {
            fitAgain = true
            return
        }
        aligning = true
        val snapshot = assets
        val drawn = view(sp)
        scope.launch {
            val run = veil.Run(this)
            val fixed = try {
                withContext(Dispatchers.Default) {
                    runCatching { FlexPainter.rescue(drawn, ct, snapshot) }.getOrNull()?.let { rebaseSpec(it, drawn, sp) }
                }
            } finally {
                aligning = false
            }
            val stale = spec != sp
            run.finish(if (fixed != null && !stale) ({ if (spec == sp) commit(fixed, join = join, force = settling || join) }) else null)
            if (fitAgain || (fixed != null && stale)) {
                fitAgain = false
                rescue(join = true)
            }
        }
    }

    fun fitByItself(join: Boolean) {
        val sp = spec ?: return
        val ct = content ?: return
        when (sp.style.layoutMode) {
            FlexLayoutMode.SPLIT -> rescue(join)
            FlexLayoutMode.FREE -> {
                val drawn = view(sp)
                val placed = rebaseSpec(FlexPainter.placeBoxes(drawn, ct, assets), drawn, sp)
                if (placed != sp) commit(placed, join = join, force = true)
                markFitted(placed)
            }
        }
    }

    fun bestFit(quiet: Boolean = false, join: Boolean = false, then: ((FlexAutoResult) -> Unit)? = null) {
        val sp = spec ?: return
        val ct = content ?: return
        if (aligning) {
            if (quiet) fitAgain = true
            return
        }
        aligning = true
        val snapshot = assets
        val drawn = view(sp)
        scope.launch {
            val run = veil.Run(this)
            val aligned = try {
                withContext(Dispatchers.Default) { runCatching { FlexPainter.autoAlign(drawn, ct, snapshot) }.getOrNull() }
            } finally {
                aligning = false
            }
            // The result is made on the poster as drawn; what goes into the editor is the preset's own spec with its layout.
            val resultSpec = aligned?.let { rebaseSpec(it.spec, drawn, sp) }
            val result = aligned
            run.finish(if (result != null && resultSpec != null && result.changed && spec == sp) ({ if (spec == sp) commit(resultSpec, join = join, force = true) }) else null)
            if (result == null) {
                if (!quiet) Toast.makeText(context, "Couldn't align the poster", Toast.LENGTH_SHORT).show()
            } else if (spec == sp || spec == resultSpec) {
                if (!quiet) Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
                then?.invoke(result)
            }
            if (fitAgain) {
                fitAgain = false
                rescue(join = true)
            }
        }
    }

    fun setMode(mode: FlexLayoutMode) {
        val sp = spec ?: return
        val ct = content ?: return
        if (sp.style.layoutMode == mode) return
        val snapshot = assets
        val drawn = view(sp)
        scope.launch {
            val run = veil.Run(this)
            val next = withContext(Dispatchers.Default) {
                runCatching { FlexPainter.placeBoxes(FlexPainter.withMode(drawn, ct, snapshot, mode), ct, snapshot) }.getOrNull()
                    ?.let { rebaseSpec(it, drawn, sp) }
            }
            if (next == null || spec != sp) {
                run.finish(null)
                return@launch
            }
            run.finish {
                commit(next, force = true)
                markFitted(next)
                selectedBlock = null
                if (mode == FlexLayoutMode.SPLIT) {
                    if (next.layout == null) bestFit(quiet = true, join = true) else rescue(join = true)
                }
            }
        }
    }

    var alignOnOpen by remember { mutableStateOf(prepared == null) }
    LaunchedEffect(spec != null, content, assets, alignOnOpen) {
        if (!alignOnOpen || spec == null || content == null || !assets.ready) return@LaunchedEffect
        alignOnOpen = false
        val sp = spec ?: return@LaunchedEffect
        markFitted(sp)
        if (sp.style.layoutMode == FlexLayoutMode.SPLIT && sp.layout == null) bestFit(quiet = true) else fitByItself(join = false)
    }
    LaunchedEffect(alignOnOpen, aligning, veil.up) {
        if (settling && !alignOnOpen && !aligning && !veil.up) settling = false
    }
    // Use screen: new data (a choice changed) can need another fit. While nothing was changed by hand
    // that fit belongs to the starting card (like the first one), after hand changes it is a change of its own.
    var lastContent by remember { mutableStateOf<FlexContent?>(null) }
    LaunchedEffect(content) {
        val c = content ?: return@LaunchedEffect
        val first = lastContent == null
        lastContent = c
        if (first || !use) return@LaunchedEffect
        if (spec == startSpec) {
            settling = true
            alignOnOpen = true
        } else {
            delay(FIT_DELAY_MS)
            fitByItself(join = true)
        }
    }
    // Screen share: a card turned on or added here takes what the screen supplies (the item's session, workout, streak ...). Any other
    // card has no data: it is an empty slot until the person fills it with its +.
    val activeCards = spec?.blocks?.filter { it.enabled }?.map { it.id to it.type }
    LaunchedEffect(use, activeCards, screenFlow) {
        val sp = spec
        if (!screenFlow || sp == null || share == null || library == null) return@LaunchedEffect
        val exerciseName = library.templateExerciseNames[share.b]?.takeIf { it.isNotBlank() }
        val supplied = sp.blocks.filter { it.enabled && it.id !in bindings }
            .mapNotNull { b -> share.supplyFor(b, exerciseName)?.let { b.id to it } }.toMap()
        if (supplied.isNotEmpty()) bindings = bindings.adding(sp, supplied)
    }
    val fitKey = shown?.let { rescueKeyOf(it) }
    LaunchedEffect(fitKey, assets.ready) {
        val key = fitKey ?: return@LaunchedEffect
        if (alignOnOpen || !assets.ready || content == null || key == fittedKey) return@LaunchedEffect
        delay(FIT_DELAY_MS)
        awaitFingerUp()
        fittedKey = key
        // Only a poster that is broken (a card hidden or cut) is arranged again, as a step of its own.
        fitByItself(join = false)
    }

    /**
     * A text size is a request: it is kept at or under what the poster can take (the mark on the slider, [textMax]) and the cards give up
     * room for it when the sizes pause (the effect below). Not held to the content budget: a size adds no content.
     */
    fun setTextSize(type: FlexTextType?, v: Float) {
        val sp = spec ?: return
        val now = if (type == null) sp.style.text.mean else sp.style.text.of(type)
        val cap = textMax?.takeIf { it.first == type }?.second
        var next = (v * 100f).roundToInt() / 100f
        if (cap != null && next > now) next = min(next, max(cap, now))
        if (next == now) return
        commit(withTextSize(sp, type, next), continuous = true, force = true)
    }
    val textOpen = lookTool == FlexTool.TEXT
    val textKey = shown?.let { listOf(it.style.text, rescueKeyOf(it), textType, textOpen) }
    LaunchedEffect(textKey, assets.ready) {
        val sp = spec ?: return@LaunchedEffect
        val ct = content ?: return@LaunchedEffect
        if (alignOnOpen || !assets.ready || settling) return@LaunchedEffect
        val held = textBase ?: sp
        val undone = skipTextFit[0]
        skipTextFit[0] = false
        if (!textOpen && (undone || sp.style.text == held.style.text)) {
            textBase = sp
            return@LaunchedEffect
        }
        delay(TEXT_IDLE_MS)
        awaitFingerUp()
        if (spec != sp) return@LaunchedEffect
        val snapshot = assets
        val drawn = view(sp)
        val type = textType
        fun sizeOf(s: FlexSpec) = if (type == null) s.style.text.mean else s.style.text.of(type)
        val result = withContext(Dispatchers.Default) {
            runCatching {
                val refs = FlexPainter.textReferences(view(held), ct, snapshot)
                val changed = !undone && drawn.style.text != view(held).style.text
                val fitted = if (changed) FlexPainter.fitText(drawn, refs, ct, snapshot) else drawn
                val room = if (textOpen) FlexPainter.textRoom(refs, { v -> withTextSize(fitted ?: drawn, type, v) }, sizeOf(fitted ?: drawn), FLEX_TEXT_MAX, ct, snapshot) else null
                Triple(fitted, room, refs)
            }.getOrNull()
        } ?: return@LaunchedEffect
        if (spec != sp) return@LaunchedEffect
        val (fitted, room, _) = result
        if (room != null) textMax = type to room
        var next: FlexSpec? = null
        if (fitted != null && fitted != drawn) next = rebaseSpec(fitted, drawn, sp)
        // A size over what the poster takes (nothing arranges it) stops at that: the one move the thumb makes by itself.
        if (fitted == null && room != null && sizeOf(sp) > room + 0.004f) next = withTextSize(sp, type, room)
        if (next != null) commit(next, force = true)
        textBase = spec
    }

    val picker = rememberImagePicker(aspect = null, outputWidth = 1600, outputHeight = 1600) { uri ->
        updateStyle { it.copy(photoUri = uri.toString(), bgMode = FlexBgMode.PHOTO) }
    }

    /** The empty photo card the "+" on the poster was tapped for (the picker answers for it; editor only, the Use screen asks with [FlexFillDialog]). */
    var photoFor by remember { mutableStateOf<Int?>(null) }
    val cardPicker = rememberImagePicker(aspect = null, outputWidth = 1600, outputHeight = 1600) { uri ->
        val id = photoFor ?: return@rememberImagePicker
        photoFor = null
        val picked = uri.toString()
        update { sp -> sp.copy(blocks = sp.blocks.map { if (it.id == id) it.copy(keys = listOf(picked), text = "") else it }) }
    }

    val ready = spec != null && content != null

    val stored = initial != null && initial.id > 0
    val dirty = spec != startSpec || name != startName
    /** 0: none, 1: asking the name to save a new preset, 2: renaming. */
    var nameDialog by remember { mutableStateOf(0) }
    var nameDraft by remember { mutableStateOf("") }
    var askDiscard by remember { mutableStateOf(false) }

    /** Cards whose graph has no metric: the preset is not stored until each says what it shows. */
    val noMetric = spec?.invalidGraphCards().orEmpty()
    /** True (after telling the person and opening the first such card) when the preset cannot be stored. */
    fun refuseNoMetric(): Boolean {
        val id = noMetric.firstOrNull() ?: return false
        Toast.makeText(context, "Choose what the graph shows first", Toast.LENGTH_LONG).show()
        select(id)
        return true
    }
    fun save(withName: String) {
        if (refuseNoMetric()) return
        val sp = spec ?: return
        val saved = presetStore.save(
            FlexCardPreset(id = initial?.id ?: 0L, name = withName, spec = sp, updatedAt = 0L)
        )
        Toast.makeText(context, "Preset saved", Toast.LENGTH_SHORT).show()
        onSaved(saved)
    }
    /** Use screen: stores the layout, look and card options as the preset's new spec (not the data choices). */
    fun updatePreset() {
        if (refuseNoMetric()) return
        val sp = spec ?: return
        val base = initial ?: return
        val saved = presetStore.save(base.copy(spec = sp))
        startSpec = sp
        Toast.makeText(context, "Preset updated", Toast.LENGTH_SHORT).show()
        onSaved(saved)
    }
    /** Screen share: the Use screen as opened or as last saved; what "the person turned a card on or off here" is measured against. */
    var enabledRef by remember { mutableStateOf(initial?.spec) }
    /** Screen share: the preset's spec as it is stored now (what a card the person did not touch goes back to). */
    var blueprintNow by remember { mutableStateOf(blueprint) }
    /** Screen share: the stored preset "Save layout to <name>" writes. */
    val layoutTarget = initial?.takeIf { it.id > 0 }
    /**
     * Screen share: the poster in the form the preset stores. Writes the base spec (layout, look, card options; never the data
     * choices). Cards the share turned off for lack of text ([prepareScreenShare]) keep the enabled state of the stored
     * spec, unless the person turned that card on or off on this screen since the screen opened (or was last saved).
     */
    fun layoutToStore(): FlexSpec? {
        val sp = spec ?: return null
        val ref = enabledRef?.blocks.orEmpty().associateBy { it.id }
        val kept = blueprintNow?.blocks.orEmpty().associateBy { it.id }
        val base = blueprintNow
        return if (base == null) sp else sp.copy(blocks = sp.blocks.map { c ->
            val r = ref[c.id]
            val o = kept[c.id]
            if (o == null) {
                // A card added on this screen: saved in blueprint form (data is the share's, not this card's).
                if (c.type == FlexBlockType.PHOTO) c.copy(keys = null, text = "") else c
            } else {
                // The stored card with this screen's layout/look and card options; what the share filled in
                // (photo pictures) and the card's own text stay the stored ones.
                c.copy(
                    keys = o.keys,
                    text = o.text,
                    enabled = if (r == null || c.enabled != r.enabled) c.enabled else o.enabled
                )
            }
        }).reconciled()
    }
    /** Screen share: "Save layout to <preset name>" writes the stored preset (through the store, so Undo last change works). */
    fun saveToPreset() {
        if (refuseNoMetric()) return
        val target = layoutTarget ?: return
        val sp = spec ?: return
        val out = layoutToStore() ?: return
        presetStore.save(FlexCardPreset(id = target.id, name = target.name, spec = out, updatedAt = 0L))
        enabledRef = sp
        blueprintNow = out
        startSpec = sp
        Toast.makeText(context, "Saved to ${target.name}. Undo from Presets > Undo last change.", Toast.LENGTH_LONG).show()
    }
    fun askName(mode: Int) {
        nameDraft = name.ifBlank { initial?.name?.takeIf { it.isNotBlank() } ?: presetStore.nextDefaultName() }
        nameDialog = mode
    }
    fun requestClose() {
        if (use && quick && !quickMode) {
            // Back from the full editor goes to the quick-share screen, keeping every change.
            selectedBlock = null
            openTool = null
            focusText = false
            quickMode = true
        } else if (dirty && !(quickNow && !openedFull)) {
            // The quick screen only changes the size (and fills cards): nothing is lost by leaving it, so nothing is asked.
            askDiscard = true
        } else {
            onClose()
        }
    }
    /** Share was tapped: a poster with an empty card is not shared as it is (see [FLEX_EMPTY_CARDS_MESSAGE]); the person is asked first. */
    fun startShare() {
        if (emptyIds.isNotEmpty()) askEmpty = true else sharing = true
    }

    // Back: the open panel and the selected card first, then the screen. The steps are registered inside the scaffold below.
    BackHandler(enabled = true) { requestClose() }
    val openCard = selectedBlock?.takeIf { id -> spec?.blocks?.any { it.id == id } == true }
    // What every colour row of the editor offers besides the quick swatches: the colours already on the poster and those of its photo.
    val posterColours = remember(shown) { shown?.let { flexPosterColours(it.style) }.orEmpty() }
    val photoUri = remember(shown, content) { flexColourPhotoOf(shown, content) }
    val photoColours by produceState(emptyList<Int>(), photoUri) {
        value = photoUri?.let { uri ->
            withContext(Dispatchers.Default) {
                runCatching { FlexBitmaps.load(context, uri, 96)?.let { flexDominantColours(it) } }.getOrNull()
            }
        }.orEmpty()
    }
    val colourSources = remember(posterColours, photoColours) { FlexColourSources(posterColours, photoColours) }
    /** Use screen: the ⋮ button and its menu (update or save the layout, the Story safe zones guide). */
    val moreButton: @Composable () -> Unit = {
        Box {
            IconButton(onClick = { moreMenu = true }) {
                Icon(Icons.Default.MoreVert, contentDescription = "More")
            }
            DropdownMenu(expanded = moreMenu, onDismissRequest = { moreMenu = false }) {
                if (screenFlow) {
                    val target = layoutTarget
                    DropdownMenuItem(
                        text = { Text("Save layout to ${target?.name.orEmpty()}") },
                        enabled = ready && dirty && target != null,
                        onClick = {
                            moreMenu = false
                            saveToPreset()
                        }
                    )
                } else {
                    DropdownMenuItem(
                        text = { Text("Update preset to current") },
                        enabled = ready && dirty,
                        onClick = {
                            moreMenu = false
                            updatePreset()
                        }
                    )
                }
                DropdownMenuItem(
                    text = { Text("Story safe zones") },
                    trailingIcon = if (safeZones) ({ Icon(Icons.Default.Check, contentDescription = "On") }) else null,
                    onClick = {
                        moreMenu = false
                        safeZones = !safeZones
                    }
                )
            }
        }
    }
    CompositionLocalProvider(
        LocalFlexColourSources provides colourSources,
        LocalFlexDeleteCard provides { id: Int -> deleteCard(id) }
    ) {
        ScreenScaffold(
            title = name.ifBlank { "New preset" },
            subtitle = if (quickNow) "Share" else if (use) "Use preset" else "Preset",
            // Editing: a tap on the title renames the preset.
            onTitleClick = if (use) null else ({ askName(2) }),
            subPages = if (quickNow) null else bar,
            onBack = { requestClose() },
            onHome = onHome,
            onOpenSettings = onOpenSettings,
            topBarActions = {
                if (quickNow) {
                    moreButton()
                } else {
                    if (com.ashrdev.aznd.ui.common.isCompactBar()) {
                        // Too narrow for four icons beside the title: undo, redo (and Discard) share one menu button.
                        var historyMenu by remember { mutableStateOf(false) }
                        Box {
                            IconButton(enabled = ready && (history.canUndo || history.canRedo), onClick = { historyMenu = true }) {
                                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo and redo")
                            }
                            DropdownMenu(expanded = historyMenu, onDismissRequest = { historyMenu = false }) {
                                DropdownMenuItem(text = { Text("Undo") }, enabled = history.canUndo, onClick = { historyMenu = false; undo() })
                                DropdownMenuItem(text = { Text("Redo") }, enabled = history.canRedo, onClick = { historyMenu = false; redo() })
                                if (!use) DropdownMenuItem(text = { Text("Discard changes") }, onClick = { historyMenu = false; requestClose() })
                            }
                        }
                    } else {
                        IconButton(enabled = ready && history.canUndo, onClick = { undo() }) {
                            Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo")
                        }
                        IconButton(enabled = ready && history.canRedo, onClick = { redo() }) {
                            Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo")
                        }
                    }
                    if (use) {
                        IconButton(enabled = ready && !aligning && !veil.up, onClick = { startShare() }) {
                            Icon(Icons.Default.Share, contentDescription = "Share")
                        }
                        moreButton()
                    } else {
                        if (!com.ashrdev.aznd.ui.common.isCompactBar()) IconButton(onClick = { requestClose() }) {
                            Icon(Icons.Default.Close, contentDescription = "Discard")
                        }
                        // A stored preset is saved once something changed; a new one can always be saved (it is not stored yet).
                        val canSave = ready && (dirty || !stored)
                        IconButton(
                            enabled = canSave,
                            onClick = {
                                if (!refuseNoMetric()) {
                                    if (stored) save(name.ifBlank { initial?.name.orEmpty() }) else askName(1)
                                }
                            }
                        ) {
                            Icon(Icons.Default.Check, contentDescription = if (canSave || !ready) "Save" else "Save (nothing changed yet)")
                        }
                    }
                }
            }
        ) { padding ->
            // Back goes one step: the open panel, the Add view, the selected card, a side page back to Poster (the scaffold's own),
            // then the screen. Registered in the reverse order, since the last one registered runs first.
            val onPoster = !quickNow && pagerState.currentPage == PAGE_POSTER
            // Back from a card inside a container goes to the container first.
            BackStep(active = openCard != null && onPoster) {
                selectedBlock = spec?.blocks?.firstOrNull { it.id == openCard }?.parent?.takeIf { it != 0 }
            }
            BackStep(active = adding && !quickNow && pagerState.currentPage == PAGE_CARDS) {
                adding = false
                addOnPhoto = null
            }
            BackStep(active = openTool != null && onPoster) {
                openTool = null
                focusText = false
            }
            BackStep(active = lookTool != null && !quickNow && pagerState.currentPage == PAGE_LOOK) { lookTool = null }
            val sp = drawnSpec
            val ct = content
            val pl = plan
            if (sp == null || ct == null || pl == null) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                val bottom = padding.calculateBottomPadding()
                // Landscape: the strip stands on the right edge and the panel opens to its left.
                val sideLayout = isRailLayout()
                // The selected card: what its data choice is (Use screen), and its tools.
                val cardBlock = openCard?.let { id -> sp.blocks.firstOrNull { it.id == id } }
                val choiceBlock = openCard?.let { id ->
                    val own = spec?.blocks?.firstOrNull { it.id == id }
                    // A share from a screen: the screen fixes the data it supplies (the session, lifts, workout, streaks
                    // and day note), so only the title, text, photo and a graph's range are chosen here for those (a
                    // screen's own photo cards are shown as a photo choice too: the item's pictures and the gallery).
                    // A card of a kind the screen does not supply is chosen as on Home.
                    when {
                        own == null -> null
                        !screenFlow -> own
                        own.type == FlexBlockType.PHOTO -> own.copy(text = "")
                        own.type == FlexBlockType.HEADER || own.type == FlexBlockType.TEXT ||
                            own.readsMetric || own.dataNeed() == FlexDataNeed.PERIOD -> own
                        share != null && own.suppliedBy(share.source) -> null
                        else -> own
                    }
                }
                // The data choice is the card's first tool (Use screen); the card's own tabs follow it.
                // A card inside a container never asks for dates or sessions (its container does, in Dates).
                val needsContainer = choiceBlock != null && choiceBlock.parent != 0 &&
                    choiceBlock.dataNeed().let { it == FlexDataNeed.SESSION || it == FlexDataNeed.PERIOD }
                val dataTab = use && library != null && choiceBlock != null && choiceBlock.type != FlexBlockType.COMPARE &&
                    choiceBlock.dataNeed() != null && !needsContainer
                val cardTabs = cardBlock?.let { flexCardTabs(it, dataTab = dataTab, dataBound = use, photoSlot = slotEdit) }.orEmpty()
                // The strip: the poster's tools, or the selected card's (one per tab it has, then Nudge; the poster's backdrop photo cannot move).
                val nudgeable = cardBlock != null && cardBlock.enabled &&
                    !(cardBlock.type == FlexBlockType.PHOTO && cardBlock.variant == FLEX_PHOTO_BACKGROUND_VARIANT)
                val tools = if (cardBlock == null) FlexTool.posterTools
                else cardTabs.map { FlexTool.of(it) } + listOfNotNull(FlexTool.NUDGE.takeIf { nudgeable })
                val activeTool = openTool?.takeIf { it in tools }
                // Another card keeps the open tool when it has it; with no such tool (or no card) the panel closes.
                LaunchedEffect(openCard, tools) {
                    if (openTool != null && openTool !in tools) {
                        openTool = null
                        focusText = false
                    }
                }
                // A double tap on a Title or Text card: its Content tool opens at half height with the text field focused.
                LaunchedEffect(pendingEdit) {
                    val id = pendingEdit ?: return@LaunchedEffect
                    pendingEdit = null
                    if (openCard == id && FlexTool.CONTENT in tools) {
                        openTool = FlexTool.CONTENT
                        if (sheetLevel == FlexSheetLevel.PEEK) sheetLevel = FlexSheetLevel.HALF
                        focusText = true
                    }
                }
                fun pickTool(tool: FlexTool) {
                    focusText = false
                    if (activeTool == tool) {
                        openTool = null
                    } else {
                        openTool = tool
                    }
                }
                val container = cardBlock?.let { c -> sp.blocks.firstOrNull { it.id == c.parent && c.parent != 0 } }
                if (quickNow) FlexQuickPage(
                    spec = sp,
                    content = ct,
                    assets = assets,
                    plan = pl,
                    bottom = bottom,
                    veiled = veil.up,
                    sizes = FLEX_QUICK_SIZES +
                        listOfNotNull(FlexAspect.FREE.takeIf { sp.style.aspect == it || (blueprint ?: initial?.spec)?.style?.aspect == it }),
                    onSize = { picked -> update { it.copy(style = it.style.copy(aspect = picked)) } },
                    suggestedAspect = rememberSuggestedAspect(sp, ct, assets),
                    templates = templates,
                    currentPresetId = initial?.id ?: 0L,
                    onTemplate = { picked -> onSwitchTemplate(picked, sp.style.aspect) },
                    onAllPresets = onAllPresets,
                    safeZones = safeZones,
                    onPickEmpty = { id -> fillFor = id },
                    onRemoveEmpty = { id -> removeEmpty(setOf(id)) },
                    shareEnabled = ready && !aligning && !veil.up,
                    onShare = { startShare() },
                    onEdit = {
                        openedFull = true
                        quickMode = false
                    },
                    holding = prepared?.bitmap,
                    peek = if (share != null) ({ other: FlexCardPreset, shape: FlexAspect -> flexPeekPrepared(other, share, shape) }) else null,
                    prepare = if (share != null && library != null && workoutViewModel != null && streakViewModel != null) {
                        // Typed first: a lambda inside an if-expression is not taken as a suspend lambda on its own.
                        val work: suspend (FlexCardPreset, FlexAspect) -> FlexPrepared? = { other, shape ->
                            flexPrepareStart(context, other, share, shape, library, workoutViewModel, streakViewModel)
                        }
                        work
                    } else null
                ) else Box(
                    modifier = Modifier.fillMaxSize().pointerInput(Unit) {
                        // Watches the fingers without taking anything: what changes between the first finger down and the last one up is one undo step (see UndoStack).
                        awaitPointerEventScope {
                            var down = false
                            while (true) {
                                val pressed = awaitPointerEvent(PointerEventPass.Initial).changes.any { it.pressed }
                                if (pressed && !down) history.gestureDown() else if (!pressed && down) history.gestureUp()
                                down = pressed
                            }
                        }
                    }
                ) {
                    // Paging is off while a card is selected on a Free poster (a drag there moves the card), while anything is being dragged
                    // on a poster, and while a panel's handle is held.
                    val paging = !pagerBusy && !(pagerState.currentPage == PAGE_POSTER && openCard != null && sp.style.layoutMode == FlexLayoutMode.FREE)
                    HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize(), userScrollEnabled = paging) { page ->
                        when (page) {
                            // Look: the poster shown on top (pinch only) and the poster's tools in the strip under it.
                            PAGE_LOOK -> Column(modifier = Modifier.fillMaxSize()) {
                                Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                FlexViewPage(
                                    spec = sp,
                                    content = ct,
                                    assets = assets,
                                    plan = pl,
                                    onCard = {},
                                    selectedId = null,
                                    onSelect = {},
                                    sheetOpen = lookTool != null,
                                    level = lookLevel,
                                    onLevel = { lookLevel = it },
                                    onSheetClose = { lookTool = null },
                                    sheet = { _ ->
                                        // The tool is held while the panel closes, so the panel fades out with its content; another tool fades through.
                                        val heldTool = rememberHeld(lookTool)
                                        if (heldTool != null) FlexFadeThrough(heldTool) { tool ->
                                            Column(modifier = Modifier.fillMaxSize()) {
                                                FlexPanelHeader(
                                                    title = tool.label,
                                                    onDone = { lookTool = null },
                                                    // The tool puts back only its own style fields (one undo step).
                                                    onReset = {
                                                        update { it.copy(style = flexResetToolStyle(tool, it.style)) }
                                                    }
                                                )
                                                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                                    FlexPosterToolPanel(
                                                        tool = tool,
                                                        spec = sp,
                                                        content = ct,
                                                        assets = assets,
                                                        onStyle = { updateStyle(it) },
                                                        onMode = { setMode(it) },
                                                        onAutoAlign = { bestFit() },
                                                        aligning = aligning,
                                                        onPickPhoto = { picker.launch() },
                                                        textType = textType,
                                                        onTextType = { textType = it },
                                                        textMax = textMax?.takeIf { it.first == textType }?.second,
                                                        onTextSize = { t, v -> setTextSize(t, v) }
                                                    )
                                                }
                                            }
                                        }
                                    },
                                    onDuplicate = {},
                                    onDelete = {},
                                    onEditText = {},
                                    onAutoAlign = { bestFit() },
                                    aligning = aligning,
                                    onMode = { setMode(it) },
                                    onResizeLayout = {},
                                    onFreeBox = { _, _, _, _, _, _ -> },
                                    onLayer = { _, _ -> },
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                    veiled = veil.up,
                                    readOnly = true,
                                    onBusy = { pagerBusy = it },
                                    safeZones = use && safeZones,
                                    sideSheet = sideLayout
                                )
                                    if (sideLayout) FlexToolStrip(
                                        tools = FlexTool.posterTools,
                                        active = lookTool,
                                        onTool = { tool -> lookTool = if (lookTool == tool) null else tool },
                                        vertical = true
                                    )
                                }
                                if (!sideLayout) FlexToolStrip(
                                    tools = FlexTool.posterTools,
                                    active = lookTool,
                                    onTool = { tool ->
                                        lookTool = if (lookTool == tool) null else tool
                                    }
                                )
                                Spacer(modifier = Modifier.height(bottom))
                            }
                            // Poster: the live poster; a selected card brings its tools (and their panel) in the strip under it.
                            PAGE_POSTER -> Column(modifier = Modifier.fillMaxSize()) {
                                // No card selected: no strip, the poster has the room (the Look page is a swipe away).
                                // It is held while it hides, so it slides down and fades with its tools still drawn.
                                val liveStrip = cardBlock?.takeIf { !peek }?.let { c ->
                                    PosterStrip(
                                        tools, if (container != null) c.insideName() else c.type.label, flexTypeIcon(c.type),
                                        container?.let { "In " + it.type.label }, container?.id
                                    )
                                }
                                val strip = rememberHeld(liveStrip)
                                Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                FlexViewPage(
                                    spec = sp,
                                    content = ct,
                                    assets = assets,
                                    plan = pl,
                                    onCard = { card -> spec?.let { base -> commit(rebaseSpec(card, sp, base)) } },
                                    selectedId = selectedBlock,
                                    onSelect = { select(it) },
                                    sheetOpen = activeTool != null && !peek,
                                    onPeek = { peek = it },
                                    level = sheetLevel,
                                    onLevel = { sheetLevel = it },
                                    onSheetClose = {
                                        openTool = null
                                        focusText = false
                                    },
                                    sheet = { placement ->
                                        val heldTool = rememberHeld(activeTool)
                                        if (heldTool != null) FlexFadeThrough(heldTool) { activeTool ->
                                            Column(modifier = Modifier.fillMaxSize()) {
                                                FlexPanelHeader(
                                                    title = activeTool.label,
                                                    onDone = {
                                                        openTool = null
                                                        focusText = false
                                                    }
                                                )
                                                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                                    when {
                                                        activeTool == FlexTool.NUDGE -> CompositionLocalProvider(LocalFlexFlat provides FlexFlat(titles = false)) {
                                                            Column(
                                                                modifier = Modifier
                                                                    .fillMaxSize()
                                                                    .verticalScroll(rememberScrollState())
                                                                    .padding(horizontal = Space.lg)
                                                            ) {
                                                                if (openCard != null) placement(openCard)
                                                            }
                                                        }
                                                        openCard != null -> Column(
                                                            modifier = Modifier
                                                                .fillMaxSize()
                                                                .verticalScroll(rememberScrollState())
                                                                .padding(horizontal = Space.lg)
                                                        ) {
                                                            FlexCardConfig(
                                                                blockId = openCard,
                                                                spec = sp,
                                                                content = ct,
                                                                assets = assets,
                                                                mode = FlexConfigMode.PANEL,
                                                                onChange = { continuous, transform ->
                                                                    update(continuous = continuous, transform = transform)
                                                                },
                                                                onSelect = { select(it) },
                                                                // Free placement (Tiles / Flow): the card floats where it is drawn now, or goes back into the layout.
                                                                onFloat = if (sp.style.layoutMode == FlexLayoutMode.SPLIT) ({ on: Boolean ->
                                                                    update { s -> s.withFloating(openCard, on, pl.box(openCard)) }
                                                                }) else null,
                                                                floatNote = "Every card is free in Free mode",
                                                                onAddOnPhoto = { photoId ->
                                                                    // The Add view of the Cards page, with the new card going on this photo.
                                                                    addOnPhoto = photoId
                                                                    adding = true
                                                                    openTool = null
                                                                    scope.launch { pagerState.animateScrollToPage(PAGE_CARDS) }
                                                                },
                                                                dataBound = use,
                                                                photoSlot = slotEdit,
                                                                data = if (dataTab && library != null && choiceBlock != null) ({
                                                                    FlexDataChoice(
                                                                        block = choiceBlock,
                                                                        binding = bindings[openCard] ?: FlexBinding(),
                                                                        library = library,
                                                                        onChange = { chosen -> bindings = bindings.choosingThen(spec ?: sp, library.sessions, openCard, chosen) },
                                                                        // The screen supplies a graph's subject (the exercise, the streak): only its window is chosen here.
                                                                        subjectFixed = share != null && choiceBlock.suppliedBy(share.source),
                                                                        anchor = ct.anchor(),
                                                                        onThen = { next -> bindings = bindings.withThen(spec ?: sp, library.sessions, openCard, next) }
                                                                    )
                                                                }) else null,
                                                                // A Before / after container of the Use screen: its dates (and sessions) are kept in its data choice.
                                                                pairDates = if (use && library != null && choiceBlock != null && choiceBlock.type == FlexBlockType.COMPARE) ({
                                                                    FlexDataChoice(
                                                                        block = choiceBlock,
                                                                        binding = bindings[openCard] ?: FlexBinding(),
                                                                        library = library,
                                                                        onChange = { chosen -> bindings = bindings + (openCard to chosen) },
                                                                        anchor = ct.anchor(),
                                                                        inside = (spec ?: sp).insideOf(openCard)
                                                                    )
                                                                }) else null,
                                                                pairLink = pl.pairLink(openCard),
                                                                openTab = activeTool.tab?.name,
                                                                showTabs = false,
                                                                focusText = focusText && activeTool == FlexTool.CONTENT,
                                                                onTextFocus = { on -> textFocused = on }
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    },
                                    onDuplicate = { id -> duplicateCard(id) },
                                    onLock = { id, on -> update { sp -> sp.copy(blocks = sp.blocks.map { if (it.id == id) it.copy(locked = on) else it }) } },
                                    onDelete = { id -> deleteCard(id) },
                                    onEditText = { id ->
                                        select(id)
                                        pendingEdit = id
                                    },
                                    onAutoAlign = { bestFit() },
                                    aligning = aligning,
                                    onMode = { setMode(it) },
                                    onResizeLayout = { tree ->
                                        // A card dropped at a height in its cell (cellY) keeps no place the border has made another size.
                                        update(continuous = true) { sp ->
                                            val moved = TileTree.resizedLeaves(sp.layout ?: pl.tree, tree)
                                            sp.copy(layout = tree, blocks = sp.blocks.map { if (it.id in moved && it.cellY >= 0f) it.copy(cellY = -1f) else it })
                                        }
                                    },
                                    onFreeBox = { id, x, y, w, h, continuous ->
                                        update(continuous = continuous) { sp ->
                                            sp.copy(blocks = sp.blocks.map { if (it.id == id) it.copy(freeX = x, freeY = y, freeW = w, freeH = h) else it })
                                        }
                                    },
                                    onLayer = { id, front ->
                                        update { sp ->
                                            val b = sp.blocks.first { it.id == id }
                                            val rest = sp.blocks.filter { it.id != id }
                                            sp.copy(blocks = if (front) rest + b else listOf(b) + rest)
                                        }
                                    },
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                    veiled = veil.up,
                                    // Assigned preset's editor: photo cards are slots (the shared item's photos), there is nothing to pick.
                                    // Use screen: the + of an empty card chooses its data; its delete button takes the card off this poster.
                                    onPickPhoto = if (slotEdit) null else ({ id: Int ->
                                        if (use) {
                                            fillFor = id
                                        } else {
                                            photoFor = id
                                            cardPicker.launch()
                                        }
                                    }),
                                    onRemoveEmpty = if (use) ({ id: Int -> removeEmpty(setOf(id)); Unit }) else null,
                                    onBusy = { pagerBusy = it },
                                    safeZones = use && safeZones,
                                    sideSheet = sideLayout
                                )
                                    if (sideLayout) {
                                if (strip != null) FlexToolStrip(
                                    vertical = true,
                                    tools = strip.tools,
                                    active = if (liveStrip != null) activeTool else null,
                                    onTool = { pickTool(it) },
                                    cardName = strip.cardName,
                                    cardIcon = strip.cardIcon,
                                    crumb = strip.crumb,
                                    onCrumb = strip.containerId?.let { id -> { select(id) } },
                                    visible = liveStrip != null
                                )
                                    }
                                }
                                if (!sideLayout) {
                                if (strip != null) FlexToolStrip(
                                    tools = strip.tools,
                                    active = if (liveStrip != null) activeTool else null,
                                    onTool = { pickTool(it) },
                                    cardName = strip.cardName,
                                    cardIcon = strip.cardIcon,
                                    crumb = strip.crumb,
                                    onCrumb = strip.containerId?.let { id -> { select(id) } },
                                    visible = liveStrip != null
                                )
                                }
                                Spacer(modifier = Modifier.height(bottom))
                            }
                            // Cards: the list, with Add at its head; picking a card goes to the Poster page with it selected.
                            else -> FlexCardsPage(
                                spec = sp,
                                content = ct,
                                assets = assets,
                                plan = pl,
                                selectedId = selectedBlock,
                                bottom = bottom,
                                onPick = { id -> select(id) },
                                adding = adding,
                                onAdd = { adding = true },
                                onAddBack = {
                                    adding = false
                                    addOnPhoto = null
                                },
                                addView = {
                                    FlexAddPage(
                                        spec = sp,
                                        content = ct,
                                        onAdd = { draft, newId ->
                                            // A refused add leaves the poster as it was (the full dialog tells why).
                                            val done = tryCommit(rebaseSpec(draft, sp, spec ?: sp))
                                            if (done) {
                                                // The new card is selected on the Poster page, with its tools in the strip and no panel open.
                                                adding = false
                                                addOnPhoto = null
                                                openTool = null
                                                select(newId)
                                            }
                                            done
                                        },
                                        library = if (use) library else null,
                                        screens = menuScreens,
                                        onPhotoId = addOnPhoto
                                    )
                                },
                                update = { transform -> update(transform = transform) },
                                reorder = { transform -> update(continuous = true, transform = transform) },
                                emptyTypes = spec?.blocks?.filter { it.id in emptyIds }?.associate { it.id to it.type }.orEmpty()
                            )
                        }
                    }
                    val typed = cardBlock?.takeIf { textFocused && activeTool == FlexTool.CONTENT && (it.type == FlexBlockType.HEADER || it.type == FlexBlockType.TEXT) }
                    if (typed != null) {
                        FlexTextToolbar(
                            st = sp.style,
                            type = if (typed.type == FlexBlockType.HEADER) FlexTextType.TITLE else FlexTextType.BODY,
                            onStyle = { f -> updateStyle(f) },
                            onSize = { t, v -> setTextSize(t, v) },
                            modifier = Modifier.align(Alignment.BottomCenter).imePadding()
                        )
                    }
                    deletedToken?.let { token ->
                        // Above the strip of the page that is showing (the Look page's, or the Poster page's while a card is selected).
                        val stripShown = when (pagerState.currentPage) {
                            PAGE_LOOK -> true
                            PAGE_POSTER -> cardBlock != null && !peek
                            else -> false
                        }
                        FlexUndoBar(
                            message = "Card deleted",
                            token = token,
                            onUndo = { undo() },
                            onGone = { if (deletedToken == token) deletedToken = null },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = bottom + (if (stripShown) FLEX_STRIP_HEIGHT else 0.dp) + Space.sm)
                        )
                    }
                }
            }
        }
    }
    val shareSpec = shareCopy?.drawn ?: shown
    val shareContent = content
    if (sharing && shareSpec != null && shareContent != null && initial != null) {
        FlexShareSheet(
            spec = shareSpec,
            content = shareContent,
            presetId = initial.id,
            bindings = shareCopy?.bindings ?: bindings,
            onKept = onKept,
            onDismiss = {
                sharing = false
                shareCopy = null
            },
            rememberChoices = !screenFlow,
            presetName = name,
            baseSpec = shareCopy?.base ?: spec
        )
    }
    if (full) FlexFullDialog { full = false }
    if (askEmpty) {
        AlertDialog(
            onDismissRequest = { askEmpty = false },
            title = { Text(if (emptyIds.size == 1) "1 card is empty" else "${emptyIds.size} cards are empty") },
            text = { Text("Empty cards are not shared. Share the poster without them, remove them from it, or go back and fill them in with the +.") },
            confirmButton = {
                Column(horizontalAlignment = Alignment.End) {
                    TextButton(onClick = {
                        askEmpty = false
                        // The poster stays as it is (no undo step): the sheet gets a copy without the empty cards, laid out again for it.
                        val sp = spec
                        val ct = content
                        if (sp != null && ct != null) {
                            val ids = emptyIds.toSet()
                            val base = sp.withoutCards(ids)
                            val left = bindings - ids
                            val snapshot = assets
                            scope.launch {
                                val drawn = withContext(Dispatchers.Default) { fittedTo(base.bound(left), ct, snapshot) }
                                shareCopy = ShareCopy(drawn, base, left)
                                sharing = true
                            }
                        }
                    }) { Text("Share without them") }
                    TextButton(onClick = {
                        askEmpty = false
                        // The share goes on with what is left (the poster as it is without them).
                        if (removeEmpty(emptyIds.toSet())) sharing = true
                    }) { Text("Remove empty cards") }
                }
            },
            dismissButton = { TextButton(onClick = { askEmpty = false }) { Text("Back to fill them") } }
        )
    }
    val fillBlock = fillFor?.let { id -> spec?.blocks?.firstOrNull { it.id == id } }
    if (fillBlock != null && library != null) {
        FlexFillDialog(
            block = fillBlock,
            library = library,
            onDone = { chosen ->
                // The poster's own cards, not the drawn ones: the cards of a group take the same session.
                spec?.let { sp -> bindings = bindings.choosingThen(sp, library.sessions, fillBlock.id, chosen) }
                fillFor = null
            },
            onCancel = { fillFor = null },
            anchor = content?.anchor() ?: flexToday(),
            inside = spec?.insideOf(fillBlock.id).orEmpty()
        )
    }
    if (nameDialog != 0) {
        val saving = nameDialog == 1
        AlertDialog(
            onDismissRequest = { nameDialog = 0 },
            title = { Text(if (saving) "Name this preset" else "Rename preset") },
            text = {
                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { nameDraft = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    enabled = nameDraft.isNotBlank(),
                    onClick = {
                        val chosen = nameDraft.trim()
                        nameDialog = 0
                        name = chosen
                        if (saving) save(chosen)
                    }
                ) { Text(if (saving) "Save" else "OK") }
            },
            dismissButton = { TextButton(onClick = { nameDialog = 0 }) { Text("Cancel") } }
        )
    }
    if (askDiscard) {
        AlertDialog(
            onDismissRequest = { askDiscard = false },
            title = { Text("Discard changes?") },
            text = { Text(if (use) "Your layout changes will not be kept." else "Your changes to this preset have not been saved.") },
            confirmButton = {
                TextButton(onClick = {
                    askDiscard = false
                    onClose()
                }) { Text("Discard") }
            },
            dismissButton = { TextButton(onClick = { askDiscard = false }) { Text("Keep editing") } }
        )
    }
}

/** What the Poster page's strip shows for the selected card (see [FlexToolStrip]); held while the strip hides. */
private data class PosterStrip(
    val tools: List<FlexTool>,
    val cardName: String,
    val cardIcon: androidx.compose.ui.graphics.vector.ImageVector,
    val crumb: String?,
    val containerId: Int?
)

/**
 * What "Share without them" hands the share sheet: [drawn], the poster as drawn without its empty cards (laid out again), [base] the
 * preset's own spec without them (stored with the picture, see [FlexSavedImages]) and the [bindings] that are left. The poster in the
 * editor is not changed.
 */
private class ShareCopy(val drawn: FlexSpec, val base: FlexSpec, val bindings: FlexBindings)

/** Refusals closer together than this belong to one drag (one buzz); a longer pause starts a new run. */
private const val REFUSED_RUN_GAP_MS = 500L

/**
 * The picture the poster's colours are taken from: its background photo (the one picked, or the share's own) when the
 * background is a photo, else the picture of the first card that has one; null when there is none.
 */
private fun flexColourPhotoOf(spec: FlexSpec?, content: FlexContent?): String? {
    if (spec == null || content == null) return null
    val style = spec.style
    if (style.bgMode == FlexBgMode.PHOTO) (style.photoUri ?: content.photoUri)?.let { return it }
    return spec.blocks.firstNotNullOfOrNull { b ->
        if (b.enabled && b.type == FlexBlockType.PHOTO && !b.isEmptyPhoto()) b.keys?.firstOrNull() ?: content.forBlock(b.id).photoUri else null
    }
}
