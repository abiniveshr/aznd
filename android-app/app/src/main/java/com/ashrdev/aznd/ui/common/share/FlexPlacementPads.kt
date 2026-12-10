package com.ashrdev.aznd.ui.common.share

import android.widget.Toast
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.ui.common.tiling.DropZone
import com.ashrdev.aznd.ui.common.tiling.TileLock
import com.ashrdev.aznd.ui.common.tiling.TileTree
import com.ashrdev.aznd.ui.theme.Space
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterIsInstance
import kotlin.math.abs
import kotlin.math.min

/** Card pixels one tap on a pad moves or resizes by, on the app's 4 px grid. */
private const val PAD_STEP = 4

/** A held button speeds up: the step doubles every [PAD_DOUBLE_EVERY] repeats, up to [PAD_STEP_MAX] card pixels. */
private const val PAD_DOUBLE_EVERY = 4
private const val PAD_STEP_MAX = 64

/** The step of the [repeat]th repeat (0 is the first) of a held button: 4, 4, 4, 4, 8, 8, 8, 8, 16 ... up to 64 card pixels. */
private fun padStepOfRepeat(repeat: Int): Int =
    (PAD_STEP shl (repeat / PAD_DOUBLE_EVERY).coerceAtMost(8)).coerceAtMost(PAD_STEP_MAX)

/** How long a pad button is held before it starts repeating, and how often it repeats then. */
private const val HOLD_MS = 400L
private const val REPEAT_MS = 80L

/** How long a held tiled Move button waits between two places: a whole place is a big step, so it repeats slower than the small steps. */
private const val TILED_REPEAT_MS = 350L

private val PAD_BUTTON = 48.dp

/**
 * What dragging on the poster does, as buttons, for the selected card [id]: a folded section with a Move pad, a Resize
 * pad. A tap moves or resizes by [PAD_STEP] card pixels; holding a button repeats and speeds up (see [padStepOfRepeat]).
 *
 * Free poster (and a floating card): Move shifts the card's box, a tap jumping to the next snap place that way (see [FlexSnap.next]) and
 * holding moving it smoothly and faster, with no snapping; Resize moves its bottom right corner (right wider, left narrower, down
 * taller, up shorter). Tiled poster: Move puts the card one place over (see [TileLock.stepped]; a grouped card that
 * leaves its place takes its group along), one place per press and, held, one more every [TILED_REPEAT_MS]. Resize moves the card's border with
 * its neighbours the same four ways; a tap snaps to the even split like a pulled border, a hold moves smoothly. Holding a button repeats it.
 */
@Composable
internal fun FlexPlacementPads(
    spec: FlexSpec,
    content: FlexContent,
    assets: FlexAssets,
    plan: FlexPlan,
    id: Int,
    barSides: Set<FlexSide>,
    onCard: (FlexSpec) -> Unit,
    onFreeBox: (id: Int, x: Float, y: Float, w: Float, h: Float, continuous: Boolean) -> Unit,
    onResizeLayout: (com.ashrdev.aznd.ui.common.tiling.TileNode?) -> Unit
) {
    val context = LocalContext.current
    val box = plan.box(id) ?: return
    // A Free poster's cards and a floating card of a tiled one are moved by the box; the others by their place in the tiling.
    val free = spec.style.layoutMode == FlexLayoutMode.FREE || spec.blocks.any { it.id == id && it.floats }

    /** Says why nothing happened; not while a button is held, which would repeat the message. */
    fun refuse(held: Boolean, message: String = FLEX_NO_ROOM) {
        if (!held) Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    fun moveFree(side: FlexSide, held: Boolean, step: Float) {
        if (!held) {
            // A tap goes to the next snap place that way (a line, a card's edge, an equal spacing, else the poster's edge); holding moves smoothly, with no snapping.
            val to = FlexSnap.next(plan, id, side, box.cellLeft, box.cellTop, box.cellWidth, box.cellHeight, FlexPainter.gridColumns(spec.style))
            if (to == null) {
                refuse(false, "The card is at the edge")
                return
            }
            val across = side == FlexSide.LEFT || side == FlexSide.RIGHT
            onFreeBox(id, if (across) to else box.cellLeft, if (across) box.cellTop else to, box.cellWidth, box.cellHeight, false)
            return
        }
        val dx = when (side) { FlexSide.LEFT -> -step; FlexSide.RIGHT -> step; else -> 0f }
        val dy = when (side) { FlexSide.TOP -> -step; FlexSide.BOTTOM -> step; else -> 0f }
        val x = (box.cellLeft + dx).coerceIn(0f, (plan.width - box.cellWidth).coerceAtLeast(0f))
        val y = (box.cellTop + dy).coerceIn(0f, (plan.height - box.cellHeight).coerceAtLeast(0f))
        // A held button's repeats are one undo step.
        onFreeBox(id, x, y, box.cellWidth, box.cellHeight, held)
    }

    fun resizeFree(side: FlexSide, held: Boolean, step: Float) {
        val w = box.cellWidth + when (side) { FlexSide.LEFT -> -step; FlexSide.RIGHT -> step; else -> 0f }
        val h = box.cellHeight + when (side) { FlexSide.TOP -> -step; FlexSide.BOTTOM -> step; else -> 0f }
        val limits = FlexPainter.boxLimits(spec, content, assets, id)
        val (cw, ch) = limits?.clamp(w, h) ?: (w to h)
        val x = box.cellLeft.coerceAtMost((plan.width - cw).coerceAtLeast(0f))
        val y = box.cellTop.coerceAtMost((plan.height - ch).coerceAtLeast(0f))
        onFreeBox(id, x, y, cw, ch, held)
    }

    /** When the card last moved a place by a held button: a hold moves one place every [TILED_REPEAT_MS], not at the repeat rate. */
    val movedAt = remember { LongArray(1) }

    fun moveTiled(side: FlexSide, held: Boolean) {
        val root = plan.tree ?: return
        if (held && System.currentTimeMillis() - movedAt[0] < TILED_REPEAT_MS) return
        val tree = TileLock.stepped(root, flexGroups(spec.blocks), id, neighbourOf(plan, id, side), zoneOf(side))
        if (tree == null || TileTree.sameShape(tree, root)) {
            refuse(held, "The card can't go further that way")
            return
        }
        val next = FlexPainter.moved(spec, tree, id, content, assets)
        when {
            TileTree.sameShape(next.layout, root) -> refuse(held, "The card can't go further that way")
            !FlexPainter.holdsAsMuch(spec, next, content, assets) -> refuse(held)
            else -> {
                movedAt[0] = System.currentTimeMillis()
                onCard(next)
            }
        }
    }

    val edges = if (free) emptyList() else plan.edgesOf(id).filter { it.side in barSides }

    /** The border a Resize press moves: the card's right or bottom one, else its left or top one. */
    fun edgeFor(wide: Boolean): FlexEdge? =
        if (wide) edges.firstOrNull { it.side == FlexSide.RIGHT } ?: edges.firstOrNull { it.side == FlexSide.LEFT }
        else edges.firstOrNull { it.side == FlexSide.BOTTOM } ?: edges.firstOrNull { it.side == FlexSide.TOP }

    fun resizeTiled(side: FlexSide, held: Boolean, step: Float) {
        val wide = side == FlexSide.LEFT || side == FlexSide.RIGHT
        val grow = side == FlexSide.RIGHT || side == FlexSide.BOTTOM
        val edge = edgeFor(wide) ?: return
        // The right and bottom borders grow the card when they move out; the left and top ones when they move in.
        val outward = edge.side == FlexSide.RIGHT || edge.side == FlexSide.BOTTOM
        val direction = if (grow == outward) 1f else -1f
        val keep = FlexPainter.keeper(spec, content, assets)
        // A step too long for the room that is left is tried again at the shortest length.
        for (length in listOf(step, min(step, PAD_STEP.toFloat())).distinct()) {
            // A tap snaps to the even split like a pulled border does (same reach), and a step from the even split leaves it; a held button moves smoothly, with no snapping.
            val tree = TileTree.resized(plan.tree, edge.divider, direction * length, FlexTileRules, snap = !held, leaveEven = true)
            if (keep.holds(spec.copy(layout = tree))) {
                onResizeLayout(tree)
                return
            }
        }
        refuse(held)
    }

    FlexFoldSection("Move & resize") {
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalArrangement = Arrangement.spacedBy(Space.lg)
        ) {
            DPad(
                title = "Move",
                labels = listOf("Move up", "Move left", "Move right", "Move down"),
                enabled = { free || plan.boxes.size > 1 },
                repeats = true
            ) { side, held, step -> if (free) moveFree(side, held, step) else moveTiled(side, held) }
            DPad(
                title = "Resize",
                labels = listOf("Shorter", "Narrower", "Wider", "Taller"),
                enabled = { side -> free || edgeFor(side == FlexSide.LEFT || side == FlexSide.RIGHT) != null },
                repeats = true
            ) { side, held, step -> if (free) resizeFree(side, held, step) else resizeTiled(side, held, step) }
        }
    }
}

/** Four arrow buttons in a cross. [labels] name the up, left, right and down buttons for screen readers. */
@Composable
private fun DPad(
    title: String,
    labels: List<String>,
    enabled: (FlexSide) -> Boolean,
    repeats: Boolean,
    onPress: (side: FlexSide, held: Boolean, step: Float) -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.size(Space.sm))
        @Composable
        fun button(side: FlexSide, label: String) {
            PadButton(enabled = enabled(side), repeats = repeats, onPress = { held, step -> onPress(side, held, step.toFloat()) }) {
                val icon = when (side) {
                    FlexSide.TOP -> Icons.Default.ArrowUpward
                    FlexSide.LEFT -> Icons.AutoMirrored.Filled.ArrowBack
                    FlexSide.RIGHT -> Icons.AutoMirrored.Filled.ArrowForward
                    FlexSide.BOTTOM -> Icons.Default.ArrowDownward
                }
                Icon(icon, contentDescription = label)
            }
        }
        button(FlexSide.TOP, labels[0])
        Row {
            button(FlexSide.LEFT, labels[1])
            Spacer(modifier = Modifier.size(PAD_BUTTON))
            button(FlexSide.RIGHT, labels[2])
        }
        button(FlexSide.BOTTOM, labels[3])
    }
}

/** One pad button: a tap is one press of [PAD_STEP]; holding it presses again and again (when [repeats]), each press with the step it has sped up to. */
@Composable
private fun PadButton(
    enabled: Boolean,
    repeats: Boolean,
    onPress: (held: Boolean, step: Int) -> Unit,
    icon: @Composable () -> Unit
) {
    val interactions = remember { MutableInteractionSource() }
    val press by rememberUpdatedState(onPress)
    val live by rememberUpdatedState(enabled && repeats)
    // Whether the finger that is down has already repeated: lifting it is then not one more press.
    val repeated = remember { BooleanArray(1) }
    LaunchedEffect(interactions) {
        // collectLatest stops the repeating as soon as the finger lifts or slides off.
        interactions.interactions.filterIsInstance<PressInteraction>().collectLatest { event ->
            // A press that slid off ends without a click, so nothing is left to hold back.
            if (event is PressInteraction.Cancel) repeated[0] = false
            if (event !is PressInteraction.Press) return@collectLatest
            repeated[0] = false
            delay(HOLD_MS)
            var repeat = 0
            while (live) {
                repeated[0] = true
                press(true, padStepOfRepeat(repeat++))
                delay(REPEAT_MS)
            }
        }
    }
    FilledTonalIconButton(
        onClick = {
            if (!repeated[0]) press(false, PAD_STEP)
            repeated[0] = false
        },
        enabled = enabled,
        interactionSource = interactions,
        modifier = Modifier.size(PAD_BUTTON),
        content = icon
    )
}

/** The card next to the card [id] on its [side]: the nearest one that faces it, null when there is none. */
private fun neighbourOf(plan: FlexPlan, id: Int, side: FlexSide): Int? {
    val b = plan.box(id) ?: return null
    val across = side == FlexSide.LEFT || side == FlexSide.RIGHT
    fun overlap(o: FlexBlockBox): Float =
        if (across) min(b.cellTop + b.cellHeight, o.cellTop + o.cellHeight) - maxOf(b.cellTop, o.cellTop)
        else min(b.cellLeft + b.cellWidth, o.cellLeft + o.cellWidth) - maxOf(b.cellLeft, o.cellLeft)
    fun distance(o: FlexBlockBox): Float = when (side) {
        FlexSide.LEFT -> b.cellLeft - (o.cellLeft + o.cellWidth)
        FlexSide.RIGHT -> o.cellLeft - (b.cellLeft + b.cellWidth)
        FlexSide.TOP -> b.cellTop - (o.cellTop + o.cellHeight)
        FlexSide.BOTTOM -> o.cellTop - (b.cellTop + b.cellHeight)
    }
    return plan.boxes
        .filter { it.id != id && distance(it) > -1f && overlap(it) > 1f }
        // The nearest; of two as near (to the same pixel), the one beside more of the card.
        .minWithOrNull(compareBy<FlexBlockBox> { abs(distance(it)).toInt() }.thenByDescending { overlap(it) })
        ?.id
}

private fun zoneOf(side: FlexSide): DropZone = when (side) {
    FlexSide.LEFT -> DropZone.LEFT
    FlexSide.TOP -> DropZone.TOP
    FlexSide.RIGHT -> DropZone.RIGHT
    FlexSide.BOTTOM -> DropZone.BOTTOM
}
