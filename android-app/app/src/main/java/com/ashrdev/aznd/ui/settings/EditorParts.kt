package com.ashrdev.aznd.ui.settings

import android.os.Build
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

/** Editor page 1, top: the base colour and how shades are made from it, folded into one card. */
@Composable
internal fun BaseColourSection() {
    val working by ThemeLibrary.working.collectAsState()
    val settings by ThemeStore.draft.collectAsState()
    val followsBase = working.kind == ThemeKind.MONO || (working.kind == ThemeKind.TEMPLATE && working.variable)
    if (!followsBase) return
    val base = remember(working.id, settings.baseColor) { opaque(ThemeLibrary.baseOf(working.id)) }
    val shade = remember(working.id, settings.shade) { ThemeLibrary.shadeOf(working.id) }
    var picking by remember { mutableStateOf(false) }
    if (picking) AdvancedColorPickerDialog("Base colour", base, { picking = false }, { ThemeLibrary.setBase(it); picking = false })
    CollapsibleCard("Base colour", Color(base).toHexString(), key = "editor-base") {
        // The swatch and its name stay together; the Change button drops to the next line rather than squeezing the name.
        @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
        androidx.compose.foundation.layout.FlowRow(
            Modifier.fillMaxWidth().clickable { picking = true }.padding(vertical = Space.xs),
            horizontalArrangement = Arrangement.spacedBy(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.xs),
            itemVerticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(32.dp).background(Color(base), CircleShape).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape))
                Column(Modifier.padding(start = Space.lg)) {
                    Text("Base colour", maxLines = 1); com.ashrdev.aznd.ui.common.SupportingText(Color(base).toHexString())
                }
            }
            OutlinedButton(onClick = { picking = true }) { Text("Change") }
        }
        if (working.kind == ThemeKind.MONO) {
            ChoiceDropdown("Shades by", ContrastShade.mono, shade, { it.label }, { ThemeLibrary.setShade(it) },
                info = if (shade == ContrastShade.ALPHA) "Highlights and outlines are the base colour at less opacity over black."
                else "Highlights and outlines are the base colour with less saturation (white and grey bases switch to lightness shades).")
        } else {
            val mode = working.look.templateShade
            ChoiceDropdown("Shades by", ContrastShade.entries.toList(), mode, { it.label }, { p -> ThemeLibrary.editLook { it.copy(templateShade = p) } },
                info = "Tone keeps each colour's designed brightness and turns it to the base hue; Opacity fades the base over black or white; Saturation greys it the further its brightness is from the base's. Roles never fall closer than a minimum tonal step.")
        }
    }
}

/**
 * A colour a scope can override (an element's border or text colour): swatch of what is drawn now, the hex or "Follows theme" (or "Mixed"
 * while the picked elements differ), and the reset icon while it is overridden. [value] null: follows the theme.
 */
@Composable
internal fun ScopeColourRow(label: String, value: Int?, shown: Color, mixed: Boolean, onPick: (Int) -> Unit, onReset: (() -> Unit)?) {
    var picking by remember { mutableStateOf(false) }
    if (picking) AdvancedColorPickerDialog(label, shown.toArgb(), { picking = false }, { picking = false; onPick(it) })
    Row(Modifier.fillMaxWidth().clickable { picking = true }.padding(vertical = Space.xs), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(28.dp).background(shown, CircleShape).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape))
        Column(Modifier.weight(1f).padding(start = Space.md)) {
            Text(label)
            Text(
                if (mixed) "Mixed" else if (value == null) "Follows theme" else Color(value).toHexString(),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (onReset != null) ResetIcon(label, onReset)
    }
}
