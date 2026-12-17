package com.ashrdev.aznd.ui.settings

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.ui.common.SupportingText
import com.ashrdev.aznd.ui.common.CollapsibleCard
import com.ashrdev.aznd.ui.common.MultiChoiceDropdown
import com.ashrdev.aznd.ui.common.CollapsibleCard
import com.ashrdev.aznd.ui.common.MultiChoiceDropdown
import com.ashrdev.aznd.ui.components.Card
import com.ashrdev.aznd.ui.theme.*
import kotlin.math.roundToInt

// Appearance -> Colours -> "Calendars" and "Graphs": each element family has its own colours, opacity and highlight style.
// Pick one or several elements (chips) and every control changes all the picked ones at once (multi-select).

/** A colour row: swatch of what is drawn now and one dropdown: Follows theme, any palette colour, or Custom.... */
@Composable
private fun ColourRow(label: String, custom: Int?, shown: Color, mixed: Boolean, onPick: (Int?) -> Unit) {
    ColourDropdown(label, custom, shown, mixed, "Follows theme", onPick = onPick)
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, mixed: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label)
            if (mixed) Text("Mixed", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        androidx.compose.material3.Switch(checked = checked && !mixed, onCheckedChange = onChange)
    }
}

@Composable
private fun OpacityRow(label: String, value: Float, mixed: Boolean, onChange: (Float) -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, modifier = Modifier.weight(1f))
            Text(if (mixed) "Mixed" else "${(value * 100).roundToInt()}%", style = MaterialTheme.typography.bodySmall, maxLines = 1, softWrap = false, modifier = Modifier.padding(start = Space.sm))
        }
        Slider(value, { v -> ThemeLibrary.coalescing("slider:$label") { onChange(((v * 100).roundToInt() / 100f)) } }, Modifier.semantics { contentDescription = label }, valueRange = 0f..1f)
    }
}

@Composable
internal fun CalendarStyleCard(initial: CalendarKind? = null, startOpen: Boolean = false) {
    val working by ThemeLibrary.working.collectAsState()
    val style = LocalAzndStyle.current
    var picked by rememberSaveable { mutableStateOf(initial?.let { listOf(it.name) } ?: CalendarKind.entries.map { it.name }) }
    val kinds = picked.map { CalendarKind.valueOf(it) }.toSet()
    val els = working.look.elements
    val looks = kinds.map { els.calendar(it) }
    val first = looks.first()
    val shown = style.calendarOf(kinds.first())
    fun edit(t: (CalendarLook) -> CalendarLook) = ThemeLibrary.editLook { it.copy(elements = it.elements.editCalendars(kinds, t)) }
    fun <T> mixed(f: (CalendarLook) -> T) = looks.map(f).distinct().size > 1

    CollapsibleCard("Calendars", if (kinds.size == CalendarKind.entries.size) "All calendars" else kinds.joinToString { it.label }, key = "style_calendars", startOpen = startOpen) {
        run {
            MultiChoiceDropdown(
                "Edit", CalendarKind.entries, kinds, { it.label }, { s -> picked = s.map { it.name } }, allText = "All calendars",
                info = "Pick the calendars to change; every setting below applies to all the ones you pick."
            )
            ColourRow("Day numbers", first.day, shown.day, mixed { it.day }) { c -> edit { it.copy(day = c) } }
            ColourRow("Highlight", first.highlight, shown.highlight, mixed { it.highlight }) { c -> edit { it.copy(highlight = c) } }
            ColourRow("Today", first.today, shown.today, mixed { it.today }) { c -> edit { it.copy(today = c) } }
            ColourRow("Outline", first.outline, shown.outline, mixed { it.outline }) { c -> edit { it.copy(outline = c) } }
            OpacityRow("Highlight opacity", first.opacity, mixed { it.opacity }) { v -> edit { it.copy(opacity = v) } }
            SegmentedChoice(
                CalendarHighlight.entries.map { it.label },
                if (mixed { it.type }) -1 else first.type.ordinal,
                label = "Highlight type"
            ) { i -> edit { it.copy(type = CalendarHighlight.entries[i]) } }
            SwitchRow("Harmonised heat gradient", first.heatGradient, mixed { it.heatGradient }) { v -> edit { it.copy(heatGradient = v) } }
            SupportingText("Heat scale: the levels run through a gradient made from the palette's harmony instead of steps of the highlight colour's opacity.", maxLines = 4)
            SwitchRow("Show legend", first.legend, mixed { it.legend }) { v -> edit { it.copy(legend = v) } }
            CalendarPreview(kinds.first())
        }
    }
}

@Composable
internal fun GraphStyleCard(initial: GraphKind? = null, startOpen: Boolean = false) {
    val working by ThemeLibrary.working.collectAsState()
    val style = LocalAzndStyle.current
    var picked by rememberSaveable { mutableStateOf(initial?.let { listOf(it.name) } ?: GraphKind.entries.map { it.name }) }
    val kinds = picked.map { GraphKind.valueOf(it) }.toSet()
    val els = working.look.elements
    val looks = kinds.map { els.graph(it) }
    val first = looks.first()
    val shown = style.graphOf(kinds.first())
    fun edit(t: (GraphLook) -> GraphLook) = ThemeLibrary.editLook { it.copy(elements = it.elements.editGraphs(kinds, t)) }
    fun <T> mixed(f: (GraphLook) -> T) = looks.map(f).distinct().size > 1

    CollapsibleCard("Graphs", if (kinds.size == GraphKind.entries.size) "All graphs" else kinds.joinToString { it.label }, key = "style_graphs", startOpen = startOpen) {
        run {
            MultiChoiceDropdown(
                "Edit", GraphKind.entries, kinds, { it.label }, { s -> picked = s.map { it.name } }, allText = "All graphs",
                info = "Pick the graphs to change (for example all line graphs); every setting below applies to all the ones you pick."
            )
            ColourRow("Line / bar colour", first.line, shown.line, mixed { it.line }) { c -> edit { it.copy(line = c) } }
            ColourRow("Grid and track", first.grid, shown.grid, mixed { it.grid }) { c -> edit { it.copy(grid = c) } }
            ColourRow("Axis labels", first.axis, shown.axis, mixed { it.axis }) { c -> edit { it.copy(axis = c) } }
            OpacityRow("Area fill under line", first.fillOpacity, mixed { it.fillOpacity }) { v -> edit { it.copy(fillOpacity = v) } }
            OpacityRow("Bars not selected", first.barOpacity, mixed { it.barOpacity }) { v -> edit { it.copy(barOpacity = v) } }
            Text("Series colours (stacked / layered)", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalAlignment = Alignment.CenterVertically) {
                shown.series.forEachIndexed { i, c ->
                    var open by remember { mutableStateOf(false) }
                    Box {
                        Box(Modifier.size(26.dp).background(c, RoundedCornerShape(6.dp)).border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(6.dp)).clickable { open = true })
                        ColourMenu(open, { open = false }, "Series ${i + 1}", c.toArgb(), null) { argb ->
                            if (argb != null) edit { l -> l.copy(series = l.series.ifEmpty { shown.series.map { s -> s.toArgb() } }.toMutableList().also { s -> if (i < s.size) s[i] = argb }) }
                        }
                    }
                }
                if (first.series.isNotEmpty() || mixed { it.series }) TextButton({ edit { it.copy(series = emptyList()) } }) { Text("Auto") }
            }
            SegmentedChoice(
                GraphHighlight.entries.map { it.label },
                if (mixed { it.highlight }) -1 else first.highlight.ordinal,
                label = "Selected point"
            ) { i -> edit { it.copy(highlight = GraphHighlight.entries[i]) } }
        }
    }
}

/** A few day cells in the calendar's current look, so the settings can be judged without leaving the page. */
@Composable
internal fun CalendarPreview(kind: CalendarKind) {
    val c = LocalAzndStyle.current.calendarOf(kind)
    Row(Modifier.fillMaxWidth().padding(top = Space.sm), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
        listOf("1" to 0f, "2" to 0.35f, "3" to 0.7f, "4" to 1f, "T" to -1f).forEach { (label, level) ->
            val fillAlpha = if (level < 0f) 0f else c.opacity * (0.4f + 0.6f * level)
            val today = level < 0f
            val shape = RoundedCornerShape(8.dp)
            val painted = c.type == CalendarHighlight.FILL || c.type == CalendarHighlight.GRADIENT || c.type == CalendarHighlight.HEAT
            Box(
                Modifier.weight(1f, fill = false).widthIn(max = 40.dp).aspectRatio(1f)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f), shape)
                    .then(if (painted && level >= 0f) Modifier.background(
                        if (c.type == CalendarHighlight.HEAT && c.heat.isNotEmpty()) c.heat[(level * 3).roundToInt().coerceIn(0, c.heat.lastIndex)]
                        else c.highlight.copy(alpha = if (c.type == CalendarHighlight.HEAT) (0.25f + 0.25f * (level * 3).roundToInt()).coerceAtMost(1f) else fillAlpha), shape) else Modifier)
                    .then(if (c.type == CalendarHighlight.RING && level > 0f) Modifier.border(2.dp, c.highlight, shape) else Modifier)
                    .then(if (today) Modifier.border(1.dp, c.today, shape) else Modifier),
                contentAlignment = Alignment.Center
            ) {
                Text(label, color = c.day)
                if (c.type == CalendarHighlight.DOT && level > 0f) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp).size(5.dp).background(c.highlight, RoundedCornerShape(50)))
            }
        }
    }
}

/** A few bars and a line in the graphs' current look, for the editor's preview strip. */
@Composable
internal fun GraphPreviewStrip() {
    val g = LocalAzndStyle.current.graphOf(GraphKind.BARS)
    Row(Modifier.fillMaxWidth().height(40.dp), horizontalArrangement = Arrangement.spacedBy(Space.xs), verticalAlignment = Alignment.Bottom) {
        listOf(0.4f, 0.7f, 0.5f, 1f, 0.8f, 0.6f).forEachIndexed { i, h ->
            Box(Modifier.weight(1f).fillMaxWidth(1f).height((40 * h).dp).background(g.line.copy(alpha = if (i == 3) 1f else g.barOpacity), RoundedCornerShape(3.dp)))
        }
    }
}
