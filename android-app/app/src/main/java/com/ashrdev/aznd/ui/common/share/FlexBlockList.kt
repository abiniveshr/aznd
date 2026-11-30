@file:OptIn(ExperimentalMaterial3Api::class)

package com.ashrdev.aznd.ui.common.share

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.unit.Dp
import com.ashrdev.aznd.ui.components.Button
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.ui.common.ReorderableItem
import com.ashrdev.aznd.ui.common.dragReorderHandle
import com.ashrdev.aznd.ui.common.dragReorderOnLongPress
import com.ashrdev.aznd.ui.common.rememberReorderState
import com.ashrdev.aznd.ui.components.Card
import com.ashrdev.aznd.ui.components.OutlinedButton
import com.ashrdev.aznd.ui.common.tiling.TileTree
import com.ashrdev.aznd.ui.theme.Space

/**
 * The Cards page of the preset editor: an Add button over the poster's cards as a list. Switch a card on or off, drag
 * the handle (or hold the row) to reorder, tap a row to open that card's settings on the Poster page ([onPick]).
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
    onAdd: () -> Unit,
    update: ((FlexSpec) -> FlexSpec) -> Unit,
    reorder: ((FlexSpec) -> FlexSpec) -> Unit,
    /** Undo and Redo, shown as the floating menu over the page (the same one the Poster page has). */
    historyActions: List<FlexMenuAction> = emptyList(),
    /** Use screen: the empty cards (no data yet) and what each really is; [spec] draws them as photo cards. */
    emptyTypes: Map<Int, FlexBlockType> = emptyMap()
) {
    Box(modifier = Modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = Space.lg)
    ) {
        Button(onClick = onAdd, modifier = Modifier.fillMaxWidth().padding(top = Space.lg)) {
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
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(bottom))
    }
    if (historyActions.isNotEmpty()) {
        FlexFloatingMenu(
            actions = historyActions,
            label = "Undo and redo",
            modifier = Modifier
                .matchParentSize()
                .padding(start = Space.xs, end = Space.xs, top = Space.xs, bottom = bottom)
        )
    }
    }
}

/**
 * The poster's cards as a compact list. The order here is the order of the tiles (left to right, top to bottom):
 * reordering swaps the cards between tiles.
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

    val listState = rememberLazyListState()
    val listOrder = rememberReorderState(
        listState = listState,
        firstItemIndex = 0,
        itemCount = spec.blocks.size,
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
        if (from !in spec.blocks.indices || to !in spec.blocks.indices) return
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
        contentPadding = PaddingValues(vertical = Space.lg),
        verticalArrangement = Arrangement.spacedBy(Space.lg)
    ) {
        if (spec.blocks.isEmpty()) {
            item(key = "empty") {
                Text(
                    "No cards yet. Tap Add a card to put one on the poster.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = Space.xl, horizontal = Space.lg)
                )
            }
        }
        items(spec.blocks, key = { it.id }) { block ->
            val at = spec.blocks.indexOf(block)
            ReorderableItem(listOrder, block.id) {
                BlockRow(
                    block = block,
                    type = emptyTypes[block.id] ?: block.type,
                    empty = block.id in emptyTypes,
                    content = content,
                    plan = plan,
                    selected = selectedId == block.id,
                    onSelect = { onSelect(block.id) },
                    canMoveUp = at > 0,
                    canMoveDown = at < spec.blocks.lastIndex,
                    onMove = { delta -> move(at, at + delta) },
                    onEnabled = { on ->
                        update { sp -> sp.copy(blocks = sp.blocks.map { if (it.id == block.id) it.copy(enabled = on) else it }) }
                    },
                    dragModifier = Modifier.dragReorderOnLongPress(listOrder, block.id),
                    handleModifier = Modifier.dragReorderHandle(listOrder, block.id)
                )
            }
        }
    }
}

private const val REFUSED_NOTE_MS = 2500L

private fun reordered(sp: FlexSpec, from: Int, to: Int): FlexSpec {
    if (from !in sp.blocks.indices || to !in sp.blocks.indices) return sp
    val moved = flexMovedBlocks(sp.blocks, from, to)
    return sp.copy(blocks = moved, layout = sp.layout?.let { TileTree.relabel(it, moved.map { b -> b.id }) })
}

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
    /** Put on the row: hold it, then drag the block to a new place. */
    dragModifier: Modifier = Modifier,
    /** Put on the hamburger icon: drag straight away. */
    handleModifier: Modifier = Modifier
) {
    var menu by remember { mutableStateOf(false) }
    Card(modifier = Modifier.fillMaxWidth(), highlight = selected) {
        Row(
            modifier = dragModifier.padding(horizontal = Space.xs, vertical = Space.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.Menu,
                contentDescription = "Drag to reorder",
                modifier = handleModifier
                    .size(48.dp)
                    .padding(12.dp)
            )
            Switch(
                checked = block.enabled,
                onCheckedChange = onEnabled,
                modifier = Modifier.semantics { contentDescription = "Show ${type.label} on the poster" }
            )
            Spacer(modifier = Modifier.width(Space.md))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onSelect)
                    .padding(vertical = Space.sm)
            ) {
                Text(type.label, style = MaterialTheme.typography.titleMedium)
                val note = when {
                    empty -> "No data yet: tap to choose"
                    !content.forBlock(block.id).has(type) -> "Nothing to show here"
                    block.enabled && block.id in plan.hidden -> "Not shown: the poster cannot fit any more content"
                    else -> null
                }
                if (note != null) {
                    Text(
                        note,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "More for ${type.label}")
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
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
                }
            }
        }
    }
}
