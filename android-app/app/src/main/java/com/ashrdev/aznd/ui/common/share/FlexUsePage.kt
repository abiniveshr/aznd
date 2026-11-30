package com.ashrdev.aznd.ui.common.share

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.ui.components.Button
import com.ashrdev.aznd.ui.components.Card
import com.ashrdev.aznd.ui.theme.Space

/**
 * The Presets page of the Flex screen: every card preset, each with a small picture of the poster (generic placeholders, see
 * [FlexPlaceholderContent]). Tapping a row uses the preset ([onUse], see [FlexUseHost]). Nothing is edited here: presets are
 * made and changed in Settings -> Flex ([FlexPresetsPage]). A screen's Share button shows this page with the presets assigned to it.
 */
@Composable
internal fun FlexUsePage(
    bottom: Dp,
    presets: List<FlexCardPreset>,
    onUse: (FlexCardPreset) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = Space.lg, end = Space.lg, top = Space.lg, bottom = bottom),
        verticalArrangement = Arrangement.spacedBy(Space.lg)
    ) {
        items(presets, key = { "p${it.id}" }) { preset ->
            UseRow(preset = preset, onUse = { onUse(preset) })
        }
    }
}

@Composable
private fun UseRow(
    preset: FlexCardPreset,
    onUse: () -> Unit
) {
    Card(modifier = Modifier
        .fillMaxWidth()
        .clickable(onClick = onUse)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Space.lg),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CardThumbnail(
                preset,
                modifier = Modifier.size(width = 84.dp, height = 96.dp)
            )
            Spacer(modifier = Modifier.width(Space.md))
            Column(modifier = Modifier.weight(1f)) {
                Text(preset.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    presetDetail(preset),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(Icons.Default.ChevronRight, contentDescription = null)
        }
    }
}

/**
 * The Share list of a screen when no preset is assigned to it: says how to assign one, with a button that opens Settings -> Flex
 * ([onOpenFlexSettings]).
 */
@Composable
internal fun FlexNoneAssigned(
    screen: FlexPreset,
    bottom: Dp,
    onOpenFlexSettings: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = Space.xl, end = Space.xl, bottom = bottom),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            Icons.Default.Dashboard,
            contentDescription = null,
            modifier = Modifier.size(40.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(Space.sm))
        Text(
            "No preset is assigned to ${screen.defaultsName()} yet. In Settings > Flex, open a preset's menu, choose Assign… and tick ${screen.defaultsName()}.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(Space.md))
        Button(onClick = onOpenFlexSettings) { Text("Open Flex settings") }
    }
}
