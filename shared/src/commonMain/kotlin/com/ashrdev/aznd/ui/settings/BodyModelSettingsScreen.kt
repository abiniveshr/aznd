package com.ashrdev.aznd.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.ashrdev.aznd.platform.AppAssets
import com.ashrdev.aznd.ui.body3d.BodyAntiAlias
import com.ashrdev.aznd.ui.body3d.BodyQuality
import com.ashrdev.aznd.ui.body3d.BodyRenderMode
import com.ashrdev.aznd.ui.body3d.normalMapShadingSupported
import com.ashrdev.aznd.ui.common.ScreenScaffold
import com.ashrdev.aznd.ui.common.readableWidth
import com.ashrdev.aznd.ui.components.AlertDialog
import com.ashrdev.aznd.ui.components.Card
import com.ashrdev.aznd.ui.theme.Space
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext

private const val THREE_D_TEXT =
    "Body screens show the body as a 3D model you can turn and zoom to see every muscle from any side. " +
        "It looks best but uses the most graphics power, memory and battery, and can feel slow on older phones."

private const val TWO_D_TEXT =
    "Body screens show a drawing of the model from the front and the back instead of the 3D model. Your own measurements do not change it. " +
        "It opens instantly and uses far less graphics power, memory and battery: the better choice for older phones."

private fun qualityNote(quality: BodyQuality): String = when (quality) {
    BodyQuality.LOW -> "About 350,000 triangles. Lightest; fine for older phones."
    BodyQuality.MEDIUM -> "About 750,000 triangles. A good balance for most phones."
    BodyQuality.HIGH -> "About 1 million triangles, finer where muscles grow. Needs a recent phone or tablet."
    BodyQuality.ULTRA -> "The High model subdivided once, about 4 million triangles, so muscles round out smoothly as they grow. Desktop or tablet recommended."
}

private fun drawTypeNote(mode: BodyRenderMode): String = when (mode) {
    BodyRenderMode.TEXTURED -> "Opaque, lit muscles with their fibres."
    BodyRenderMode.SOLID -> "Smooth, plain surfaces: the shape of every muscle and nothing on it."
    BodyRenderMode.XRAY -> "Muscles that are not highlighted turn almost transparent, so highlighted ones and bones show through."
    BodyRenderMode.WIREFRAME -> "Every muscle as a mesh of edges; highlighted ones are also filled."
    BodyRenderMode.FIBRE_LINES -> "Fibre hatching along every muscle in the group colours, with faint outlines. See through to the layers below."
    BodyRenderMode.HOLOGRAM -> "Glowing translucent layers in the group colours."
}

private fun antiAliasNote(mode: BodyAntiAlias): String = when (mode) {
    BodyAntiAlias.OFF -> "Fastest. Outlines look jagged."
    BodyAntiAlias.FULL -> "Smooth edges: 4x multisampling. Without graphics acceleration the model is drawn at twice the size once it stops moving, which uses more power and memory."
}

private val QUALITIES = BodyQuality.entries
private val BODY_LABELS = listOf("3D", "2D")
private val AA_MODES = BodyAntiAlias.entries

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BodyModelSettingsScreen(
    onBack: () -> Unit,
    onHome: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val bodyModel = PerformanceStore.bodyModel
    var credits by remember { mutableStateOf(false) }
    ScreenScaffold(
        title = "3D Model",
        onBack = onBack,
        onHome = onHome,
        onOpenSettings = onOpenSettings
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .readableWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = Space.lg, end = Space.lg, top = Space.lg, bottom = padding.calculateBottomPadding()),
            verticalArrangement = Arrangement.spacedBy(Space.xl)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.lg)) {
                Text("Body model", style = MaterialTheme.typography.titleMedium)
                ChoiceRow(
                    options = BODY_LABELS,
                    selected = bodyModel.ordinal,
                    onSelect = { PerformanceStore.setBodyModel(BodyModelMode.entries[it]) }
                )
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(Space.lg)) {
                        LearnMore(
                            summary = if (bodyModel == BodyModelMode.THREE_D) "A 3D model you can turn and zoom; the most graphics power." else "A flat drawing; opens instantly, far lighter.",
                            detail = if (bodyModel == BodyModelMode.THREE_D) THREE_D_TEXT else TWO_D_TEXT
                        )
                    }
                }
            }
            if (bodyModel == BodyModelMode.THREE_D) {
                val quality = PerformanceStore.bodyQuality
                val normalMaps = PerformanceStore.bodyNormalMaps
                val drawType = PerformanceStore.bodyDrawType
                val aa = PerformanceStore.bodyAntiAlias
                Column(verticalArrangement = Arrangement.spacedBy(Space.lg)) {
                    Text("Quality", style = MaterialTheme.typography.titleMedium)
                    ChoiceRow(
                        options = QUALITIES.map { it.label },
                        selected = QUALITIES.indexOf(quality),
                        onSelect = { PerformanceStore.setBodyQuality(QUALITIES[it]) }
                    )
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(Space.lg),
                            verticalArrangement = Arrangement.spacedBy(Space.md)
                        ) {
                            Text(qualityNote(quality), style = MaterialTheme.typography.bodyMedium)
                            if (quality.mapLod != null) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                                        Text("Normal maps", style = MaterialTheme.typography.bodyLarge)
                                        Text(
                                            "Baked surface detail; needs Android 13+ on Android.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = normalMaps,
                                        onCheckedChange = { PerformanceStore.setBodyNormalMaps(it) },
                                        enabled = normalMapShadingSupported()
                                    )
                                }
                                if (!normalMapShadingSupported()) {
                                    Text(
                                        "Not available on this device.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
                if (quality != BodyQuality.LOW) {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(Space.lg), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                                Text("Shadows and reflections", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    "Studio light on the skin. Turn it off if turning the body stutters.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(checked = PerformanceStore.bodyShadows, onCheckedChange = { PerformanceStore.setBodyShadows(it) })
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(Space.lg)) {
                    Text("Draw type", style = MaterialTheme.typography.titleMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Space.sm),
                        verticalArrangement = Arrangement.spacedBy(Space.sm)
                    ) {
                        for (mode in BodyRenderMode.entries) {
                            FilterChip(
                                selected = drawType == mode,
                                onClick = { PerformanceStore.setBodyDrawType(mode) },
                                label = { Text(mode.label) }
                            )
                        }
                    }
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Text(drawTypeNote(drawType), modifier = Modifier.padding(Space.lg), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(Space.lg)) {
                    Text("Anti-aliasing", style = MaterialTheme.typography.titleMedium)
                    ChoiceRow(
                        options = AA_MODES.map { it.label },
                        selected = aa.ordinal,
                        onSelect = { PerformanceStore.setBodyAntiAlias(AA_MODES[it]) }
                    )
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Text(antiAliasNote(aa), modifier = Modifier.padding(Space.lg), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(Space.lg), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                        Text("Match my measurements", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Shape the body from your logged tape measurements. Off shows the plain preset for your sex.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = PerformanceStore.matchMeasurements,
                        onCheckedChange = { PerformanceStore.setMatchMeasurements(it) }
                    )
                }
            }
            Card(modifier = Modifier.fillMaxWidth().clickable { credits = true }) {
                Column(Modifier.padding(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    Text("Model credits", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Sources and licences of the 3D body model and the exercise movements",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
    if (credits) {
        val text by produceState("", credits) {
            value = withContext(Dispatchers.IO) {
                try {
                    AppAssets.readText("body/CREDITS.txt") + "\n\ntalktofit-3d-exercises\n\n" + AppAssets.readText("form/LICENSE.txt")
                } catch (e: Exception) {
                    "Credits could not be loaded."
                }
            }
        }
        AlertDialog(
            onDismissRequest = { credits = false },
            confirmButton = { TextButton(onClick = { credits = false }) { Text("Close") } },
            title = { Text("Model credits") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(text, style = MaterialTheme.typography.bodySmall)
                }
            }
        )
    }
}
