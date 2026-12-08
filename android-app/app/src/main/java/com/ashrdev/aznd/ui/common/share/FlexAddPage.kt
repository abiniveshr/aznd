package com.ashrdev.aznd.ui.common.share

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.ListAlt
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.StickyNote2
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Title
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.ui.common.AppDialog
import com.ashrdev.aznd.ui.common.AppDialogSize
import com.ashrdev.aznd.ui.common.ScreenScaffold
import com.ashrdev.aznd.ui.components.Button
import com.ashrdev.aznd.ui.components.Card
import com.ashrdev.aznd.ui.theme.Space

/**
 * The Add view of the editor's Cards page: every kind of card the poster can get (those the content has something for), under
 * the category headings (empty categories are left out). Picking one adds it at once with its starting settings
 * ([newCardOf]): [onAdd] gets the poster with the card in it and the id of the card to select (it returns false when the poster
 * cannot hold it, as the editor then says). Only a card that would be invalid without a choice (a Graph or a Metric change with no
 * metric yet) opens its settings in a popup on a draft of the poster with the new card in it; Add there hands the draft to [onAdd]
 * (the popup stays when it returns false), Cancel changes nothing. Each tile shows a small rendering of the new card ([FlexCardThumb]).
 * "Before / after" (first, under Compare) is a container card: it opens a popup of quick starts (Then vs now, Month vs last month,
 * Lift progress, Body progress, Month vs month: one tap makes the container with its cards inside) and Custom, a checklist of the
 * cards to put inside. The container's own settings (Inside, Dates, Layout) open on the poster afterwards.
 */
@Composable
internal fun FlexAddPage(
    spec: FlexSpec,
    content: FlexContent,
    onAdd: (draft: FlexSpec, newId: Int) -> Boolean,
    /** The person's real data (Use screen): then what to offer is decided from it, since the shared content lacks per-card data. */
    library: FlexLibrary? = null,
    /** The screens this poster is assigned to (editing an assigned preset, or a share from a screen); empty = a preset for no screen in particular. */
    screens: Set<FlexPreset> = emptySet(),
    modifier: Modifier = Modifier,
    /**
     * The photo card the new card is laid on ("Add on this photo" of a photo card's tools): only kinds that can lie on a photo are listed,
     * and the card is added on that photo (after its other cards, with [FlexBlock.overlay] on). Null = an ordinary add.
     */
    onPhotoId: Int? = null
) {
    // An assigned preset's editor (a blueprint, no library): a Photo card is a slot for the shared item's photos.
    val photoSlot = screens.isNotEmpty() && library == null
    val target = onPhotoId?.let { id -> spec.blocks.firstOrNull { it.id == id && it.canHoldCards() } }
    /** The draft with the new card [id] laid on the target photo, when there is one. */
    fun placed(draft: FlexSpec, id: Int): FlexSpec = if (target == null) draft else draft.withCardOnPhoto(id, target.id)
    val groups = remember(content, library, target?.id) {
        FlexCategory.entries.mapNotNull { cat ->
            // The 3D body model stays hidden until the model is real.
            val types = FlexBlockType.entries.filter {
                it.category == cat && it != FlexBlockType.MODEL && offered(it, content, library, blueprint = photoSlot) &&
                    (target == null || (it.blockClass != FlexBlockClass.DRAWABLE && it != FlexBlockType.COMPARE))
            }
            if (types.isEmpty()) null else cat to types
        }
    }
    var picked by remember { mutableStateOf<FlexBlockType?>(null) }
    // Before / after is a container: its popup asks what goes inside (a quick start or a checklist) and adds it at once.
    var comparing by remember { mutableStateOf(false) }
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = Space.lg, end = Space.lg, top = Space.sm, bottom = Space.lg),
        verticalArrangement = Arrangement.spacedBy(Space.md)
    ) {
        if (target != null) {
            item(key = "target") {
                Text(
                    "The new card goes on ${spec.cardName(target)}.",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(start = Space.xs)
                )
            }
        }
        if (groups.isEmpty()) {
            item(key = "none") {
                Text(
                    "No card can be added here yet: there is no data for any card this poster can show.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = Space.xl, horizontal = Space.xs)
                )
            }
        }
        groups.forEach { (cat, types) ->
            item(key = "cat:" + cat.name) {
                Text(
                    cat.label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = Space.sm, start = Space.xs)
                )
            }
            // Two tiles to a row, each the height of the taller one.
            types.chunked(2).forEach { pair ->
                item(key = "row:" + pair.first().name) {
                    Row(
                        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(Space.md)
                    ) {
                        pair.forEach { type ->
                            val card = if (type == FlexBlockType.COMPARE) null else newCardOf(type, spec, spec.nextBlockId(), photoSlot)
                            AddTile(
                                type,
                                preview = card?.takeIf { it.previewable(photoSlot) }?.let { flexThumbSpec(spec.style, it) },
                                content = content,
                                modifier = Modifier.weight(1f).fillMaxHeight()
                            ) {
                                if (card == null) {
                                    comparing = true
                                } else {
                                    val draft = spec.copy(blocks = spec.blocks + card)
                                    // A card that cannot be saved as it starts asks first; any other is added at once.
                                    if (card.id in draft.invalidGraphCards()) picked = type else onAdd(placed(draft, card.id), card.id)
                                }
                            }
                        }
                        if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }

    if (comparing) {
        val have = groups.flatMap { it.second }.toSet()
        FlexCompareDialog(
            offer = { kind -> kind.type in have },
            onCancel = { comparing = false },
            onCreate = { make ->
                // The container is first and the poster selects it; its cards go in with it.
                val firstId = spec.nextBlockId()
                val draft = spec.copy(blocks = spec.blocks + make(firstId))
                val added = onAdd(draft, firstId)
                if (added) comparing = false
                added
            }
        )
    }
    val type = picked
    if (type != null) {
        val newId = spec.nextBlockId()
        AddCardDialog(
            start = spec.copy(blocks = spec.blocks + newCardOf(type, spec, newId, photoSlot)),
            newId = newId,
            content = content,
            photoSlot = photoSlot,
            onCancel = { picked = null },
            onAdd = { draft, id -> onAdd(placed(draft, newId), id) }
        )
    }
}

/** A new card of [type] with its starting settings; [spec] is the poster it is added to. */
private fun newCardOf(
    type: FlexBlockType,
    spec: FlexSpec,
    id: Int,
    photoSlot: Boolean
): FlexBlock {
    val stats = FlexWorkoutStat.entries.toList()
    val stat = stats.firstOrNull { s ->
        spec.blocks.none { it.type == FlexBlockType.WORKOUT_STATS && it.stat == s }
    } ?: stats.first()
    // The card starts with the house look of its kind (what the shipped presets do), under the settings it needs to be a new card.
    return FlexHouseRules.styled(FlexBlock(
        id = id,
        type = type,
        limit = if (type == FlexBlockType.WORKOUT_PLAN) 10 else 3,
        text = if (type == FlexBlockType.TEXT) "Your text here" else "",
        stat = if (type == FlexBlockType.WORKOUT_STATS) stat else FlexWorkoutStat.entries.first(),
        // A new Session stats card starts without the "workout & date" line (the title usually says it).
        flag = !(type == FlexBlockType.WORKOUT_STATS && stat == FlexWorkoutStat.SESSION),
        // A Graph card starts with no metric: the Add popup asks what it shows before the card can be added.
        graph = FlexGraphConfig(),
        cal = FlexCalendarSpec(source = ""),
        // A new photo card starts with no picture (null keys would be the screen's own photo); the + on the poster picks one.
        // A blueprint's photo card is a slot: null keys draw the sample picture, the share fills it with the item's photo.
        keys = if (type == FlexBlockType.PHOTO && !photoSlot) listOf(FLEX_NO_PHOTO) else null
    ))
}

/**
 * The popup of the Add screen: the new card's settings on the draft poster ([start]: the poster plus the card).
 * The poster itself is not touched until Add; [onAdd] returning false (no room) leaves the popup open.
 */
@Composable
private fun AddCardDialog(
    start: FlexSpec,
    newId: Int,
    content: FlexContent,
    photoSlot: Boolean,
    onCancel: () -> Unit,
    onAdd: (FlexSpec, Int) -> Boolean
) {
    var draft by remember { mutableStateOf(start) }
    var focus by remember { mutableIntStateOf(newId) }
    val assets = rememberFlexAssets(draft, content)
    val shown = focus.takeIf { id -> draft.blocks.any { it.id == id } } ?: newId
    val shownBlock = draft.blocks.firstOrNull { it.id == shown }
    val label = shownBlock?.type?.label ?: ""

    AppDialog(
        title = "Add: $label",
        onDismiss = onCancel,
        actions = {
            TextButton(onClick = onCancel) { Text("Cancel") }
            // A Graph card cannot be added until it says what it shows.
            Button(enabled = newId !in draft.invalidGraphCards(), onClick = { onAdd(draft, shown) }) { Text("Add") }
        }
    ) {
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
        ) {
            // The draft is not the editor's poster: a Delete in here asks, it does not go to the editor's undo bar.
            CompositionLocalProvider(LocalFlexDeleteCard provides null) {
                FlexCardConfig(
                    blockId = shown,
                    spec = draft,
                    content = content,
                    assets = assets,
                    mode = FlexConfigMode.ADD,
                    onChange = { _, transform -> draft = transform(draft) },
                    onSelect = { id -> if (id != null && draft.blocks.any { it.id == id }) focus = id },
                    photoSlot = photoSlot
                )
            }
        }
    }
}

/**
 * Whether a small rendering of this new card says anything: not a card that shows a metric before one is chosen (nothing
 * to draw) and not a Photo card with no picture yet (a blueprint's Photo card draws the sample picture).
 */
private fun FlexBlock.previewable(photoSlot: Boolean): Boolean =
    !(readsMetric && !graph.isChosen) && !(type == FlexBlockType.PHOTO && !photoSlot)

/** One kind of card on the Add screen: a rendering of the new card ([preview], the icon while it is drawn or when there is none), name and what it shows. Tap to add it. */
@Composable
private fun AddTile(type: FlexBlockType, preview: FlexSpec?, content: FlexContent, modifier: Modifier, onClick: () -> Unit) {
    AddEntryTile(flexTypeIcon(type), type.label, addNoteOf(type), modifier, pictureArea = true, preview = preview, content = content, onClick = onClick)
}

/** The height of the picture area of a tile: the rendering of the card, or the icon in its place. */
private val ADD_PREVIEW_HEIGHT = 96.dp

/**
 * One entry of the Add screen: an icon, a name and a short note. With [pictureArea] the icon sits in a taller area that shows the
 * card [preview] instead once it is drawn (the area keeps its height, so a tile does not grow when the rendering arrives).
 */
@Composable
private fun AddEntryTile(
    icon: ImageVector,
    title: String,
    note: String,
    modifier: Modifier,
    pictureArea: Boolean = false,
    preview: FlexSpec? = null,
    content: FlexContent? = null,
    onClick: () -> Unit
) {
    Card(modifier = modifier.clickable(onClick = onClick)) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(Space.lg),
            verticalArrangement = Arrangement.spacedBy(Space.xs)
        ) {
            val thumb = if (preview != null && content != null) rememberFlexCardThumb(preview, content) else FlexThumb.Failed
            Box(
                modifier = if (pictureArea) Modifier.fillMaxWidth().height(ADD_PREVIEW_HEIGHT) else Modifier,
                contentAlignment = Alignment.Center
            ) {
                if (thumb is FlexThumb.Ready) {
                    FlexThumbBox(thumb, Modifier.fillMaxSize())
                } else {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.secondaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.size(Space.xs))
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                note,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** The icon of a kind of card: the Add screen's tiles and the Cards list's rows. */
internal fun flexTypeIcon(type: FlexBlockType): ImageVector = when (type) {
    FlexBlockType.HEADER -> Icons.Default.Title
    FlexBlockType.STREAKS -> Icons.Default.LocalFireDepartment
    FlexBlockType.WORKOUT_STATS -> Icons.Default.FitnessCenter
    FlexBlockType.EXERCISES -> Icons.Default.FormatListBulleted
    FlexBlockType.WORKOUT_PLAN -> Icons.Default.ListAlt
    FlexBlockType.GRAPH -> Icons.Default.ShowChart
    FlexBlockType.DAY_NOTE -> Icons.Default.StickyNote2
    FlexBlockType.PHOTO -> Icons.Default.Image
    FlexBlockType.TEXT -> Icons.Default.TextFields
    FlexBlockType.CALENDAR -> Icons.Default.CalendarMonth
    FlexBlockType.MODEL -> Icons.Default.ViewInAr
    FlexBlockType.COMPARE -> Icons.Default.CompareArrows
}

private fun addNoteOf(type: FlexBlockType): String = when (type) {
    FlexBlockType.HEADER -> "Title and date"
    FlexBlockType.STREAKS -> "Current and longest runs"
    FlexBlockType.WORKOUT_STATS -> "Top set, one rep max, session or period totals"
    FlexBlockType.EXERCISES -> "Exercises with their sets"
    FlexBlockType.WORKOUT_PLAN -> "The workout's exercises"
    FlexBlockType.GRAPH -> "A metric over a time window, with an optional comparison"
    FlexBlockType.DAY_NOTE -> "The note for the day"
    FlexBlockType.PHOTO -> "A picture"
    FlexBlockType.TEXT -> "Your own words"
    FlexBlockType.CALENDAR -> "A month of days with highlights"
    FlexBlockType.MODEL -> "The 3D body model"
    FlexBlockType.COMPARE -> "Cards for two dates side by side, with the change"
}

/** Whether a card of [type] can be offered: from the [library] when there is one (Use screen), else from what the [content] has. */
private fun offered(type: FlexBlockType, content: FlexContent, library: FlexLibrary?, blueprint: Boolean): Boolean {
    // A blueprint is a layout for a screen: any type can be put on it (the data comes from the screen later).
    if (blueprint) return true
    if (library == null) return content.has(type)
    return when (type) {
        FlexBlockType.HEADER, FlexBlockType.TEXT -> true
        // The phone's gallery can always give a photo.
        FlexBlockType.PHOTO -> true
        FlexBlockType.STREAKS, FlexBlockType.DAY_NOTE -> library.streaks.isNotEmpty()
        FlexBlockType.WORKOUT_STATS -> library.sessions.isNotEmpty() || library.exercisesWithData.isNotEmpty()
        FlexBlockType.EXERCISES -> library.sessions.isNotEmpty()
        FlexBlockType.WORKOUT_PLAN -> library.workouts.isNotEmpty()
        FlexBlockType.GRAPH -> library.graphs.isNotEmpty()
        FlexBlockType.CALENDAR -> library.calendars.isNotEmpty()
        FlexBlockType.MODEL -> false
        // A container is worth offering when something can go inside it.
        FlexBlockType.COMPARE -> FlexBlockType.entries.any { it.fitsInside() && it != FlexBlockType.COMPARE && offered(it, content, library, blueprint = false) }
    }
}

// ---------------------------------------------------------------------------------------------
// Before / after: what goes inside
// ---------------------------------------------------------------------------------------------

/** A kind of card that can go inside a Before / after container: its name, a note, and what a new one of it is. */
internal class FlexInsideKind(val label: String, val note: String, val type: FlexBlockType, val stat: FlexWorkoutStat = FlexWorkoutStat.TOP_SET)

private val KIND_SESSION = FlexInsideKind("Session stats", "Volume, sets and time of a session", FlexBlockType.WORKOUT_STATS, FlexWorkoutStat.SESSION)
private val KIND_EXERCISES = FlexInsideKind("Exercises", "The exercises with their sets", FlexBlockType.EXERCISES)
private val KIND_PERIOD = FlexInsideKind("Period totals", "Sessions, volume, sets and time", FlexBlockType.WORKOUT_STATS, FlexWorkoutStat.PERIOD)
private val KIND_ONE_RM = FlexInsideKind("One rep max", "The best estimated max of a lift", FlexBlockType.WORKOUT_STATS, FlexWorkoutStat.ONE_RM)
private val KIND_TOP_SET = FlexInsideKind("Top set", "The heaviest set of a lift", FlexBlockType.WORKOUT_STATS, FlexWorkoutStat.TOP_SET)
private val KIND_METRIC = FlexInsideKind("Metric change", "One number and how it changed", FlexBlockType.WORKOUT_STATS, FlexWorkoutStat.METRIC)
private val KIND_GRAPH = FlexInsideKind("Graph", "A metric over the window", FlexBlockType.GRAPH)
private val KIND_CALENDAR = FlexInsideKind("Calendar", "A month of days with highlights", FlexBlockType.CALENDAR)
private val KIND_STREAKS = FlexInsideKind("Streaks", "Current and longest runs", FlexBlockType.STREAKS)
private val KIND_PHOTO = FlexInsideKind("Photo", "The picture nearest each date", FlexBlockType.PHOTO)

/** Every kind of card a container can hold, in the order the lists show them. */
internal val FLEX_INSIDE_KINDS: List<FlexInsideKind> = listOf(
    KIND_SESSION, KIND_EXERCISES, KIND_PERIOD, KIND_ONE_RM, KIND_TOP_SET, KIND_METRIC, KIND_GRAPH, KIND_CALENDAR, KIND_STREAKS, KIND_PHOTO
)

/** A new card of [kind] to go inside a container (its container sets [FlexBlock.parent]): the house look, a graph with its first metric. */
internal fun flexInsideCard(kind: FlexInsideKind, id: Int): FlexBlock = FlexHouseRules.styled(
    FlexBlock(
        id = id,
        type = kind.type,
        stat = kind.stat,
        limit = 3,
        flag = !(kind.type == FlexBlockType.WORKOUT_STATS && kind.stat == FlexWorkoutStat.SESSION),
        graph = when {
            kind.type == FlexBlockType.GRAPH -> FlexGraphConfig(listOf(FlexGraphLine("volume")))
            kind.stat == FlexWorkoutStat.METRIC && kind.type == FlexBlockType.WORKOUT_STATS -> FlexGraphConfig(listOf(FlexGraphLine("bodyweight")))
            else -> FlexGraphConfig()
        },
        cal = FlexCalendarSpec(source = "")
    )
)

/** The quick starts of the Before / after popup: each pre-picks the cards inside and the dates. */
internal enum class FlexCompareStart(val label: String, val note: String, val icon: ImageVector) {
    SESSION("Then vs now", "A session against the same workout months ago", Icons.Default.FitnessCenter),
    PERIOD("Month vs last month", "Totals and volume, this month and last", Icons.Default.DateRange),
    LIFT("Lift progress", "One rep max and its graph, now and a year ago", Icons.Default.TrendingUp),
    BODY("Body progress", "Photos and bodyweight, then and now", Icons.Default.PhotoCamera),
    CALENDAR("Month vs month", "Training days and streak, this month and last", Icons.Default.CalendarMonth)
}

/** What a quick start is made of: the kinds inside, the two windows and how each side adds up (its labels follow the windows, see [FlexPair.autoLabels]). */
private class StartDef(
    val kinds: List<FlexInsideKind>,
    val time: FlexTime,
    val per: FlexPer
)

private fun FlexCompareStart.def(): StartDef = when (this) {
    FlexCompareStart.SESSION -> StartDef(
        listOf(KIND_SESSION, KIND_EXERCISES),
        FlexTime(FlexSpan(1, FlexTimeUnit.MONTH), 0, FlexCompare(FlexGap(3, FlexTimeUnit.MONTH))), FlexPer.SESSION
    )
    FlexCompareStart.PERIOD -> StartDef(
        listOf(KIND_PERIOD, KIND_GRAPH),
        FlexTime(FlexSpan(1, FlexTimeUnit.MONTH, calendar = true), 0, FlexCompare(FlexGap(1, FlexTimeUnit.MONTH))), FlexPer.MONTH
    )
    FlexCompareStart.LIFT -> StartDef(
        listOf(KIND_ONE_RM, KIND_GRAPH),
        FlexTime(FlexSpan(3, FlexTimeUnit.MONTH), 0, FlexCompare(FlexGap(1, FlexTimeUnit.YEAR))), FlexPer.MONTH
    )
    FlexCompareStart.BODY -> StartDef(
        listOf(KIND_PHOTO, KIND_PHOTO, KIND_METRIC),
        FlexTime(FlexSpan(1, FlexTimeUnit.WEEK), 0, FlexCompare(FlexGap(3, FlexTimeUnit.MONTH))), FlexPer.WEEK
    )
    FlexCompareStart.CALENDAR -> StartDef(
        listOf(KIND_CALENDAR, KIND_STREAKS),
        FlexTime(FlexSpan(1, FlexTimeUnit.MONTH, calendar = true), 0, FlexCompare(FlexGap(1, FlexTimeUnit.MONTH))), FlexPer.MONTH
    )
}

/** The cards a quick start makes: the container with id [firstId], then its cards inside it. */
internal fun flexCompareCards(start: FlexCompareStart, firstId: Int): List<FlexBlock> {
    val def = start.def()
    val container = flexNewCompare(firstId).copy(
        time = def.time,
        pair = FlexPair(per = def.per)
    )
    val kids = def.kinds.mapIndexed { i, kind ->
        var card = flexInsideCard(kind, firstId + 1 + i).copy(parent = firstId)
        card = when {
            start == FlexCompareStart.SESSION && kind.type == FlexBlockType.EXERCISES -> card.copy(variant = 1)
            start == FlexCompareStart.LIFT && kind.type == FlexBlockType.GRAPH -> card.copy(graph = FlexGraphConfig(listOf(FlexGraphLine("e1rm"))))
            start == FlexCompareStart.LIFT && kind.type == FlexBlockType.WORKOUT_STATS -> card.copy(variant = 0)
            start == FlexCompareStart.CALENDAR && kind.type == FlexBlockType.STREAKS -> card.copy(variant = 2, limit = 1)
            else -> card
        }
        card
    }
    return listOf(container) + kids
}

/** The container with the cards the person ticked in Custom: one month against three months earlier. */
internal fun flexCustomCompareCards(kinds: List<FlexInsideKind>, firstId: Int): List<FlexBlock> =
    listOf(flexNewCompare(firstId)) + kinds.mapIndexed { i, kind -> flexInsideCard(kind, firstId + 1 + i).copy(parent = firstId) }

/**
 * The popup of the Before / after entry: the quick starts as big tiles (one tap makes the container with its cards inside), and
 * Custom, a checklist of the cards to put inside. [offer] says which kinds the poster's data can show; a start whose cards are not all
 * offered is left out. [onCreate] gets how to make the cards from the id the container takes; it returns false when the poster is
 * full (the popup stays).
 */
@Composable
internal fun FlexCompareDialog(
    offer: (FlexInsideKind) -> Boolean,
    onCancel: () -> Unit,
    onCreate: (make: (firstId: Int) -> List<FlexBlock>) -> Boolean
) {
    val starts = FlexCompareStart.entries.filter { s -> s.def().kinds.all(offer) }
    val kinds = FLEX_INSIDE_KINDS.filter(offer)
    var custom by remember { mutableStateOf(false) }
    var ticked by remember { mutableStateOf(emptyList<String>()) }
    AppDialog(
        title = if (custom) "Before / after: inside" else "Before / after",
        onDismiss = onCancel,
        actions = {
            if (custom) {
                TextButton(onClick = { custom = false }) { Text("Back") }
                Button(
                    enabled = ticked.isNotEmpty(),
                    onClick = {
                        val chosen = kinds.filter { it.label in ticked }
                        onCreate { id -> flexCustomCompareCards(chosen, id) }
                    }
                ) { Text("Add") }
            } else {
                TextButton(onClick = onCancel) { Text("Cancel") }
            }
        }
    ) {
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(Space.md)
        ) {
            if (custom) {
                // The cards grouped by what they are about (Workout, Drawables, Streaks), each with its checkboxes.
                FlexCategory.entries.forEach { cat ->
                    val inCat = kinds.filter { it.type.category == cat }
                    if (inCat.isNotEmpty()) {
                        Text(
                            cat.label,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = Space.xs, top = Space.xs)
                        )
                        inCat.forEach { kind ->
                            val on = kind.label in ticked
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(MaterialTheme.shapes.small)
                                    .clickable { ticked = if (on) ticked - kind.label else ticked + kind.label }
                                    .padding(horizontal = Space.sm),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Space.md)
                            ) {
                                Checkbox(checked = on, onCheckedChange = null)
                                Icon(flexTypeIcon(kind.type), contentDescription = null, modifier = Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(kind.label, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        kind.note,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                // Two tiles to a row; Custom is the last tile.
                val tiles: List<FlexCompareStart?> = starts + listOf<FlexCompareStart?>(null)
                tiles.chunked(2).forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(Space.md)
                    ) {
                        row.forEach { start ->
                            val tileModifier = Modifier.weight(1f).fillMaxHeight()
                            if (start != null) {
                                val def = start.def()
                                CompareStartTile(start.label, def.kinds, def.datesText(), tileModifier) { onCreate { id -> flexCompareCards(start, id) } }
                            } else {
                                AddEntryTile(Icons.Default.ListAlt, "Custom", "Tick the cards to put inside", tileModifier) { custom = true }
                            }
                        }
                        if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

/** The default dates of a quick start in words: "Now vs 3 months ago", "This month vs last month". */
private fun StartDef.datesText(): String {
    val gap = (time.compare ?: FLEX_HOUSING_GAP).gap
    val month = time.span.calendar && time.span.unit == FlexTimeUnit.MONTH
    return when {
        month && gap.unit == FlexTimeUnit.MONTH && gap.length == 1 -> "This month vs last month"
        month -> "This month vs ${gap.unit.count(gap.length)} ago"
        else -> "Now vs ${gap.unit.count(gap.length)} ago"
    }
}

/**
 * One quick start of the Before / after popup: a small diagram of what it makes (the cards inside as mini blocks, drawn once for each
 * of the two sides), its name, its default dates and the cards' names. Tap to make it.
 */
@Composable
private fun CompareStartTile(title: String, kinds: List<FlexInsideKind>, dates: String, modifier: Modifier, onClick: () -> Unit) {
    Card(modifier = modifier.clickable(onClick = onClick)) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(Space.md),
            verticalArrangement = Arrangement.spacedBy(Space.xs)
        ) {
            FlexCompareSketch(kinds, modifier = Modifier.fillMaxWidth().height(72.dp))
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                dates,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                kinds.map { it.label }.distinct().joinToString(", "),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * A schematic of a container made of [kinds]: two sides next to each other, a heading bar over each and the cards as mini blocks
 * (a line chart, a photo, a month of dots, number and lines), tallest where the real card is tallest.
 */
@Composable
private fun FlexCompareSketch(kinds: List<FlexInsideKind>, modifier: Modifier = Modifier) {
    val ink = MaterialTheme.colorScheme.onSecondaryContainer
    val panel = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
    Canvas(modifier = modifier) {
        val gap = 6.dp.toPx()
        val sideW = (size.width - gap) / 2f
        val r = CornerRadius(4.dp.toPx())
        val line = 1.5.dp.toPx()
        // The weight of a card in the height, as it is on the poster: pictures and months are tall, numbers short.
        fun weight(k: FlexInsideKind) = when (k.type) {
            FlexBlockType.PHOTO, FlexBlockType.CALENDAR -> 3f
            FlexBlockType.GRAPH -> 2.2f
            FlexBlockType.EXERCISES -> 2f
            else -> 1.2f
        }
        for (side in 0..1) {
            val x0 = side * (sideW + gap)
            drawRoundRect(panel, Offset(x0, 0f), Size(sideW, size.height), r)
            // The heading: a short bar for the label and a shorter one for the dates.
            val pad = 4.dp.toPx()
            drawRoundRect(ink.copy(alpha = 0.8f), Offset(x0 + pad, pad), Size(sideW * 0.4f, 3.dp.toPx()), CornerRadius(1.5.dp.toPx()))
            drawRoundRect(ink.copy(alpha = 0.35f), Offset(x0 + pad, pad + 6.dp.toPx()), Size(sideW * 0.6f, 2.dp.toPx()), CornerRadius(1.dp.toPx()))
            var y = pad + 14.dp.toPx()
            val room = size.height - y - pad
            val total = kinds.sumOf { weight(it).toDouble() }.toFloat().coerceAtLeast(1f)
            val inner = gap / 2f
            kinds.forEach { k ->
                val h = (room - inner * (kinds.size - 1)).coerceAtLeast(1f) * weight(k) / total
                val left = x0 + pad
                val w = sideW - 2 * pad
                when (k.type) {
                    FlexBlockType.GRAPH -> {
                        drawRoundRect(ink.copy(alpha = 0.12f), Offset(left, y), Size(w, h), r)
                        val path = Path().apply {
                            moveTo(left + w * 0.06f, y + h * 0.75f)
                            lineTo(left + w * 0.35f, y + h * 0.5f)
                            lineTo(left + w * 0.6f, y + h * 0.62f)
                            lineTo(left + w * 0.94f, y + h * (if (side == 0) 0.4f else 0.2f))
                        }
                        drawPath(path, ink, style = Stroke(line))
                    }
                    FlexBlockType.PHOTO -> {
                        drawRoundRect(ink.copy(alpha = 0.18f), Offset(left, y), Size(w, h), r)
                        val hill = Path().apply {
                            moveTo(left, y + h)
                            lineTo(left + w * 0.35f, y + h * 0.45f)
                            lineTo(left + w * 0.6f, y + h * 0.75f)
                            lineTo(left + w * 0.78f, y + h * 0.55f)
                            lineTo(left + w, y + h)
                            close()
                        }
                        drawPath(hill, ink.copy(alpha = 0.45f))
                    }
                    FlexBlockType.CALENDAR -> {
                        val cols = 7
                        val rows = 4
                        val dot = (minOf(w / cols, h / rows) * 0.28f).coerceAtLeast(1f)
                        for (cx in 0 until cols) for (cy in 0 until rows) {
                            val on = (cx * 3 + cy * 2 + side) % 4 != 0
                            drawCircle(ink.copy(alpha = if (on) 0.75f else 0.2f), dot, Offset(left + w * (cx + 0.5f) / cols, y + h * (cy + 0.5f) / rows))
                        }
                    }
                    FlexBlockType.EXERCISES -> {
                        val n = 3
                        for (i in 0 until n) {
                            drawRoundRect(ink.copy(alpha = 0.45f), Offset(left, y + h * (i + 0.3f) / n), Size(w * (if (i == 1) 0.7f else 0.9f), 2.dp.toPx()), CornerRadius(1.dp.toPx()))
                        }
                    }
                    else -> {
                        // A number and its label.
                        drawRoundRect(ink.copy(alpha = 0.85f), Offset(left, y + h * 0.1f), Size(w * 0.45f, (h * 0.5f).coerceAtLeast(2.dp.toPx())), CornerRadius(1.5.dp.toPx()))
                        drawRoundRect(ink.copy(alpha = 0.35f), Offset(left, y + h * 0.75f), Size(w * 0.7f, 2.dp.toPx()), CornerRadius(1.dp.toPx()))
                    }
                }
                y += h + inner
            }
        }
        // The line between the two sides.
        drawLine(ink.copy(alpha = 0.3f), Offset(sideW + gap / 2f, 0f), Offset(sideW + gap / 2f, size.height), strokeWidth = line)
    }
}

/** A kind the Inside tab lists: [reason] says why it cannot be added to this container now (null: it can). */
internal class FlexInsideChoice(val kind: FlexInsideKind, val reason: String? = null) {
    val available: Boolean get() = reason == null
}

/**
 * The kinds the Inside tab lists for the container [containerId]: those that make sense beside the cards already inside it first, the
 * most useful first; then the ones that cannot be added, each with its reason. A kind already inside is left out (a graph, a photo or a
 * metric can be added again, last); a session card (Session stats, Exercises) does not sit with period cards (Period totals, Calendar),
 * which cover a window and not one session, so each side's kinds are listed with that reason while the other side is inside.
 * Related cards come first: a graph goes with totals and lifts, streaks with a calendar, a metric with photos.
 */
internal fun flexInsideChoices(spec: FlexSpec, containerId: Int): List<FlexInsideChoice> {
    val have = spec.insideOf(containerId).mapNotNull { flexKindOf(it) }
    val sessionWise = have.any { it === KIND_SESSION || it === KIND_EXERCISES }
    val windowWise = have.any { it === KIND_PERIOD || it === KIND_CALENDAR }
    val again = setOf(KIND_GRAPH, KIND_PHOTO, KIND_METRIC)
    fun needsWindow(k: FlexInsideKind) = k === KIND_PERIOD || k === KIND_CALENDAR
    fun needsSession(k: FlexInsideKind) = k === KIND_SESSION || k === KIND_EXERCISES
    val new = FLEX_INSIDE_KINDS.filter { k -> k !in have || k in again }
    val fit = new.filter { k -> !(sessionWise && needsWindow(k)) && !(windowWise && needsSession(k)) }
    val blocked = new.filter { it !in fit }.map { k ->
        FlexInsideChoice(
            k,
            if (needsWindow(k)) "This box compares two sessions; ${k.label} needs a date range"
            else "This box compares date ranges; ${k.label} needs a session"
        )
    }
    // What goes well with each kind, best first.
    fun related(k: FlexInsideKind): List<FlexInsideKind> = when {
        k === KIND_SESSION -> listOf(KIND_EXERCISES, KIND_TOP_SET, KIND_GRAPH)
        k === KIND_EXERCISES -> listOf(KIND_SESSION, KIND_TOP_SET, KIND_GRAPH)
        k === KIND_PERIOD -> listOf(KIND_GRAPH, KIND_STREAKS, KIND_METRIC)
        k === KIND_ONE_RM -> listOf(KIND_GRAPH, KIND_TOP_SET, KIND_EXERCISES)
        k === KIND_TOP_SET -> listOf(KIND_GRAPH, KIND_ONE_RM, KIND_EXERCISES)
        k === KIND_METRIC -> listOf(KIND_PHOTO, KIND_GRAPH, KIND_PERIOD)
        k === KIND_GRAPH -> listOf(KIND_PERIOD, KIND_ONE_RM, KIND_METRIC)
        k === KIND_CALENDAR -> listOf(KIND_STREAKS, KIND_PERIOD, KIND_GRAPH)
        k === KIND_STREAKS -> listOf(KIND_CALENDAR, KIND_PERIOD, KIND_GRAPH)
        k === KIND_PHOTO -> listOf(KIND_METRIC, KIND_PERIOD, KIND_GRAPH)
        else -> emptyList()
    }
    val first = have.flatMap { related(it) }.distinct().filter { it in fit && it !in have }
    // Kinds already inside that can be added again go after the ones that are new.
    val rest = fit.filter { it !in first }.sortedBy { it in have }
    return (first + rest).map { FlexInsideChoice(it) } + blocked
}

/** The kind a card inside a container is of (a Workout stats card by its stat), null for a card no kind stands for. */
internal fun flexKindOf(block: FlexBlock): FlexInsideKind? =
    FLEX_INSIDE_KINDS.firstOrNull { it.type == block.type && (block.type != FlexBlockType.WORKOUT_STATS || it.stat == block.stat) }

/**
 * The popup of the Inside tab's "Add inside": [kinds] (see [flexInsideChoices]), the most useful first; one tap adds one. A kind that cannot
 * be added now is greyed out, says why under its name and does nothing when tapped.
 */
@Composable
internal fun FlexInsideDialog(kinds: List<FlexInsideChoice>, onPick: (FlexInsideKind) -> Unit, onCancel: () -> Unit) {
    AppDialog(
        title = "Add inside",
        onDismiss = onCancel,
        size = AppDialogSize.COMPACT,
        actions = { TextButton(onClick = onCancel) { Text("Cancel") } }
    ) {
        kinds.forEach { choice ->
            val kind = choice.kind
            // An unavailable kind is dimmed and not clickable.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(MaterialTheme.shapes.small)
                    .then(if (choice.available) Modifier.clickable { onPick(kind) } else Modifier.alpha(0.38f))
                    .padding(horizontal = Space.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.md)
            ) {
                Icon(flexTypeIcon(kind.type), contentDescription = null, modifier = Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
                Column(modifier = Modifier.weight(1f)) {
                    Text(kind.label, style = MaterialTheme.typography.titleSmall)
                    Text(
                        choice.reason ?: kind.note,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = if (choice.available) 1 else 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
