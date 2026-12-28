package com.ashrdev.aznd.ui.body.shape

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DonutLarge
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.ui.body3d.BodyCamera
import com.ashrdev.aznd.ui.common.MenuChoice
import com.ashrdev.aznd.ui.common.readableWidth
import com.ashrdev.aznd.ui.common.sliders.AxisDial
import com.ashrdev.aznd.ui.common.sliders.AxisSlider
import com.ashrdev.aznd.ui.common.sliders.DIAL_LEAST
import com.ashrdev.aznd.ui.common.sliders.SliderAxis
import com.ashrdev.aznd.ui.theme.Space
import kotlinx.coroutines.launch

/** The value row under the dial. */
private val ValueRoom = 68.dp

/** The choices, one slider and a switch. */
private val FewRoom = 216.dp

/** The model over its values, or beside them in a wide window. With [few] values the model takes what they leave. */
@Composable
internal fun ModelAndValues(bottom: Dp, few: Boolean = false, model: @Composable (Modifier) -> Unit, values: @Composable (Modifier) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth > maxHeight) {
            Row(Modifier.fillMaxSize()) {
                model(Modifier.weight(0.5f).fillMaxHeight().padding(bottom = bottom))
                values(Modifier.weight(0.5f).fillMaxHeight())
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                model(Modifier.fillMaxWidth().weight(0.42f))
                values(if (few) Modifier.fillMaxWidth().height(bottom + FewRoom) else Modifier.fillMaxWidth().weight(0.58f))
            }
        }
    }
}

/** The one line of choices over the values: [choices], then the side, then dial or list. */
@Composable
internal fun ChoiceLine(round: Boolean, sided: Boolean, side: BodySide, onSide: (BodySide) -> Unit, choices: @Composable () -> Unit) {
    val store = BodyShapeStore
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = Space.md, end = Space.xs),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)
    ) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            choices()
            if (sided) MenuChoice(BodySide.entries, side, { it.label }, onSide, title = "Side the values are for")
        }
        if (round) {
            IconButton(onClick = { store.chooseDial(!store.dial) }) {
                Icon(if (store.dial) Icons.AutoMirrored.Filled.List else Icons.Default.DonutLarge, contentDescription = if (store.dial) "Show as a list" else "Show as a dial")
            }
        } else Spacer(Modifier)
    }
}

/**
 * The values of one page, as a dial that fills the room or as a list. [chosen] is the id of the value to bring to the front, and [corner] stands in the upper left
 * corner, which the round dial leaves free. [below] follows the last value of a list.
 */
@Composable
internal fun AxisPanel(axes: List<SliderAxis>, bottom: Dp, chosen: String? = null, tint: (String) -> Color = { Color.Unspecified }, corner: (@Composable () -> Unit)? = null, below: (@Composable () -> Unit)? = null) {
    Column(Modifier.fillMaxSize()) {
        Changes(axes)
        AxisValues(axes, bottom, chosen, tint, corner, below)
    }
}

@Composable
private fun AxisValues(axes: List<SliderAxis>, bottom: Dp, chosen: String?, tint: (String) -> Color, corner: (@Composable () -> Unit)?, below: (@Composable () -> Unit)?) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val free = maxHeight - bottom - ValueRoom
        if (axes.size >= DIAL_LEAST && BodyShapeStore.dial) {
            val dial: @Composable (Dp) -> Unit = { h ->
                Box(Modifier.padding(horizontal = Space.sm)) {
                    AxisDial(axes, height = h, chosen = chosen, tint = tint)
                    if (corner != null) Box(Modifier.align(Alignment.TopStart).padding(start = Space.xs)) { corner() }
                }
            }
            if (free >= LeastDial) dial(free.coerceAtMost(520.dp))
            else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = bottom)) { dial(LeastDial) }
        } else {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).readableWidth().padding(start = Space.lg, end = Space.lg, top = Space.sm, bottom = bottom + Space.lg),
                verticalArrangement = Arrangement.spacedBy(Space.lg)
            ) {
                corner?.invoke()
                // the one that was tapped comes first
                axes.sortedBy { if (it.id == chosen) 0 else 1 }.forEach { AxisSlider(it) }
                below?.invoke()
            }
        }
    }
}

/** How many of [axes] were changed, with a way back for all of them at once, and for those that went past what is natural. */
@Composable
private fun Changes(axes: List<SliderAxis>) {
    val changed = axes.filter { it.changed }
    if (changed.isEmpty()) return
    val beyond = axes.filter { it.beyond }
    Row(Modifier.fillMaxWidth().padding(horizontal = Space.md), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End) {
        if (beyond.isNotEmpty()) {
            TextButton(onClick = { beyond.forEach { it.onNatural() } }) { Text("Back to natural", color = MaterialTheme.colorScheme.tertiary) }
        }
        Spacer(Modifier.weight(1f))
        TextButton(onClick = { changed.forEach { it.onReset() } }) { Text(if (changed.size == 1) "Reset 1 change" else "Reset ${changed.size} changes") }
    }
}

private val LeastDial = 190.dp

/** Asks before other values are changed so that one can go past its limit; without a [demand] it says that this is being worked out. */
@Composable
internal fun DemandDialog(demand: Demand?, onForce: () -> Unit, onDismiss: () -> Unit) {
    val others = demand?.others.orEmpty()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (demand == null) "Looking for what holds it" else "${demand.title}?") },
        text = {
            if (demand == null) LinearProgressIndicator(Modifier.fillMaxWidth())
            else if (others.isEmpty()) Text("Nothing you set holds it. This is as far as it goes.")
            else Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Text("Other values hold it. They would change with it:")
                others.forEach { o ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(o.name, Modifier.weight(1f))
                        Text("${o.from} → ${o.to}")
                    }
                }
            }
        },
        confirmButton = { if (demand != null) TextButton(onClick = if (others.isEmpty()) onDismiss else onForce) { Text(if (others.isEmpty()) "Close" else "Change them") } },
        dismissButton = { if (others.isNotEmpty()) TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/** The button on the model for how it is looked at, and with [layers] for what is shown of it. */
@Composable
internal fun ViewMenu(camera: BodyCamera, layers: Boolean, modifier: Modifier = Modifier, fat: Boolean = false) {
    val store = BodyShapeStore
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        IconButton(onClick = { open = true }) { Icon(Icons.Default.Visibility, contentDescription = "View") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            fun turn(yaw: Float) { open = false; scope.launch { camera.animateTo(yaw, 0f) } }
            DropdownMenuItem(text = { Text("Front") }, onClick = { turn(0f) })
            DropdownMenuItem(text = { Text("Side") }, onClick = { turn(90f) })
            DropdownMenuItem(text = { Text("Back") }, onClick = { turn(180f) })
            DropdownMenuItem(text = { Text("Whole body") }, onClick = { open = false; scope.launch { camera.animateTo(camera.yaw, 0f, 1f, 0.5f) } })
            if (layers) {
                HorizontalDivider()
                Layer("Muscles", store.showMuscles) { store.chooseMuscles(it) }
                Layer("Bones", store.showBones) { store.chooseBones(it) }
                Layer("Fat", store.showFat) { store.chooseFat(it) }
            }
            if (fat) {
                HorizontalDivider()
                Layer("See-through", store.clearFat) { store.chooseClearFat(it) }
            }
        }
    }
}

@Composable
private fun Layer(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    DropdownMenuItem(
        text = { Text(label) }, onClick = { onChange(!on) },
        trailingIcon = { if (on) Icon(Icons.Default.Check, contentDescription = "Shown") }
    )
}
