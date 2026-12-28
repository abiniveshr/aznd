package com.ashrdev.aznd.ui.body.shape

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import com.ashrdev.aznd.domain.nutrition.Sex
import com.ashrdev.aznd.ui.body3d.BodyFatLayer
import com.ashrdev.aznd.ui.body3d.BodyStyles
import com.ashrdev.aznd.ui.body3d.BodyView
import com.ashrdev.aznd.ui.body3d.EyeColour
import com.ashrdev.aznd.ui.body3d.FaceControl
import com.ashrdev.aznd.ui.body3d.BeardStyle
import com.ashrdev.aznd.ui.body3d.Hair
import com.ashrdev.aznd.ui.body3d.HairColour
import com.ashrdev.aznd.ui.body3d.HairStyle
import com.ashrdev.aznd.ui.body3d.HairType
import com.ashrdev.aznd.ui.body3d.SkinStudio
import com.ashrdev.aznd.ui.body3d.SkinTier
import com.ashrdev.aznd.ui.body3d.rememberBodyCamera
import com.ashrdev.aznd.ui.body3d.rememberBodyColors
import com.ashrdev.aznd.ui.common.MenuChoice
import com.ashrdev.aznd.ui.common.readableWidth
import com.ashrdev.aznd.ui.theme.Space
import kotlin.math.roundToInt

/** What is set together, and how the camera looks at it: turned by [yaw] and this close. */
internal enum class FacePart(val label: String, val controls: List<FaceControl>, val yaw: Float, val zoom: Float, val focus: Float) {
    HEAD("Head", listOf(FaceControl.HEAD_SHAPE, FaceControl.HEAD_OVAL, FaceControl.WIDTH, FaceControl.FULLNESS, FaceControl.CHEEKS, FaceControl.CHEEKBONES, FaceControl.EARS, FaceControl.NECK), 25f, 5f, 0.93f),
    JAW("Jaw and chin", listOf(FaceControl.JAW_WIDTH, FaceControl.JAW_ANGLE, FaceControl.CHIN, FaceControl.CHIN_HEIGHT), 40f, 6.5f, 0.90f),
    EYES("Eyes and brows", listOf(FaceControl.EYE_SIZE, FaceControl.EYELID_FOLD, FaceControl.BROW_ANGLE), 0f, 9f, 0.935f),
    NOSE("Nose", listOf(FaceControl.NOSE_WIDTH, FaceControl.NOSE_HEIGHT, FaceControl.NOSE_DEPTH, FaceControl.NOSE_BRIDGE), 50f, 8.5f, 0.92f),
    MOUTH("Mouth", listOf(FaceControl.UPPER_LIP, FaceControl.LOWER_LIP, FaceControl.MOUTH_WIDTH), 15f, 10f, 0.895f),
    AGE("Age and proportions", emptyList(), 25f, 5f, 0.93f),
    HAIR("Hair and colours", emptyList(), 25f, 5f, 0.93f)
}

/** The head: its proportions part by part, its age, and the hair on it. */
@Composable
internal fun FacePage(controls: BodyControls, bottom: Dp) {
    val store = BodyShapeStore
    val camera = rememberBodyCamera()
    val colors = rememberBodyColors()
    val style = remember(colors) { BodyStyles.groups(colors, showBones = true) }
    var partName by rememberSaveable { mutableStateOf(FacePart.HEAD.name) }
    val part = FacePart.valueOf(partName)
    // the plain skin of the low quality shows neither brows nor hair
    DisposableEffect(Unit) {
        SkinStudio.tier = SkinTier.MEDIUM
        onDispose { SkinStudio.tier = null }
    }
    LaunchedEffect(part) { camera.animateTo(yaw = part.yaw, pitch = 0f, zoom = part.zoom, focus = part.focus) }
    ModelAndValues(
        bottom,
        model = { m ->
            Box(m) {
                BodyView(style = style, shape = store.shape, camera = camera, modifier = Modifier.fillMaxSize(), fat = BodyFatLayer(store.cover.fat))
                ViewMenu(camera, layers = false, Modifier.align(Alignment.TopEnd))
            }
        },
        values = { m ->
            Column(m) {
                ChoiceLine(part != FacePart.HAIR, false, BodySide.BOTH, {}) {
                    MenuChoice(FacePart.entries, part, { it.label }, { partName = it.name }, title = "What to set")
                }
                when (part) {
                    FacePart.AGE -> AxisPanel(listOf(controls.ageAxis()) + controls.mixAxes(), bottom)
                    FacePart.HAIR -> HairValues(bottom)
                    else -> AxisPanel(controls.faceAxes(part), bottom)
                }
            }
        }
    )
}

@Composable
private fun HairValues(bottom: Dp) {
    val store = BodyShapeStore
    val c = store.skin
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).readableWidth().padding(start = Space.lg, end = Space.lg, top = Space.sm, bottom = bottom + Space.lg),
        verticalArrangement = Arrangement.spacedBy(Space.md)
    ) {
        // hair with a length covers what is cut to the skin
        Share("Length", c.hairLength, if (c.hairLength < 0.02f) "None" else "${(c.hairLength * 100f).roundToInt()} %") { store.chooseSkin(c.copy(hairLength = if (it < 0.02f) 0f else it)) }
        if (c.hairLength < 0.02f) Pick("Hair", Hair.entries, c.hair, { it.label }) { store.chooseSkin(c.copy(hair = it)) } else {
            Pick("Style", HairStyle.entries, c.hairStyle, { it.label }) { store.chooseSkin(c.copy(hairStyle = it)) }
            Pick("Type", HairType.entries, c.hairType, { it.label }) { store.chooseSkin(c.copy(hairType = it)) }
            Share("Shorter at the sides", c.hairFade) { store.chooseSkin(c.copy(hairFade = it)) }
            Share("Density", c.hairDensity) { store.chooseSkin(c.copy(hairDensity = it)) }
        }
        Pick("Hair colour", HairColour.entries, c.hairColour, { it.label }) { store.chooseSkin(c.copy(hairColour = it)) }
        Share("Brows", c.brows) { store.chooseSkin(c.copy(brows = it)) }
        if (store.sex != Sex.FEMALE) {
            Share("Beard length", c.beardLength, if (c.beardLength < 0.02f) "None" else "${(c.beardLength * 100f).roundToInt()} %") { store.chooseSkin(c.copy(beardLength = if (it < 0.02f) 0f else it)) }
            Share("Beard shadow", c.stubble) { store.chooseSkin(c.copy(stubble = it)) }
            Pick("Beard", BeardStyle.entries, c.look.beard, { it.label }) { store.chooseSkin(c.copy(look = c.look.copy(beard = it))) }
        }
        Pick("Eyes", EyeColour.entries, c.eyeColour, { it.label }) { store.chooseSkin(c.copy(eyeColour = it)) }
    }
}
