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

/** The speeds of the pads: one press moves or resizes by the speed times [PAD_STEP] card pixels. */
internal val FLEX_PAD_SPEEDS = 1..10
internal const val FLEX_PAD_SPEED_DEFAULT = 4

/** Card pixels per speed step, on the app's 4 px grid. */
private const val PAD_STEP = 4

/** How long a pad button is held before it starts repeating, and how often it repeats then. */
private const val HOLD_MS = 400L
private const val REPEAT_MS = 80L

private val PAD_BUTTON = 48.dp

/**
 * What dragging on the poster does, as buttons, for the selected card [id]: a folded section with a Move pad, a Resize
 * pad and one [speed] slider for both.
 *
 * Free poster: Move shifts the card's box; Resize moves its bottom right corner (right wider, left narrower, down
 * taller, up shorter). Tiled poster: Move puts the card one place over (see [TileLock.stepped]; a grouped card that
 * leaves its place takes its group along), one place per press. Resize moves the card's border with its neighbours the
 * same four ways. Holding a button repeats it, except the tiled Move pad.
 */
@Composable
internal fun FlexPlacementPads(
    spec: FlexSpec,
    content: FlexContent,
    assets: FlexAssets,
    plan: FlexPlan,
    id: Int,
    barSides: Set<FlexSide>,
    speed: Int,
    onSpeed: (Int) -> Unit,
    onCard: (FlexSpec) -> Unit,
    onFreeBox: (id: Int, x: Float, y: Float, w: Float, h: Float, continuous: Boolean) -> Unit,
    onResizeLayout: (com.ashrdev.aznd.ui.common.tiling.TileNode?) -> Unit
) {
    val context = LocalContext.current
    val box = plan.box(id) ?: return
    val free = spec.style.layoutMode == FlexLayoutMode.FREE
    val step = (speed * PAD_STEP).toFloat()

    /** Says why nothing happened; not while a button is held, which would repeat the message. */
    fun refuse(held: Boolean, message: String = FLEX_NO_ROOM) {
        if (!held) Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    fun moveFree(side: FlexSide, held: Boolean) {
        val dx = when (side) { FlexSide.LEFT -> -step; FlexSide.RIGHT -> step; else -> 0f }
        val dy = when (side) { FlexSide.TOP -> -step; FlexSide.BOTTOM -> step; else -> 0f }
        val x = (box.cellLeft + dx).coerceIn(0f, (plan.width - box.cellWidth).coerceAtLeast(0f))
        val y = (box.cellTop + dy).coerceIn(0f, (plan.height - box.cellHeight).coerceAtLeast(0f))
        // A held button's repeats are one undo step.
        onFreeBox(id, x, y, box.cellWidth, box.cellHeight, held)
    }

    fun resizeFree(side: FlexSide, held: Boolean) {
        val w = box.cellWidth + when (side) { FlexSide.LEFT -> -step; FlexSide.RIGHT -> step; else -> 0f }
        val h = box.cellHeight + when (side) { FlexSide.TOP -> -step; FlexSide.BOTTOM -> step; else -> 0f }
        val limits = FlexPainter.boxLimits(spec, content, assets, id)
        val (cw, ch) = limits?.clamp(w, h) ?: (w to h)
        val x = box.cellLeft.coerceAtMost((plan.width - cw).coerceAtLeast(0f))
        val y = box.cellTop.coerceAtMost((plan.height - ch).coerceAtLeast(0f))
        onFreeBox(id, x, y, cw, ch, held)
    }

    fun moveTiled(side: FlexSide) {
        val root = plan.tree ?: return
        val tree = TileLock.stepped(root, flexGroups(spec.blocks), id, neighbourOf(plan, id, side), zoneOf(side))
        if (tree == null || TileTree.sameShape(tree, root)) {
            refuse(false, "The card can't go further that way")
            return
        }
        val next = FlexPainter.moved(spec, tree, id, content, assets)
        when {
            TileTree.sameShape(next.layout, root) -> refuse(false, "The card can't go further that way")
            !FlexPainter.holdsAsMuch(spec, next, content, assets) -> refuse(false)
            else -> onCard(next)
        }
    }

    val edges = if (free) emptyList() else plan.edgesOf(id).filter { it.side in barSides }

    /** The border a Resize press moves: the card's right or bottom one, else its left or top one. */
    fun edgeFor(wide: Boolean): FlexEdge? =
        if (wide) edges.firstOrNull { it.side == FlexSide.RIGHT } ?: edges.firstOrNull { it.side == FlexSide.LEFT }
        else edges.firstOrNull { it.side == FlexSide.BOTTOM } ?: edges.firstOrNull { it.side == FlexSide.TOP }

    fun resizeTiled(side: FlexSide, held: Boolean) {
        val wide = side == FlexSide.LEFT || side == FlexSide.RIGHT
        val grow = side == FlexSide.RIGHT || side == FlexSide.BOTTOM
        val edge = edgeFor(wide) ?: return
        // The right and bottom borders grow the card when they move out; the left and top ones when they move in.
        val outward = edge.side == FlexSide.RIGHT || edge.side == FlexSide.BOTTOM
        val direction = if (grow == outward) 1f else -1f
        val keep = FlexPainter.keeper(spec, content, assets)
        // A step too long for the room that is left is tried again at the shortest length.
        for (length in listOf(step, min(step, PAD_STEP.toFloat())).distinct()) {
            // No snapping to the even split: a short step from it would snap straight back.
            val tree = TileTree.resized(plan.tree, edge.divider, direction * length, FlexTileRules, snap = false)
            if (keep.holds(spec.copy(layout = tree))) {
                onResizeLayout(tree)
                return
            }
        }
        refuse(held)
    }

    FlexFoldSection("Move & resize", "Without dragging") {
        LabeledSlider(
            label = "Speed",
            valueText = "$speed",
            value = speed.toFloat(),
            range = FLEX_PAD_SPEEDS.first.toFloat()..FLEX_PAD_SPEEDS.last.toFloat(),
            steps = FLEX_PAD_SPEEDS.last - FLEX_PAD_SPEEDS.first - 1
        ) { v -> onSpeed((v + 0.5f).toInt().coerceIn(FLEX_PAD_SPEEDS.first, FLEX_PAD_SPEEDS.last)) }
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
                repeats = free
            ) { side, held -> if (free) moveFree(side, held) else moveTiled(side) }
            DPad(
                title = "Resize",
                labels = listOf("Shorter", "Narrower", "Wider", "Taller"),
                enabled = { side -> free || edgeFor(side == FlexSide.LEFT || side == FlexSide.RIGHT) != null },
                repeats = true
            ) { side, held -> if (free) resizeFree(side, held) else resizeTiled(side, held) }
        }
        Text(
            if (free) "Resize: right wider, left narrower, down taller, up shorter. Hold a button to repeat."
            else "Move goes one place per press. Resize: right wider, left narrower, down taller, up shorter; hold to repeat." +
                if (edges.isEmpty()) " This card has no edge that can move." else "",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** Four arrow buttons in a cross. [labels] name the up, left, right and down buttons for screen readers. */
@Composable
private fun DPad(
    title: String,
    labels: List<String>,
    enabled: (FlexSide) -> Boolean,
    repeats: Boolean,
    onPress: (side: FlexSide, held: Boolean) -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = MaterialTheme.typography.labelMedium)
        Spacer(modifier = Modifier.size(Space.sm))
        @Composable
        fun button(side: FlexSide, label: String) {
            PadButton(enabled = enabled(side), repeats = repeats, onPress = { held -> onPress(side, held) }) {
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

/** One pad button: a tap is one press; holding it presses again and again (when [repeats]). */
@Composable
private fun PadButton(
    enabled: Boolean,
    repeats: Boolean,
    onPress: (held: Boolean) -> Unit,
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
            while (live) {
                repeated[0] = true
                press(true)
                delay(REPEAT_MS)
            }
        }
    }
    FilledTonalIconButton(
        onClick = {
            if (!repeated[0]) press(false)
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
