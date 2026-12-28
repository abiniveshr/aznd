package com.ashrdev.aznd.ui.body.shape

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import com.ashrdev.aznd.ui.body3d.AbAnatomy
import com.ashrdev.aznd.ui.body3d.BodyParts
import com.ashrdev.aznd.ui.body3d.BodyRig
import com.ashrdev.aznd.ui.body3d.BodyStyles
import com.ashrdev.aznd.ui.body3d.BodyView
import com.ashrdev.aznd.ui.body3d.PartStyle
import com.ashrdev.aznd.ui.body3d.rememberBodyCamera
import com.ashrdev.aznd.ui.body3d.rememberBodyColors
import com.ashrdev.aznd.ui.common.MenuChoice
import com.ashrdev.aznd.ui.common.readableWidth
import com.ashrdev.aznd.ui.common.sliders.DIAL_LEAST
import com.ashrdev.aznd.ui.theme.Space
import kotlin.math.roundToInt

/** The muscles, part by part: the model, turned to [area], and under or beside it what can be set. [onArea] also gets the muscle that was tapped, if one was. */
@Composable
internal fun MusclePage(area: BodyArea, muscle: String?, controls: BodyControls, bottom: Dp, onArea: (BodyArea, String?) -> Unit) {
    val store = BodyShapeStore
    val camera = rememberBodyCamera()
    LaunchedEffect(area) { camera.animateTo(area.yaw, 0f, area.zoom, area.focus) }
    val colors = rememberBodyColors()
    val style = remember(area, colors) {
        if (area == BodyArea.WHOLE) BodyStyles.groups(colors, showBones = true)
        else BodyStyles.neutral(colors, showBones = true).copy(
            byPart = area.stems.flatMap { BodyParts.partsOf(it) }.associateWith { part -> PartStyle(BodyParts.colorOf(part, colors)) }
        )
    }
    ModelAndValues(
        bottom,
        model = { m ->
            Box(m) {
                BodyView(style = style, shape = store.shape, camera = camera, modifier = Modifier.fillMaxSize(), frontOnly = true, onPick = { part ->
                    if (part != null) BodyArea.ofPart(part.name)?.let { onArea(it, BodyRig.stem(part.name)) }
                })
                ViewMenu(camera, layers = false, Modifier.align(Alignment.TopEnd))
            }
        },
        values = { m -> Values(area, muscle, controls, bottom, onArea, m) }
    )
}

@Composable
private fun Values(area: BodyArea, muscle: String?, controls: BodyControls, bottom: Dp, onArea: (BodyArea, String?) -> Unit, modifier: Modifier) {
    var kindName by rememberSaveable { mutableStateOf(ControlKind.SIZE.name) }
    val kind = area.kinds.firstOrNull { it.name == kindName } ?: ControlKind.SIZE
    var sideName by rememberSaveable { mutableStateOf(BodySide.BOTH.name) }
    val sided = area.sided(kind)
    val side = if (sided) BodySide.valueOf(sideName) else BodySide.BOTH
    val whole = kind == ControlKind.INSERTIONS && area == BodyArea.WHOLE
    val axes = if (whole) emptyList() else controls.axes(area, kind, side)

    Column(modifier) {
        ChoiceLine(axes.size >= DIAL_LEAST, sided, side, { sideName = it.name }) {
            MenuChoice(BodyArea.entries, area, { it.label }, { onArea(it, null) }, title = "Part of the body", marked = { controls.changed(it) })
            MenuChoice(area.kinds, kind, { it.label }, { kindName = it.name }, title = "What to set")
        }
        when (kind) {
            ControlKind.SIZE -> AxisPanel(axes, bottom, muscle?.let { "growth-$it" })
            ControlKind.LINES -> AxisPanel(axes, bottom) { LineCount(controls) }
            ControlKind.GAP -> AxisPanel(axes, bottom) { GapShape(side) }
            ControlKind.MUSCLES -> rememberBodyColors().let { colors ->
                AxisPanel(axes, bottom, tint = { name -> BodyArea.around.firstOrNull { it.short == name }?.let { BodyParts.colorOf(BodyParts.partsOf(it.growth.first()).first(), colors) } ?: Color.Unspecified })
            }
            ControlKind.FULLNESS -> AxisPanel(axes, bottom)
            ControlKind.INSERTIONS ->
                if (whole) Column(Modifier.readableWidth().padding(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                    BellyLength(area)
                    Text(
                        "This sets how far down every muscle belly reaches at once. Pick a part of the body to set its muscles by themselves.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else AxisPanel(axes, bottom) { BellyLength(area) }
        }
    }
}

/** The simple way to set insertions: one length for all bellies of the area. */
@Composable
private fun BellyLength(area: BodyArea) {
    val store = BodyShapeStore
    MenuChoice(
        InsertionPreset.entries, InsertionPreset.of(area, store.custom), { it.label },
        { store.edit(it.applied(area, store.custom)); store.commit() }, title = "Length of the muscle bellies", empty = "Custom"
    )
}

/** The type of the gap between the two sides of the chest. */
@Composable
private fun GapShape(side: BodySide) {
    val store = BodyShapeStore
    MenuChoice(
        GapType.entries, GapType.of(store.custom, side), { it.label },
        { store.edit(it.applied(store.custom, side)); store.commit() }, title = "Type of gap", empty = "Custom"
    )
}

@Composable
private fun LineCount(controls: BodyControls) {
    MenuChoice(
        (0..AbAnatomy.MOST_LINES).toList(), BodyShapeStore.custom.abs?.count ?: AbChoice().count, { if (it == 1) "1 line" else "$it lines" }, controls::lineCount,
        title = "Lines on each side",
        note = { n -> AbAnatomy.usual[n]?.let { "About ${(it * 100f).roundToInt()} of 100 muscles" } ?: "Not seen in the 82 muscles studied" }
    )
}
