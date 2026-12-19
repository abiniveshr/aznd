package com.ashrdev.aznd.ui.home

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.ui.theme.LocalAzndStyle
import com.ashrdev.aznd.ui.theme.Space
import com.ashrdev.aznd.ui.theme.ThemeColor
import com.ashrdev.aznd.ui.theme.themedFill
import kotlin.math.roundToInt

/**
 * The dashboard's pages as tabs in the top bar (large devices): the page you are on is highlighted, following the scroll;
 * a tap goes to that page. Many pages scroll sideways.
 */
@Composable
fun DashPageTabs(names: List<String>, position: () -> Float, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val style = LocalAzndStyle.current
    val last = names.lastIndex
    val selected by remember(last) { derivedStateOf { position().roundToInt().coerceIn(0, last.coerceAtLeast(0)) } }
    Row(
        modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(Space.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        names.forEachIndexed { index, name ->
            val on = index == selected
            Box(
                Modifier
                    .height(36.dp)
                    .clip(style.buttonShape)
                    .then(if (on) Modifier.themedFill(ThemeColor.HIGHLIGHT) else Modifier)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .selectable(selected = on, role = Role.Tab) { onSelect(index) }
                    .padding(horizontal = Space.md),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    name,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (on) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
