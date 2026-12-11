@file:OptIn(ExperimentalMaterial3Api::class)

package com.ashrdev.aznd.ui.common.share

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import com.ashrdev.aznd.ui.components.Button
import androidx.compose.ui.unit.Dp
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.MoreVert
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.ui.common.AppDialog
import com.ashrdev.aznd.ui.common.AppDialogSize
import com.ashrdev.aznd.ui.common.ReorderableItem
import com.ashrdev.aznd.ui.common.dragReorderHandle
import com.ashrdev.aznd.ui.common.dragReorderOnLongPress
import com.ashrdev.aznd.ui.common.rememberReorderState
import com.ashrdev.aznd.ui.components.Card
import com.ashrdev.aznd.ui.components.OutlinedButton
import com.ashrdev.aznd.ui.common.tiling.TileTree
import com.ashrdev.aznd.ui.theme.Space

/**
 * The Cards page of the preset editor: an Add button at its head over the poster's cards as a list. Add ([onAdd]) opens
 * the kinds of card in [addView] on this page, in place of the list, under a bar with a back arrow ([adding], [onAddBack]).
 * Tap a row to select that card on the Poster page ([onPick]). [bottom] is the room the scaffold's bottom bar takes.
 */
@Composable
internal fun FlexCardsPage(
    spec: FlexSpec,
    content: FlexContent,
    assets: FlexAssets,
    plan: FlexPlan,
    selectedId: Int?,
    bottom: Dp,
    onPick: (Int) -> Unit,
    adding: Boolean,
    onAdd: () -> Unit,
    onAddBack: () -> Unit,
    addView: @Composable () -> Unit,
    update: ((FlexSpec) -> FlexSpec) -> Unit,
    reorder: ((FlexSpec) -> FlexSpec) -> Unit,
    /** Use screen: the empty cards (no data yet) and what each really is; [spec] draws them as photo cards. */
    emptyTypes: Map<Int, FlexBlockType> = emptyMap()
) {
    Column(modifier = Modifier.fillMaxSize()) {
        if (adding) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = Space.xs, end = Space.lg),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onAddBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to the cards")
                }
                Text("Add a card", style = MaterialTheme.typography.titleMedium)
            }
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) { addView() }
        } else {
            Button(
                onClick = onAdd,
                modifier = Modifier.fillMaxWidth().padding(start = Space.lg, end = Space.lg, top = Space.lg)
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(modifier = Modifier.width(Space.sm))
                Text("Add a card")
            }
            BlockListPanel(
                spec = spec,
                content = content,
                assets = assets,
                plan = plan,
                selectedId = selectedId,
                onSelect = { id -> if (id != null) onPick(id) },
                update = update,
                reorder = reorder,
                emptyTypes = emptyTypes,
                modifier = Modifier.weight(1f).fillMaxWidth()
            )
        }
        Spacer(modifier = Modifier.height(bottom))
    }
}

/**
 * The poster's cards as a compact list. The order here is the order of the tiles
 * (left to right, top to bottom): reordering swaps the cards between tiles. Switch a card on or off, drag the handle (or
 * hold the row) to reorder, tap a row to select that card on the poster ([onSelect]), and its menu moves, duplicates or
 * deletes it (at once where the editor offers Undo, see [LocalFlexDeleteCard], else after asking). The list of the editor's Cards page.
 */
@Composable
internal fun BlockListPanel(
    spec: FlexSpec,
    content: FlexContent,
    assets: FlexAssets,
    plan: FlexPlan,
    selectedId: Int?,
    onSelect: (Int?) -> Unit,
    update: ((FlexSpec) -> FlexSpec) -> Unit,
    reorder: ((FlexSpec) -> FlexSpec) -> Unit,
    modifier: Modifier = Modifier,
    emptyTypes: Map<Int, FlexBlockType> = emptyMap()
) {
    val context = LocalContext.current
    val checked = remember(spec, content, assets) { HashMap<Long, Boolean>() }
    val toldAt = remember { LongArray(1) }

    /** The card whose Delete in its menu waits for the answer to "Delete this card?". */
    var deleteFor by remember { mutableStateOf<Int?>(null) }
    val deleteNow = LocalFlexDeleteCard.current
    deleteFor?.let { id ->
        FlexDeleteCardDialog(
            onDelete = {
                deleteFor = null
                update { sp -> sp.withoutBlock(id) }
            },
            onKeep = { deleteFor = null },
            withInside = spec.insideOf(id).isNotEmpty()
        )
    }

    /** The card whose "Move into Before / after" waits for the choice of container. */
    var moveFor by remember { mutableStateOf<Int?>(null) }
    moveFor?.let { id ->
        MoveIntoDialog(
            spec = spec,
            onPick = { containerId ->
                moveFor = null
                update { sp ->
                    if (containerId != 0) sp.movedInto(id, containerId)
                    else {
                        // A new container where the card is: it takes the card in.
                        val made = sp.nextBlockId()
                        sp.withBlockAfter(id, flexNewCompare(made)).movedInto(id, made)
                    }
                }
            },
            onCancel = { moveFor = null }
        )
    }

    // The rows are the cards of the poster; the cards inside a Before / after container are nested in its row.
    val top = remember(spec.blocks) { spec.blocks.filter { it.parent == 0 } }

    val listState = rememberLazyListState()
    val listOrder = rememberReorderState(
        listState = listState,
        firstItemIndex = 0,
        itemCount = top.size,
        canMove = { from, to ->
            spec.style.layoutMode != FlexLayoutMode.SPLIT || checked.getOrPut(from * 4096L + to) {
                val ok = runCatching { FlexPainter.holdsAsMuch(spec, reordered(spec, from, to), content, assets) }.getOrDefault(false)
                val now = System.currentTimeMillis()
                if (!ok && now - toldAt[0] > REFUSED_NOTE_MS) {
                    toldAt[0] = now
                    Toast.makeText(context, FLEX_NO_ROOM, Toast.LENGTH_SHORT).show()
                }
                ok
            }
        }
    ) { from, to -> reorder { sp -> reordered(sp, from, to) } }

    /** Move up / Move down from a card's menu: the buttons that do what dragging does. One undo step each. */
    fun move(from: Int, to: Int) {
        if (from !in top.indices || to !in top.indices) return
        if (spec.style.layoutMode == FlexLayoutMode.SPLIT) {
            val ok = runCatching { FlexPainter.holdsAsMuch(spec, reordered(spec, from, to), content, assets) }.getOrDefault(false)
            if (!ok) {
                Toast.makeText(context, FLEX_NO_ROOM, Toast.LENGTH_SHORT).show()
                return
            }
        }
        update { sp -> reordered(sp, from, to) }
    }

    LazyColumn(
        state = listState,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = Space.lg, vertical = Space.lg),
        verticalArrangement = Arrangement.spacedBy(Space.md)
    ) {
        if (top.isEmpty()) {
            item(key = "empty") {
                Text(
                    "No cards yet. Tap Add a card above to put one on the poster.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = Space.xl, horizontal = Space.lg)
                )
            }
        }
        items(top, key = { it.id }) { block ->
            val at = top.indexOf(block)
            val inside = if (block.type == FlexBlockType.COMPARE) spec.insideOf(block.id) else emptyList()
            ReorderableItem(listOrder, block.id) {
                BlockRow(
                    block = block,
                    type = emptyTypes[block.id] ?: block.type,
                    empty = block.id in emptyTypes,
                    content = content,
                    plan = plan,
                    spec = spec,
                    selected = selectedId == block.id,
                    onSelect = { onSelect(block.id) },
                    canMoveUp = at > 0,
                    canMoveDown = at < top.lastIndex,
                    onMove = { delta -> move(at, at + delta) },
                    onEnabled = { on ->
                        update { sp -> sp.copy(blocks = sp.blocks.map { if (it.id == block.id) it.copy(enabled = on) else it }) }
                    },
                    onLock = { on -> update { sp -> sp.copy(blocks = sp.blocks.map { if (it.id == block.id) it.copy(locked = on) else it }) } },
                    onDuplicate = { update { sp -> sp.withDuplicate(block.id, sp.nextBlockId()) } },
                    onDelete = { if (deleteNow != null) deleteNow(block.id) else deleteFor = block.id },
                    onMoveInto = if (block.type.fitsInside()) ({ moveFor = block.id }) else null,
                    dragModifier = Modifier.dragReorderOnLongPress(listOrder, block.id),
                    handleModifier = Modifier.dragReorderHandle(listOrder, block.id)
                ) {
                    inside.forEachIndexed { i, child ->
                        FlexInsideRow(
                            block = child,
                            spec = spec,
                            canUp = i > 0,
                            canDown = i < inside.lastIndex,
                            selected = selectedId == child.id,
                            onOpen = { onSelect(child.id) },
                            onUp = { update { sp -> sp.withInsideMoved(child.id, -1) } },
                            onDown = { update { sp -> sp.withInsideMoved(child.id, 1) } },
                            onOut = { update { sp -> sp.movedOut(child.id) } },
                            onDelete = { if (deleteNow != null) deleteNow(child.id) else deleteFor = child.id },
                            onEnabled = { on ->
                                update { sp -> sp.copy(blocks = sp.blocks.map { if (it.id == child.id) it.copy(enabled = on) else it }) }
                            }
                        )
                    }
                }
            }
        }
    }
}

private const val REFUSED_NOTE_MS = 2500L

/**
 * The poster with the row [from] moved to row [to] of the list: rows are the poster's own cards, so a Before / after container
 * moves with the cards inside it (they stay after it in the card order).
 */
private fun reordered(sp: FlexSpec, from: Int, to: Int): FlexSpec {
    val top = sp.blocks.filter { it.parent == 0 }
    if (from !in top.indices || to !in top.indices) return sp
    val moved = flexMovedBlocks(top, from, to)
    val kids = sp.blocks.filter { it.parent != 0 }.groupBy { it.parent }
    val placed = moved.flatMap { listOf(it) + kids[it.id].orEmpty() }
    // Cards whose container is gone keep their place at the end.
    val orphans = kids.filterKeys { k -> moved.none { it.id == k } }.values.flatten()
    return sp.copy(blocks = placed + orphans, layout = sp.layout?.let { TileTree.relabel(it, moved.map { b -> b.id }) })
}

/**
 * The question of "Move into Before / after": which container the card goes into, or a new one. Calls [onPick] with the
 * container's id, 0 for a new container.
 */
@Composable
private fun MoveIntoDialog(spec: FlexSpec, onPick: (Int) -> Unit, onCancel: () -> Unit) {
    val containers = spec.blocks.filter { it.type == FlexBlockType.COMPARE }
    AppDialog(
        title = "Move into",
        onDismiss = onCancel,
        size = AppDialogSize.COMPACT,
        actions = { TextButton(onClick = onCancel) { Text("Cancel") } }
    ) {
        containers.forEach { c ->
            MoveIntoRow(
                title = "Before / after",
                note = flexCardSummary(c, c.type, spec),
                icon = flexTypeIcon(FlexBlockType.COMPARE),
                onClick = { onPick(c.id) }
            )
        }
        MoveIntoRow("New Before / after", "A container with this card inside", Icons.Default.Add) { onPick(0) }
    }
}

@Composable
private fun MoveIntoRow(title: String, note: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .padding(horizontal = Space.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md)
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            if (note.isNotBlank()) {
                Text(
                    note,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * What the card is set to, in a few words for its row in the list: the stat or metric it
 * shows, its look and "On the photo"; a Before / after container says what is inside it and its two labels ([spec] is the poster, for
 * the cards inside). Empty when there is nothing to say.
 */
internal fun flexCardSummary(block: FlexBlock, type: FlexBlockType = block.type, spec: FlexSpec? = null): String {
    val parts = ArrayList<String>()
    when (type) {
        FlexBlockType.WORKOUT_STATS -> parts += block.stat.label
        FlexBlockType.GRAPH -> block.graph.lines.firstOrNull()?.kind?.label?.let { parts += it }
        FlexBlockType.HEADER, FlexBlockType.TEXT ->
            block.text.replace('\n', ' ').trim().takeIf { it.isNotEmpty() }?.let { parts += it.take(40) }
        FlexBlockType.COMPARE -> {
            val pair = spec?.pairOf(block) ?: block.pair ?: FlexPair()
            val kids = spec?.insideOf(block.id).orEmpty()
            parts += if (kids.isEmpty()) "Nothing inside" else kids.joinToString(", ") { it.insideName() }
            parts += "${pair.beforeLabel} / ${pair.afterLabel}"
        }
        else -> Unit
    }
    // The container's one look is not a choice worth saying.
    val looks = if (type == FlexBlockType.COMPARE) emptyList() else block.variantLabels
    if (looks.size >= 2) looks.getOrNull(block.variant)?.let { parts += it }
    if (block.overlay) parts += "On the photo"
    if (block.floats) parts += "Free placement"
    return parts.joinToString(" · ")
}

/**
 * One card of the list: the drag handle, the card's icon and name with what it is set to (tap to open its settings), its
 * on / off switch and a menu (move, duplicate, delete). The part you tap to select is apart from the actions, and Delete
 * is only in the menu, away from the drag handle.
 */
@Composable
private fun BlockRow(
    block: FlexBlock,
    /** What the card is (an empty card of the Use screen is drawn as a photo card). */
    type: FlexBlockType,
    /** An empty card: it has no data yet. */
    empty: Boolean,
    content: FlexContent,
    plan: FlexPlan,
    selected: Boolean,
    onSelect: () -> Unit,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    /** Move up (-1) or down (+1) one place: the button alternative to dragging. */
    onMove: (delta: Int) -> Unit,
    onEnabled: (Boolean) -> Unit,
    /** Locks or unlocks the card on the poster (see [FlexBlock.locked]): the lock button before the switch. */
    onLock: (Boolean) -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    /** "Move into Before / after" in the menu; null for a card that cannot go inside one. */
    onMoveInto: (() -> Unit)? = null,
    /** The poster, for the summary of a container. */
    spec: FlexSpec? = null,
    /** Put on the row: hold it, then drag the block to a new place. */
    dragModifier: Modifier = Modifier,
    /** Put on the drag handle: drag straight away. */
    handleModifier: Modifier = Modifier,
    /** The cards inside a container, as rows under it. */
    nested: @Composable ColumnScope.() -> Unit = {}
) {
    var menu by remember { mutableStateOf(false) }
    val note = when {
        empty -> "No data yet: tap to choose"
        !content.forBlock(block.id).has(type) -> "Nothing to show here"
        block.enabled && block.id in plan.hidden -> "Not shown: the poster cannot fit any more content"
        else -> null
    }
    val summary = flexCardSummary(block, type, spec)
    // Tight (large text or a narrow window): the type icon goes and the handle shrinks, so the name and summary keep their room.
    val tight = com.ashrdev.aznd.ui.common.isTight()
    Card(modifier = Modifier.fillMaxWidth(), highlight = selected) {
      Column {
        Row(
            modifier = dragModifier.padding(horizontal = Space.xs, vertical = Space.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.DragHandle,
                contentDescription = "Drag to reorder",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = handleModifier
                    .size(if (tight) 36.dp else 48.dp)
                    .padding(if (tight) 6.dp else 12.dp)
            )
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(MaterialTheme.shapes.small)
                    .clickable(onClick = onSelect)
                    .padding(vertical = Space.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!tight) Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(if (block.enabled) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        flexTypeIcon(type),
                        contentDescription = null,
                        tint = if (block.enabled) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp)
                    )
                }
                if (!tight) Spacer(modifier = Modifier.width(Space.md))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            type.label,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = if (tight) 2 else 1,
                            overflow = TextOverflow.Ellipsis,
                            color = if (block.enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        // A locked card cannot be picked or moved on the poster; the lock is set in the menu.
                        if (block.locked) {
                            Icon(
                                Icons.Default.Lock, contentDescription = "Locked",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(start = Space.xs).size(16.dp)
                            )
                        }
                    }
                    if (summary.isNotBlank()) {
                        Text(
                            summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = if (tight) 2 else 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (note != null) {
                        Text(
                            note,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Switch(
                checked = block.enabled,
                onCheckedChange = onEnabled,
                modifier = Modifier.semantics { contentDescription = "Show ${type.label} on the poster" }
            )
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "More for ${type.label}")
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(if (block.locked) "Unlock on the poster" else "Lock on the poster") },
                        onClick = {
                            menu = false
                            onLock(!block.locked)
                        },
                        leadingIcon = { Icon(if (block.locked) Icons.Default.LockOpen else Icons.Default.Lock, contentDescription = null) }
                    )
                    DropdownMenuItem(
                        text = { Text("Move up") },
                        leadingIcon = { Icon(Icons.Default.ArrowUpward, contentDescription = null) },
                        enabled = canMoveUp,
                        onClick = {
                            menu = false
                            onMove(-1)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Move down") },
                        leadingIcon = { Icon(Icons.Default.ArrowDownward, contentDescription = null) },
                        enabled = canMoveDown,
                        onClick = {
                            menu = false
                            onMove(1)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Duplicate") },
                        leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
                        onClick = {
                            menu = false
                            onDuplicate()
                        }
                    )
                    if (onMoveInto != null) {
                        DropdownMenuItem(
                            text = { Text("Move into Before / after") },
                            leadingIcon = { Icon(Icons.Default.CompareArrows, contentDescription = null) },
                            onClick = {
                                menu = false
                                onMoveInto()
                            }
                        )
                    }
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
        // The cards inside a container, indented under it.
        Column(
            modifier = Modifier.fillMaxWidth().padding(start = Space.xl, end = Space.xs, bottom = Space.xs),
            verticalArrangement = Arrangement.spacedBy(Space.xs)
        ) { nested() }
      }
    }
}
