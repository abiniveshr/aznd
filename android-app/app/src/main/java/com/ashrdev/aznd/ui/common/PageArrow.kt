package com.ashrdev.aznd.ui.common

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * The subtle hint on stacked (vertically paged) screens that there is a page below or above: a small, faint
 * chevron instead of a "swipe up for ..." caption. Tapping it moves to that page. Used by every VerticalPager
 * screen (Nutrition food log, workout stats, freestyle exercise stats) so the hint looks the same everywhere.
 */
@Composable
fun PageArrow(up: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick = onClick, modifier = modifier.size(36.dp)) {
        Icon(
            if (up) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
            contentDescription = if (up) "Page above" else "Page below",
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier.size(22.dp)
        )
    }
}
