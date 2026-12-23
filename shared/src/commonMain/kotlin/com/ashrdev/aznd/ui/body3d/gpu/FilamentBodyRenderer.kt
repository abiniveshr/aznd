package com.ashrdev.aznd.ui.body3d.gpu

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import com.ashrdev.aznd.ui.body3d.BodyPartInfo
import com.ashrdev.aznd.ui.body3d.BodyRenderMode
import com.ashrdev.aznd.ui.body3d.BodyStyle
import io.github.erkko68.filament.Engine
import io.github.erkko68.filament.Scene

/**
 * Draws the body with Filament: owns the [BodyStage] (lights and the like) and the [BodyGpuModel] of the current level of
 * detail, and keeps them in step with what the view asks for. What is asked for may arrive before the scene exists; it is
 * applied as soon as it does. Main thread only. The same class serves Android, desktop and iOS: Filament's Kotlin API and
 * the materials are common, only the surface the view draws into differs.
 */
internal class FilamentBodyRenderer(private val bytes: BodyMaterialBytes) {
    val stage = BodyStage()
    private var engine: Engine? = null
    private var scene: Scene? = null
    private var model: BodyGpuModel? = null
    private var modelLod = -1
    private var picker: BodyPicker? = null

    private var frame: BodyGpuFrame? = null
    private var frameApplied: BodyGpuFrame? = null
    private var lod = 0
    private var mapImage: ImageBitmap? = null
    private var style: BodyStyle? = null
    private var mode = BodyRenderMode.SOLID
    private var maps = false
    private var styleDirty = true
    private var resolved: GpuStyle? = null

    /** Counts the bodies shown so far; read it where a change of body has to re-run something. */
    var revision by mutableIntStateOf(0)
        private set

    /** Body being shown, in the object space of its asset (for the camera). */
    val body get() = frame?.body

    fun attach(engine: Engine, scene: Scene) {
        this.engine = engine
        this.scene = scene
        stage.attach(engine, scene)
        sync()
    }

    fun detach() {
        disposeModel()
        stage.detach()
        engine = null
        scene = null
    }

    /**
     * What to show: the shaped body [frame] of level of detail [lod], drawn in [style] and [mode], with its normal map when
     * [maps] is on and [image] is given or the map is already uploaded. Returns whether anything changed.
     */
    fun set(frame: BodyGpuFrame, lod: Int, image: ImageBitmap?, style: BodyStyle, mode: BodyRenderMode, maps: Boolean): Boolean {
        val changed = frame !== this.frame || lod != this.lod || style != this.style || mode != this.mode || maps != this.maps
        if (!changed && model != null) return false
        if (style != this.style || mode != this.mode || frame.body.asset !== this.frame?.body?.asset) styleDirty = true
        this.frame = frame
        this.lod = lod
        if (image != null) mapImage = image
        this.style = style
        this.mode = mode
        this.maps = maps
        sync()
        revision++
        return true
    }

    private fun sync() {
        val e = engine ?: return
        val s = scene ?: return
        val f = frame ?: return
        val style = style ?: return
        var m = model
        val asset = f.body.asset
        val wantTexture = maps && asset.uv != null && lod in 0..1 && (mapImage != null || BodyGpuEngine.hasNormalMap(lod))
        val hadMap = m?.hasNormalMap == true
        if (m == null || m.asset !== asset || hadMap != wantTexture) {
            val old = m
            val oldLod = modelLod
            val texture = if (wantTexture) BodyGpuEngine.acquireNormalMap(e, lod, mapImage) else null
            m = BodyGpuModel(e, s, BodyGpuEngine.materials(e, bytes), asset, texture, BodyGpuEngine.blank(e), f)
            model = m
            modelLod = if (texture != null) lod else -1
            picker = BodyPicker(asset)
            frameApplied = f
            styleDirty = true
            old?.dispose()
            if (old?.hasNormalMap == true) BodyGpuEngine.releaseNormalMap(oldLod)
            mapImage = null
        } else if (frameApplied !== f) {
            m.update(f)
            frameApplied = f
        }
        if (styleDirty) {
            val r = GpuStyle.resolve(asset, style, mode)
            resolved = r
            m.apply(r, maps)
            styleDirty = false
        }
    }

    private fun disposeModel() {
        model?.dispose()
        if (model?.hasNormalMap == true) BodyGpuEngine.releaseNormalMap(modelLod)
        model = null
        modelLod = -1
        frameApplied = null
        picker = null
    }

    /** Where the camera stands for the current body, or null before one is shown. */
    fun viewFrame(yaw: Float, pitch: Float, zoom: Float, width: Float, height: Float, focus: Float): BodyViewFrame? {
        val b = frame?.body ?: return null
        return BodyViewFrame.of(b.bbox, yaw, pitch, zoom, width, height, focus)
    }

    /** Aims the lights for [frame] and returns nothing else; called whenever the camera moves. */
    fun aim(frame: BodyViewFrame) = stage.aim(frame)

    /** The parts under pixel ([x], [y]), front-most first. */
    fun pickAll(x: Float, y: Float, width: Float, height: Float, yaw: Float, pitch: Float, zoom: Float, focus: Float): List<BodyPartInfo> {
        val b = frame?.body ?: return emptyList()
        val style = resolved ?: return emptyList()
        val view = BodyViewFrame.of(b.bbox, yaw, pitch, zoom, width, height, focus)
        return picker?.pickAll(b, view, x, y, width, height) { style.pickable(it) }.orEmpty()
    }
}
