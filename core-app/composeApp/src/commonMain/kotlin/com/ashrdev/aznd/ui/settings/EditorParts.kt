package com.ashrdev.aznd.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.ui.common.AdvancedColorPickerDialog
import com.ashrdev.aznd.ui.common.ChoiceDropdown
import com.ashrdev.aznd.ui.common.CollapsibleCard
import com.ashrdev.aznd.ui.components.OutlinedButton
import com.ashrdev.aznd.ui.theme.ColorEngine
import com.ashrdev.aznd.ui.theme.ContrastShade
import com.ashrdev.aznd.ui.theme.HighContrast
import com.ashrdev.aznd.ui.theme.LocalAzndStyle
import com.ashrdev.aznd.ui.theme.Space
import com.ashrdev.aznd.ui.theme.ThemeKind
import com.ashrdev.aznd.ui.theme.ThemeLibrary
import com.ashrdev.aznd.ui.theme.ThemeStore
import com.ashrdev.aznd.ui.theme.toHexString
import androidx.compose.ui.graphics.toArgb
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import com.ashrdev.aznd.ui.theme.ColourRef
import com.ashrdev.aznd.ui.theme.Harmony
import com.ashrdev.aznd.ui.theme.HarmonyStrategy
import com.ashrdev.aznd.ui.theme.MonoVariation
import com.ashrdev.aznd.ui.theme.readableOn
import com.ashrdev.aznd.ui.common.SupportingText

/** Editor page 1, top: the theme's palette (named colours, harmony, count, Generate) and, for a theme that follows its base, how shades are made. */
@Composable
internal fun ColoursSection() {
    val working by ThemeLibrary.working.collectAsState()
    if (working.kind == ThemeKind.WALLPAPER) return
    val p = working.colours
    var menuFor by remember { mutableStateOf<Int?>(null) }
    var picking by remember { mutableStateOf<Int?>(null) }
    picking?.let { i ->
        AdvancedColorPickerDialog(p.slots[i].name, opaque(p.slots[i].argb), { picking = null }, { c -> picking = null; ThemeLibrary.editColours { it.withColour(i, c) } })
    }
    CollapsibleCard("Colours", "${p.size} colours, ${p.strategy.label}", key = "editor-colours") {
        @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
        androidx.compose.foundation.layout.FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Space.md), verticalArrangement = Arrangement.spacedBy(Space.sm)
        ) {
            p.slots.forEachIndexed { i, s ->
                Box {
                    Column(
                        Modifier.clickable { menuFor = i }.padding(Space.xs).widthIn(min = 56.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(Modifier.size(40.dp).background(Color(s.argb), CircleShape).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape), contentAlignment = Alignment.Center) {
                            if (s.locked) Icon(
                                Icons.Default.Lock, contentDescription = "${s.name} is locked",
                                modifier = Modifier.size(16.dp), tint = readableOn(Color(s.argb))
                            )
                        }
                        Text(s.name, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                    DropdownMenu(menuFor == i, { menuFor = null }) {
                        DropdownMenuItem({ Text("Pick colour\u2026") }, { menuFor = null; picking = i })
                        DropdownMenuItem({ Text(if (s.locked) "Unlock (let Generate change it)" else "Lock (keep when generating)") }, {
                            menuFor = null; ThemeLibrary.editColours { it.withLocked(i, !s.locked) }
                        })
                    }
                }
            }
        }
        SupportingText("Tap a colour to pick your own or lock it. Generate fills only the unlocked colours to suit the locked ones.", maxLines = 4)
        ChoiceDropdown("Harmony", HarmonyStrategy.entries.toList(), p.strategy, { it.label }, { s -> ThemeLibrary.editColours { it.withStrategy(s) } },
            info = "How the generated colours relate to the locked ones: shades of one colour, neighbours on the colour wheel, opposites, or evenly spread.")
        if (p.strategy == HarmonyStrategy.MONOCHROMATIC) {
            ChoiceDropdown("Varies by", MonoVariation.entries.toList(), p.variation, { it.label }, { v -> ThemeLibrary.editColours { it.withVariation(v) } },
                info = "What changes from one colour to the next: Opacity (the colour over black) and Saturation are how the Mono theme has always shaded; Lightness and Lightness + saturation work in perceptual (OKLCH) terms.")
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Number of colours", Modifier.weight(1f))
            IconButton({ ThemeLibrary.editColours { it.withCount(it.size - 1) } }, enabled = p.size > Harmony.MIN_COLOURS) { Icon(Icons.Default.Remove, contentDescription = "Fewer colours") }
            Text("${p.size}", Modifier.widthIn(min = 24.dp), maxLines = 1)
            IconButton({ ThemeLibrary.editColours { it.withCount(it.size + 1) } }, enabled = p.size < Harmony.MAX_COLOURS) { Icon(Icons.Default.Add, contentDescription = "More colours") }
        }
        OutlinedButton(onClick = { ThemeLibrary.editColours { it.generated() } }) { Text("Generate") }
        if (working.kind == ThemeKind.TEMPLATE) {
            SwitchRow("Assign theme colours from the palette", working.autoRoles) { ThemeLibrary.setAutoRoles(it) }
            SupportingText(
                "Buttons use Primary. Highlight cards and outlines take Secondary and Tertiary while they sit close to Primary on the colour wheel, so a wide harmony never turns a big surface into a clash. The calendar's today marker and the graph colours use the whole palette. Pick a colour by hand for an element to take it out of this, or choose Auto to give it back.",
                maxLines = 8
            )
        }
        val followsBase = working.kind == ThemeKind.MONO || (working.kind == ThemeKind.TEMPLATE && working.variable)
        if (followsBase) {
            val shade = remember(working.id, working.colours) { ThemeLibrary.shadeOf(working.id) }
            if (working.kind == ThemeKind.MONO) {
                ChoiceDropdown("Shades by", ContrastShade.mono, shade, { it.label }, { ThemeLibrary.setShade(it) },
                    info = if (shade == ContrastShade.ALPHA) "Highlights and outlines are Primary at less opacity over black."
                    else "Highlights and outlines are Primary with less saturation (white and grey colours switch to lightness shades).")
            } else {
                val mode = working.look.templateShade
                ChoiceDropdown("Shades by", ContrastShade.entries.toList(), mode, { it.label }, { m -> ThemeLibrary.editLook { it.copy(templateShade = m) } },
                    info = "Tone keeps each colour's designed brightness and turns it to Primary's hue; Opacity fades Primary over black or white; Saturation greys it the further its brightness is from Primary's. Roles never fall closer than a minimum tonal step.")
            }
        }
    }
}

/** The menu of a colour choice: Follows theme (when [autoLabel] is given), each palette colour (swatch and name) and Custom... [onPick] gets null for Follows theme. */
@Composable
internal fun ColourMenu(
    expanded: Boolean, onDismiss: () -> Unit, title: String, initial: Int, autoLabel: String?,
    tintable: Boolean = false, onPick: (Int?) -> Unit
) {
    val working by ThemeLibrary.working.collectAsState()
    var custom by remember { mutableStateOf(false) }
    if (custom) AdvancedColorPickerDialog(title, opaque(ColourRef.resolve(initial, working.colours)), { custom = false }, { c -> custom = false; onPick(c) })
    DropdownMenu(expanded, onDismiss) {
        if (autoLabel != null) DropdownMenuItem({ Text(autoLabel) }, { onDismiss(); onPick(null) })
        working.colours.slots.forEachIndexed { i, s ->
            @Composable
            fun item(label: String, ref: Int) = DropdownMenuItem(
                text = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(20.dp).background(Color(s.argb), CircleShape).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape))
                        Text(label, Modifier.padding(start = Space.md))
                    }
                },
                onClick = { onDismiss(); onPick(ref) }
            )
            item(s.name, ColourRef.slot(i))
            // For a surface: the palette colour's hue at the brightness the theme designed, so it stays a dark card with readable text.
            if (tintable) item("${s.name} (tinted)", ColourRef.tonedSlot(i))
        }
        DropdownMenuItem({ Text("Custom\u2026") }, { onDismiss(); custom = true })
    }
}

/**
 * The one control for choosing an element's colour: a row (swatch, [label], the palette colour's name, the hex of a custom one, "Follows
 * theme" or "Mixed") that opens a dropdown of the palette colours and Custom.... [value] is a [ColourRef], an ARGB or null (follows the theme).
 */
@Composable
internal fun ColourDropdown(label: String, value: Int?, shown: Color, mixed: Boolean, autoLabel: String?, tintable: Boolean = false, onPick: (Int?) -> Unit) {
    val working by ThemeLibrary.working.collectAsState()
    var open by remember { mutableStateOf(false) }
    val drawn = if (value != null) Color(ColourRef.resolve(value, working.colours)) else shown
    Box {
        Row(Modifier.fillMaxWidth().clickable { open = true }.padding(vertical = Space.xs), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(28.dp).background(drawn, CircleShape).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape))
            Column(Modifier.weight(1f).padding(start = Space.md)) {
                Text(label)
                Text(
                    if (mixed) "Mixed" else if (value == null) (autoLabel ?: "Follows theme") else ColourRef.name(value, working.colours),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(Icons.Default.ArrowDropDown, contentDescription = "Choose $label")
        }
        ColourMenu(open, { open = false }, label, drawn.toArgb(), autoLabel, tintable, onPick)
    }
}

/**
 * A colour a scope can override (an element's border or text colour): swatch of what is drawn now, the hex or "Follows theme" (or "Mixed"
 * while the picked elements differ), and the reset icon while it is overridden. [value] null: follows the theme.
 */
@Composable
internal fun ScopeColourRow(label: String, value: Int?, shown: Color, mixed: Boolean, onPick: (Int) -> Unit, onReset: (() -> Unit)?) {
    ColourDropdown(label, value, shown, mixed, autoLabel = "Follows theme") { c -> if (c == null) onReset?.invoke() else onPick(c) }
}
