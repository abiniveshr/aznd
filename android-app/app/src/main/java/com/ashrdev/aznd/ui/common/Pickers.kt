package com.ashrdev.aznd.ui.common

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.ui.components.Card
import com.ashrdev.aznd.ui.components.OutlinedButton
import com.ashrdev.aznd.ui.theme.LocalAzndStyle
import com.ashrdev.aznd.ui.theme.Space
import com.ashrdev.aznd.ui.theme.cornerExtraPad
import com.ashrdev.aznd.ui.theme.cornerOf

/**
 * A dropdown menu on the theme: the Cards/menus fill (colour, gradient or pattern), the card corner radius, the card border and
 * the extra inner room a strong rounding needs. Every dropdown in the app goes through this.
 */
@Composable
fun ThemedMenu(expanded: Boolean, onDismissRequest: () -> Unit, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val style = LocalAzndStyle.current
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(style.cornerOf(com.ashrdev.aznd.ui.theme.ShapeElement.DIALOG).dp)
    val extra = cornerExtraPad(style.cornerOf(com.ashrdev.aznd.ui.theme.ShapeElement.DIALOG).dp)
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        shape = shape,
        // A menu is its own window, outside the screen's pattern field: it takes the card's flat colour (the fill's representative).
        containerColor = style.card.compositeOver(style.background),
        border = if (style.cardBorder > 0.dp && !style.cardBorderLine) androidx.compose.foundation.BorderStroke(style.cardBorder, style.outline) else null,
    ) {
        Column(Modifier.padding(horizontal = extra, vertical = extra / 2)) { content() }
    }
}

/** The explanation of a picker lives behind this small (i) beside its label, not in a paragraph on the screen. */
@Composable
private fun PickerInfo(label: String, info: String?) {
    if (info != null) InfoButton(info, title = label, modifier = Modifier.size(48.dp))
}

/** One compact dropdown ("Label: value") with the optional info button beside it. Replaces rows of uneven chips. */
@Composable
fun <T> ChoiceDropdown(
    label: String,
    options: List<T>,
    selected: T?,
    optionText: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    info: String? = null,
    noneText: String = "Mixed"
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        DropdownField(
            label = label,
            valueText = selected?.let(optionText) ?: noneText,
            options = options,
            optionText = optionText,
            onSelect = onSelect,
            modifier = Modifier.weight(1f)
        )
        PickerInfo(label, info)
    }
}

/**
 * The multi-select variant: checkboxes with an "All" item on top, the menu stays open while ticking, at least one stays ticked.
 * The field reads "All calendars" or "Year, Month". With [soloFromAll], tapping an item while everything is ticked picks just that one.
 */
@Composable
fun <T> MultiChoiceDropdown(
    label: String,
    options: List<T>,
    selected: Set<T>,
    optionText: (T) -> String,
    onChange: (Set<T>) -> Unit,
    modifier: Modifier = Modifier,
    allText: String = "All",
    info: String? = null,
    soloFromAll: Boolean = false
) {
    var expanded by remember { mutableStateOf(false) }
    val all = selected.size == options.size
    val summary = if (all) allText else options.filter { it in selected }.joinToString(", ", transform = optionText)
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
                Text("$label: $summary", modifier = Modifier.weight(1f), maxLines = if (isLargeText()) 2 else 1, overflow = TextOverflow.Ellipsis)
                Icon(Icons.Default.ArrowDropDown, contentDescription = null)
            }
            ThemedMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                DropdownMenuItem(
                    text = { Text("All") },
                    leadingIcon = { Checkbox(checked = all, onCheckedChange = null) },
                    onClick = { onChange(if (all) setOf(options.first()) else options.toSet()) }
                )
                options.forEach { o ->
                    DropdownMenuItem(
                        text = { Text(optionText(o)) },
                        leadingIcon = { Checkbox(checked = o in selected, onCheckedChange = null) },
                        onClick = {
                            val next = if (soloFromAll && all) setOf(o) else if (o in selected) selected - o else selected + o
                            if (next.isNotEmpty()) onChange(next)
                        }
                    )
                }
            }
        }
        PickerInfo(label, info)
    }
}

/**
 * A settings card whose body folds away: title, the current value in short, and a chevron. The open state is remembered
 * across rotation and navigation under [key].
 */
@Composable
fun CollapsibleCard(
    title: String,
    summary: String,
    key: String,
    modifier: Modifier = Modifier,
    startOpen: Boolean = true,
    content: @Composable () -> Unit
) {
    var open by rememberSaveable(key) { mutableStateOf(startOpen) }
    val turn by animateFloatAsState(if (open) 180f else 0f, label = "chevron")
    Card(modifier.fillMaxWidth().animateContentSize()) {
        Column {
            Row(
                Modifier.fillMaxWidth().clickable(role = Role.Button) { open = !open }.heightIn(min = 56.dp).padding(horizontal = Space.lg),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.sm)
            ) {
                Column(Modifier.weight(1f).padding(vertical = Space.sm)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    if (!open && summary.isNotBlank()) {
                        Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Icon(Icons.Default.ExpandMore, contentDescription = if (open) "Collapse $title" else "Expand $title", modifier = Modifier.rotate(turn))
            }
            AnimatedVisibility(visible = open) {
                Column(Modifier.padding(start = Space.lg, end = Space.lg, bottom = Space.lg), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                    content()
                }
            }
        }
    }
}
