package com.ashrdev.aznd.ui.body3d.gpu

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import com.ashrdev.aznd.ui.body3d.BodyAnimationGate
import com.ashrdev.aznd.ui.body3d.BodyAntiAlias
import com.ashrdev.aznd.ui.body3d.BodyAssets
import com.ashrdev.aznd.ui.body3d.BodyCamera
import com.ashrdev.aznd.ui.body3d.BodyChooser
import com.ashrdev.aznd.ui.body3d.BodyDeformer
import com.ashrdev.aznd.ui.body3d.BodyPartInfo
import com.ashrdev.aznd.ui.body3d.BodyQuality
import com.ashrdev.aznd.ui.body3d.BodyRenderMode
import com.ashrdev.aznd.ui.body3d.BodyShape
import com.ashrdev.aznd.ui.body3d.BodyStyle
import com.ashrdev.aznd.ui.body3d.bodyGestures
import com.ashrdev.aznd.ui.settings.PerformanceStore
import io.github.erkko68.filament.Engine
import io.github.erkko68.filament.compose.FilamentEffect
import io.github.erkko68.filament.compose.FilamentView
import io.github.erkko68.filament.compose.rememberFilamentScene
import io.github.erkko68.filament.compose.scene.AntiAliasing
import io.github.erkko68.filament.compose.scene.ColorGrade
import io.github.erkko68.filament.compose.scene.Direction
import io.github.erkko68.filament.compose.scene.Position
import io.github.erkko68.filament.compose.scene.PostProcessing
import io.github.erkko68.filament.compose.scene.Projection
import io.github.erkko68.filament.compose.scene.ToneMapping
import io.github.erkko68.filament.compose.scene.Viewpoint
import io.github.erkko68.filament.compose.scene.rememberCameraState
import io.github.erkko68.filament.compose.scene.CameraState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext

/** One level of detail, shaped, with everything the GPU needs worked out off the main thread. */
private class GpuSlot(val frame: BodyGpuFrame, val lod: Int, val image: androidx.compose.ui.graphics.ImageBitmap?)

private class GpuParts {
    var deformer: BodyDeformer? = null
}

@Composable
private fun rememberGpuSlot(quality: BodyQuality, shape: BodyShape, maps: Boolean, parts: GpuParts, onFailure: () -> Unit): GpuSlot? {
    // Shapes come faster than they can be worked out while a slider moves: each one is finished, then the newest is taken next.
    val wanted by rememberUpdatedState(shape)
    val slot by produceState<GpuSlot?>(null, quality, maps) {
        try {
            val asset = BodyAssets.load(quality)
            val deformer = parts.deformer ?: BodyDeformer(asset).also { parts.deformer = it }
            val mapLod = quality.mapLod
            val image = if (maps && asset.uv != null && mapLod != null && !BodyGpuEngine.hasNormalMap(mapLod)) BodyAssets.decodeNormalMap(mapLod) else null
            snapshotFlow { wanted }.conflate().collect { next ->
                val frame = withContext(Dispatchers.Default) { BodyGpuFrame.build(deformer.deform(next)) }
                value = GpuSlot(frame, mapLod ?: -1, image)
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
    onPick: ((BodyPartInfo?) -> Unit)?,
    onFailure: () -> Unit
) {
    val base = quality ?: PerformanceStore.bodyQuality
    val maps = PerformanceStore.bodyNormalMaps && base.mapLod != null
    val drawType = PerformanceStore.bodyDrawType
    val effective = remember(style, drawType) { if (style.mode == null) style.copy(mode = drawType) else style }
    val mode = effective.mode ?: BodyRenderMode.SOLID
    val antiAlias = PerformanceStore.bodyAntiAlias != BodyAntiAlias.OFF

    val parts = remember(base) { GpuParts() }
    val slot = rememberGpuSlot(base, shape, maps, parts, onFailure)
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
        val hits = renderer?.pickAll(position.x, position.y, boxSize.width.toFloat(), boxSize.height.toFloat(), camera.yaw, camera.pitch, camera.zoom, camera.focus).orEmpty()
        if (hits.size > 1) {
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
            SideEffect {
                val s = slot
                if (s != null) {
                    try {
                        if (renderer.set(s.frame, s.lod, s.image, effective, mode, maps)) gate.keep(scope)
                    } catch (e: Throwable) {
                        println("body3d: filament renderer failed: ${e.message}")
                        onFailure()
                    }
                }
            }
            CameraSync(renderer, cameraState, camera, boxSize, gate, scope)
            FilamentView(
                scene = filamentScene,
                modifier = Modifier.matchParentSize(),
                cameraState = cameraState,
                postProcessing = PostProcessing(
                    antiAliasing = AntiAliasing(msaaEnabled = antiAlias, msaaSampleCount = 4, fxaaEnabled = false),
                    colorGrade = ColorGrade(toneMapping = ToneMapping.Linear)
                ),
                shadows = null,
                transparent = true,
                renderingEnabled = gate.running
            )
        }
        BodyChooser(chooser, boxSize, { chooser = null }) { info ->
            chooser = null
            pickCallback?.invoke(info)
        }
    }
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
    SideEffect {
        if (revision < 0) return@SideEffect
        val frame = renderer.viewFrame(yaw, pitch, zoom, size.width.toFloat(), size.height.toFloat(), focus) ?: return@SideEffect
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
