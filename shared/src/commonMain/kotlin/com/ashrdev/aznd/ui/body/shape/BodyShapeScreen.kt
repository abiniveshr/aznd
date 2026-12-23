package com.ashrdev.aznd.ui.body.shape

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DonutLarge
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.domain.body.MeasurementSite
import com.ashrdev.aznd.platform.nowMillis
import com.ashrdev.aznd.ui.body3d.AbAnatomy
import com.ashrdev.aznd.ui.body3d.BodyCamera
import com.ashrdev.aznd.ui.body3d.BodyParts
import com.ashrdev.aznd.ui.body3d.BodyShape
import com.ashrdev.aznd.ui.body3d.BodyStyle
import com.ashrdev.aznd.ui.body3d.BodyStyles
import com.ashrdev.aznd.ui.body3d.BodyView
import com.ashrdev.aznd.ui.body3d.PartStyle
import com.ashrdev.aznd.ui.body3d.rememberBodyCamera
import com.ashrdev.aznd.ui.body3d.rememberBodyColors
import com.ashrdev.aznd.ui.common.BarPage
import com.ashrdev.aznd.ui.common.InfoButton
import com.ashrdev.aznd.ui.common.ScreenScaffold
import com.ashrdev.aznd.ui.common.pagerInput
import com.ashrdev.aznd.ui.common.readableWidth
import com.ashrdev.aznd.ui.common.rememberSubPageBar
import com.ashrdev.aznd.ui.common.sliders.AxisDial
import com.ashrdev.aznd.ui.common.sliders.AxisSlider
import com.ashrdev.aznd.ui.common.sliders.DIAL_LEAST
import com.ashrdev.aznd.ui.components.AlertDialog
import com.ashrdev.aznd.ui.components.Card
import com.ashrdev.aznd.ui.settings.ThemeNameDialog
import com.ashrdev.aznd.ui.theme.Space
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private val Pages = listOf(
    BarPage("Muscle", Icons.Default.FitnessCenter),
    BarPage("Body", Icons.Default.AccessibilityNew),
    BarPage("Fat", Icons.Default.WaterDrop)
)
private const val PAGE_MUSCLE = 0
private const val PAGE_BODY = 1

private enum class ShapeDialog { SAVE, RESET }

/**
 * Settings, Me, Body: the figure of the user. Muscle sets sizes, growth, insertions and bones part by part, Body shows the whole figure with its layers and the
 * saved shapes, Fat is for the fat layer. [onLog] writes a tape value set here into the measurements.
 */
@Composable
fun BodyShapeScreen(
    onBack: () -> Unit,
    onHome: () -> Unit,
    onOpenSettings: () -> Unit,
    onLog: (MeasurementSite, Double, Long) -> Unit
) {
    val store = BodyShapeStore
    val pager = rememberPagerState(initialPage = PAGE_BODY) { Pages.size }
    val subPages = rememberSubPageBar(pager, Pages)
    var areaName by rememberSaveable { mutableStateOf(BodyArea.WHOLE.name) }
    val area = BodyArea.entries.firstOrNull { it.name == areaName } ?: BodyArea.WHOLE
    val controls = remember { BodyControls(::nowMillis) }
    var menu by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<ShapeDialog?>(null) }
    val scope = rememberCoroutineScope()

    DisposableEffect(Unit) { onDispose { store.commit() } }

    when (dialog) {
        ShapeDialog.SAVE -> ThemeNameDialog(
            title = "Save this shape", initial = "", label = "Shape name", onDismiss = { dialog = null },
            onConfirm = { store.save(it); dialog = null }
        )
        ShapeDialog.RESET -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Reset the whole body?") },
            text = { Text("The body follows your measurements again. Saved shapes stay.") },
            confirmButton = { TextButton(onClick = { store.edit(BodyCustom()); store.commit(); dialog = null }) { Text("Reset") } },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text("Cancel") } }
        )
        null -> {}
    }

    ScreenScaffold(
        title = "Body",
        onBack = onBack,
        onHome = onHome,
        onOpenSettings = onOpenSettings,
        settingsEnabled = false,
        subPages = subPages,
        topBarActions = {
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, contentDescription = "More") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Save shape…") }, onClick = { menu = false; dialog = ShapeDialog.SAVE })
                    if (pager.currentPage == PAGE_MUSCLE) {
                        DropdownMenuItem(
                            text = { Text("Reset ${area.label.lowercase()}") },
                            enabled = controls.changed(area),
                            onClick = { menu = false; controls.reset(area) }
                        )
                    }
                    DropdownMenuItem(text = { Text("Reset everything…") }, enabled = !store.custom.isEmpty, onClick = { menu = false; dialog = ShapeDialog.RESET })
                }
            }
        }
    ) { padding ->
        val bottom = padding.calculateBottomPadding()
        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize().pagerInput(pager)) { page ->
            when (page) {
                PAGE_MUSCLE -> MusclePage(area, { areaName = it.name }, controls, onLog, bottom)
                PAGE_BODY -> FigurePage(bottom, onSave = { dialog = ShapeDialog.SAVE }) { picked ->
                    areaName = picked.name
                    scope.launch { pager.animateScrollToPage(PAGE_MUSCLE) }
                }
                else -> FatPage(bottom)
            }
        }
    }
}

/** The muscles of [area] in their colours, the others in the neutral one; the whole body has all of them in colour. */
@Composable
private fun rememberAreaStyle(area: BodyArea, muscles: Boolean, bones: Boolean): BodyStyle {
    val colors = rememberBodyColors()
    return remember(area, muscles, bones, colors) {
        val hidden = PartStyle(colors.neutralMuscle, visible = false)
        when {
            !muscles -> BodyStyles.neutral(colors, showBones = bones).copy(muscleBase = hidden)
            area == BodyArea.WHOLE -> BodyStyles.groups(colors, showBones = bones)
            else -> BodyStyles.neutral(colors, showBones = bones).copy(byPart = area.stems.flatMap { BodyParts.partsOf(it) }.associateWith { part -> PartStyle(BodyParts.colorOf(part, colors)) })
        }
    }
}

@Composable
private fun MusclePage(area: BodyArea, onArea: (BodyArea) -> Unit, controls: BodyControls, onLog: (MeasurementSite, Double, Long) -> Unit, bottom: Dp) {
    val store = BodyShapeStore
    val camera = rememberBodyCamera()
    LaunchedEffect(area) { camera.animateTo(area.yaw, 0f, area.zoom, area.focus) }
    val style = rememberAreaStyle(area, store.showMuscles, true)

    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth > maxHeight) {
            Row(Modifier.fillMaxSize()) {
                ModelPane(style, store.shape, camera, Modifier.weight(0.45f).fillMaxHeight().padding(bottom = bottom), onArea)
                ControlPane(area, onArea, controls, onLog, bottom, Modifier.weight(0.55f).fillMaxHeight())
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                ModelPane(style, store.shape, camera, Modifier.fillMaxWidth().weight(0.37f), onArea)
                ControlPane(area, onArea, controls, onLog, bottom, Modifier.fillMaxWidth().weight(0.63f))
            }
        }
    }
}

@Composable
private fun ModelPane(style: BodyStyle, shape: BodyShape, camera: BodyCamera, modifier: Modifier, onArea: (BodyArea) -> Unit) {
    BodyView(
        style = style, shape = shape, camera = camera, modifier = modifier,
        onPick = { part -> if (part != null) BodyArea.ofPart(part.name)?.let(onArea) }
    )
}

@Composable
private fun <T> ChipRow(options: List<T>, selected: T, label: (T) -> String, marked: (T) -> Boolean = { false }, onSelect: (T) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Space.lg),
        horizontalArrangement = Arrangement.spacedBy(Space.sm)
    ) {
        for (o in options) {
            FilterChip(
                selected = o == selected,
                onClick = { onSelect(o) },
                label = { Text(label(o)) },
                trailingIcon = if (marked(o)) {
                    { Box(Modifier.padding(end = 2.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary).padding(3.dp)) }
                } else null
            )
        }
    }
}

@Composable
private fun ControlPane(
    area: BodyArea, onArea: (BodyArea) -> Unit, controls: BodyControls, onLog: (MeasurementSite, Double, Long) -> Unit, bottom: Dp, modifier: Modifier
) {
    val store = BodyShapeStore
    var kindName by rememberSaveable { mutableStateOf(ControlKind.SIZE.name) }
    val kind = area.kinds.firstOrNull { it.name == kindName } ?: ControlKind.SIZE
    var sideName by rememberSaveable { mutableStateOf(BodySide.BOTH.name) }
    val sided = area.sided(kind)
    val side = if (sided) BodySide.valueOf(sideName) else BodySide.BOTH
    var advanced by rememberSaveable { mutableStateOf(false) }
    val axes = controls.axes(area, kind, side)

    Column(modifier) {
        ChipRow(BodyArea.entries, area, { it.label }, { controls.changed(it) }, onArea)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { ChipRow(area.kinds, kind, { it.label }) { kindName = it.name } }
            if (sided) SideChoice(side) { sideName = it.name }
            if (axes.size >= DIAL_LEAST) {
                IconButton(onClick = { store.chooseDial(!store.dial) }) {
                    Icon(if (store.dial) Icons.AutoMirrored.Filled.List else Icons.Default.DonutLarge, contentDescription = if (store.dial) "Show as a list" else "Show as a dial")
                }
            }
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // the dial takes the room between the chips and the bottom bar, with its value under it
            val taken = if (kind == ControlKind.LINES) DialValueRoom + LineCountRoom else DialValueRoom
            val dialHeight = (maxHeight - bottom - taken).coerceIn(210.dp, 380.dp)
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).readableWidth().padding(start = Space.lg, end = Space.lg, bottom = bottom + Space.lg),
                verticalArrangement = Arrangement.spacedBy(Space.lg)
            ) {
                if (kind == ControlKind.INSERTIONS) InsertionPresets(area, advanced) { advanced = it }
                if (kind == ControlKind.LINES) LineCount(controls)
                if (kind != ControlKind.INSERTIONS || (advanced && area != BodyArea.WHOLE)) {
                    if (store.dial && axes.size >= DIAL_LEAST) AxisDial(axes, height = dialHeight) else axes.forEach { AxisSlider(it) }
                }
                if (kind == ControlKind.SIZE) SizeNotes(area, side, onLog)
            }
        }
    }
}

private val DialValueRoom = 84.dp
private val LineCountRoom = 80.dp

/** Which side the values are for; a button of its own, since it is seldom changed. */
@Composable
private fun SideChoice(side: BodySide, onSide: (BodySide) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(Modifier.padding(start = Space.sm)) {
        FilterChip(selected = side != BodySide.BOTH, onClick = { open = true }, label = { Text(side.label) }, trailingIcon = { Icon(Icons.Default.ArrowDropDown, contentDescription = "Side the values are for") })
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            BodySide.entries.forEach { s -> DropdownMenuItem(text = { Text(s.label) }, onClick = { open = false; onSide(s) }) }
        }
    }
}

@Composable
private fun InsertionPresets(area: BodyArea, advanced: Boolean, onAdvanced: (Boolean) -> Unit) {
    val store = BodyShapeStore
    val now = InsertionPreset.of(area, store.custom)
    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(now?.label ?: "Custom", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            InfoButton("How far down a muscle's belly runs before it turns into tendon is given by birth and does not change with training. Short bellies leave a gap at the joint and look more peaked, long ones fill the limb.", title = "Insertions")
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            InsertionPreset.entries.forEach { p ->
                FilterChip(selected = p == now, onClick = { store.edit(p.applied(area, store.custom)); store.commit() }, label = { Text(p.label) })
            }
        }
        if (area == BodyArea.WHOLE) {
            Text("This moves every muscle at once. Pick a part of the body to set its muscles one by one.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Set muscles one by one", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Switch(checked = advanced, onCheckedChange = onAdvanced)
            }
        }
    }
}

@Composable
private fun LineCount(controls: BodyControls) {
    val count = BodyShapeStore.custom.abs?.count ?: AbChoice().count
    val share = AbAnatomy.usual[count]
    Column {
        Text(
            if (share != null) "Lines on each side: about ${(share * 100f).roundToInt()} of 100 muscles have $count" else "Lines on each side: $count was not seen in the 82 muscles studied",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            (0..AbAnatomy.MOST_LINES).forEach { n -> FilterChip(selected = n == count, onClick = { controls.lineCount(n) }, label = { Text("$n") }) }
        }
    }
}

/** What the sizes mean, and the button that turns the ones set by hand into measurements. */
@Composable
private fun SizeNotes(area: BodyArea, side: BodySide, onLog: (MeasurementSite, Double, Long) -> Unit) {
    val store = BodyShapeStore
    val own = area.sites.flatMap { sitesOf(it, side) }.filter { store.isSet(it) }
    if (own.isNotEmpty()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
            Text(
                "Set by hand. A newer measurement takes over again.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f)
            )
            TextButton(onClick = {
                val at = nowMillis()
                own.forEach { onLog(it, store.cm(it), at) }
                store.edit(store.custom.copy(sizes = store.custom.sizes - own.toSet()))
                store.commit()
            }) { Text(if (own.size == 1) "Log it as today's" else "Log them as today's") }
        }
    }
    Text(
        buildString {
            if (area.sites.isNotEmpty()) append("Coloured band: where about 95 of 100 adults lie (US Army survey, 2012). ")
            if (area.growth.isNotEmpty()) append("Muscle size is on top of the tape: 100 % is a very well trained muscle, −100 % a wasted one.")
        }.trim(),
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun FigurePage(bottom: Dp, onSave: () -> Unit, onArea: (BodyArea) -> Unit) {
    val store = BodyShapeStore
    val camera = rememberBodyCamera()
    val scope = rememberCoroutineScope()
    var comparing by remember { mutableStateOf(false) }
    val style = rememberAreaStyle(BodyArea.WHOLE, store.showMuscles, store.showBones)
    var toDelete by remember { mutableStateOf<SavedShape?>(null) }

    toDelete?.let { s ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Delete ${s.name}?") },
            text = { Text("This can't be undone.") },
            confirmButton = { TextButton(onClick = { store.delete(s); toDelete = null }) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Cancel") } }
        )
    }

    val model: @Composable (Modifier) -> Unit = { m ->
        Box(m) {
            ModelPane(style, if (comparing) store.measuredShape else store.shape, camera, Modifier.fillMaxSize(), onArea)
            if (!store.custom.isEmpty) {
                Text(
                    if (comparing) "As measured" else "Hold to compare",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.align(Alignment.BottomEnd).pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown().consume()
                            comparing = true
                            waitForUpOrCancellation()
                            comparing = false
                        }
                    }.padding(Space.lg)
                )
            }
        }
    }
    val options: @Composable (Modifier) -> Unit = { m ->
        Column(m, verticalArrangement = Arrangement.spacedBy(Space.md)) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Space.lg), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                LayerChip("Muscles", store.showMuscles) { store.chooseMuscles(it) }
                LayerChip("Bones", store.showBones) { store.chooseBones(it) }
                listOf("Front" to 0f, "Side" to 90f, "Back" to 180f).forEach { (name, yaw) ->
                    FilterChip(selected = false, onClick = { scope.launch { camera.animateTo(yaw, 0f, 1f, 0.5f) } }, label = { Text(name) })
                }
            }
            Card(Modifier.fillMaxWidth().padding(horizontal = Space.lg)) {
                Column(Modifier.padding(horizontal = Space.lg, vertical = Space.sm)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Saved shapes", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        TextButton(onClick = onSave) { Text("Save this one") }
                    }
                    if (store.saved.isEmpty()) {
                        Text("None yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = Space.sm))
                    }
                    store.saved.forEach { s ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(s.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            TextButton(onClick = { store.load(s, nowMillis()) }) { Text("Use") }
                            TextButton(onClick = { toDelete = s }) { Text("Delete") }
                        }
                    }
                }
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth > maxHeight) {
            Row(Modifier.fillMaxSize()) {
                model(Modifier.weight(0.55f).fillMaxHeight().padding(bottom = bottom))
                options(Modifier.weight(0.45f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(top = Space.lg, bottom = bottom + Space.lg))
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                model(Modifier.fillMaxWidth().weight(1f))
                options(Modifier.fillMaxWidth().padding(top = Space.sm, bottom = bottom + Space.md))
            }
        }
    }
}

@Composable
private fun LayerChip(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    FilterChip(
        selected = on, onClick = { onChange(!on) }, label = { Text(label) },
        leadingIcon = if (on) { { Icon(Icons.Default.Check, contentDescription = null) } } else null
    )
}

@Composable
private fun FatPage(bottom: Dp) {
    Box(Modifier.fillMaxSize().padding(start = Space.xl, end = Space.xl, bottom = bottom), contentAlignment = Alignment.Center) {
        Text(
            "The fat layer isn't built yet. Its sliders will be here.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center
        )
    }
}
