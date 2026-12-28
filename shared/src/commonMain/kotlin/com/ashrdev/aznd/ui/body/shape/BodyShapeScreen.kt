package com.ashrdev.aznd.ui.body.shape

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.ashrdev.aznd.domain.body.MeasurementSite
import com.ashrdev.aznd.platform.nowMillis
import com.ashrdev.aznd.ui.common.BarPage
import com.ashrdev.aznd.ui.common.ScreenScaffold
import com.ashrdev.aznd.ui.common.pagerInput
import com.ashrdev.aznd.ui.common.rememberSubPageBar
import com.ashrdev.aznd.ui.components.AlertDialog
import com.ashrdev.aznd.ui.body3d.FaceShape
import com.ashrdev.aznd.ui.body3d.gpu.BodyFigures
import com.ashrdev.aznd.ui.settings.PerformanceStore
import com.ashrdev.aznd.ui.settings.ThemeNameDialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val Pages = listOf(
    BarPage("Muscle", Icons.Default.FitnessCenter),
    BarPage("Body", Icons.Default.AccessibilityNew),
    BarPage("Fat", Icons.Default.WaterDrop),
    BarPage("Face", Icons.Default.Face),
    BarPage("Skin", Icons.Default.Palette)
)
private const val PAGE_MUSCLE = 0
private const val PAGE_BODY = 1
private const val PAGE_FAT = 2
private const val PAGE_FACE = 3

private const val EXPLANATION = "The dashed line is the average and the coloured band is where most people lie: for sizes about 95 of 100 adults (US Army survey, 2012). " +
    "A pull stops at the end of the band. Let go and pull again to go further.\n\n" +
    "Sizes follow your measurements. One set here counts until you log a newer one.\n\n" +
    "A muscle at 0 % is untrained, +100 % is very well trained, −100 % wasted. One you set keeps its size; the others make up the rest of the tape and show what they have. " +
    "A tape nobody measured or set follows its muscles.\n\n" +
    "A red mark is where other values stop this one. Pull past it twice to make them give way.\n\n" +
    "Two fingers move and zoom the model.\n\n" +
    "Insertions, how far a belly reaches before it turns into tendon, are given by birth and do not change with training.\n\n" +
    "Joints follow big muscles by themselves until you set them.\n\n" +
    "Body fat is estimated from height and waist and is off by 3 to 4 points for one person in three. The formula comes from the DXA scans of 12 600 US adults. " +
    "A logged body fat takes its place. The thickness of the fat is a model too: it follows ultrasound studies and the same scans, and people differ a lot."

/**
 * Settings, Me, Body: the figure of the user. Muscle sets sizes, growth and insertions part by part, Body the height, the bones and the layers, Fat how much fat there is and where, Face the head, and Skin what covers it. [onLog] writes a tape value set here into the measurements.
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
    var frameName by rememberSaveable { mutableStateOf(FrameArea.WHOLE.name) }
    val area = BodyArea.valueOf(areaName)
    val frame = FrameArea.valueOf(frameName)
    /** The muscle last tapped on the model: its slider comes to the front. */
    var muscle by rememberSaveable { mutableStateOf<String?>(null) }
    val balance = remember { BodyBalance() }
    val working = rememberCoroutineScope()
    val controls = remember { BodyControls(::nowMillis, balance, working) }
    var menu by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var browsing by remember { mutableStateOf(false) }
    var explaining by remember { mutableStateOf(false) }
    var replacing by remember { mutableStateOf<String?>(null) }
    var resetting by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val shown by rememberUpdatedState(if (pager.currentPage == PAGE_MUSCLE) area.sites.flatMap { sitesOf(it, BodySide.BOTH) } else emptyList())
    LaunchedEffect(balance) {
        runCatching { balance.follow { shown } }.onFailure {
            if (it is CancellationException) throw it
            println("body: could not work out what the values come to: ${it.message}")
        }
    }

    DisposableEffect(Unit) { onDispose { store.commit() } }
    val quality = PerformanceStore.bodyQuality
    LaunchedEffect(quality) {
        // the figure comes from the store first; what changing it takes is read once it stands
        delay(600)
        runCatching { BodyFigures.prepare(quality, store.shape) }.onFailure { if (it is CancellationException) throw it }
    }

    if (controls.asking) DemandDialog(null, {}, {})
    controls.demand?.let { d -> DemandDialog(d, onForce = { controls.force(d) }, onDismiss = { controls.demand = null }) }
    if (browsing) SavedShapesDialog { browsing = false }
    if (explaining) {
        AlertDialog(
            onDismissRequest = { explaining = false },
            title = { Text("What the numbers mean") },
            text = { Text(EXPLANATION) },
            confirmButton = { TextButton(onClick = { explaining = false }) { Text("Close") } }
        )
    }
    if (saving) {
        ThemeNameDialog(title = "Save this shape", initial = "", label = "Shape name", onDismiss = { saving = false }) { name ->
            saving = false
            if (store.saved.any { it.name == name }) replacing = name else store.save(name)
        }
    }
    replacing?.let { name ->
        AlertDialog(
            onDismissRequest = { replacing = null },
            title = { Text("Replace $name?") },
            text = { Text("There is a saved shape with this name already.") },
            confirmButton = { TextButton(onClick = { store.save(name); replacing = null }) { Text("Replace") } },
            dismissButton = { TextButton(onClick = { replacing = null }) { Text("Cancel") } }
        )
    }
    if (resetting) {
        AlertDialog(
            onDismissRequest = { resetting = false },
            title = { Text("Reset the whole body?") },
            text = { Text("The body follows your measurements again. Saved shapes stay.") },
            confirmButton = { TextButton(onClick = { store.edit(BodyCustom()); store.commit(); resetting = false }) { Text("Reset") } },
            dismissButton = { TextButton(onClick = { resetting = false }) { Text("Cancel") } }
        )
    }

    ScreenScaffold(
        title = "Body",
        onBack = onBack,
        onHome = onHome,
        onOpenSettings = onOpenSettings,
        settingsEnabled = false,
        subPages = subPages,
        topBarActions = {
            IconButton(onClick = { saving = true }) { Icon(Icons.Default.Save, contentDescription = "Save this shape") }
            IconButton(onClick = store::undo, enabled = store.canUndo) { Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo") }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, contentDescription = "More") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Saved shapes…") }, onClick = { menu = false; browsing = true })
                    val own = MeasurementSite.entries.filter { store.isSet(it) }
                    if (own.isNotEmpty()) {
                        DropdownMenuItem(
                            text = { Text("Save sizes as today's measurements") },
                            onClick = {
                                menu = false
                                val at = nowMillis()
                                own.forEach { onLog(it, balance.cm(it).toDouble(), at) }
                                store.edit(store.custom.copy(sizes = store.custom.sizes - own.toSet()))
                                store.commit()
                            }
                        )
                    }
                    DropdownMenuItem(text = { Text("What the numbers mean…") }, onClick = { menu = false; explaining = true })
                    val here: ShapeArea? = when (pager.currentPage) { PAGE_MUSCLE -> area; PAGE_BODY -> frame; else -> null }
                    if (pager.currentPage == PAGE_FAT) {
                        DropdownMenuItem(
                            text = { Text("Reset fat") }, enabled = store.custom.fat != FatChoice(),
                            onClick = { menu = false; store.edit(store.custom.copy(fat = FatChoice())); store.commit() }
                        )
                    }
                    if (pager.currentPage == PAGE_FACE) {
                        DropdownMenuItem(
                            text = { Text("Reset face") }, enabled = store.custom.face != FaceShape(),
                            onClick = { menu = false; store.edit(store.custom.copy(face = FaceShape())); store.commit() }
                        )
                    }
                    if (here != null) {
                        DropdownMenuItem(
                            text = { Text(if (here == BodyArea.WHOLE) "Reset sizes and insertions" else "Reset ${here.label.lowercase()}") },
                            enabled = controls.changed(here),
                            onClick = { menu = false; controls.reset(here) }
                        )
                    }
                    DropdownMenuItem(text = { Text("Reset everything…") }, enabled = !store.custom.isEmpty, onClick = { menu = false; resetting = true })
                }
            }
        }
    ) { padding ->
        val bottom = padding.calculateBottomPadding()
        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize().pagerInput(pager)) { page ->
            when (page) {
                PAGE_MUSCLE -> MusclePage(area, muscle, controls, bottom) { to, stem -> areaName = to.name; muscle = stem }
                PAGE_BODY -> FigurePage(
                    frame, { frameName = it.name }, controls, bottom,
                    onMuscle = { to, stem ->
                        areaName = to.name
                        muscle = stem
                        scope.launch { pager.animateScrollToPage(PAGE_MUSCLE) }
                    }
                )
                PAGE_FAT -> FatPage(controls, balance, bottom)
                PAGE_FACE -> FacePage(controls, bottom)
                else -> SkinPage(bottom)
            }
        }
    }
}
