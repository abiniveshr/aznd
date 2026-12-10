@file:OptIn(ExperimentalMaterial3Api::class)

package com.ashrdev.aznd.ui.common.share

import androidx.compose.foundation.background
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.ui.calendar.CalendarZoom
import com.ashrdev.aznd.ui.calendar.MonthKey
import com.ashrdev.aznd.ui.calendar.inZoom
import com.ashrdev.aznd.ui.calendar.quadrantTitles
import com.ashrdev.aznd.ui.calendar.title
import com.ashrdev.aznd.ui.common.rememberImagePicker
import com.ashrdev.aznd.ui.common.tiling.DropZone
import com.ashrdev.aznd.ui.common.tiling.TileTree
import com.ashrdev.aznd.ui.components.AlertDialog
import com.ashrdev.aznd.ui.components.Card
import com.ashrdev.aznd.ui.components.OutlinedButton
import com.ashrdev.aznd.ui.components.OutlinedTextField
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.roundToInt
import com.ashrdev.aznd.ui.theme.Space

/*
 * The settings of one card (one FlexBlock) on a poster: the "rules in card edit".
 *
 * One tab row, the same for every card; a tab with nothing in it for this card is left out, and a card with only one
 * tab shows no row:
 *   Data     (Use screen) which data the card shows, supplied by the caller.
 *   Inside   (Before / after container) the cards inside it: open, reorder, move out, delete, add.
 *   Dates    (Before / after container) the two sides: their dates, the gap, how long each covers, whether they move together.
 *   Content  what the card shows, the main choice first: the stat of a Workout stats card, a Graph's metric, subject and range,
 *            a Calendar's source and period, a Photo's picture, which items and how many, the type's detail switch, its text;
 *            (a Before / after container has Inside and Dates tabs instead of Content, and its Layout starts with how its sides sit).
 *   Style    how it looks: the type's variants; for a photo its frame, "Use as background", turn and crop.
 *   Adjust   (photo) light, colour and effects: brightness, contrast, saturation, grain, vignette and more.
 *   Filters  (photo) the picture drawn in each named look, and how strongly the picked one is applied.
 *   On photo (photo) the cards laid on this photo, and a way to add one there.
 *   Layout   where it goes: the 3 × 3 alignment pad, Size,
 *            Spacing (a card on a photo: where on the photo it is pinned).
 * Move & resize (the nudge pads) is a tool of its own in the editor's strip, and Duplicate and Delete are the pill on the selected
 * card on the poster; neither is part of these settings.
 * Every change goes through [FlexCardConfig]'s onChange as a transform of the card with this id inside the poster the
 * caller holds (the caller budget-checks it and records undo, and may refuse it), and the panel always draws from the
 * spec it is given, never from what it asked for.
 */

/** Where the card settings are shown: under the poster for a card on it, or in the Add popup for a card on a draft. */
enum class FlexConfigMode { PANEL, ADD }

/** The tabs of the card settings, in the order they are shown. */
internal enum class CardTab(val label: String) {
    DATA("Data"), INSIDE("Inside"), CONTENT("Content"), DATES("Dates"), STYLE("Style"), ADJUST("Adjust"), FILTERS("Filters"),
    ON_PHOTO("On photo"), LAYOUT("Layout")
}

/**
 * The tabs the settings of [block] have: Data when the caller gives a data choice ([dataTab]), Content when the card has
 * something to pick or type, Style when it has looks, a photo with a picture Adjust and Filters, a photo of the poster that is not
 * its backdrop On photo, Layout unless it is the poster's backdrop. The editor reads this to
 * show them as the card tools of its strip while [FlexCardConfig] draws the open one.
 */
internal fun flexCardTabs(block: FlexBlock, dataTab: Boolean, dataBound: Boolean, photoSlot: Boolean): List<CardTab> {
    val type = block.type
    // A Before / after container reads as Inside / Dates / Layout; the dates are chosen in Dates (also on the Use screen).
    if (type == FlexBlockType.COMPARE) return listOf(CardTab.INSIDE, CardTab.DATES, CardTab.LAYOUT)
    val variants = block.variantLabels
    val backdrop = type == FlexBlockType.PHOTO && block.variant == FLEX_PHOTO_BACKGROUND_VARIANT
    val textual = !dataBound && (type == FlexBlockType.HEADER || type == FlexBlockType.TEXT)
    val hasContent = type == FlexBlockType.WORKOUT_STATS ||
        (type == FlexBlockType.PHOTO && !photoSlot && !dataBound && block.parent == 0) ||
        (!dataBound && (type == FlexBlockType.GRAPH || type == FlexBlockType.CALENDAR)) ||
        textual || block.isListy || block.flagText != null
    val hasStyle = type == FlexBlockType.PHOTO || variants.size >= 2
    return buildList {
        if (dataTab) add(CardTab.DATA)
        if (hasContent) add(CardTab.CONTENT)
        if (hasStyle) add(CardTab.STYLE)
        if (type == FlexBlockType.PHOTO && !block.isEmptyPhoto()) {
            add(CardTab.ADJUST)
            add(CardTab.FILTERS)
        }
        if (type == FlexBlockType.PHOTO && block.parent == 0 && !backdrop) add(CardTab.ON_PHOTO)
        if (!backdrop) add(CardTab.LAYOUT)
    }
}

/**
 * True for a kind of card that can sit inside a Before / after container: those whose content depends on a time window, a
 * session or a day (graphs, every Workout stats stat, exercises, calendars, streaks, photos).
 */
internal fun FlexBlockType.fitsInside(): Boolean = when (this) {
    FlexBlockType.GRAPH, FlexBlockType.WORKOUT_STATS, FlexBlockType.EXERCISES, FlexBlockType.CALENDAR,
    FlexBlockType.STREAKS, FlexBlockType.PHOTO -> true
    FlexBlockType.HEADER, FlexBlockType.DAY_NOTE, FlexBlockType.WORKOUT_PLAN, FlexBlockType.TEXT,
    FlexBlockType.MODEL, FlexBlockType.COMPARE -> false
}

/** A card this panel put on the poster, to be selected once the poster has it ([before] = the poster when asked). */
private class PendingSelect(val id: Int, val before: FlexSpec)

/**
 * The settings of the card [blockId] on [spec] (in [FlexConfigMode.ADD] the draft, which already holds the new card),
 * as tabs (see the note above). Plain content (a Column, no scrolling of its own): the caller puts it in a scrolling
 * bottom half or a popup. [onSelect] moves the caller's focus: to a card this panel added ("Add another"), once that
 * card is on the poster.
 */
@Composable
internal fun FlexCardConfig(
    blockId: Int,
    spec: FlexSpec,
    content: FlexContent,
    assets: FlexAssets,
    mode: FlexConfigMode,
    onChange: (continuous: Boolean, transform: (FlexSpec) -> FlexSpec) -> Unit,
    onSelect: (Int?) -> Unit,
    modifier: Modifier = Modifier,
    /**
     * The card's data is chosen by its data choice (the Use screen's [FlexDataChoice] is the [data] tab): the options
     * that pick data (graph variables and range, calendar source and period, photo, text, which items) are left out
     * here, since the data choice would override them.
     */
    dataBound: Boolean = false,
    /** Blueprint editor: a Photo card is "the screen's photo #n" (nothing to pick). */
    photoSlot: Boolean = false,
    /** The Data tab's content (Use screen); null = no such tab. */
    data: (@Composable () -> Unit)? = null,
    /**
     * The Dates tab of a Before / after container when its dates are chosen elsewhere (the Use screen keeps them, and the
     * sessions, in its data choice); null: the container's own dates are edited here.
     */
    pairDates: (@Composable () -> Unit)? = null,
    /** What Auto chose for a Before / after container on the poster ([FlexPlan.pairLink]); null until the poster has it. */
    pairLink: FlexPairLink? = null,
    /**
     * The open tab when the caller shows the tabs itself (as the tools of its strip; [showTabs] false); [CardTab.name], and the
     * first tab when it is null or the card has no such tab.
     */
    openTab: String? = null,
    /** False when the caller draws the tabs (see [flexCardTabs]); this then draws only the open one. */
    showTabs: Boolean = true,
    /** A Title or Text card's text field takes the focus (and the keyboard) as it appears: the poster's double tap on such a card. */
    focusText: Boolean = false,
    /** A photo card's "Add on this photo": opens the list of cards to add, the new one going on the photo with this id; null (the Add popup) = no On photo tab. */
    onAddOnPhoto: ((photoId: Int) -> Unit)? = null,
    /** The "Free placement" switch of the Layout tool (Tiles / Flow only; see [FlexBlock.placement]): sets the card floating or back in the layout; null: the switch is not shown. */
    onFloat: ((floating: Boolean) -> Unit)? = null,
    /** With no [onFloat]: why the switch cannot be used here (shown with the switch turned off and dimmed); null: it is not shown at all. */
    floatNote: String? = null,
    /** Told when a Title or Text card's text field gains or loses the focus (the editor's keyboard toolbar follows it). */
    onTextFocus: (Boolean) -> Unit = {}
) {
    val block = spec.blocks.firstOrNull { it.id == blockId }
    // Each card reads its own part of the content (two cards may show different sessions).
    @Suppress("NAME_SHADOWING")
    val content = content.forBlock(blockId)
    val selectNow by rememberUpdatedState(onSelect)

    // The caller may refuse a change (the poster is full), so a card added here is selected only once it is really
    // on the poster; a later change that does not hold it means it was refused, and nothing is selected.
    var pending by remember(blockId) { mutableStateOf<PendingSelect?>(null) }
    LaunchedEffect(spec, pending) {
        val p = pending ?: return@LaunchedEffect
        if (spec.blocks.any { it.id == p.id }) {
            pending = null
            selectNow(p.id)
        } else if (spec != p.before) {
            pending = null
        }
    }

    /** Changes this card, as it is in the poster at the time the change is made. */
    fun edit(continuous: Boolean = false, f: (FlexBlock) -> FlexBlock) {
        onChange(continuous) { sp -> sp.copy(blocks = sp.blocks.map { if (it.id == blockId) f(it) else it }) }
    }

    /** Puts a new card inside this Before / after container, then selects it once the poster has it. */
    fun addInside(kind: FlexInsideKind) {
        val newId = spec.nextBlockId()
        onChange(false) { sp -> sp.withInside(blockId, flexInsideCard(kind, newId)) }
        pending = PendingSelect(newId, spec)
    }

    /** Puts a new card made from this one ([make] gets this card and the new id) right after it, then selects it. */
    fun addAfter(make: (FlexBlock, Int) -> FlexBlock) {
        val newId = spec.nextBlockId()
        onChange(false) { sp -> sp.withCardAfter(blockId, newId, make) }
        pending = PendingSelect(newId, spec)
    }

    // The open tab is kept per card: another card starts on its first tab.
    key(blockId) {
        Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.md)) {
            if (block == null) {
                ConfigHint("This card is no longer on the poster.")
            } else {
                when {
                    !block.enabled -> ConfigHint("This card is hidden. Turn it on in Cards to show it on the poster.")
                    !content.has(block.type) -> ConfigHint("Nothing to show for this card here.")
                }

                val type = block.type
                // The look variants, the items and the detail switch come from the card (a Workout stats card's from its
                // stat): a Graph has one look (bars or line is each variable's own), so it shows no Style.
                val variants = block.variantLabels
                val hero = variants.getOrNull(block.variant) == "Hero"
                val backdrop = type == FlexBlockType.PHOTO && block.variant == FLEX_PHOTO_BACKGROUND_VARIANT
                val textual = !dataBound && (type == FlexBlockType.HEADER || type == FlexBlockType.TEXT)

                val tabs = flexCardTabs(block, dataTab = data != null, dataBound = dataBound, photoSlot = photoSlot)
                    .filter { it != CardTab.ON_PHOTO || onAddOnPhoto != null }
                var savedTab by rememberSaveable(blockId) { mutableStateOf("") }
                val tab = tabs.firstOrNull { it.name == (openTab ?: savedTab) } ?: tabs.firstOrNull()
                if (showTabs && tabs.size > 1 && tab != null) {
                    FlexTabs(tabs, tab, { it.label }) { picked -> savedTab = picked.name }
                }

                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.md)) {
                    when (tab) {
                        CardTab.DATA -> data?.invoke()
                        CardTab.INSIDE -> CompareInside(
                            container = block,
                            spec = spec,
                            onOpen = { id -> selectNow(id) },
                            onAdd = { kind -> addInside(kind) },
                            change = { f -> onChange(false, f) },
                            drag = { f -> onChange(true, f) }
                        )
                        CardTab.DATES -> {
                            if (pairDates != null) pairDates() else {
                                val pair = spec.pairOf(block)
                                FlexCompareDates(
                                    block.time, content.anchor(), pair.beforeLabel, pair.afterLabel, { t -> edit { it.copy(time = t) } },
                                    points = pair.points,
                                    onPoints = { n -> edit { it.copy(pair = it.compareRules().copy(points = n)) } },
                                    labels = block.pair?.pointLabels(block.time, spec.holdsSessions(block.id))
                                )
                            }
                        }
                        CardTab.CONTENT -> {
                            when (type) {
                                FlexBlockType.WORKOUT_STATS -> WorkoutStatsOptions(
                                    block = block,
                                    spec = spec,
                                    content = content,
                                    stats = FlexWorkoutStat.entries.toList(),
                                    dataBound = dataBound,
                                    edit = { c, f -> edit(c, f) },
                                    onAddStat = { stat -> addAfter { from, id -> from.copy(id = id, stat = stat, variant = 0, keys = null) } }
                                )
                                FlexBlockType.GRAPH -> if (!dataBound) GraphOptions(block, content) { f -> edit(false, f) }
                                FlexBlockType.CALENDAR -> if (!dataBound) CalendarOptions(
                                    inside = block.parent != 0,
                                    block = block,
                                    spec = spec,
                                    content = content,
                                    edit = { f -> edit { it.copy(cal = f(it.cal)) } },
                                    onAdd = { cal -> addAfter { from, id -> from.copy(id = id, cal = cal) } }
                                )
                                FlexBlockType.PHOTO -> if (!photoSlot && !dataBound && block.parent == 0) PhotoPick(block) { c, f -> edit(c, f) }
                                else -> Unit
                            }
                            if (block.isListy) {
                                // A hero look shows one item (the first picked), so it has no count.
                                ItemOptions(if (dataBound) emptyList() else content.choices(type), block, hideCount = hero) { c, f -> edit(c, f) }
                            }
                            block.flagText?.let { label -> SwitchRow(label, block.flag) { on -> edit { it.copy(flag = on) } } }
                            if (textual) {
                                val textFocus = remember { FocusRequester() }
                                if (focusText) LaunchedEffect(Unit) { runCatching { textFocus.requestFocus() } }
                                FlexTextField(
                                    value = block.text,
                                    onCommit = { t -> edit(continuous = true) { it.copy(text = t.take(300)) } },
                                    label = if (type == FlexBlockType.TEXT) "Text" else "Title (empty = default)",
                                    modifier = Modifier.focusRequester(textFocus),
                                    onFocus = onTextFocus
                                )
                            }
                        }
                        CardTab.STYLE -> {
                            if (type == FlexBlockType.PHOTO) {
                                PhotoStyle(block, backdrop, content, assets) { c, f -> edit(c, f) }
                            } else {
                                StyleChoice(
                                    "Style", variants, block.variant,
                                    // A card inside a container is drawn by its container, so it keeps the plain choice.
                                    preview = if (block.parent == 0 && type != FlexBlockType.COMPARE) StylePreview(spec.style, block, content) else null
                                ) { v -> edit { it.copy(variant = v) } }
                            }
                        }
                        CardTab.ADJUST -> FlexPhotoAdjustPanel(block.photoAdjust) { c, f -> edit(c) { it.copy(photoAdjust = f(it.photoAdjust)) } }
                        CardTab.FILTERS -> FlexPhotoFilters(
                            block.photoAdjust,
                            (block.keys?.firstOrNull() ?: content.photoUri)?.let { assets.images[it] }
                        ) { c, f -> edit(c) { it.copy(photoAdjust = f(it.photoAdjust)) } }
                        CardTab.ON_PHOTO -> FlexOnPhotoCards(
                            photo = block,
                            spec = spec,
                            onOpen = { id -> selectNow(id) },
                            onAdd = { onAddOnPhoto?.invoke(block.id) }
                        )
                        CardTab.LAYOUT -> {
                            if (type == FlexBlockType.COMPARE) CompareLayout(block, spec, pairLink) { f -> edit(false, f) }
                            LayoutOptions(block, onFloat?.takeIf { block.canFloat() }, floatNote.takeIf { block.canFloat() }) { c, f -> edit(c, f) }
                        }
                        null -> Unit
                    }
                }
            }
        }
    }
}

/**
 * Set by the preset editor: deletes the card with this id at once (the editor then offers Undo in a bar). Where it is null (the
 * Add popup) a card's Delete asks first with [FlexDeleteCardDialog].
 */
internal val LocalFlexDeleteCard = compositionLocalOf<((Int) -> Unit)?> { null }

/** The question before a card is deleted, where there is no editor to offer Undo (see [LocalFlexDeleteCard]). */
@Composable
internal fun FlexDeleteCardDialog(onDelete: () -> Unit, onKeep: () -> Unit, withInside: Boolean = false) {
    AlertDialog(
        onDismissRequest = onKeep,
        title = { Text("Delete this card?") },
        text = { Text(if (withInside) "It and the cards inside it are taken off the poster. Undo brings them back." else "It is taken off the poster. Undo brings it back.") },
        confirmButton = { TextButton(onClick = onDelete) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = onKeep) { Text("Keep") } }
    )
}

// ---------------------------------------------------------------------------------------------
// Layout tab
// ---------------------------------------------------------------------------------------------

/**
 * Where the card goes and how big its content is: the alignment pad beside Size and Spacing. A card on a photo (see [FlexBlock.overlay];
 * it is put there and taken off by dragging it on the poster) has the pad say where on the photo it sits: its rows pin it to the top,
 * middle or bottom of the photo, its columns line its content up. Above them, in Tiles / Flow, the "Free placement" row ([FlexFloatRow]). (Where a card sits on the poster's height is set by dragging it, see [FlexBlock.cellY].)
 */
@Composable
private fun LayoutOptions(
    block: FlexBlock,
    onFloat: ((floating: Boolean) -> Unit)?,
    floatNote: String?,
    edit: (continuous: Boolean, (FlexBlock) -> FlexBlock) -> Unit
) {
    // Free placement: the card is moved anywhere (snapping to lines), and the other cards make room for it.
    if (onFloat != null) {
        FlexFloatRow(block.floats, onFloat)
        Spacer(modifier = Modifier.height(Space.md))
    } else if (floatNote != null) {
        FlexFloatRow(false, {}, enabled = false, note = floatNote)
        Spacer(modifier = Modifier.height(Space.md))
    }
    // A card is laid on a photo (and taken off it) by dragging it on the poster, not here; on a photo its pad places it on the photo.
    Row(horizontalArrangement = Arrangement.spacedBy(Space.lg), verticalAlignment = Alignment.Top) {
        Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            FlexFieldLabel(if (block.overlay) "Position on photo" else "Align content")
            if (block.overlay) {
                // On a photo the rows are where it is pinned on the photo (the top, the middle or the bottom), the columns how its content lines up.
                val row = when (block.pin) {
                    FlexPin.TOP -> FlexVAlign.TOP
                    FlexPin.MIDDLE -> FlexVAlign.CENTER
                    else -> FlexVAlign.BOTTOM
                }
                FlexAlignPad(block.hAlign, row) { h, v ->
                    val pin = when (v) {
                        FlexVAlign.TOP -> FlexPin.TOP
                        FlexVAlign.CENTER -> FlexPin.MIDDLE
                        FlexVAlign.BOTTOM -> FlexPin.BOTTOM
                    }
                    edit(false) { it.copy(hAlign = h, pin = pin) }
                }
            } else {
                FlexAlignPad(block.hAlign, block.vAlign) { h, v -> edit(false) { it.copy(hAlign = h, vAlign = v) } }
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.md)) {
            if (block.hasSpacing()) {
                Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    FlexFieldLabel("Spacing")
                    FlexSegmented(FlexSpacing.entries.toList(), block.spacing, { it.label }) { picked ->
                        edit(false) { it.copy(spacing = picked) }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Before / after
// ---------------------------------------------------------------------------------------------

/**
 * This time as a before / after pair needs it: a window that has an earlier one ([forHousing]). All time has none, so it becomes the
 * past month.
 */
internal fun FlexTime.forPair(): FlexTime =
    (if (span.isAll) copy(span = FlexSpan(1, FlexTimeUnit.MONTH), back = 0) else this).forHousing()

/** The Before / after container's rules, as the container reads them: its own, else the defaults. */
private fun FlexBlock.compareRules(): FlexPair = pair ?: FlexPair()

/** The label pairs the Labels control offers (the first is the default). */
private val LABEL_PAIRS = listOf("Before" to "After", "Then" to "Now", "Last" to "This")

/** The first choice of the Labels control: the labels follow the container's time ([FlexPair.autoLabels]). */
private const val LABELS_AUTO = "Auto"

/** The words of the Labels choice that stands for [pair]'s labels: one of the pairs, else Custom. */
private fun labelChoiceOf(pair: FlexPair): String =
    LABEL_PAIRS.firstOrNull { it.first == pair.beforeLabel && it.second == pair.afterLabel }?.let { "${it.first} / ${it.second}" } ?: "Custom"

/**
 * The Layout tab of a Before / after container, above the common layout controls: how its two sides sit (Auto lets the layout
 * pick and says what it chose), their labels, whether the change chips and the graph overlay are on, and, when a card inside
 * uses them, what each side adds up per and by.
 */
@Composable
private fun CompareLayout(
    block: FlexBlock,
    spec: FlexSpec,
    autoLink: FlexPairLink?,
    edit: ((FlexBlock) -> FlexBlock) -> Unit
) {
    val pair = block.compareRules()
    fun setPair(f: (FlexPair) -> FlexPair) = edit { it.copy(pair = f(it.compareRules())) }
    Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
        Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            FlexFieldLabel("Sides")
            // A timeline with more points than the poster has columns for is never side by side.
            val columns = flexMaxPointColumns(spec.style.aspect)
            val sideOk = pair.points <= columns
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm), modifier = Modifier.fillMaxWidth()) {
                FlexPairLink.entries.forEach { link ->
                    val blocked = link == FlexPairLink.SIDE_BY_SIDE && !sideOk
                    SidesTile(
                        link = link,
                        // Auto says what the layout chose for this poster under its name; Side by side says why it is off.
                        note = if (blocked) "up to $columns points" else if (link == FlexPairLink.AUTO) autoLink?.label?.lowercase() else null,
                        selected = pair.link == link,
                        enabled = !blocked,
                        modifier = Modifier.weight(1f)
                    ) { setPair { it.copy(link = link) } }
                }
            }
        }
        val choices = listOf(LABELS_AUTO) + LABEL_PAIRS.map { "${it.first} / ${it.second}" } + "Custom"
        val current = labelChoiceOf(pair)
        // What the sides are called now: with Auto on, the words worked out from the container's time.
        val shown = spec.pairOf(block)
        var custom by remember(block.id) { mutableStateOf(!pair.autoLabels && current == "Custom") }
        Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            FlexFieldLabel("Labels")
            // Custom labels are for two points; a timeline's earlier points read as auto text.
            ChipChoice(choices, if (pair.autoLabels) LABELS_AUTO else if (custom) "Custom" else current, { it }, { it != "Custom" || pair.points == FLEX_POINTS_MIN }) { picked ->
                if (picked == LABELS_AUTO) {
                    custom = false
                    setPair { it.copy(autoLabels = true) }
                } else if (picked == "Custom") {
                    custom = true
                    // Custom starts from the words that were showing.
                    setPair { it.copy(autoLabels = false, beforeLabel = shown.beforeLabel, afterLabel = shown.afterLabel) }
                } else {
                    custom = false
                    LABEL_PAIRS.firstOrNull { "${it.first} / ${it.second}" == picked }?.let { p ->
                        setPair { it.copy(autoLabels = false, beforeLabel = p.first, afterLabel = p.second) }
                    }
                }
            }
            if (pair.autoLabels) {
                Text(
                    pair.pointLabels(block.time, spec.holdsSessions(block.id)).joinToString(" / "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (custom && !pair.autoLabels && pair.points == FLEX_POINTS_MIN) {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                Box(modifier = Modifier.weight(1f)) {
                    FlexTextField(pair.beforeLabel, { t -> setPair { it.copy(beforeLabel = t.take(FLEX_LABEL_MAX)) } }, "Before side")
                }
                Box(modifier = Modifier.weight(1f)) {
                    FlexTextField(pair.afterLabel, { t -> setPair { it.copy(afterLabel = t.take(FLEX_LABEL_MAX)) } }, "After side")
                }
            }
        }
        SwitchRow("Show change", pair.showChange) { on -> setPair { it.copy(showChange = on) } }
        if (spec.compareHoldsGraph(block.id)) {
            SwitchRow("Overlay graphs", pair.overlayGraphs) { on -> setPair { it.copy(overlayGraphs = on) } }
        }
        // Only the cards that group their data (totals, graphs, exercises) use these two.
        if (spec.compareUsesPer(block.id)) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                FlexFieldLabel("Shown per")
                FlexSegmented(FlexPer.entries.toList(), pair.per, { it.label }) { picked -> setPair { it.copy(per = picked) } }
            }
        }
        if (spec.compareUsesItem(block.id)) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                FlexFieldLabel("Per item")
                FlexSegmented(FlexPerItem.entries.toList(), pair.item, { it.label }) { picked -> setPair { it.copy(item = picked) } }
            }
        }
        HorizontalDivider()
    }
}

/**
 * One choice of the Sides control: a tiny diagram of how the two sides sit (two panels side by side, one above the other, or a
 * panel cut in two for Auto, which lets the layout pick), the name under it and, for Auto, what it chose ([note]).
 */
@Composable
private fun SidesTile(link: FlexPairLink, note: String?, selected: Boolean, modifier: Modifier = Modifier, enabled: Boolean = true, onPick: () -> Unit) {
    val ink = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    val fill = ink.copy(alpha = 0.22f)
    val shape = MaterialTheme.shapes.medium
    Column(
        modifier = modifier
            .heightIn(min = 88.dp)
            .clip(shape)
            .background(if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f) else Color.Transparent)
            .border(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, shape)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onPick)
            .alpha(if (enabled) 1f else 0.38f)
            .padding(Space.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.xs)
    ) {
        Canvas(modifier = Modifier.size(width = 48.dp, height = 36.dp)) {
            val gap = 4.dp.toPx()
            val r = CornerRadius(3.dp.toPx())
            when (link) {
                FlexPairLink.SIDE_BY_SIDE -> {
                    val w = (size.width - gap) / 2f
                    drawRoundRect(fill, Offset.Zero, Size(w, size.height), r)
                    drawRoundRect(fill, Offset(w + gap, 0f), Size(w, size.height), r)
                    drawRoundRect(ink, Offset.Zero, Size(w, size.height), r, style = Stroke(1.5.dp.toPx()))
                    drawRoundRect(ink, Offset(w + gap, 0f), Size(w, size.height), r, style = Stroke(1.5.dp.toPx()))
                }
                FlexPairLink.STACKED -> {
                    val h = (size.height - gap) / 2f
                    drawRoundRect(fill, Offset.Zero, Size(size.width, h), r)
                    drawRoundRect(fill, Offset(0f, h + gap), Size(size.width, h), r)
                    drawRoundRect(ink, Offset.Zero, Size(size.width, h), r, style = Stroke(1.5.dp.toPx()))
                    drawRoundRect(ink, Offset(0f, h + gap), Size(size.width, h), r, style = Stroke(1.5.dp.toPx()))
                }
                FlexPairLink.AUTO -> {
                    drawRoundRect(fill, Offset.Zero, size, r)
                    drawRoundRect(ink, Offset.Zero, size, r, style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))))
                    drawLine(ink, Offset(size.width * 0.3f, size.height), Offset(size.width * 0.7f, 0f), strokeWidth = 1.5.dp.toPx())
                }
            }
        }
        Text(link.label, style = MaterialTheme.typography.labelLarge, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (note != null) Text(note, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

/**
 * The Inside tab of a Before / after container: the cards inside it as rows (tap one to edit it; its menu moves it up or down,
 * out onto the poster, or deletes it) and "Add inside" for the kinds of card that fit.
 */
@Composable
private fun CompareInside(
    container: FlexBlock,
    spec: FlexSpec,
    onOpen: (Int) -> Unit,
    onAdd: (FlexInsideKind) -> Unit,
    change: ((FlexSpec) -> FlexSpec) -> Unit,
    /** A change made while a row is dragged: the steps of one drag are one undo step. */
    drag: ((FlexSpec) -> FlexSpec) -> Unit
) {
    val inside = spec.insideOf(container.id)
    var adding by remember { mutableStateOf(false) }
    var deleteFor by remember { mutableStateOf<Int?>(null) }
    val deleteNow = LocalFlexDeleteCard.current
    deleteFor?.let { id ->
        FlexDeleteCardDialog(
            onDelete = {
                deleteFor = null
                change { sp -> sp.withoutBlock(id) }
            },
            onKeep = { deleteFor = null }
        )
    }
    val choices = remember(spec.blocks, container.id) { flexInsideChoices(spec, container.id) }
    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        FlexFieldLabel("Inside")
        if (inside.isEmpty()) {
            Text("Nothing inside yet", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        // Drag a row by its handle to reorder (what the Cards list does); the menu keeps Move up / down for a tap.
        FlexDragColumn(
            items = inside,
            keyOf = { it.id },
            onMove = { from, to ->
                val id = inside.getOrNull(from)?.id
                if (id != null) drag { sp -> sp.withInsideMoved(id, to - from) }
            }
        ) { child, i, handle, held ->
            FlexInsideRow(
                block = child,
                spec = spec,
                canUp = i > 0,
                canDown = i < inside.lastIndex,
                selected = held,
                onOpen = { onOpen(child.id) },
                onUp = { change { sp -> sp.withInsideMoved(child.id, -1) } },
                onDown = { change { sp -> sp.withInsideMoved(child.id, 1) } },
                onOut = { change { sp -> sp.movedOut(child.id) } },
                onDelete = { if (deleteNow != null) deleteNow(child.id) else deleteFor = child.id },
                onEnabled = { on -> change { sp -> sp.copy(blocks = sp.blocks.map { if (it.id == child.id) it.copy(enabled = on) else it }) } },
                handle = handle
            )
        }
        OutlinedButton(onClick = { adding = true }, enabled = choices.any { it.available }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(Space.sm))
            Text("Add inside")
        }
    }
    if (adding) {
        FlexInsideDialog(
            kinds = choices,
            onPick = { kind ->
                adding = false
                onAdd(kind)
            },
            onCancel = { adding = false }
        )
    }
}

/**
 * One card inside a container as a row: its icon, name and what it is set to (tap to edit it), an on / off switch and a menu
 * (move up, move down, move out onto the poster, delete). Used by the Inside tab and by the Cards list, where [selected] marks
 * the card being edited.
 */
@Composable
internal fun FlexInsideRow(
    block: FlexBlock,
    spec: FlexSpec,
    canUp: Boolean,
    canDown: Boolean,
    selected: Boolean,
    onOpen: () -> Unit,
    onUp: () -> Unit,
    onDown: () -> Unit,
    onOut: () -> Unit,
    onDelete: () -> Unit,
    onEnabled: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    /** The modifier of a drag handle ([FlexDragColumn]): the row then starts with the handle; null = no handle (the Cards list reorders its own way). */
    handle: Modifier? = null
) {
    var menu by remember { mutableStateOf(false) }
    val summary = flexCardSummary(block, block.type, spec)
    val tint = if (block.enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
            .clickable(onClick = onOpen)
            .padding(start = if (handle == null) Space.md else Space.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (handle != null) {
            Icon(
                Icons.Default.DragHandle,
                contentDescription = "Drag to reorder",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = handle.size(48.dp).padding(12.dp)
            )
        }
        Icon(flexTypeIcon(block.type), contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
        Spacer(modifier = Modifier.width(Space.md))
        Column(modifier = Modifier.weight(1f).padding(vertical = Space.sm)) {
            Text(block.insideName(), style = MaterialTheme.typography.titleSmall, color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (summary.isNotBlank()) {
                Text(
                    summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Switch(
            checked = block.enabled,
            onCheckedChange = onEnabled,
            modifier = Modifier.semantics { contentDescription = "Show ${block.insideName()} inside" }
        )
        Box {
            IconButton(onClick = { menu = true }) {
                Icon(Icons.Default.MoreVert, contentDescription = "More for ${block.insideName()}")
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text("Move up") },
                    leadingIcon = { Icon(Icons.Default.ArrowUpward, contentDescription = null) },
                    enabled = canUp,
                    onClick = {
                        menu = false
                        onUp()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Move down") },
                    leadingIcon = { Icon(Icons.Default.ArrowDownward, contentDescription = null) },
                    enabled = canDown,
                    onClick = {
                        menu = false
                        onDown()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Move out to the poster") },
                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null) },
                    onClick = {
                        menu = false
                        onOut()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                    leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                    onClick = {
                        menu = false
                        onDelete()
                    }
                )
            }
        }
    }
}

/** The name of a card in a list inside a container: a Workout stats card by its stat. */
internal fun FlexBlock.insideName(): String = if (type == FlexBlockType.WORKOUT_STATS) stat.label else type.label

/**
 * The subject (the exercise, the streak) of each line of a graph or Metric change card that has one, picked among the series the
 * content has. "Ask when making" leaves it open, as the preset editor did before: the Use screen then asks.
 */
@Composable
private fun SubjectEdit(block: FlexBlock, content: FlexContent, edit: ((FlexBlock) -> FlexBlock) -> Unit) {
    block.graph.lines.forEachIndexed { i, line ->
        val kind = line.kind ?: return@forEachIndexed
        if (!kind.asksSubject) return@forEachIndexed
        val options = content.graphs.filter { it.metric == kind.id && it.subject != null }
        if (options.isEmpty()) return@forEachIndexed
        val same = block.graph.lines.count { it.kind?.subject == kind.subject }
        val nth = block.graph.lines.take(i).count { it.kind?.subject == kind.subject } + 1
        val current = options.firstOrNull { it.subject == line.subject }
        FlexPickField(
            label = if (same > 1) "${kind.subject.label} $nth" else kind.subject.label,
            valueText = current?.subjectName ?: "Ask when making",
            options = listOf<FlexGraphSeries?>(null) + options,
            optionLabel = { it?.subjectName ?: "Ask when making" },
            isSelected = { it?.subject == line.subject },
            placeholder = current == null
        ) { picked ->
            edit { b -> b.copy(graph = b.graph.copy(lines = b.graph.lines.mapIndexed { j, l -> if (j == i) l.copy(subject = picked?.subject) else l })) }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Spec edits
// ---------------------------------------------------------------------------------------------

/** Duplicate: a card as it is, with another id. A grouped card's copy stays in its group (see [withBlockAfter]). */
private fun copyOf(from: FlexBlock, id: Int): FlexBlock = from.copy(id = id)

/** The poster with a card made from [afterId] ([make] gets it and [newId]) put right after it, in no box of its own yet. */
private fun FlexSpec.withCardAfter(afterId: Int, newId: Int, make: (FlexBlock, Int) -> FlexBlock): FlexSpec {
    val from = blocks.firstOrNull { it.id == afterId }
    return if (from == null || blocks.any { it.id == newId }) this else withBlockAfter(afterId, make(from, newId).unplaced())
}

/**
 * The poster with a copy of the card [id] (as [newId]) right after it: what Duplicate does, in the card's settings and on the poster.
 * A Before / after container is copied with the cards inside it (they take the ids after [newId]); a card inside one is copied inside it.
 * The copy of a card that has a box of its own (a floating card, or any card of a Free poster) lies one step ([DUPLICATE_STEP] of the poster's
 * width) down and right of it, inside the poster, so it is seen at once and does not hide the card it was made from.
 */
internal fun FlexSpec.withDuplicate(id: Int, newId: Int): FlexSpec {
    val from = blocks.firstOrNull { it.id == id } ?: return this
    val whole = withCardAfter(id, newId, ::copyOf)
    val boxed = from.placed && (from.floats || style.layoutMode == FlexLayoutMode.FREE)
    val copied = if (!boxed || whole === this) whole else {
        val step = style.aspect.width * DUPLICATE_STEP
        val x = (from.freeX + step).coerceAtMost((style.aspect.width - from.freeW).coerceAtLeast(0f))
        val y = (from.freeY + step).let { if (style.aspect.height > 0) it.coerceAtMost((style.aspect.height - from.freeH).coerceAtLeast(0f)) else it }
        whole.copy(blocks = whole.blocks.map { if (it.id == newId) it.copy(freeX = x, freeY = y, freeW = from.freeW, freeH = from.freeH) else it })
    }
    if (from.type != FlexBlockType.COMPARE || copied === this) return copied
    val kids = insideOf(id).mapIndexed { i, kid -> kid.copy(id = newId + 1 + i, parent = newId).unplaced() }
    val at = copied.blocks.indexOfLast { it.id == id || it.parent == id }
    return copied.copy(blocks = copied.blocks.toMutableList().also { it.addAll(at + 1, kids) })
}

/** How far a duplicated card with a box of its own is offset from the original, as a share of the poster's width. */
private const val DUPLICATE_STEP = 0.04f

/** The cards inside the Before / after container [id], in the poster's card order. */
internal fun FlexSpec.insideOf(id: Int): List<FlexBlock> = blocks.filter { it.parent == id }

/**
 * The poster with [child] put inside the Before / after container [containerId], after the cards already inside it. A card inside
 * a container is not a tile, so it is not in the tiling.
 */
internal fun FlexSpec.withInside(containerId: Int, child: FlexBlock): FlexSpec {
    val at = blocks.indexOfLast { it.id == containerId || it.parent == containerId }
    if (at < 0 || blocks.any { it.id == child.id }) return this
    return copy(blocks = blocks.toMutableList().also { it.add(at + 1, child.copy(parent = containerId).unplaced()) })
}

/** The poster with the card inside a container [id] swapped with its neighbour inside the same container ([delta] -1 up, +1 down). */
internal fun FlexSpec.withInsideMoved(id: Int, delta: Int): FlexSpec {
    val me = blocks.firstOrNull { it.id == id && it.parent != 0 } ?: return this
    val mates = blocks.indices.filter { blocks[it].parent == me.parent }
    val at = mates.indexOfFirst { blocks[it].id == id }
    val to = at + delta
    if (at < 0 || to !in mates.indices) return this
    val list = blocks.toMutableList()
    val a = mates[at]
    val b = mates[to]
    list[a] = blocks[b]
    list[b] = blocks[a]
    return copy(blocks = list)
}

/** The poster with the card inside a container taken out onto the poster, in a row of its own right after the container. */
internal fun FlexSpec.movedOut(id: Int): FlexSpec {
    val me = blocks.firstOrNull { it.id == id && it.parent != 0 } ?: return this
    val rest = copy(blocks = blocks.filter { it.id != id })
    val placed = rest.withBlockAfter(me.parent, me.copy(parent = 0).unplaced())
    // The container's cards stay together after it: the card goes after the last of them, not between them.
    val others = placed.blocks.filter { it.id != id }
    val at = others.indexOfLast { it.id == me.parent || it.parent == me.parent }
    val out = placed.blocks.first { it.id == id }
    return placed.copy(blocks = others.toMutableList().also { it.add(at + 1, out) })
}

/** The poster with the card [id] of the poster moved inside the Before / after container [containerId] (out of the tiling). */
internal fun FlexSpec.movedInto(id: Int, containerId: Int): FlexSpec {
    val me = blocks.firstOrNull { it.id == id && it.parent == 0 } ?: return this
    if (!me.type.fitsInside() || blocks.none { it.id == containerId && it.type == FlexBlockType.COMPARE }) return this
    val rest = blocks.filter { it.id != id }
    val at = rest.indexOfLast { it.id == containerId || it.parent == containerId }
    val list = rest.toMutableList().also {
        it.add(at + 1, me.copy(parent = containerId, group = 0, overlay = false, cellY = -1f).unplaced())
    }
    val top = list.filter { it.parent == 0 }.map { it.id }.toSet()
    return copy(blocks = list, layout = layout?.let { TileTree.prune(it, top) })
}

/** A new, empty Before / after container: one month against three months earlier, labels following the time, every change shown. */
internal fun flexNewCompare(id: Int): FlexBlock = FlexBlock(
    id = id,
    type = FlexBlockType.COMPARE,
    flag = true,
    time = FlexTime(FlexSpan(1, FlexTimeUnit.MONTH), 0, FlexCompare(FlexGap(3, FlexTimeUnit.MONTH))),
    pair = FlexPair()
)

/** The block with no box of its own in Free mode (so a copy is put below the others instead of on top of its source). */
private fun FlexBlock.unplaced(): FlexBlock = copy(freeX = 0f, freeY = 0f, freeW = 0f, freeH = 0f)

/**
 * The poster with [block] put right after the card [afterId]: next in the card list, and in the tiling a row of its
 * own right after the row that holds [afterId] (what the painter does by itself for a card the tiling does not hold
 * yet, see [TileTree.effective], so the poster shows the same either way, but kept in the layout so it stays there).
 * An automatic tiling (null layout) stays automatic: there the list order is the order on the poster.
 * A grouped card goes next to [afterId] in the row or column its group is in.
 */
internal fun FlexSpec.withBlockAfter(afterId: Int, block: FlexBlock): FlexSpec {
    val at = blocks.indexOfFirst { it.id == afterId }
    val list = blocks.toMutableList().also { it.add(if (at < 0) it.size else at + 1, block) }
    val tree = layout
    val leaves = TileTree.leaves(tree)
    val placed = if (tree != null && afterId in leaves && block.id !in leaves) {
        val order = leaves.toMutableList().also { it.add(it.indexOf(afterId) + 1, block.id) }
        val added = TileTree.effective(tree, order, style.aspect == FlexAspect.WIDE) ?: tree
        val line = if (block.group != 0 && blocks.any { it.id == afterId && it.group == block.group }) TileTree.refOf(tree, afterId) else null
        if (line == null) added
        else TileTree.moveBeside(added, block.id, setOf(afterId), if (line.group.vertical) DropZone.BOTTOM else DropZone.RIGHT) ?: added
    } else tree
    return copy(blocks = list, layout = placed)
}

/** The poster without the card [id], taken out of the tiling too; a Before / after container takes the cards inside it along. */
internal fun FlexSpec.withoutBlock(id: Int): FlexSpec = withoutCards(setOf(id) + insideOf(id).map { it.id })

// ---------------------------------------------------------------------------------------------
// Small pieces
// ---------------------------------------------------------------------------------------------

/** One line of help under a control (why something is off or empty); [warn] draws it as a problem to fix. */
@Composable
private fun ConfigHint(text: String, warn: Boolean = false) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = if (warn) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
    )
}

/** What [StyleChoice] draws its look previews from: the poster's look, the card, and the content it shows. */
private class StylePreview(val style: FlexStyle, val block: FlexBlock, val content: FlexContent)

/**
 * The card's look variant: with a [preview] a row of small pictures of the card in each look (swipe sideways, the chosen one
 * outlined), otherwise a segmented row for up to four, a dropdown for more. Nothing for one look.
 */
@Composable
private fun StyleChoice(label: String, labels: List<String>, variant: Int, preview: StylePreview? = null, onPick: (Int) -> Unit) {
    if (labels.size < 2) return
    val current = variant.coerceIn(0, labels.lastIndex)
    if (preview != null) {
        Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            FlexFieldLabel(label)
            val listState = rememberLazyListState(initialFirstVisibleItemIndex = current)
            LazyRow(state = listState, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                itemsIndexed(labels) { i, text ->
                    StyleThumbItem(
                        text = text,
                        selected = i == current,
                        spec = flexThumbSpec(preview.style, preview.block.copy(variant = i)),
                        content = preview.content,
                        onClick = { onPick(i) }
                    )
                }
            }
        }
    } else if (labels.size <= 4) {
        Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            FlexFieldLabel(label)
            FlexSegmented(labels.indices.toList(), current, { labels[it] }, onSelect = onPick)
        }
    } else {
        DropdownField(label, labels.indices.toList(), current, { labels[it] }, onSelect = onPick)
    }
}

/** One look in [StyleChoice]'s row: the card drawn in it with its name under it, outlined in the primary colour when chosen; a text chip when it cannot be drawn. */
@Composable
private fun StyleThumbItem(text: String, selected: Boolean, spec: FlexSpec, content: FlexContent, onClick: () -> Unit) {
    val thumb = rememberFlexCardThumb(spec, content)
    if (thumb == FlexThumb.Failed) {
        FlexChip(selected = selected, onClick = onClick, label = text)
        return
    }
    val outline = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    Column(
        modifier = Modifier.width(96.dp).clip(MaterialTheme.shapes.small).clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(Space.xs),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        FlexThumbBox(
            thumb,
            modifier = Modifier
                .size(96.dp)
                .border(if (selected) 2.dp else 1.dp, outline, MaterialTheme.shapes.small)
        )
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Which items a list card shows ("Auto" = the first few) and, for Auto, how many. */
@Composable
private fun ItemOptions(
    choices: List<Pair<String, String>>,
    block: FlexBlock,
    hideCount: Boolean = false,
    edit: (continuous: Boolean, (FlexBlock) -> FlexBlock) -> Unit
) {
    if (choices.isNotEmpty()) {
        MultiSelectDropdown("Show", choices, block.keys) { keys -> edit(false) { it.copy(keys = keys) } }
    }
    if (block.keys == null && !hideCount) {
        LabeledSlider(
            label = "Max items",
            valueText = block.limit.toString(),
            value = block.limit.toFloat(),
            range = 1f..20f,
            steps = 18,
            default = 3f
        ) { v -> edit(true) { it.copy(limit = v.roundToInt()) } }
    }
}

// ---------------------------------------------------------------------------------------------
// Workout stats
// ---------------------------------------------------------------------------------------------

/**
 * A Workout stats card: which stat (Top set / One rep max / Session stats) and "Add another" (a second card with a
 * stat no Workout stats card on the poster shows yet). The stat's own look, lifts and detail switch follow in the
 * common part of the panel (through [variantLabels], [isListy] and [flagText], which ask the stat).
 */
@Composable
private fun WorkoutStatsOptions(
    block: FlexBlock,
    spec: FlexSpec,
    content: FlexContent,
    /** The stats this card may show; the card's current stat is always listed. */
    stats: List<FlexWorkoutStat>,
    /** The Use screen's Data fold picks the card's data (metric subject, window): only the card's look options stay here. */
    dataBound: Boolean,
    edit: (continuous: Boolean, (FlexBlock) -> FlexBlock) -> Unit,
    onAddStat: (FlexWorkoutStat) -> Unit
) {
    val stat = block.stat
    val choices = if (stat in stats) stats else stats + stat
    val next = stats.firstOrNull { s ->
        spec.blocks.none { it.type == FlexBlockType.WORKOUT_STATS && it.stat == s }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(Space.md), verticalAlignment = Alignment.Bottom) {
        Box(modifier = Modifier.weight(1f)) {
            DropdownField("Shows", choices, stat, { it.label }) { s ->
                // Each stat has its own looks: keep the look's number when the new stat has it, else its last.
                edit(false) { it.copy(stat = s, variant = it.variant.coerceIn(0, s.variants.lastIndex.coerceAtLeast(0))) }
            }
        }
        OutlinedButton(onClick = { next?.let(onAddStat) }, enabled = next != null) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(Space.sm))
            Text("Add another")
        }
    }
    if (stat == FlexWorkoutStat.METRIC) {
        if (!dataBound) {
            val line = block.graph.lines.firstOrNull()
            FlexMetricField("Metric", line?.kind, info = line?.kind?.takeIf { it.asksSubject }?.subjectNote()) { m ->
                // 1RM and Best set are also the Compare choices below: picking one here sets that choice.
                edit(false) { it.copy(graph = FlexGraphConfig(listOf(FlexGraphLine(m.id))), measure = m.measureOf() ?: it.measure) }
            }
            SubjectEdit(block, content, edit = { f -> edit(false) { b -> f(b) } })
            // With a data fold (the Use screen) these two are chosen there: the same controls are not offered twice.
            if (block.hasMeasure) {
                Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    FlexFieldLabel("Compare")
                    FlexSegmented(FlexMeasure.entries.toList(), block.measure, { m: FlexMeasure -> m.label }) { m: FlexMeasure ->
                        edit(false) { it.withMeasure(m) }
                    }
                }
            }
            if (!(block.hasMeasure && block.measure == FlexMeasure.SESSION)) {
                Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    FlexFieldLabel("Leads with")
                    FlexSegmented(FlexFocus.entries.toList(), block.focus, { f: FlexFocus -> f.label }) { f: FlexFocus -> edit(false) { it.copy(focus = f) } }
                }
            }
        }
    }
    // A card inside a Before / after container takes its windows from the container: no dates here.
    if (!dataBound && block.parent == 0 && (stat == FlexWorkoutStat.METRIC || stat == FlexWorkoutStat.PERIOD)) {
        FlexTimeEdit(block.time, allowCompare = block.pair == null) { t -> edit(false) { it.copy(time = t) } }
    }
    val empty = when (stat) {
        FlexWorkoutStat.TOP_SET, FlexWorkoutStat.ONE_RM -> content.lifts.isEmpty()
        FlexWorkoutStat.SESSION, FlexWorkoutStat.PERIOD, FlexWorkoutStat.METRIC -> content.stats.isEmpty()
    }
    if (empty) ConfigHint("There is no ${stat.label.lowercase()} to show here.")
}

// ---------------------------------------------------------------------------------------------
// Graph
// ---------------------------------------------------------------------------------------------

/**
 * A Graph card in the preset editor: what it shows (the kind of metric: "Choose what this graph shows" until one is picked; its subject, the
 * exercise or streak, is asked when the poster is made), an optional second metric to compare with, and the time window with its optional
 * earlier-window comparison. A card compares either another metric or an earlier window of the first, not both.
 */
@Composable
private fun GraphOptions(block: FlexBlock, content: FlexContent, edit: ((FlexBlock) -> FlexBlock) -> Unit) {
    val first = block.graph.lines.getOrNull(0)
    val second = block.graph.lines.getOrNull(1)
    val subjectInfo = block.graph.lines.mapNotNull { it.kind }.filter { it.asksSubject }.distinctBy { it.subject }
        .joinToString("\n\n") { it.subjectNote() }.ifBlank { null }
    FlexMetricField("Shows", first?.kind, info = subjectInfo) { m ->
        edit { b -> b.copy(graph = FlexGraphConfig(listOf(FlexGraphLine(m.id)) + b.graph.lines.drop(1))) }
    }
    SubjectEdit(block, content) { f -> edit(f) }
    FlexPickField(
        label = "Compare with another metric",
        valueText = second?.kind?.label ?: "Nothing",
        options = listOf<FlexMetric?>(null) + FlexMetrics.all,
        optionLabel = { it?.listName ?: "Nothing" },
        isSelected = { it?.id == second?.metric },
        group = { it?.group ?: "" },
        enabled = first != null && block.time.compare == null && block.parent == 0
    ) { picked ->
        edit { b ->
            val main = b.graph.lines.firstOrNull() ?: return@edit b
            b.copy(graph = FlexGraphConfig(listOfNotNull(main, picked?.let { m -> FlexGraphLine(m.id) })))
        }
    }
    if (block.parent == 0) {
        FlexTimeEdit(block.time, allowCompare = second == null && block.pair == null) { t ->
            edit { b -> b.copy(time = t, graph = if (t.compare != null) b.graph.copy(lines = b.graph.lines.take(1)) else b.graph) }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Calendar
// ---------------------------------------------------------------------------------------------

private fun zoomName(zoom: CalendarZoom): String = when (zoom) {
    CalendarZoom.MONTH -> "Month"
    CalendarZoom.QUADRANT -> "Quadrant"
    CalendarZoom.YEAR -> "Year"
}

/**
 * A Calendar card: which days (the source; "Pick a source" while none is picked, as a new card starts), how much of
 * the year (month, quadrant or year), which one (year, and month or quadrant), where its weeks start, and "Add
 * another" which puts a second calendar card after this one for a different period of the same days.
 */
@Composable
private fun CalendarOptions(
    /** Inside a Before / after container: the period comes from the container, so there is no stepper. */
    inside: Boolean,
    block: FlexBlock,
    spec: FlexSpec,
    content: FlexContent,
    edit: ((FlexCalendarSpec) -> FlexCalendarSpec) -> Unit,
    onAdd: (FlexCalendarSpec) -> Unit
) {
    val cal = block.cal
    val anchor = flexCalendarAnchor(content.calendarDay, content.calendarToday)
    val view = cal.view(anchor)
    val picked = content.calendars.firstOrNull { it.key == cal.source }
    // The days the card draws: the picked source, else (not picked yet) the first, as the painter does.
    val source = picked ?: content.calendars.sourceFor(cal.source)
    val (first, last) = flexCalendarRange(source, flexCalendarAnchor("", content.calendarToday))

    if (content.calendars.isEmpty()) ConfigHint("There are no days to show yet.")
    if (content.calendars.size > 1 || picked == null) {
        FlexPickField(
            label = "Days shown",
            valueText = picked?.label ?: "Pick a source",
            options = content.calendars,
            optionLabel = { it.label },
            isSelected = { it.key == cal.source },
            placeholder = picked == null
        ) { s -> edit { it.copy(source = s.key) } }
    }
    if (!inside) FlexCalendarStepper(cal, view, first, last) { next -> edit { next } }
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        FlexFieldLabel("Shows a")
        FlexSegmented(listOf(CalendarZoom.MONTH, CalendarZoom.QUADRANT, CalendarZoom.YEAR), view.zoom, { zoomName(it) }) { zoom ->
            // A card on the screen's own month keeps following it; a picked period moves to the one of the new mode that holds it.
            edit { c ->
                if (c.year <= 0) c.copy(zoom = zoom) else {
                    val moved = c.view(anchor).inZoom(zoom)
                    c.copy(zoom = zoom, year = moved.year, index = moved.index)
                }
            }
        }
    }
    if (!inside) {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.md)) {
            Box(modifier = Modifier.weight(1f)) {
                DropdownField("Year", flexCalendarYears(first, last, view.year), view.year, { it.toString() }) { y ->
                    edit { it.copy(year = y, index = view.index) }
                }
            }
            when (view.zoom) {
                CalendarZoom.MONTH -> Box(modifier = Modifier.weight(1f)) {
                    DropdownField("Month", (1..12).toList(), view.index, { MonthKey(view.year, it).name() }) { m ->
                        edit { it.copy(year = view.year, index = m) }
                    }
                }
                CalendarZoom.QUADRANT -> Box(modifier = Modifier.weight(1f)) {
                    DropdownField("Quadrant", (0..2).toList(), view.index, { quadrantTitles(view.year)[it] }) { q ->
                        edit { it.copy(year = view.year, index = q) }
                    }
                }
                CalendarZoom.YEAR -> Unit
            }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Week starts on", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        FlexSegmented(
            options = listOf(Calendar.SUNDAY, Calendar.MONDAY),
            selected = cal.weekStart,
            label = { if (it == Calendar.SUNDAY) "Sunday" else "Monday" },
            modifier = Modifier.weight(1.3f)
        ) { day -> edit { it.copy(weekStart = day) } }
    }

    if (inside) return
    // Periods of this mode that no calendar card of the same days shows yet.
    val taken = spec.blocks
        .filter { it.type == FlexBlockType.CALENDAR && content.calendars.sourceFor(it.cal.source)?.key == source?.key }
        .map { it.cal.view(anchor) }
        .toSet()
    val choices = flexCalendarChoices(view.zoom, first, last, taken)
    var menu by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { menu = true }, enabled = choices.isNotEmpty()) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(Space.sm))
            Text("Add another ${zoomName(view.zoom).lowercase()}")
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            choices.forEach { period ->
                DropdownMenuItem(
                    text = { Text(period.title()) },
                    onClick = {
                        menu = false
                        onAdd(cal.copy(year = period.year, index = period.index))
                    }
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Photo
// ---------------------------------------------------------------------------------------------

/** A Photo card's picture: choose one (gallery or camera, through the app's picker), or go back to the screen's own. */
@Composable
private fun PhotoPick(block: FlexBlock, edit: (continuous: Boolean, (FlexBlock) -> FlexBlock) -> Unit) {
    val picker = rememberImagePicker(aspect = null, outputWidth = 1600, outputHeight = 1600) { uri ->
        val uriText = uri.toString()
        edit(false) { it.copy(keys = listOf(uriText), text = if (it.text == FLEX_SCREEN_PHOTO) "" else it.text) }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(onClick = { picker.launch() }) {
            Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(Space.sm))
            Text("Choose photo")
        }
        if (block.keys != null) {
            TextButton(onClick = { edit(false) { it.copy(keys = null) } }) { Text("Use default") }
        }
    }
}

/**
 * A Photo card's look: "Use as background" (the photo becomes the poster's backdrop, see [FLEX_PHOTO_BACKGROUND_VARIANT]),
 * its frame (Rounded / Circle / Full width; not for a backdrop), the crop (every shape is on offer on every card; a backdrop
 * is either filled or cropped free), the turn / flip / straighten bar, then zoom and move for a fixed shape or the frame
 * editor for a free crop.
 */
@Composable
private fun PhotoStyle(
    block: FlexBlock,
    backdrop: Boolean,
    content: FlexContent,
    assets: FlexAssets,
    edit: (continuous: Boolean, (FlexBlock) -> FlexBlock) -> Unit
) {
    SwitchRow("Use as background", backdrop) { on ->
        edit(false) { it.copy(variant = if (on) FLEX_PHOTO_BACKGROUND_VARIANT else 0) }
    }
    if (!backdrop) {
        StyleChoice("Frame", block.variantLabels.take(FLEX_PHOTO_BACKGROUND_VARIANT), block.variant) { v -> edit(false) { it.copy(variant = v) } }
    }
    val free = block.photoRatio == FLEX_PHOTO_FREE
    // The crop shape is the most used choice; turning and the zoom and move sliders are chips below it, one at a time.
    val options = FlexPhotoRatio.entries.toList()
    val current = options.firstOrNull { abs(it.ratio - block.photoRatio) < 0.01f } ?: FlexPhotoRatio.AUTO
    if (backdrop) {
        val modes = listOf(FlexPhotoRatio.AUTO, FlexPhotoRatio.FREE)
        FlexSegmented(modes, if (free) FlexPhotoRatio.FREE else FlexPhotoRatio.AUTO, { if (it == FlexPhotoRatio.FREE) "Free crop" else "Fill" }) { r ->
            edit(false) { it.copy(photoRatio = r.ratio) }
        }
    } else {
        DropdownField(label = "Crop shape", options = options, selected = current, optionLabel = { it.label }) { r ->
            edit(false) { it.copy(photoRatio = r.ratio) }
        }
    }
    val turned = block.photoTurns != 0 || block.photoStraighten != 0f || block.photoFlipH
    FlexParts("photoStyle", buildList {
        if (free) {
            // Free crop: the frame is dragged on the photo itself, so zoom and move have no part in it.
            add(FlexPart("Crop") {
                val photo = (block.keys?.firstOrNull() ?: content.photoUri)?.let { assets.images[it] }
                FlexCropEditor(block = block, photo = photo) { crop, continuous ->
                    edit(continuous) { it.copy(cropL = crop.l, cropT = crop.t, cropR = crop.r, cropB = crop.b) }
                }
            })
        } else {
            add(FlexPart("Zoom", "${(block.photoZoom * 10).roundToInt() / 10f}×") {
                LabeledSlider("Zoom", "${(block.photoZoom * 10).roundToInt() / 10f}×", block.photoZoom, 1f..3f, default = 1f) { v ->
                    edit(true) { it.copy(photoZoom = v) }
                }
            })
            add(FlexPart("Left / right", "${(block.photoX * 100).roundToInt()}%") {
                LabeledSlider("Move left / right", "${(block.photoX * 100).roundToInt()}%", block.photoX, 0f..1f, default = 0.5f, toField = ::flexPercentToField, fromField = ::flexPercentFromField) { v ->
                    edit(true) { it.copy(photoX = v) }
                }
            })
            add(FlexPart("Up / down", "${(block.photoY * 100).roundToInt()}%") {
                LabeledSlider("Move up / down", "${(block.photoY * 100).roundToInt()}%", block.photoY, 0f..1f, default = 0.5f, toField = ::flexPercentToField, fromField = ::flexPercentFromField) { v ->
                    edit(true) { it.copy(photoY = v) }
                }
            })
        }
        // Turn, flip and tilt the picture; the crop frame works in the picture as it is then shown.
        add(FlexPart("Rotate", if (turned) "changed" else null) {
            FlexRotateBar(
                turns = block.photoTurns,
                straighten = block.photoStraighten,
                flipH = block.photoFlipH,
                onTurns = { d -> edit(false) { it.withPhotoTurn(right = d > 0) } },
                onStraighten = { v -> edit(true) { it.copy(photoStraighten = v) } },
                onFlip = { edit(false) { it.withPhotoFlip() } },
                onReset = { edit(false) { it.withPhotoReset() } }
            )
        })
    })
}

/**
 * True when the card lists entries that can be spread over its tile (see [FlexSpacing]): Exercises and Workout plan in every
 * look, Streaks in its list looks (not the Hero number), Workout stats in its Rows and Tiles looks.
 */
private fun FlexBlock.hasSpacing(): Boolean = when (type) {
    FlexBlockType.EXERCISES, FlexBlockType.WORKOUT_PLAN -> true
    FlexBlockType.STREAKS -> type.variants.getOrNull(variant) != "Hero number"
    FlexBlockType.WORKOUT_STATS -> variantLabels.getOrNull(variant).let { it == "Rows" || it == "Tiles" }
    else -> false
}
