package com.ashrdev.aznd.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import com.ashrdev.aznd.platform.formatLocal
import com.ashrdev.aznd.ui.common.ChoiceDropdown
import com.ashrdev.aznd.ui.common.CollapsibleCard
import com.ashrdev.aznd.ui.common.TaperLineControls
import com.ashrdev.aznd.ui.theme.*
import kotlin.math.roundToInt


/**
 * Editor page 2: shape settings (corners with automatic padding, borders and line shape, opacity, text size, extra padding,
 * spacing) for the whole theme ([els] null) or for the picked element types, inner cards included: every element has the same controls
 * in the same order (a control an element does not use is left out). A control whose picked elements differ reads "Mixed" until set; one
 * that differs from the theme-wide value has a reset icon. Inner cards add their colour and overlay card below.
 */
@Composable
fun EditorSurfacesPage(bottomPadding: Dp, els: Set<ShapeElement>?, unsupported: Boolean = false) {
    val working by ThemeLibrary.working.collectAsState()
    val look = working.look
    val sc = ScopeShape(look, els)
    val single = els?.singleOrNull()
    val names = if (single != null) single.label else "Selected elements"

    fun editInner(t: (InnerCardStyle) -> InnerCardStyle) = ThemeLibrary.editLook { it.copy(innerCard = t(it.innerCard)) }
    fun reset(p: ShapeProp): (() -> Unit)? = if (sc.overridden(p)) ({ sc.reset(p) }) else null

    val corner = sc.read(ShapeProp.CORNER, sc::cornerOf)
    val border = sc.read(ShapeProp.BORDER, sc::borderOf)
    val line = sc.read(ShapeProp.LINE, sc::lineOf)
    val opacity = sc.read(ShapeProp.OPACITY, sc::opacityOf)
    val textScale = sc.read(ShapeProp.TEXT, sc::textOf).let { it.copy(value = it.value.coerceIn(MIN_TEXT_SCALE, MAX_TEXT_SCALE)) }
    val padding = sc.read(ShapeProp.PADDING, sc::paddingOf)
    val onlyInner = els != null && els.all { it == ShapeElement.INNER }
    val ov = els?.firstOrNull { it in look.shapes }?.let { look.shapes[it] }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = Space.lg, end = Space.lg, top = Space.lg, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(Space.lg)
    ) {
        if (unsupported) com.ashrdev.aznd.ui.common.SupportingText("This element has no shape settings. Its options are on the Details page.", maxLines = 6)
        if (!unsupported && (sc.has(ShapeProp.CORNER) || sc.has(ShapeProp.PADDING) || els == null)) {
            CollapsibleCard("Corners and spacing", "${if (corner.mixed) "mixed" else "${corner.value}"} dp · ${look.density.name.lowercase()}", key = "surf-corners") {
                if (sc.has(ShapeProp.CORNER)) {
                    SliderRow("Corner radius", corner.value, 0..if (onlyInner) 32 else 48, mixed = corner.mixed, onReset = reset(ShapeProp.CORNER),
                        info = "Padding grows with the radius on its own: +${cornerExtraPad(Dp(corner.value.toFloat())).value.roundToInt()} dp at ${corner.value} dp.") { v ->
                        if (els == null) ThemeLibrary.editLook { it.copy(cardCorner = v, shapes = it.shapes.edit(ShapeElement.entries) { o -> o.copy(corner = null) }) }
                        else sc.edit(ShapeProp.CORNER, { it.copy(cornerDp = v.coerceAtMost(32)) }) { o -> o.copy(corner = v) }
                    }
                    if (sc.hasInner) SwitchRow("Automatic corner", look.innerCard.cornerDp < 0) { on -> editInner { it.copy(cornerDp = if (on) InnerCardStyle.AUTO_CORNER else corner.value.coerceAtMost(32)) } }
                }
                if (sc.has(ShapeProp.PADDING)) SliderRow("Extra padding", padding.value, 0..24, mixed = padding.mixed, onReset = reset(ShapeProp.PADDING)) { v ->
                    sc.edit(ShapeProp.PADDING) { o -> o.copy(padding = v.takeIf { it > 0 }) }
                }
                if (els == null) {
                    ChoiceDropdown("Spacing", UiDensity.entries.toList(), look.density, { it.name.lowercase().replaceFirstChar(Char::uppercase) },
                        { d -> ThemeLibrary.editLook { it.copy(density = d) } }, info = "Scales every gap and padding in the app.")
                }
            }
        }
        if (!unsupported && sc.has(ShapeProp.BORDER)) {
            val lineOn = sc.has(ShapeProp.LINE)
            CollapsibleCard("Borders and line", if (border.mixed) "Mixed" else if (border.value <= 0f) "Off" else "${formatLocal("%.1f", border.value)} dp" + if (lineOn && line.value) " · line" else "", key = "surf-borders") {
                BorderSlider(if (els == null) "All elements" else names, border.value, if (lineOn) line.value else null, { on ->
                    if (els == null) ThemeLibrary.editLook { it.copy(cardBorderLine = on, topBarBorderLine = on, bottomBarBorderLine = on, fieldBorderLine = on, outlinedButtonBorderLine = on, filledButtonBorderLine = on) }
                    else sc.edit(ShapeProp.LINE) { o -> o.copy(borderLine = on) }
                }, mixed = border.mixed, onReset = reset(ShapeProp.BORDER)) { v ->
                    if (els == null) ThemeLibrary.editLook {
                        it.copy(cardBorder = v, topBarBorder = v, bottomBarBorder = v, fieldBorder = v, outlinedButtonBorder = v, filledButtonBorder = v,
                            shapes = it.shapes.edit(ShapeElement.entries) { o -> o.copy(border = null) })
                    }
                    else sc.edit(ShapeProp.BORDER, { it.copy(borderDp = v) }) { o -> o.copy(border = v) }
                }
                if (lineOn && line.value) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Line shape", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                        if (sc.overridden(ShapeProp.LINE)) ResetIcon("Line shape") { sc.reset(ShapeProp.LINE) }
                    }
                    TaperLineControls(ov?.taper ?: look.borderTaper, MaterialTheme.colorScheme.outline) { t ->
                        if (els == null) ThemeLibrary.editLook { it.copy(borderTaper = t) } else sc.edit(ShapeProp.LINE) { o -> o.copy(taper = t) }
                    }
                }
            }
        }
        if (!unsupported && (sc.has(ShapeProp.OPACITY) || sc.has(ShapeProp.TEXT))) {
            CollapsibleCard("Opacity and text", "${if (opacity.mixed) "mixed" else "${(opacity.value * 100).roundToInt()}%"} · text ${if (textScale.mixed) "mixed" else "${(textScale.value * 100).roundToInt()}%"}", key = "surf-opacity") {
                if (sc.has(ShapeProp.OPACITY)) FillOpacitySlider(sc)
                if (sc.has(ShapeProp.TEXT)) PercentSlider("Text size", textScale.value, MIN_TEXT_SCALE..MAX_TEXT_SCALE, mixed = textScale.mixed, onReset = reset(ShapeProp.TEXT)) { v ->
                    val s = ((v * 20f).roundToInt() / 20f).coerceIn(MIN_TEXT_SCALE, MAX_TEXT_SCALE)
                    if (els == null) ThemeLibrary.editLook { it.copy(textScale = s, shapes = it.shapes.edit(ShapeElement.entries) { o -> o.copy(textScale = null) }) }
                    else sc.edit(ShapeProp.TEXT) { o -> o.copy(textScale = s.takeIf { it != look.textScale }) }
                }
            }
        }
        if (sc.hasInner) InnerCardColourCard()
        if (els != null && !unsupported) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(if (sc.anyOverride) "$names differ from the theme" else "$names follow the theme", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                androidx.compose.material3.TextButton({ sc.resetAll() }) { Text("Reset") }
            }
        }
    }
}

/** The fill opacity of the picked elements (inner cards keep their own), with its reset icon; on the Shape page and the Look page. */
@Composable
internal fun FillOpacitySlider(sc: ScopeShape) {
    val o = sc.read(ShapeProp.OPACITY, sc::opacityOf)
    val onlyInner = sc.els != null && sc.els.all { it == ShapeElement.INNER }
    PercentSlider("Fill opacity", o.value, if (onlyInner) 0f..1f else 0.2f..1f, mixed = o.mixed, onReset = if (sc.overridden(ShapeProp.OPACITY)) ({ sc.reset(ShapeProp.OPACITY) }) else null) { v ->
        val snapped = (v * 20).roundToInt() / 20f
        sc.edit(ShapeProp.OPACITY, { it.copy(opacity = v) }) { s -> s.copy(opacity = snapped.takeIf { it < 1f }) }
    }
}
