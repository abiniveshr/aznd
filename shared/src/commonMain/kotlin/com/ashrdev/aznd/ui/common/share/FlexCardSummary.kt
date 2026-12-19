package com.ashrdev.aznd.ui.common.share

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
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
import androidx.compose.ui.graphics.vector.ImageVector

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

/** The name of a card in a list inside a container: a Workout stats card by its stat. */
internal fun FlexBlock.insideName(): String = if (type == FlexBlockType.WORKOUT_STATS) stat.label else type.label

/** The cards inside the Before / after container [id], in the poster's card order. */
internal fun FlexSpec.insideOf(id: Int): List<FlexBlock> = blocks.filter { it.parent == id }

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
