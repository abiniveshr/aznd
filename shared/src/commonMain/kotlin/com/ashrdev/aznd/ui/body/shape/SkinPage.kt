package com.ashrdev.aznd.ui.body.shape

import androidx.compose.foundation.background
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.domain.nutrition.Sex
import com.ashrdev.aznd.ui.body3d.BodyFatLayer
import com.ashrdev.aznd.ui.body3d.BodyPoses
import com.ashrdev.aznd.ui.body3d.BodyStyles
import com.ashrdev.aznd.ui.body3d.BodyView
import com.ashrdev.aznd.ui.body3d.Finish
import com.ashrdev.aznd.ui.body3d.FreckleArea
import com.ashrdev.aznd.ui.body3d.PoseStudio
import com.ashrdev.aznd.ui.body3d.RenderStyle
import com.ashrdev.aznd.ui.body3d.SkinChoice
import com.ashrdev.aznd.ui.body3d.SkinStudio
import com.ashrdev.aznd.ui.body3d.SkinTier
import com.ashrdev.aznd.ui.body3d.SkinTone
import com.ashrdev.aznd.ui.body3d.Undertone
import com.ashrdev.aznd.ui.body3d.VeinType
import com.ashrdev.aznd.ui.body3d.rememberBodyCamera
import com.ashrdev.aznd.ui.body3d.rememberBodyColors
import com.ashrdev.aznd.ui.common.MenuChoice
import com.ashrdev.aznd.ui.common.readableWidth
import com.ashrdev.aznd.ui.theme.Space
import kotlin.math.roundToInt

/** How the skin over the body looks. Veins, muscle fibres and stretch marks follow the body until they are set here. */
@Composable
internal fun SkinPage(bottom: Dp) {
    val store = BodyShapeStore
    val camera = rememberBodyCamera()
    val colors = rememberBodyColors()
    val style = remember(colors) { BodyStyles.groups(colors, showBones = true) }
    // the plain skin of the low quality shows neither freckles nor eyes
    DisposableEffect(Unit) {
        SkinStudio.tier = SkinTier.MEDIUM
        onDispose {
            SkinStudio.tier = null
            // the other pages show the body as it stands
            PoseStudio.take(BodyPoses.STANDING)
        }
    }
    var pose by remember { mutableStateOf(BodyPoses.STANDING) }
    var working by remember { mutableStateOf(false) }
    var partName by rememberSaveable { mutableStateOf(SkinPart.LOOK.name) }
    val part = SkinPart.valueOf(partName)
    ModelAndValues(
        bottom,
        model = { m ->
            Box(m) {
                BodyView(
                    style = if (working) PoseStudio.fire(style) else style, shape = store.shape, camera = camera, modifier = Modifier.fillMaxSize(),
                    fat = if (working) null else BodyFatLayer(store.cover.fat)
                )
                ViewMenu(camera, layers = false, Modifier.align(Alignment.TopEnd))
            }
        },
        values = { m ->
            Column(m) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Space.md),
                    horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalAlignment = Alignment.CenterVertically
                ) {
                    for (p in SkinPart.entries) FilterChip(selected = p == part, onClick = { partName = p.name }, label = { Text(p.label) })
                }
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).readableWidth().padding(start = Space.lg, end = Space.lg, top = Space.sm, bottom = bottom + Space.lg),
                    verticalArrangement = Arrangement.spacedBy(Space.md)
                ) {
                    if (part == SkinPart.POSE) {
                        Pick("Pose", BodyPoses.entries, pose, { it.label }) {
                            pose = it
                            PoseStudio.take(it)
                            // one who lies is seen from the side
                            camera.yaw = if (it.name.startsWith("BENCH") || it.name.startsWith("PUSH_UP")) 75f else 0f
                        }
                        OnOff("Working muscles", "Shows the muscles instead of the skin, brighter the harder they work", working) { working = it }
                    } else if (!store.skinOn && part != SkinPart.LOOK) {
                        Text("The skin is off. Turn it on under Look.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else when (part) {
                        SkinPart.LOOK -> LookValues()
                        SkinPart.TONE -> ToneValues()
                        SkinPart.VEINS -> VeinValues()
                        else -> BodyHairValues()
                    }
                }
            }
        }
    )
}

/** What the page sets, a few values at a time. */
private enum class SkinPart(val label: String) { LOOK("Look"), POSE("Pose"), TONE("Skin"), VEINS("Veins"), HAIR("Body hair") }

private fun set(value: SkinChoice) = BodyShapeStore.chooseSkin(value)

@Composable
private fun OnOff(label: String, detail: String?, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = on, onCheckedChange = onChange)
    }
}

@Composable
private fun LookValues() {
    val store = BodyShapeStore
    val c = store.skin
    OnOff("Show skin", "Off shows the fat under it", store.skinOn, store::chooseSkinOn)
    if (!store.skinOn) return
    Pick("Drawn as", RenderStyle.offered, c.render, { it.label }) { set(c.copy(render = it)) }
    // the drawn looks have their own light and know neither sweat nor oil
    if (!c.render.plain) {
        Pick("Finish", Finish.entries, c.finish, { it.label }) { set(c.copy(finish = it)) }
        OnOff("Stage lights", "Two more lights from behind", c.stageLights) { set(c.copy(stageLights = it)); store.writeSkin() }
    }
    // the hair of the head and the face have a page of their own
    if (c != SkinChoice()) TextButton(onClick = { set(SkinChoice()); store.writeSkin() }) { Text("Reset skin and hair") }
}

@Composable
private fun ToneValues() {
    val store = BodyShapeStore
    val c = store.skin
    Tones(c) { set(c.copy(tone = it)); store.writeSkin() }
    Pick("Undertone", Undertone.entries, c.under, { it.label }) { set(c.copy(under = it)) }
    Share("Tan lines", c.tanLine) { set(c.copy(tanLine = it)) }
    if (!c.render.plain) {
        Share("Freckles", c.freckles) { set(c.copy(freckles = it)) }
        if (c.freckles > 0f) Pick("Freckles on", FreckleArea.entries, c.freckleArea, { it.label }) { set(c.copy(freckleArea = it)) }
        Share("Moles", c.moles / 30f, "${c.moles}") { set(c.copy(moles = (it * 30f).roundToInt())) }
        Share("Pores", c.pore) { set(c.copy(pore = it)) }
        Follows("Stretch marks", c.marks) { set(c.copy(marks = it)) }
    }
    if (store.sex != Sex.FEMALE) Share("Areola size", (c.areolaSize - 8f) / 14f, "${c.areolaSize.roundToInt()} mm") { set(c.copy(areolaSize = 8f + 14f * it)) }
}

@Composable
private fun VeinValues() {
    val c = BodyShapeStore.skin
    if (c.render.plain) return NotDrawn(c.render)
    Follows("Veins", c.vascular) { set(c.copy(vascular = it)) }
    if (c.vascular != 0f) {
        Pick("Vein type", VeinType.entries, c.veinType, { it.label }) { set(c.copy(veinType = it)) }
        Share("Vein width", c.veinWidth) { set(c.copy(veinWidth = it)) }
        Share("Branches", c.veinBranches) { set(c.copy(veinBranches = it)) }
        Share("Vein pattern", (c.veinPattern - 1f) / (SkinChoice.VEIN_PATTERNS - 1), "${c.veinPattern}") { set(c.copy(veinPattern = 1 + (it * (SkinChoice.VEIN_PATTERNS - 1)).roundToInt())) }
    }
    Follows("Muscle fibres", c.striation) { set(c.copy(striation = it)) }
}

@Composable
private fun BodyHairValues() {
    val store = BodyShapeStore
    val c = store.skin
    if (c.render.plain) return NotDrawn(c.render)
    val hair = c.bodyHair
    val man = store.sex != Sex.FEMALE
    if (man) {
        Share("Chest", hair.chest) { set(c.copy(bodyHair = hair.copy(chest = it))) }
        Share("Belly", hair.belly) { set(c.copy(bodyHair = hair.copy(belly = it))) }
    }
    Share("Arms", hair.arms) { set(c.copy(bodyHair = hair.copy(arms = it))) }
    Share("Legs", hair.legs) { set(c.copy(bodyHair = hair.copy(legs = it))) }
    if (man) Share("Armpits", hair.armpits) { set(c.copy(bodyHair = hair.copy(armpits = it))) }
    Share("Length", hair.length) { set(c.copy(bodyHair = hair.copy(length = it))) }
}

@Composable
private fun NotDrawn(style: RenderStyle) =
    Text("${style.label} does not draw these. Realistic and Stylised do.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun Tones(c: SkinChoice, onPick: (Int) -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        Text("Tone", style = MaterialTheme.typography.bodyLarge)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (tone in 1..SkinTone.TONES) {
                val rgb = SkinTone.albedo(tone, c.under)
                val on = tone == c.tone
                Box(
                    Modifier.weight(1f).height(40.dp).clip(shape).background(Color(rgb[0], rgb[1], rgb[2], 1f, ColorSpaces.LinearSrgb))
                        .border(if (on) 3.dp else 0.dp, if (on) MaterialTheme.colorScheme.primary else Color.Transparent, shape)
                        .selectable(on, role = Role.RadioButton) { onPick(tone) }
                        .semantics { contentDescription = "Tone $tone" }
                )
            }
        }
    }
}

@Composable
internal fun <T> Pick(label: String, options: List<T>, now: T, name: (T) -> String, onPick: (T) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        MenuChoice(options, now, name, { onPick(it); BodyShapeStore.writeSkin() }, title = label)
    }
}

@Composable
internal fun Share(label: String, value: Float, text: String = "${(value * 100f).roundToInt()} %", onChange: (Float) -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth()) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(value.coerceIn(0f, 1f), onChange, onValueChangeFinished = BodyShapeStore::writeSkin)
    }
}

/** A value that the body gives until it is set by hand. */
@Composable
private fun Follows(label: String, value: Float?, onChange: (Float?) -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.bodyLarge)
                Text(if (value == null) "Follows the body" else "${(value * 100f).roundToInt()} %", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = value != null, onCheckedChange = { onChange(if (it) 0.5f else null); BodyShapeStore.writeSkin() })
        }
        if (value != null) Slider(value.coerceIn(0f, 1f), onChange, onValueChangeFinished = BodyShapeStore::writeSkin)
    }
}
