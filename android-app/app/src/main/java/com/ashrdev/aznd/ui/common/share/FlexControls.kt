@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.ashrdev.aznd.ui.common.share

import android.content.Context
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Warning
import androidx.compose.foundation.shape.CircleShape
import com.ashrdev.aznd.ui.components.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.ui.components.Card
import com.ashrdev.aznd.ui.components.OutlinedTextField
import kotlinx.coroutines.delay
import com.ashrdev.aznd.ui.theme.Space

/** A titled card that groups related controls. */
@Composable
fun FlexSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(Space.lg),
            verticalArrangement = Arrangement.spacedBy(Space.md)
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}

/**
 * A titled card of controls that folds: tap its header to open or close it. Closed, the header shows [summary] (what
 * the section is set to now) so the page reads at a glance. Whether it is open is kept by [title].
 */
@Composable
fun FlexFoldSection(
    title: String,
    summary: String = "",
    initiallyOpen: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    var open by rememberSaveable(title) { mutableStateOf(initiallyOpen) }
    val turn by animateFloatAsState(if (open) 180f else 0f, label = "foldArrow")
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.animateContentSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { open = !open }
                    .padding(horizontal = Space.lg, vertical = Space.lg),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    if (!open && summary.isNotBlank()) {
                        Text(
                            summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Icon(
                    Icons.Default.ExpandMore,
                    contentDescription = if (open) "Close $title" else "Open $title",
                    modifier = Modifier.rotate(turn)
                )
            }
            if (open) {
                Column(
                    modifier = Modifier.padding(start = Space.lg, end = Space.lg, bottom = Space.lg),
                    verticalArrangement = Arrangement.spacedBy(Space.md)
                ) { content() }
            }
        }
    }
}

/** Pick one of [options] with chips. */
@Composable
fun <T> ChipChoice(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Space.sm),
        verticalArrangement = Arrangement.spacedBy(Space.xs)
    ) {
        options.forEach { option ->
            FilterChip(
                selected = option == selected,
                onClick = { onSelect(option) },
                label = { Text(label(option)) }
            )
        }
    }
}

/** How often a slider hands its value on while it is dragged (each value re-lays out the poster, so not every tick). */
private const val SLIDER_STEP_MS = 120L

/**
 * A labelled slider. While it is dragged the thumb follows the finger at once, but the value is handed to [onChange] at
 * most every [SLIDER_STEP_MS] (the last value always follows), so a slider that re-lays out the poster does it a few times
 * a second, not on every touch event.
 */
@Composable
fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    onChange: (Float) -> Unit
) {
    var local by remember { mutableStateOf<Float?>(null) }
    val lastAt = remember { LongArray(1) }
    val latest by rememberUpdatedState(onChange)
    LaunchedEffect(local) {
        val v = local ?: return@LaunchedEffect
        val wait = lastAt[0] + SLIDER_STEP_MS - System.currentTimeMillis()
        if (wait > 0L) delay(wait)
        lastAt[0] = System.currentTimeMillis()
        latest(v)
        if (local == v) local = null
    }
    // A value still waiting when the slider leaves the screen is delivered, not dropped.
    val pending by rememberUpdatedState(local)
    DisposableEffect(Unit) {
        onDispose { pending?.let { latest(it) } }
    }
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(valueText, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(
            value = (local ?: value).coerceIn(range.start, range.endInclusive),
            onValueChange = { local = it },
            // Letting go delivers the last value at once.
            onValueChangeFinished = {
                local?.let { v ->
                    lastAt[0] = System.currentTimeMillis()
                    latest(v)
                    local = null
                }
            },
            valueRange = range,
            steps = steps
        )
    }
}

/**
 * A text field for text that re-lays out the poster: what is typed shows at once, but [onCommit] gets it only [delayMs]
 * after the last key (and when the field leaves the screen with a change still waiting). A change of [value] from outside
 * (Undo) replaces the text.
 */
@Composable
fun FlexTextField(
    value: String,
    onCommit: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    delayMs: Long = 250L
) {
    var text by remember { mutableStateOf(value) }
    var committed by remember { mutableStateOf(value) }
    val latest by rememberUpdatedState(onCommit)
    val textNow by rememberUpdatedState(text)
    LaunchedEffect(value) {
        if (value != committed) {
            committed = value
            text = value
        }
    }
    LaunchedEffect(text) {
        if (text != committed) {
            delay(delayMs)
            committed = text
            latest(text)
        }
    }
    DisposableEffect(Unit) {
        onDispose { if (textNow != committed) latest(textNow) }
    }
    OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        label = { Text(label) },
        modifier = modifier.fillMaxWidth()
    )
}

private const val TIP_PREFS = "flex_ui_tips"

/**
 * A one-time tip: a small card with an Info icon and [text] that the person can dismiss. Dismissed once (per [key]), it
 * never comes back. Draws nothing after that.
 */
@Composable
fun FlexTipBanner(key: String, text: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences(TIP_PREFS, Context.MODE_PRIVATE) }
    var shown by remember(key) { mutableStateOf(!prefs.getBoolean(key, false)) }
    if (!shown) return
    Card(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(start = Space.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.sm)
        ) {
            Icon(Icons.Default.Info, contentDescription = null)
            Text(text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            IconButton(onClick = {
                shown = false
                prefs.edit().putBoolean(key, true).apply()
            }) { Icon(Icons.Default.Close, contentDescription = "Dismiss the tip") }
        }
    }
}

@Composable
fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun Swatch(color: Int, selected: Boolean, size: Dp = 32.dp, onClick: () -> Unit) {
    // The circle is drawn at [size]; the touch target around it is at least 48 dp.
    Box(
        modifier = Modifier
            .size(maxOf(size, 48.dp))
            .clickable(onClick = onClick)
            .semantics { contentDescription = "Colour" },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(Color(color))
                .border(
                    width = if (selected) 3.dp else 1.dp,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    shape = CircleShape
                )
        )
    }
}

private val QuickColors = listOf(
    0xFFFFFFFF.toInt(), 0xFF000000.toInt(), 0xFFF4F1EA.toInt(), 0xFFFF5A5F.toInt(),
    0xFFFF8A4C.toInt(), 0xFFFFD166.toInt(), 0xFF5CE0A0.toInt(), 0xFF3DD6D0.toInt(),
    0xFF7C9CFF.toInt(), 0xFFC58CFF.toInt(), 0xFFFF7EB6.toInt(), 0xFF9AA0A6.toInt()
)

/** A colour with a row of quick swatches and a "Custom" button that opens the colour picker. */
@Composable
fun ColorRow(label: String, color: Int, onChange: (Int) -> Unit) {
    var dialog by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
            Swatch(color, selected = false, size = 28.dp) { dialog = true }
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = { dialog = true }) { Text("Custom") }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            items(QuickColors) { c -> Swatch(c, selected = c == color) { onChange(c) } }
        }
    }
    if (dialog) {
        ColorPickerDialog(initial = color, onDismiss = { dialog = false }) {
            onChange(it)
            dialog = false
        }
    }
}

/** The app-wide colour picker (square, hue bar, RGB, hex, swatches). Returns an opaque ARGB colour. */
@Composable
fun ColorPickerDialog(initial: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    com.ashrdev.aznd.ui.common.AdvancedColorPickerDialog(
        title = "Pick a colour",
        initial = initial,
        onDismiss = onDismiss,
        onPick = onPick
    )
}

// ---------------------------------------------------------------------------------------------
// Dropdowns
// ---------------------------------------------------------------------------------------------

/** The closed look of a dropdown: the current value and an arrow, outlined. [hint] draws the text dimmed (a "pick one" prompt). */
@Composable
private fun DropdownBox(text: String, enabled: Boolean = true, hint: Boolean = false, onClick: () -> Unit) {
    val shape = MaterialTheme.shapes.small
    val ink = if (enabled && !hint) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.5f)
            .clip(shape)
            .border(1.dp, MaterialTheme.colorScheme.outline, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = Space.lg, vertical = Space.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Icon(Icons.Default.ArrowDropDown, contentDescription = null)
    }
}

/**
 * Pick one of [options] from a dropdown that may have nothing picked yet: [valueText] is what the closed box says (a
 * prompt such as "Pick a variable" when [placeholder]), [isSelected] ticks the current option. With [group] the menu
 * lists the options under a heading per group, in the order the groups first appear (a blank group has no heading).
 */
@Composable
fun <T> FlexPickField(
    label: String,
    valueText: String,
    options: List<T>,
    optionLabel: (T) -> String,
    isSelected: (T) -> Boolean,
    placeholder: Boolean = false,
    group: ((T) -> String)? = null,
    enabled: Boolean = true,
    onSelect: (T) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box {
            DropdownBox(valueText, enabled = enabled, hint = placeholder) { open = true }
            DropdownMenu(expanded = open && enabled, onDismissRequest = { open = false }) {
                val sections: List<Pair<String, List<T>>> =
                    if (group == null) listOf("" to options) else options.groupBy(group).toList()
                if (options.isEmpty()) {
                    DropdownMenuItem(text = { Text("Nothing to pick here") }, onClick = { open = false }, enabled = false)
                }
                sections.forEach { (heading, items) ->
                    if (heading.isNotBlank()) {
                        Text(
                            heading,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = Space.md, end = Space.md, top = Space.md, bottom = 2.dp)
                        )
                    }
                    items.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(optionLabel(option), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            trailingIcon = if (isSelected(option)) {
                                { Icon(Icons.Default.Check, contentDescription = null) }
                            } else null,
                            onClick = {
                                open = false
                                onSelect(option)
                            }
                        )
                    }
                }
            }
        }
    }
}

/** Pick one of a few short [options] with a segmented row (for two to four choices; use a dropdown for more). */
@Composable
fun <T> FlexSegmented(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    modifier: Modifier = Modifier,
    onSelect: (T) -> Unit
) {
    SingleChoiceSegmentedButtonRow(modifier = modifier.fillMaxWidth()) {
        options.forEachIndexed { i, option ->
            SegmentedButton(
                selected = option == selected,
                onClick = { onSelect(option) },
                shape = SegmentedButtonDefaults.itemShape(index = i, count = options.size),
                icon = {}
            ) { Text(label(option), maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

/**
 * Where a card's content sits in its tile, as a 3 × 3 pad: the rows are top / middle / bottom, the columns left /
 * centre / right, and the picked spot is filled. One tap sets both [FlexAlign] and [FlexVAlign].
 */
@Composable
fun FlexAlignPad(
    h: FlexAlign,
    v: FlexVAlign,
    modifier: Modifier = Modifier,
    onChange: (FlexAlign, FlexVAlign) -> Unit
) {
    val shape = MaterialTheme.shapes.small
    val primary = MaterialTheme.colorScheme.primary
    val picked = MaterialTheme.colorScheme.primaryContainer
    val idle = MaterialTheme.colorScheme.outline
    Column(
        modifier = modifier
            .clip(shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .padding(Space.xs),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        FlexVAlign.entries.forEach { vv ->
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                FlexAlign.entries.forEach { hh ->
                    val on = hh == h && vv == v
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(shape)
                            .background(if (on) picked else Color.Transparent)
                            .clickable { onChange(hh, vv) }
                            .semantics {
                                contentDescription = "Align ${vv.label.lowercase()} ${hh.label.lowercase()}"
                                selected = on
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(if (on) 10.dp else 5.dp)
                                .clip(CircleShape)
                                .background(if (on) primary else idle)
                        )
                    }
                }
            }
        }
    }
}

/** Pick one of [options] from a dropdown. */
@Composable
fun <T> DropdownField(
    label: String,
    options: List<T>,
    selected: T,
    optionLabel: (T) -> String,
    onSelect: (T) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box {
            DropdownBox(optionLabel(selected)) { open = true }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(optionLabel(option)) },
                        trailingIcon = if (option == selected) {
                            { Icon(Icons.Default.Check, contentDescription = null) }
                        } else null,
                        onClick = {
                            open = false
                            onSelect(option)
                        }
                    )
                }
            }
        }
    }
}

/**
 * Pick which items a block shows: "Auto" (the first few) or any number of [choices] as (key, label).
 * [keys] null = Auto. The menu stays open while ticking so several can be picked in one go.
 */
@Composable
fun MultiSelectDropdown(
    label: String,
    choices: List<Pair<String, String>>,
    keys: List<String>?,
    onChange: (List<String>?) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    val summary = when {
        keys == null -> "Auto"
        keys.size <= 2 -> choices.filter { it.first in keys }.joinToString(", ") { it.second }.ifBlank { "Auto" }
        else -> "${keys.size} selected"
    }
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box {
            DropdownBox(summary) { open = true }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                DropdownMenuItem(
                    text = { Text("Auto") },
                    leadingIcon = { Checkbox(checked = keys == null, onCheckedChange = null) },
                    onClick = { onChange(null) }
                )
                choices.forEach { (key, name) ->
                    val on = keys?.contains(key) == true
                    DropdownMenuItem(
                        text = { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingIcon = { Checkbox(checked = on, onCheckedChange = null) },
                        onClick = {
                            val current = keys ?: emptyList()
                            val next = if (on) current - key else current + key
                            onChange(next.ifEmpty { null })
                        }
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Crowding warning
// ---------------------------------------------------------------------------------------------

internal const val FLEX_NO_ROOM = "That arrangement doesn't fit this poster"

/** What is wrong with how full the poster is, in plain words. Empty when it is fine. */
fun flexWarnings(spec: FlexSpec, plan: FlexPlan): List<String> {
    val out = ArrayList<String>()
    if (plan.hidden.isNotEmpty()) {
        val names = spec.blocks.filter { it.id in plan.hidden }.joinToString(", ") { it.type.label }
        out += "This poster cannot fit any more cards. Not shown: $names."
    }
    if (plan.clipped) {
        out += "Some content is too big for its tile and is cut off at the tile's edge. Give that tile more room, show fewer items, or use Free size."
    } else if (plan.crowded) {
        out += "Crowded: some content was shrunk to ${(plan.minScale * 100).toInt()}% to fit its tile. Give it more room, show fewer items or use a taller size."
    }
    if (plan.tooTall) {
        out += "This poster is very tall (${plan.height.toInt()} px). Some apps crop or reject images this long."
    }
    return out
}

/**
 * What the editor says when a change would take the poster past its content budget (see FlexPainter.refuses): the
 * change is not made. Nothing else about the budget is ever shown.
 */
@Composable
internal fun FlexFullDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { Text("This poster cannot fit any more cards") },
        confirmButton = { TextButton(onClick = onDismiss) { Text("OK") } }
    )
}

@Composable
fun FlexWarning(spec: FlexSpec, plan: FlexPlan, modifier: Modifier = Modifier) {
    val messages = flexWarnings(spec, plan)
    if (messages.isEmpty()) return
    val shape = MaterialTheme.shapes.small
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.tertiaryContainer)
            .padding(Space.md),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            Icons.Default.Warning,
            contentDescription = "Warning",
            tint = MaterialTheme.colorScheme.onTertiaryContainer,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(Space.md))
        Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            messages.forEach {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onTertiaryContainer)
            }
        }
    }
}
