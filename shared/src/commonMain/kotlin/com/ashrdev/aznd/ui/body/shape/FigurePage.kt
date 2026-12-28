package com.ashrdev.aznd.ui.body.shape

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import com.ashrdev.aznd.platform.nowMillis
import com.ashrdev.aznd.ui.body3d.BodyFatLayer
import com.ashrdev.aznd.ui.body3d.BodyRenderMode
import com.ashrdev.aznd.ui.body3d.BodyRig
import com.ashrdev.aznd.ui.body3d.BodyStyles
import com.ashrdev.aznd.ui.body3d.BodyView
import com.ashrdev.aznd.ui.body3d.PartStyle
import com.ashrdev.aznd.ui.body3d.rememberBodyCamera
import com.ashrdev.aznd.ui.body3d.rememberBodyColors
import com.ashrdev.aznd.ui.common.MenuChoice
import com.ashrdev.aznd.ui.common.sliders.DIAL_LEAST
import com.ashrdev.aznd.ui.theme.Space

/** How long a press on Compare has to last to end when it is let go; a shorter one switches it on until the next. */
private const val COMPARE_HOLD_MS = 300L

/** Metres the view has room for, so that a change of height shows. */
private const val TALL = 1.95f

/** The whole figure: the model with its layers and views, and under or beside it the height and the bones. */
@Composable
internal fun FigurePage(frame: FrameArea, onFrame: (FrameArea) -> Unit, controls: BodyControls, bottom: Dp, onMuscle: (BodyArea, String) -> Unit) {
    var sideName by rememberSaveable { mutableStateOf(BodySide.BOTH.name) }
    val side = if (frame.sided) BodySide.valueOf(sideName) else BodySide.BOTH
    ModelAndValues(
        bottom, few = frame == FrameArea.WHOLE,
        model = { m -> Model(frame, onFrame, onMuscle, m) },
        values = { m ->
            val axes = controls.axes(frame, side)
            Column(m) {
                ChoiceLine(axes.size >= DIAL_LEAST, frame.sided, side, { sideName = it.name }) {
                    MenuChoice(FrameArea.entries, frame, { it.label }, onFrame, title = "Bones to set", marked = { controls.changed(it) })
                }
                AxisPanel(axes, bottom, below = if (frame == FrameArea.WHOLE) ({ KeepProportions() }) else null)
            }
        }
    )
}

@Composable
private fun KeepProportions() {
    val store = BodyShapeStore
    val on = store.custom.keepProportions
    Row(
        Modifier.fillMaxWidth().toggleable(value = on, role = Role.Switch) { store.edit(store.custom.copy(keepProportions = it)); store.commit() },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)
    ) {
        Column(Modifier.weight(1f)) {
            Text("Keep proportions", style = MaterialTheme.typography.bodyLarge)
            Text("Off, height is mostly legs and spine", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = on, onCheckedChange = null)
    }
}

/** The model with its layers, views and the comparison on it. While a part of the skeleton is chosen, its bones stand out and the muscles are faint. */
@Composable
private fun Model(frame: FrameArea, onFrame: (FrameArea) -> Unit, onMuscle: (BodyArea, String) -> Unit, modifier: Modifier) {
    val store = BodyShapeStore
    val camera = rememberBodyCamera()
    LaunchedEffect(camera) { camera.room = TALL }
    val colors = rememberBodyColors()
    LaunchedEffect(frame) { camera.animateTo(frame.yaw, 0f, frame.zoom, frame.focus) }
    val muscles = store.showMuscles
    val bones = store.showBones || frame != FrameArea.WHOLE
    val style = remember(frame, muscles, bones, colors) {
        val hidden = PartStyle(colors.neutralMuscle, visible = false)
        val marked = frame.bones.associateWith { PartStyle(colors.accent) }
        when {
            !muscles -> BodyStyles.neutral(colors, showBones = bones).copy(muscleBase = hidden, byPart = marked)
            frame == FrameArea.WHOLE -> BodyStyles.groups(colors, showBones = bones)
            else -> BodyStyles.neutral(colors, BodyRenderMode.XRAY, showBones = true).copy(byPart = marked)
        }
    }
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    var kept by remember { mutableStateOf(false) }
    var since by remember { mutableStateOf(0L) }
    LaunchedEffect(pressed) { if (pressed) since = nowMillis() }
    val comparing = pressed || kept

    Box(modifier) {
        BodyView(
            style = style, shape = if (comparing && !store.custom.isEmpty) store.measuredShape else store.shape, camera = camera, modifier = Modifier.fillMaxSize(), frontOnly = true,
            fat = if (store.showFat && frame == FrameArea.WHOLE) BodyFatLayer((if (comparing) store.measuredFat else store.cover.fat), clear = muscles || bones) else null,
            onPick = { part ->
                if (part != null) {
                    if (part.isBone) FrameArea.ofPart(part.name)?.let(onFrame)
                    else if (frame == FrameArea.WHOLE) BodyArea.ofPart(part.name)?.let { onMuscle(it, BodyRig.stem(part.name)) }
                }
            }
        )
        ViewMenu(camera, layers = true, Modifier.align(Alignment.TopEnd))
        if (!store.custom.isEmpty) {
            FilterChip(
                selected = comparing, interactionSource = source,
                onClick = { if (nowMillis() - since < COMPARE_HOLD_MS) kept = !kept else kept = false },
                label = { Text(if (comparing) "As measured" else "Compare") },
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = Space.md, bottom = Space.xs)
            )
        }
    }
}
