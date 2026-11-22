package com.ashrdev.aznd.ui.common.share

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ashrdev.aznd.ui.common.ScreenScaffold
import com.ashrdev.aznd.ui.components.Button
import com.ashrdev.aznd.ui.components.Card
import com.ashrdev.aznd.ui.components.OutlinedButton
import com.ashrdev.aznd.ui.theme.Space

/**
 * The Add screen: every kind of card the poster can get (those the content has something for), under the category
 * headings (empty categories are left out). Picking one opens its settings in a popup on a draft of the poster with the
 * new card in it; Add there hands the draft to [onAdd] (which returns false when the poster cannot hold it: the popup
 * then stays), Cancel changes nothing. [onAdd] gets the draft and the id of the card to select.
 */
@Composable
internal fun FlexAddPage(
    spec: FlexSpec,
    content: FlexContent,
    onAdd: (draft: FlexSpec, newId: Int) -> Boolean,
    onBack: () -> Unit,
    onHome: () -> Unit,
    onOpenSettings: () -> Unit,
    /** The person's real data (Use screen): then what to offer is decided from it, since the shared content lacks per-card data. */
    library: FlexLibrary? = null,
    /**
     * The menu screens this poster is flagged for (editing a menu preset, or a share from a screen): only the card types every one
     * of them can show are offered. Empty = a preset for no screen in particular: all types.
     */
    screens: Set<FlexPreset> = emptySet()
) {
    val allowedTypes = remember(screens) { menuAllowedTypes(screens) }
    // A menu preset's editor (a blueprint, no library): a Photo card is a slot for the shared item's photos.
    val photoSlot = screens.isNotEmpty() && library == null
    val allowedStats = remember(screens) { menuAllowedStats(screens) }
    val exerciseScreen = FlexPreset.EXERCISE in screens
    val groups = remember(content, library, allowedTypes) {
        FlexCategory.entries.mapNotNull { cat ->
            // The 3D body model stays hidden until the model is real.
            val types = FlexBlockType.entries.filter {
                it.category == cat && it != FlexBlockType.MODEL && (allowedTypes == null || it in allowedTypes) &&
                    offered(it, content, library, blueprint = screens.isNotEmpty())
            }
            if (types.isEmpty()) null else cat to types
        }
    }
    // Types left out only because there is no data for them (the reason is said under the list).
    val leftOut = remember(content, library, allowedTypes) {
        FlexBlockType.entries.any {
            it != FlexBlockType.MODEL && (allowedTypes == null || it in allowedTypes) &&
                !offered(it, content, library, blueprint = screens.isNotEmpty())
        }
    }
    var picked by remember { mutableStateOf<FlexBlockType?>(null) }
    BackHandler { onBack() }

    ScreenScaffold(
        title = "Add a card",
        subtitle = "Preset",
        onBack = onBack,
        onHome = onHome,
        onOpenSettings = onOpenSettings
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = Space.lg, end = Space.lg, top = Space.sm, bottom = padding.calculateBottomPadding() + Space.md),
            verticalArrangement = Arrangement.spacedBy(Space.sm)
        ) {
            if (screens.isNotEmpty()) {
                item(key = "limit") {
                    val names = screens.sortedBy { FLEX_MENU_SCREENS.indexOf(it) }.joinToString(", ") { it.defaultsName() }
                    Text(
                        "Limited to cards every menu screen can show ($names)." +
                            if (library == null) " Untick a screen in Menu screens\u2026 to add more." else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = Space.xs, vertical = Space.xs)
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
                types.forEach { type ->
                    item(key = type.name) {
                        Card(modifier = Modifier.fillMaxWidth().clickable { picked = type }) {
                            Row(
                                modifier = Modifier.padding(horizontal = Space.lg, vertical = Space.md),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(addIconOf(type), contentDescription = null, modifier = Modifier.size(28.dp))
                                Spacer(modifier = Modifier.width(Space.lg))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(type.label, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        addNoteOf(type),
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
            }
            if (leftOut && groups.isNotEmpty()) {
                item(key = "left_out") {
                    Text(
                        "Cards for data you don't have yet are not listed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = Space.xs, vertical = Space.sm)
                    )
                }
            }
        }
    }

    val type = picked
    if (type != null) {
        val newId = spec.nextBlockId()
        AddCardDialog(
            start = spec.copy(blocks = spec.blocks + newCardOf(type, spec, newId, allowedStats, exerciseScreen, photoSlot)),
            newId = newId,
            content = content,
            allowedStats = allowedStats,
            fixedGraphVariable = exerciseScreen,
            photoSlot = photoSlot,
            onCancel = { picked = null },
            onAdd = onAdd
        )
    }
}

/** A new card of [type] with its starting settings; [spec] is the poster it is added to. */
private fun newCardOf(
    type: FlexBlockType,
    spec: FlexSpec,
    id: Int,
    allowedStats: List<FlexWorkoutStat>?,
    screenGraph: Boolean,
    photoSlot: Boolean
): FlexBlock {
    val stats = allowedStats ?: FlexWorkoutStat.entries.toList()
    val stat = stats.firstOrNull { s ->
        spec.blocks.none { it.type == FlexBlockType.WORKOUT_STATS && it.stat == s }
    } ?: stats.first()
    return FlexBlock(
        id = id,
        type = type,
        limit = if (type == FlexBlockType.WORKOUT_PLAN) 10 else 3,
        text = if (type == FlexBlockType.TEXT) "Your text here" else "",
        stat = if (type == FlexBlockType.WORKOUT_STATS) stat else FlexWorkoutStat.entries.first(),
        // A new Session stats card starts without the "workout & date" line (the title usually says it).
        flag = !(type == FlexBlockType.WORKOUT_STATS && stat == FlexWorkoutStat.SESSION),
        // The Exercise blueprint's graph always plots that exercise's one rep max (a placeholder the share resolves).
        graph = if (type == FlexBlockType.GRAPH && screenGraph) FlexGraphConfig(variables = listOf(FLEX_SCREEN_EXERCISE_1RM)) else FlexGraphConfig(),
        cal = FlexCalendarSpec(source = ""),
        // A new photo card starts with no picture (null keys would be the screen's own photo); the + on the poster picks one.
        // A blueprint's photo card is a slot: null keys draw the sample picture, the share fills it with the item's photo.
        keys = if (type == FlexBlockType.PHOTO && !photoSlot) listOf(FLEX_NO_PHOTO) else null
    )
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
    allowedStats: List<FlexWorkoutStat>?,
    fixedGraphVariable: Boolean,
    photoSlot: Boolean,
    onCancel: () -> Unit,
    onAdd: (FlexSpec, Int) -> Boolean
) {
    var draft by remember { mutableStateOf(start) }
    var focus by remember { mutableIntStateOf(newId) }
    val assets = rememberFlexAssets(draft, content)
    val shown = focus.takeIf { id -> draft.blocks.any { it.id == id } } ?: newId
    val label = draft.blocks.firstOrNull { it.id == shown }?.type?.label ?: ""

    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.88f)
        ) {
            Text(
                "Add: $label",
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = Space.lg, end = Space.lg, top = Space.lg, bottom = Space.sm)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Space.md)
            ) {
                FlexCardConfig(
                    blockId = shown,
                    spec = draft,
                    content = content,
                    assets = assets,
                    mode = FlexConfigMode.ADD,
                    onChange = { _, transform -> draft = transform(draft) },
                    onSelect = { id -> if (id != null && draft.blocks.any { it.id == id }) focus = id },
                    allowedStats = allowedStats,
                    fixedGraphVariable = fixedGraphVariable,
                    photoSlot = photoSlot
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(Space.md),
                horizontalArrangement = Arrangement.spacedBy(Space.md)
            ) {
                OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) { Text("Cancel") }
                Button(onClick = { onAdd(draft, shown) }, modifier = Modifier.weight(1f)) { Text("Add") }
            }
        }
    }
}

private fun addIconOf(type: FlexBlockType): ImageVector = when (type) {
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
}

private fun addNoteOf(type: FlexBlockType): String = when (type) {
    FlexBlockType.HEADER -> "Title and date"
    FlexBlockType.STREAKS -> "Current and longest runs"
    FlexBlockType.WORKOUT_STATS -> "Top set, one rep max or session totals"
    FlexBlockType.EXERCISES -> "Exercises with their sets"
    FlexBlockType.WORKOUT_PLAN -> "The workout's exercises"
    FlexBlockType.GRAPH -> "Any variable over time, with an optional second"
    FlexBlockType.DAY_NOTE -> "The note for the day"
    FlexBlockType.PHOTO -> "A picture"
    FlexBlockType.TEXT -> "Your own words"
    FlexBlockType.CALENDAR -> "A month of days with highlights"
    FlexBlockType.MODEL -> "The 3D body model"
}

/** Whether a card of [type] can be offered: from the [library] when there is one (Use screen), else from what the [content] has. */
private fun offered(type: FlexBlockType, content: FlexContent, library: FlexLibrary?, blueprint: Boolean): Boolean {
    // A blueprint is a layout for a screen: any of its allowed types can be put on it (the data comes from the screen later).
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
    }
}
