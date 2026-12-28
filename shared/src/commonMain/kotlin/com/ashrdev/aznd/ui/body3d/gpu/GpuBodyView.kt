package com.ashrdev.aznd.ui.body3d.gpu

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import com.ashrdev.aznd.platform.currentAppServices
import com.ashrdev.aznd.platform.joinPath
import com.ashrdev.aznd.ui.body3d.BodyAnimationGate
import com.ashrdev.aznd.ui.body3d.BodyAntiAlias
import com.ashrdev.aznd.ui.body3d.BodyAssets
import com.ashrdev.aznd.ui.body3d.BodyCamera
import com.ashrdev.aznd.ui.body3d.BodyChooser
import com.ashrdev.aznd.ui.body3d.BodyPartInfo
import com.ashrdev.aznd.ui.body3d.BodyFatLayer
import com.ashrdev.aznd.ui.body3d.BodyQuality
import com.ashrdev.aznd.ui.body3d.BodyRenderMode
import com.ashrdev.aznd.ui.body3d.BodyShape
import com.ashrdev.aznd.ui.body3d.BodyStyle
import com.ashrdev.aznd.ui.body3d.PoseAsk
import com.ashrdev.aznd.ui.body3d.PoseStudio
import com.ashrdev.aznd.ui.body3d.RenderStyle
import com.ashrdev.aznd.ui.body3d.SkinAsset
import com.ashrdev.aznd.ui.body3d.SkinStudio
import com.ashrdev.aznd.ui.body3d.SkinTier
import com.ashrdev.aznd.ui.body3d.SkinTone
import com.ashrdev.aznd.ui.body3d.bodyGestures
import com.ashrdev.aznd.ui.settings.PerformanceStore
import io.github.erkko68.filament.Engine
import io.github.erkko68.filament.compose.FilamentEffect
import io.github.erkko68.filament.compose.FilamentView
import io.github.erkko68.filament.compose.rememberFilamentScene
import io.github.erkko68.filament.compose.scene.AmbientOcclusion
import io.github.erkko68.filament.compose.scene.AntiAliasing
import io.github.erkko68.filament.compose.scene.ColorGrade
import io.github.erkko68.filament.compose.scene.Direction
import io.github.erkko68.filament.compose.scene.Position
import io.github.erkko68.filament.compose.scene.PostProcessing
import io.github.erkko68.filament.compose.scene.Projection
import io.github.erkko68.filament.compose.scene.Shadows
import io.github.erkko68.filament.compose.scene.ToneMapping
import io.github.erkko68.filament.compose.scene.Viewpoint
import io.github.erkko68.filament.compose.scene.rememberCameraState
import io.github.erkko68.filament.compose.scene.CameraState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.min
import kotlin.math.roundToInt

/** How long a shape has to stay before the full model is worked out for it. */
private const val SETTLED_MS = 140L

/** One level of detail, shaped, with everything the GPU needs worked out off the main thread. */
private class GpuSlot(val frame: BodyGpuFrame, val lod: Int, val image: ImageBitmap?)

@Composable
private fun rememberGpuSlot(quality: BodyQuality, shape: BodyShape, maps: Boolean, lines: Boolean, plain: Boolean, onFailure: () -> Unit): GpuSlot? {
    val files = currentAppServices().files
    remember(files) { BodyFigures.folder = joinPath(files.cacheDir, "body3d") }
    // While a shape changes the figure is carried along, step by step: each one is finished, then the newest is taken next. Once it stays it is worked out in full.
    val wanted by rememberUpdatedState(shape)
    val lod = quality.mapLod ?: -1
    // a figure still in memory is there at once, as when a list scrolls back to its model
    val first = remember(quality, maps, plain) { if (maps || lines || plain) null else BodyFigures.ready(quality, shape)?.let { GpuSlot(it, lod, null) } }
    val slot by produceState(first, quality, maps, lines, plain) {
        /** What this look needs besides, worked out before the frame is shown. */
        suspend fun ready(frame: BodyGpuFrame) {
            if (lines) withContext(Dispatchers.Default) { frame.body.asset.gpuGeometry.lines }
            if (plain) withContext(Dispatchers.Default) { frame.plainTangentBytes }
        }
        try {
            val mapLod = quality.mapLod
            if (value == null) {
                BodyFigures.kept(quality, wanted)?.let { (frame, _) ->
                    ready(frame)
                    value = GpuSlot(frame, lod, null)
                }
            }
            val image = if (maps && mapLod != null && !BodyGpuEngine.hasNormalMap(mapLod)) BodyAssets.decodeNormalMap(mapLod) else null
            suspend fun show(frame: BodyGpuFrame, image: ImageBitmap?) {
                ready(frame)
                if (frame !== value?.frame || image != null) value = GpuSlot(frame, lod, image)
            }
            var full: Job? = null
            snapshotFlow { wanted }.conflate().collect { next ->
                full?.cancel()
                val there = BodyFigures.ready(quality, next)
                if (there != null) return@collect show(there, image)
                val moving = runCatching { BodyFigures.moving(quality, next, value?.frame) }.onFailure { if (it is CancellationException) throw it }.getOrNull()
                if (moving != null) show(moving, null)
                full = launch {
                    try {
                        if (moving != null) delay(SETTLED_MS)
                        val frame = BodyFigures.make(quality, next)
                        if (wanted == next) show(frame, image)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        println("body3d: could not work out body model lod ${quality.lod}: ${e.message}")
                        if (value == null) onFailure()
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            println("body3d: could not load body model lod ${quality.lod}: ${e.message}")
            onFailure()
        }
    }
    return slot
}

/** [slot] in the pose of [PoseStudio]. */
@Composable
private fun rememberPosed(slot: GpuSlot?, quality: BodyQuality, shape: BodyShape): GpuSlot? {
    val ask = PoseStudio.ask
    val wanted by rememberUpdatedState(Triple(slot, shape, ask))
    val posed by produceState<GpuSlot?>(null, quality) {
        snapshotFlow { wanted }.conflate().collect { (of, shape, ask) ->
            value = if (of == null || ask == null) null else runCatching { GpuSlot(PosedFigures.model(quality, of.frame, shape, ask), of.lod, of.image) }
                .onFailure { if (it is CancellationException) throw it else println("body3d: could not work out the pose: ${it.message}") }
                .getOrNull()
        }
    }
    return if (ask == null) slot else posed ?: slot
}

/** The body in the movement of [PoseStudio], and its skin when it is [covered] by one; null while no movement is shown or nothing of it is ready. */
@Composable
private fun rememberReel(slot: GpuSlot?, quality: BodyQuality, shape: BodyShape, fat: BodyFatLayer?, covered: Boolean): Pair<GpuSlot, Pair<SkinGpuFrame, SkinPaint?>?>? {
    val show = PoseStudio.show
    val tier = SkinStudio.tier ?: if (quality == BodyQuality.LOW) SkinTier.LOW else SkinTier.MEDIUM
    val choice = SkinStudio.choice?.takeIf { covered && (tier != SkinTier.LOW || it.render.plain) }
    val face = SkinStudio.choice?.let { SkinStudio.face.drawnAs(it.render) } ?: SkinStudio.face
    val of by rememberUpdatedState(slot)
    val value by produceState<Pair<GpuSlot, Pair<SkinGpuFrame, SkinPaint?>?>?>(null, show, shape, fat?.fat, covered, choice, face, quality, slot != null) {
        PoseStudio.running = false
        val body = of
        if (show == null || body == null) {
            value = null
            return@produceState
        }
        val reel = FormReel(show)
        suspend fun at(time: Float) = withContext(Dispatchers.Default) {
            if (covered && fat != null && choice?.render == RenderStyle.VOXEL) {
                // cubes cannot be blended: they are laid anew for every picture, as many as there is time for
                val ask = PoseAsk(show.clip.at(time), show.load)
                val frame = PosedFigures.skin(BodyFigures.skin(shape, fat.fat, face), shape, ask)
                GpuSlot(reel.stage(body.frame), body.lod, null) to (frame to BodyFigures.paint(frame, choice))
            } else if (covered) reel.skin(time)?.let { GpuSlot(reel.stage(body.frame), body.lod, null) to it } else reel.model(time)?.let { GpuSlot(it, body.lod, null) to null }
        }
        try {
            while (!reel.complete) {
                if (covered && fat != null) reel.nextSkin(shape, fat, face, choice) else reel.nextModel(quality, body.frame, shape)
                value = at(PoseStudio.time)
            }
            PoseStudio.running = true
            snapshotFlow { PoseStudio.time }.conflate().collect { value = at(it) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            println("body3d: could not work out the movement: ${e.message}")
        }
    }
    LaunchedEffect(show) {
        if (show == null) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) withFrameNanos { now ->
            // a phone has other things to do as well: thirty pictures a second
            if (now - last < 30_000_000L) return@withFrameNanos
            if (PoseStudio.running && PoseStudio.speed > 0f) PoseStudio.time = (PoseStudio.time + min((now - last) / 1e9f, 0.1f) * PoseStudio.speed).mod(show.clip.seconds)
            last = now
        }
    }
    return if (show == null) null else value
}

private class SkinSlot(val asset: SkinAsset, val frame: SkinGpuFrame, val look: SkinLook, val paint: SkinPaint? = null)

/** The layer of fat over [shape]; it follows the shape step by step like the draft. */
@Composable
private fun rememberSkinSlot(shape: BodyShape, fat: BodyFatLayer?, mode: BodyRenderMode, quality: BodyQuality, moving: Pair<SkinGpuFrame, SkinPaint?>? = null): SkinSlot? {
    if (fat == null) return null
    val wanted by rememberUpdatedState(Triple(shape, fat.fat, SkinStudio.choice?.takeIf { !fat.clear }?.let { SkinStudio.face.drawnAs(it.render) } ?: SkinStudio.face))
    val frame by produceState<Pair<SkinAsset, SkinGpuFrame>?>(null) {
        snapshotFlow { wanted to PoseStudio.ask }.conflate().collect { (of, ask) ->
            val (shape, fat, face) = of
            runCatching { BodyFigures.skin(shape, fat, face).let { if (ask == null) it else PosedFigures.skin(it, shape, ask) } }
                .onFailure { if (it is CancellationException) throw it else println("body3d: could not work out the layer: ${it.message}") }
                .getOrNull()?.let { value = SkinAsset.load() to it }
        }
    }
    // skin hides what is under it, so the clear layer stays the fat
    val choice = SkinStudio.choice.takeIf { !fat.clear }
    val tier = SkinStudio.tier ?: if (quality == BodyQuality.LOW) SkinTier.LOW else SkinTier.MEDIUM
    val asked by rememberUpdatedState(frame?.second to choice?.takeIf { tier != SkinTier.LOW || it.render.plain })
    val paint by produceState<SkinPaint?>(null) {
        snapshotFlow { asked }.conflate().collect { (of, choice) ->
            value = if (of == null || choice == null) null else runCatching { BodyFigures.paint(of, choice) }
                .onFailure { if (it is CancellationException) throw it else println("body3d: could not work out the skin: ${it.message}") }
                .getOrNull()
        }
    }
    val look = remember(fat.clear, mode, choice) {
        if (choice == null) SkinLook(FAT, FLESH, CLOTH, if (fat.clear) CLEAR else 1f, !fat.clear && mode == BodyRenderMode.TEXTURED)
        else SkinTone.albedo(choice).let { c -> SkinLook(Triple(c[0], c[1], c[2]), Triple(c[0], c[1], c[2]), CLOTH, 1f, false, choice) }
    }
    return frame?.let { (asset, f) ->
        if (moving != null) return@let SkinSlot(asset, moving.first, look, moving.second)
        val p = paint.takeIf { choice != null && (tier != SkinTier.LOW || choice.render.plain) }
        // the frame the skin was worked out for, until the newer one has its own
        SkinSlot(asset, p?.frame ?: f, look, p)
    }
}

/** Linear colours of fatty tissue, of what is under it where it is thin, and of the shorts and top. */
private val FAT = Triple(0.80f, 0.56f, 0.20f)
private val FLESH = Triple(0.52f, 0.17f, 0.10f)
private val CLOTH = Triple(0.100f, 0.140f, 0.210f)
private const val CLEAR = 0.30f

/**
 * The Filament body view: the same gestures and tap chooser as the software one, a camera that orbits the body, and one
 * [FilamentBodyRenderer] in a scene of its own on the shared engine. Rendering pauses a moment after the last change.
 */
@Composable
internal fun GpuBodyView(
    engine: Engine,
    style: BodyStyle,
    modifier: Modifier,
    shape: BodyShape,
    quality: BodyQuality?,
    camera: BodyCamera,
    interactive: Boolean,
    allowPitch: Boolean,
    frontOnly: Boolean,
    fat: BodyFatLayer?,
    onPick: ((BodyPartInfo?) -> Unit)?,
    onFailure: () -> Unit
) {
    val base = quality ?: PerformanceStore.bodyQuality
    val maps = PerformanceStore.bodyNormalMaps && base.mapLod != null
    val drawType = PerformanceStore.bodyDrawType
    val covered = fat != null && !fat.clear
    val effective = remember(style, drawType, covered) {
        val drawn = if (style.mode == null) style.copy(mode = drawType) else style
        // nothing under a closed layer can be seen
        if (covered) drawn.copy(showBones = false, muscleBase = drawn.muscleBase.copy(visible = false), byMuscle = emptyMap(), byGroup = emptyMap(), byPart = emptyMap()) else drawn
    }
    val mode = effective.mode ?: BodyRenderMode.TEXTURED
    val antiAlias = PerformanceStore.bodyAntiAlias != BodyAntiAlias.OFF

    val lines = remember(effective, mode) {
        mode == BodyRenderMode.WIREFRAME || effective.muscleBase.wireframe || effective.bone.wireframe ||
            (effective.byPart.values + effective.byMuscle.values + effective.byGroup.values).any { it.wireframe }
    }
    val still = rememberGpuSlot(base, shape, maps, lines, mode == BodyRenderMode.SOLID, onFailure)
    val reel = rememberReel(still, base, shape, fat, covered)
    val slot = reel?.first ?: rememberPosed(still, base, shape)
    val layer = rememberSkinSlot(shape, fat, mode, base, reel?.second)
    val bytes by produceState<BodyMaterialBytes?>(null) {
        try {
            value = withContext(Dispatchers.Default) { BodyMaterialBytes.load() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            println("body3d: could not read body materials: ${e.message}")
            onFailure()
        }
    }

    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    var chooser by remember { mutableStateOf<Pair<Offset, List<BodyPartInfo>>?>(null) }
    val pickCallback by rememberUpdatedState(onPick)
    val gate = remember { BodyAnimationGate() }
    val scope = rememberCoroutineScope()

    val loaded = bytes
    val renderer = remember(loaded, engine) { loaded?.let { FilamentBodyRenderer(it) } }
    val input = Modifier.bodyGestures(camera, allowPitch, interactive, { gate.keep(scope) }, { gate.keep(scope) }) { position ->
        val hits = renderer?.pickAll(position.x, position.y, boxSize.width.toFloat(), boxSize.height.toFloat(), camera.yaw, camera.pitch, camera.zoom, camera.focus, camera.pan, camera.room).orEmpty()
        if (hits.size > 1 && !frontOnly) {
            chooser = position to hits
        } else {
            pickCallback?.invoke(hits.firstOrNull())
        }
    }

    Box(modifier.then(input).onSizeChanged { boxSize = it }) {
        if (renderer != null) {
            val filamentScene = rememberFilamentScene(engine) {
                FilamentEffect(renderer) {
                    renderer.attach(engine, scene)
                    onDispose { renderer.detach() }
                }
            }
            val cameraState = rememberCameraState()
            // real light on skin; what is drawn flat has its own
            val studio = layer?.paint != null && layer.look.skin?.render?.plain == false && SkinStudio.tier != SkinTier.LOW && PerformanceStore.bodyShadows
            SideEffect {
                val s = slot
                if (s != null) {
                    try {
                        if (renderer.set(s.frame, s.lod, s.image, effective, mode, maps)) gate.keep(scope)
                        if (renderer.skin.set(layer?.asset, layer?.frame, layer?.look, layer?.paint)) gate.keep(scope)
                        if (renderer.gear.set(if (layer != null) layer.frame.gear else s.frame.gear)) gate.keep(scope)
                        val choice = layer?.paint?.let { layer.look.skin }
                        if (renderer.stage.skinLights(choice != null, SkinStudio.tier == SkinTier.MAX, choice?.stageLights == true, studio)) gate.keep(scope)
                    } catch (e: Throwable) {
                        println("body3d: filament renderer failed: ${e.message}")
                        onFailure()
                    }
                }
            }
            CameraSync(renderer, cameraState, camera, boxSize, gate, scope)
            val retro = layer?.look?.skin?.render == RenderStyle.PS2 && layer.paint != null
            FilamentView(
                scene = filamentScene,
                modifier = Modifier.matchParentSize().then(if (retro) Modifier.coarse(boxSize.height) else Modifier),
                cameraState = cameraState,
                postProcessing = PostProcessing(
                    antiAliasing = AntiAliasing(msaaEnabled = antiAlias, msaaSampleCount = 4, fxaaEnabled = false),
                    ambientOcclusion = if (studio) AmbientOcclusion(radius = 0.10f, intensity = 1.2f) else null,
                    colorGrade = if (studio) STUDIO_GRADE else PLAIN_GRADE
                ),
                shadows = if (studio) Shadows.Pcss(penumbraScale = 5f) else null,
                transparent = true,
                renderingEnabled = gate.running
            )
        }
        if (slot == null || covered && layer == null) Loading(Modifier.align(Alignment.Center))
        BodyChooser(chooser, boxSize, { chooser = null }) { info ->
            chooser = null
            pickCallback?.invoke(info)
        }
    }
}

/** Draws in about as many lines as a television had, whatever the size of the view. */
private fun Modifier.coarse(height: Int): Modifier {
    val share = (LINES / height.coerceAtLeast(1)).coerceAtMost(1f)
    return layout { measurable, constraints ->
        val w = constraints.maxWidth
        val h = constraints.maxHeight
        val small = measurable.measure(Constraints.fixed((w * share).roundToInt().coerceAtLeast(1), (h * share).roundToInt().coerceAtLeast(1)))
        layout(w, h) {
            small.placeWithLayer(0, 0) {
                transformOrigin = TransformOrigin(0f, 0f)
                scaleX = w.toFloat() / small.width
                scaleY = h.toFloat() / small.height
            }
        }
    }
}

private const val LINES = 620f

private val PLAIN_GRADE = ColorGrade(toneMapping = ToneMapping.Linear)

/** Skin as film shows it: highlights roll off, shadows keep their colour. */
private val STUDIO_GRADE = ColorGrade(exposure = 0.22f, contrast = 1.10f, saturation = 1.16f, toneMapping = ToneMapping.ACES)

/** Says that the body is on its way, but only when that takes longer than a moment. */
@Composable
private fun Loading(modifier: Modifier) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(400)
        shown = true
    }
    if (shown) CircularProgressIndicator(modifier)
}

/** Reads the orbit camera and puts the Filament camera and the lights where it says; a small function of its own so that only it re-runs while dragging. */
@Composable
private fun CameraSync(
    renderer: FilamentBodyRenderer,
    cameraState: CameraState,
    camera: BodyCamera,
    size: IntSize,
    gate: BodyAnimationGate,
    scope: kotlinx.coroutines.CoroutineScope
) {
    val revision = renderer.revision
    val yaw = camera.yaw
    val pitch = camera.pitch
    val zoom = camera.zoom
    val focus = camera.focus
    val pan = camera.pan
    val room = camera.room
    SideEffect {
        if (revision < 0) return@SideEffect
        val frame = renderer.viewFrame(yaw, pitch, zoom, size.width.toFloat(), size.height.toFloat(), focus, pan, room) ?: return@SideEffect
        camera.perPixel = frame.shareInView / size.height.coerceAtLeast(1)
        val eye = FloatArray(3)
        val target = FloatArray(3)
        toWorld(eye, 0, frame.eye[0], frame.eye[1], frame.eye[2])
        toWorld(target, 0, frame.target[0], frame.target[1], frame.target[2])
        cameraState.projection = Projection.Perspective(BodyViewFrame.FOV_DEG, frame.near.toDouble(), frame.far.toDouble())
        cameraState.viewpoint = Viewpoint(Position(eye[0], eye[1], eye[2]), Position(target[0], target[1], target[2]), Direction.Up)
        renderer.aim(frame)
        gate.keep(scope)
    }
}
