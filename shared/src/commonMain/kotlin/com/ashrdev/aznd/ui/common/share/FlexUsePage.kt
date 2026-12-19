package com.ashrdev.aznd.ui.common.share

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.ui.components.Button
import com.ashrdev.aznd.ui.common.onSecondaryClick
import com.ashrdev.aznd.ui.components.Card
import com.ashrdev.aznd.ui.theme.Space

/**
 * The Presets page of the Flex screen: every card preset, each with a small picture of the poster (generic placeholders, see
 * [FlexPlaceholderContent]); on Home ([grouped]) the presets of each section are a grid of two large pictures with the name under each,
 * in a screen's list they are rows. Tapping a row or picture uses the preset ([onUse], see [FlexUseHost]); holding it (right-click on desktop) opens its editor ([onEditPreset]),
 * like the row's menu. Nothing is edited here: presets are
 * made and changed in Settings -> Flex ([FlexPresetsPage]). A row's menu has Edit preset ([onEditPreset], opens Settings -> Flex
 * straight in that preset's editor) and the list ends with an Edit presets button ([onEditPresets], opens Settings -> Flex); with
 * no presets the button is all there is. A screen's Share button shows this page with the presets assigned to it.
 */
@Composable
internal fun FlexUsePage(
    bottom: Dp,
    presets: List<FlexCardPreset>,
    onUse: (FlexCardPreset) -> Unit,
    onEditPreset: (FlexCardPreset) -> Unit,
    onEditPresets: () -> Unit,
    /** Split the list into sections (Comparisons, Screen shares, Summaries, see [inGroups]); a screen's own list of assigned presets stays one list. */
    grouped: Boolean = false
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = Space.lg, end = Space.lg, top = Space.lg, bottom = bottom),
        verticalArrangement = Arrangement.spacedBy(Space.lg)
    ) {
        if (grouped) {
            presets.inGroups().forEach { (group, list) ->
                item(key = "g:${group.name}") { FlexPresetGroupHeader(group) }
                // Home: two large pictures to a row, each with its name under it.
                items(list.chunked(2), key = { pair -> "r${pair.first().id}" }) { pair ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.lg)) {
                        pair.forEach { preset ->
                            UseTile(
                                preset = preset,
                                onUse = { onUse(preset) },
                                onEdit = { onEditPreset(preset) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        } else {
            items(presets, key = { "p${it.id}" }) { preset ->
                UseRow(preset = preset, onUse = { onUse(preset) }, onEdit = { onEditPreset(preset) })
            }
        }
        item(key = "edit_presets") {
            if (presets.isEmpty()) {
                Text(
                    "No presets yet. Make one in Settings > Flex.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = Space.md)
                )
            }
            OutlinedButton(onClick = onEditPresets, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Edit, contentDescription = null)
                Spacer(modifier = Modifier.width(Space.sm))
                Text("Edit presets")
            }
        }
    }
}

/** The heading of a section of the preset lists, styled like the category headings of the Add page. */
@Composable
internal fun FlexPresetGroupHeader(group: FlexPresetGroup) {
    Text(
        group.label,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = Space.xs)
    )
}

/** A preset on Home: its large picture (placeholders, never the person's data) with the ⋮ menu on it and the name under it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun UseTile(
    preset: FlexCardPreset,
    onUse: () -> Unit,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier
) {
    var menu by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val hold = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onEdit() }
    Card(modifier = modifier.combinedClickable(onClick = onUse, onLongClick = hold).onSecondaryClick(hold)) {
        Column(modifier = Modifier.fillMaxWidth().padding(Space.sm)) {
            Box {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CardThumbnail(preset, modifier = Modifier.widthIn(max = 240.dp).fillMaxWidth().aspectRatio(0.8f))
                }
                Box(modifier = Modifier.align(Alignment.TopEnd)) {
                    IconButton(onClick = { menu = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "More for ${preset.name}")
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Edit preset") }, onClick = {
                            menu = false
                            onEdit()
                        })
                    }
                }
            }
            Text(
                preset.name,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = Space.xs, vertical = Space.sm)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun UseRow(
    preset: FlexCardPreset,
    onUse: () -> Unit,
    onEdit: () -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val hold = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onEdit() }
    Card(modifier = Modifier
        .fillMaxWidth()
        .combinedClickable(onClick = onUse, onLongClick = hold)
        .onSecondaryClick(hold)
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
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "More for ${preset.name}")
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Edit preset") }, onClick = {
                        menu = false
                        onEdit()
                    })
                }
            }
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
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(Space.md))
        Button(onClick = onOpenFlexSettings) { Text("Open Flex settings") }
    }
}
