@file:OptIn(ExperimentalMaterial3Api::class)

package com.ashrdev.aznd.ui.common.share

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.ashrdev.aznd.ui.components.OutlinedButton
import com.ashrdev.aznd.ui.components.OutlinedTextField
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.roundToInt
import com.ashrdev.aznd.ui.theme.Space

/*
 * The settings of one card (one FlexBlock) on a poster: the "rules in card edit".
 *
 * Layout, the same for every card, top to bottom, each a fold (see FlexFoldSection; only the first is open):
 *   1. What the card shows and how it looks (per type, titled by it): the stat of a Workout stats card, a Graph's
 *      variables and range, a Calendar's source and period, a Photo's picture; then Style (the type's variants), which
 *      items and how many, the type's detail switch, its text, a photo's crop. A card with none of these has no such fold.
 *   2. Position & size: the 3 × 3 alignment pad (across + down) beside the Size slider.
 *   3. Card (PANEL mode): Duplicate and Delete (Delete asks first).
 * Every change goes through [FlexCardConfig]'s onChange as a transform of the card with this id inside the poster the
 * caller holds (the caller budget-checks it and records undo, and may refuse it), and the panel always draws from the
 * spec it is given, never from what it asked for.
 */

/** Where the card settings are shown: under the poster for a card on it, or in the Add popup for a card on a draft. */
enum class FlexConfigMode { PANEL, ADD }

/** Sizes a card's content may be drawn at next to the others (its [FlexBlock.size]). */
private val SIZE_RANGE = 0.5f..2f

/** A card this panel put on the poster, to be selected once the poster has it ([before] = the poster when asked). */
private class PendingSelect(val id: Int, val before: FlexSpec)

/**
 * The settings of the card [blockId] on [spec] (in [FlexConfigMode.ADD] the draft, which already holds the new card).
 * Every group of options is a [FlexFoldSection] (closed but the first, see [firstOpen]): the card's own options, then
 * "Position & size", then "Card" (PANEL mode). Plain content (a Column, no scrolling of its own): the caller puts it in a scrolling bottom half or a popup.
 * [onSelect] moves the caller's focus: to a card this panel added (Duplicate, "Add another"), once that card is on
 * the poster, or to null after Delete.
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
     * The card's data is chosen by its data choice (the Use screen's [FlexDataChoice] sits above this panel): the options
     * that pick data (graph variables and range, calendar source and period, photo, text, which items) are left out
     * here, since the data choice would override them.
     */
    dataBound: Boolean = false,
    /** Blueprint editor: a Photo card is "the screen's photo #n" (nothing to pick); a hint says so instead of the photo picker. */
    photoSlot: Boolean = false,
    /** Whether the card's first fold starts open: false when a fold above this panel (the Use screen's "Data") is the open one. */
    firstOpen: Boolean = true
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

    /** Puts a new card made from this one ([make] gets this card and the new id) right after it, then selects it. */
    fun addAfter(make: (FlexBlock, Int) -> FlexBlock) {
        val newId = spec.nextBlockId()
        onChange(false) { sp -> sp.withCardAfter(blockId, newId, make) }
        pending = PendingSelect(newId, spec)
    }

    var confirmDelete by remember(blockId) { mutableStateOf(false) }

    // The folds' open state is kept per card: another card starts with its folds as new.
    key(blockId) {
        Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.lg)) {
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
                // A card with nothing of its own to set (a hidden-by-data Graph, say) has no first fold: Position & size is it.
                val hasOwn = type == FlexBlockType.WORKOUT_STATS || type == FlexBlockType.PHOTO ||
                    (!dataBound && (type == FlexBlockType.GRAPH || type == FlexBlockType.CALENDAR ||
                        type == FlexBlockType.HEADER || type == FlexBlockType.TEXT)) ||
                    variants.size >= 2 || block.isListy || block.flagText != null

                // 1. What the card shows and how it looks (per type): the stat of a Workout stats card, a Graph's variables
                // and range, a Calendar's source and period, a Photo's picture, then Style, items, detail switch, text, crop.
                if (hasOwn) {
                    val ownTitle = when (type) {
                        FlexBlockType.WORKOUT_STATS -> "Workout stats"
                        FlexBlockType.GRAPH -> "Graph"
                        FlexBlockType.CALENDAR -> "Calendar"
                        FlexBlockType.PHOTO -> "Photo"
                        else -> type.label
                    }
                    val ownSummary = listOfNotNull(
                        when (type) {
                            FlexBlockType.WORKOUT_STATS -> block.stat.label
                            FlexBlockType.GRAPH -> block.graph.lines.firstOrNull()?.kind?.label
                            FlexBlockType.CALENDAR ->
                                zoomName(block.cal.view(flexCalendarAnchor(content.calendarDay, content.calendarToday)).zoom)
                            FlexBlockType.PHOTO -> if (photoSlot) "Screen's photo" else if (block.keys != null) "Picked photo" else null
                            else -> null
                        },
                        if (variants.size >= 2) variants[block.variant.coerceIn(0, variants.lastIndex)] else null
                    ).joinToString(" · ")
                    FlexFoldSection(ownTitle, ownSummary, initiallyOpen = firstOpen) {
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
                            FlexBlockType.GRAPH -> if (!dataBound) GraphOptions(block) { f -> edit(false, f) }
                            FlexBlockType.CALENDAR -> if (!dataBound) CalendarOptions(
                                block = block,
                                spec = spec,
                                content = content,
                                edit = { f -> edit { it.copy(cal = f(it.cal)) } },
                                onAdd = { cal -> addAfter { from, id -> from.copy(id = id, cal = cal) } }
                            )
                            FlexBlockType.PHOTO ->
                                if (photoSlot) ConfigHint("Shows the shared item's photos in order.")
                                else if (!dataBound) PhotoPick(block) { c, f -> edit(c, f) }
                            else -> Unit
                        }

                        StyleChoice(variants, block.variant) { v -> edit { it.copy(variant = v) } }
                        if (block.isListy) {
                            // A hero look shows one item (the first picked), so it has no count.
                            ItemOptions(if (dataBound) emptyList() else content.choices(type), block, hideCount = hero) { c, f -> edit(c, f) }
                        }
                        block.flagText?.let { label -> SwitchRow(label, block.flag) { on -> edit { it.copy(flag = on) } } }
                        if (!dataBound && (type == FlexBlockType.HEADER || type == FlexBlockType.TEXT)) {
                            FlexTextField(
                                value = block.text,
                                onCommit = { t -> edit(continuous = true) { it.copy(text = t.take(300)) } },
                                label = if (type == FlexBlockType.TEXT) "Text" else "Title (empty = default)"
                            )
                        }
                        if (type == FlexBlockType.PHOTO) {
                            PhotoCrop(block, spec, content, assets) { c, f -> edit(c, f) }
                        }
                    }
                }

                // 2. Universal: the 3 × 3 alignment pad (across + down) beside the Size slider.
                val where = if (block.hAlign == FlexAlign.CENTER && block.vAlign == FlexVAlign.CENTER) "Centre"
                else "${block.vAlign.label} ${block.hAlign.label.lowercase()}"
                FlexFoldSection(
                    "Position & size",
                    "$where · ${(block.size * 100).roundToInt()}%",
                    initiallyOpen = firstOpen && !hasOwn
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.lg), verticalAlignment = Alignment.Top) {
                        Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                            ConfigLabel("Align")
                            FlexAlignPad(block.hAlign, block.vAlign) { h, v -> edit { it.copy(hAlign = h, vAlign = v) } }
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                            LabeledSlider(
                                label = "Size",
                                valueText = "${(block.size * 100).roundToInt()}%",
                                value = block.size,
                                range = SIZE_RANGE
                            ) { v -> edit(continuous = true) { it.copy(size = v) } }
                        }
                    }
                }

                // 3. On the poster: duplicate / delete (Delete asks first).
                if (mode == FlexConfigMode.PANEL) {
                    FlexFoldSection("Card", "Duplicate or delete") {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                            TextButton(
                                onClick = { addAfter(::copyOf) },
                                contentPadding = PaddingValues(horizontal = Space.sm)
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(Space.sm))
                                Text("Duplicate")
                            }
                            TextButton(
                                onClick = { confirmDelete = true },
                                contentPadding = PaddingValues(horizontal = Space.sm)
                            ) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(Space.sm))
                                Text("Delete", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        FlexDeleteCardDialog(
            onDelete = {
                confirmDelete = false
                onChange(false) { sp -> sp.withoutBlock(blockId) }
                selectNow(null)
            },
            onKeep = { confirmDelete = false }
        )
    }
}

/** The question before a card is deleted: Delete in the card's settings and the Delete button on the poster both ask it. */
@Composable
internal fun FlexDeleteCardDialog(onDelete: () -> Unit, onKeep: () -> Unit) {
    AlertDialog(
        onDismissRequest = onKeep,
        title = { Text("Delete this card?") },
        text = { Text("It is taken off the poster. Undo brings it back.") },
        confirmButton = { TextButton(onClick = onDelete) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = onKeep) { Text("Keep") } }
    )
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

/** The poster with a copy of the card [id] (as [newId]) right after it: what Duplicate does, in the card's settings and on the poster. */
internal fun FlexSpec.withDuplicate(id: Int, newId: Int): FlexSpec = withCardAfter(id, newId, ::copyOf)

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

/** The poster without the card [id], taken out of the tiling too. */
internal fun FlexSpec.withoutBlock(id: Int): FlexSpec = withoutCards(setOf(id))

// ---------------------------------------------------------------------------------------------
// Small pieces
// ---------------------------------------------------------------------------------------------

@Composable
private fun ConfigLabel(text: String) {
    Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** One line of help under a control (why something is off or empty); [warn] draws it as a problem to fix. */
@Composable
private fun ConfigHint(text: String, warn: Boolean = false) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = if (warn) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
    )
}

/** The card's look variant: a segmented row for up to four, a dropdown for more, nothing for one. */
@Composable
private fun StyleChoice(labels: List<String>, variant: Int, onPick: (Int) -> Unit) {
    if (labels.size < 2) return
    val current = variant.coerceIn(0, labels.lastIndex)
    if (labels.size <= 4) {
        Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            ConfigLabel("Style")
            FlexSegmented(labels.indices.toList(), current, { labels[it] }, onSelect = onPick)
        }
    } else {
        DropdownField("Style", labels.indices.toList(), current, { labels[it] }, onPick)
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
            steps = 18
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
    if (next == null) ConfigHint("Every stat this card can show is on the poster already.")
    if (stat == FlexWorkoutStat.METRIC) {
        if (!dataBound) {
            val line = block.graph.lines.firstOrNull()
            FlexMetricField("Metric", line?.kind) { m ->
                // 1RM and Best set are also the Compare choices below: picking one here sets that choice.
                edit(false) { it.copy(graph = FlexGraphConfig(listOf(FlexGraphLine(m.id))), measure = m.measureOf() ?: it.measure) }
            }
            val kind = line?.kind
            if (kind != null && kind.asksSubject) ConfigHint(kind.subjectNote())
            else if (kind == null) ConfigHint("Choose what this card shows.", warn = true)
            // With a data fold (the Use screen) these two are chosen there: the same controls are not offered twice.
            if (block.hasMeasure) {
                Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    ConfigLabel("Compare")
                    FlexSegmented(FlexMeasure.entries.toList(), block.measure, { m: FlexMeasure -> m.label }) { m: FlexMeasure ->
                        edit(false) { it.withMeasure(m) }
                    }
                }
            }
            if (!(block.hasMeasure && block.measure == FlexMeasure.SESSION)) {
                Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    ConfigLabel("Leads with")
                    FlexSegmented(FlexFocus.entries.toList(), block.focus, { f: FlexFocus -> f.label }) { f: FlexFocus -> edit(false) { it.copy(focus = f) } }
                }
            }
        }
    }
    if (!dataBound && (stat == FlexWorkoutStat.METRIC || stat == FlexWorkoutStat.PERIOD)) {
        FlexTimeEdit(block.time, allowCompare = true) { t -> edit(false) { it.copy(time = t) } }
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
private fun GraphOptions(block: FlexBlock, edit: ((FlexBlock) -> FlexBlock) -> Unit) {
    val first = block.graph.lines.getOrNull(0)
    val second = block.graph.lines.getOrNull(1)
    if (!block.graph.isChosen) ConfigHint("Choose what this graph shows.", warn = true)
    FlexMetricField("Shows", first?.kind) { m ->
        edit { b -> b.copy(graph = FlexGraphConfig(listOf(FlexGraphLine(m.id)) + b.graph.lines.drop(1))) }
    }
    block.graph.lines.mapNotNull { it.kind }.filter { it.asksSubject }.distinctBy { it.subject }.forEach { ConfigHint(it.subjectNote()) }
    FlexPickField(
        label = "Compare with another metric",
        valueText = second?.kind?.label ?: "Nothing",
        options = listOf<FlexMetric?>(null) + FlexMetrics.all,
        optionLabel = { it?.listName ?: "Nothing" },
        isSelected = { it?.id == second?.metric },
        group = { it?.group ?: "" },
        enabled = first != null && block.time.compare == null
    ) { picked ->
        edit { b ->
            val main = b.graph.lines.firstOrNull() ?: return@edit b
            b.copy(graph = FlexGraphConfig(listOfNotNull(main, picked?.let { m -> FlexGraphLine(m.id) })))
        }
    }
    FlexTimeEdit(block.time, allowCompare = second == null) { t ->
        edit { b -> b.copy(time = t, graph = if (t.compare != null) b.graph.copy(lines = b.graph.lines.take(1)) else b.graph) }
    }
    if (first == null) ConfigHint("Pick a metric first to compare it with another.")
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
    FlexCalendarStepper(cal, view, first, last) { next -> edit { next } }
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        ConfigLabel("Shows a")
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
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Week starts on", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        FlexSegmented(
            options = listOf(Calendar.SUNDAY, Calendar.MONDAY),
            selected = cal.weekStart,
            label = { if (it == Calendar.SUNDAY) "Sunday" else "Monday" },
            modifier = Modifier.weight(1.3f)
        ) { day -> edit { it.copy(weekStart = day) } }
    }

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
    if (choices.isEmpty()) ConfigHint("Every ${zoomName(view.zoom).lowercase()} of these days is on the poster already.")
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
 * A Photo card's crop: its shape (fixed shapes keep to at most half the poster, so only those that suit that half are
 * offered; "Fill its tile" and "Free crop" are always there), then zoom and move for a fixed shape or the frame editor
 * for a free crop.
 */
@Composable
private fun PhotoCrop(
    block: FlexBlock,
    spec: FlexSpec,
    content: FlexContent,
    assets: FlexAssets,
    edit: (continuous: Boolean, (FlexBlock) -> FlexBlock) -> Unit
) {
    val limit = spec.style.photoLimit()
    val options = FlexPhotoRatio.entries.filter { it.allowedOn(limit) }
    val current = options.firstOrNull { abs(it.ratio - block.photoRatio) < 0.01f } ?: FlexPhotoRatio.AUTO
    val real = options.filter { it.ratio > 0f }
    val lowest = real.minByOrNull { it.ratio }?.label
    val highest = real.maxByOrNull { it.ratio }?.label
    DropdownField(
        label = "Crop shape" + if (lowest != null && highest != null) " (fixed: $lowest to $highest)" else "",
        options = options,
        selected = current,
        optionLabel = { it.label }
    ) { r -> edit(false) { it.copy(photoRatio = r.ratio) } }
    if (current == FlexPhotoRatio.FREE) {
        // Free crop: the frame is dragged on the photo itself, so zoom and move have no part in it.
        val photo = (block.keys?.firstOrNull() ?: content.photoUri)?.let { assets.images[it] }
        FlexCropEditor(block = block, photo = photo) { crop, continuous ->
            edit(continuous) { it.copy(cropL = crop.l, cropT = crop.t, cropR = crop.r, cropB = crop.b) }
        }
    } else {
        LabeledSlider("Zoom", "${(block.photoZoom * 10).roundToInt() / 10f}×", block.photoZoom, 1f..3f) { v ->
            edit(true) { it.copy(photoZoom = v) }
        }
        LabeledSlider("Move left / right", "${(block.photoX * 100).roundToInt()}%", block.photoX, 0f..1f) { v ->
            edit(true) { it.copy(photoX = v) }
        }
        LabeledSlider("Move up / down", "${(block.photoY * 100).roundToInt()}%", block.photoY, 0f..1f) { v ->
            edit(true) { it.copy(photoY = v) }
        }
    }
}
