package com.ashrdev.aznd.ui.workout

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.ashrdev.aznd.domain.workout.SetTag

/**
 * The set flags inside a row's "More" menu (builder and running workout): one item per [SetTag],
 * ticked when it is the row's flag. Picking the ticked one clears it; picking another replaces it
 * (a set is a warm-up OR a top set, never both).
 */
@Composable
fun SetTagMenuItems(current: SetTag?, onTag: (SetTag?) -> Unit, divider: Boolean = true) {
    if (divider) HorizontalDivider()
    SetTag.entries.forEach { tag ->
        val on = current == tag
        DropdownMenuItem(
            text = { Text(tag.label) },
            trailingIcon = if (on) {
                { Icon(Icons.Default.Check, contentDescription = null) }
            } else {
                null
            },
            onClick = { onTag(if (on) null else tag) }
        )
    }
}
