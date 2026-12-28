package com.ashrdev.aznd.ui.body3d.gpu

import androidx.compose.runtime.Composable
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import com.ashrdev.aznd.platform.AppAssets
import com.ashrdev.aznd.ui.body3d.BodyAsset
import io.github.erkko68.filament.Engine
import io.github.erkko68.filament.Filament
import io.github.erkko68.filament.Material
import io.github.erkko68.filament.Texture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.decodeToImageBitmap

/** The precompiled .filamat files of the body, read once. */
internal class BodyMaterialBytes(
    val lit: ByteArray,
    val fade: ByteArray,
    val fibre: ByteArray,
    val line: ByteArray,
    val depth: ByteArray
) {
    /** For the layer over the muscles; read when it is asked for. */
    val layer: ByteArray by lazy { read("body_layer") }
    val layerFade: ByteArray by lazy { read("body_layer_fade") }

    /** For the layer drawn as skin, and its pores. */
    val skin: ByteArray by lazy { read("body_skin") }
    val hair: ByteArray by lazy { read("body_hair") }

    /** For the looks with flat light, and the outline of the drawn one. */
    val toon: ByteArray by lazy { read("body_toon") }
    val ink: ByteArray by lazy { read("body_ink") }
    val gear: ByteArray by lazy { read("body_gear") }
    val pores: ImageBitmap by lazy { AppAssets.readBytes("body/textures/skin_detail.png").decodeToImageBitmap() }

    /** The tile of muscle bundles: slopes and height. */
    val bundles: ImageBitmap by lazy { AppAssets.readBytes("body/textures/muscle_fibre.png").decodeToImageBitmap() }

    companion object {
        private var cached: BodyMaterialBytes? = null

        fun load(): BodyMaterialBytes = cached ?: BodyMaterialBytes(
            read("body_lit"), read("body_fade"), read("body_fibre"), read("body_line"), read("body_depth")
        ).also { cached = it }

        private fun read(name: String) = AppAssets.readBytes("body/materials/$name.filamat")
    }
}

/** The materials of the body, created on one engine. */
internal class BodyMaterials(private val engine: Engine, private val bytes: BodyMaterialBytes) {
    val lit: Material = build(bytes.lit)
    val fade: Material = build(bytes.fade)
    val fibre: Material = build(bytes.fibre)
    val line: Material = build(bytes.line)
    val depth: Material = build(bytes.depth)
    private var ownLayer: Material? = null
    private var ownLayerFade: Material? = null
    val layer: Material get() = ownLayer ?: build(bytes.layer).also { ownLayer = it }
    val layerFade: Material get() = ownLayerFade ?: build(bytes.layerFade).also { ownLayerFade = it }

    /** Null where the device will not take it: the layer is drawn the plain way then. */
    val skin: Material? by lazy { runCatching { Material.Builder().payload(bytes.skin).build(engine) }.getOrNull().also { ownSkin = it } }
    private var ownSkin: Material? = null

    /** Null like [skin]: the hair stays painted on. */
    val hair: Material? by lazy { runCatching { Material.Builder().payload(bytes.hair).build(engine) }.getOrNull().also { ownHair = it } }
    private var ownHair: Material? = null
    val toon: Material? by lazy { runCatching { Material.Builder().payload(bytes.toon).build(engine) }.getOrNull().also { ownToon = it } }
    private var ownToon: Material? = null
    val ink: Material? by lazy { runCatching { Material.Builder().payload(bytes.ink).build(engine) }.getOrNull().also { ownInk = it } }
    private var ownInk: Material? = null
    val gear: Material? by lazy { runCatching { Material.Builder().payload(bytes.gear).build(engine) }.getOrNull().also { ownGear = it } }
    private var ownGear: Material? = null

    private fun build(data: ByteArray): Material =
        checkNotNull(Material.Builder().payload(data).build(engine)) { "body material payload rejected" }

    fun dispose() {
        engine.destroy(lit)
        engine.destroy(fade)
        engine.destroy(fibre)
        engine.destroy(line)
        engine.destroy(depth)
        ownLayer?.let(engine::destroy)
        ownLayerFade?.let(engine::destroy)
        ownSkin?.let(engine::destroy)
        ownHair?.let(engine::destroy)
        ownToon?.let(engine::destroy)
        ownInk?.let(engine::destroy)
        ownGear?.let(engine::destroy)
    }
}

/**
 * The one Filament engine all body views of the process share, with what is shared along with it: the materials and the
 * normal maps. Everything is used on the UI thread only. The engine goes away a little after the last view lets go of it,
 * so that views of one screen that are replaced by another do not tear it down and build it again.
 */
internal object BodyGpuEngine {
    private var engine: Engine? = null
    private var materials: BodyMaterials? = null
    private val maps = HashMap<Int, SharedTexture>()
    private var blank: Texture? = null
    private var pores: Texture? = null
    private var bundles: Texture? = null
    private var parked: BodyGpuModel? = null
    private var refs = 0
    private var failed = false
    private var teardown: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private class SharedTexture(val texture: Texture, var refs: Int)

    /** The engine, or null when Filament cannot start here; the caller must later [release] after a non-null result. */
    fun acquire(): Engine? {
        if (failed) return null
        teardown?.cancel()
        teardown = null
        var e = engine
        if (e == null) {
            e = try {
                Filament.init()
                // the skin is lit by more than one directional light; the other looks only ever have one in the scene
                Engine.Builder().backend(Engine.Backend.DEFAULT).config(Engine.Config().apply { enableMultipleDirectionalLights = true }).build()
            } catch (t: Throwable) {
                println("body3d: filament engine failed: ${t.message}")
                null
            }
            if (e == null) {
                failed = true
                return null
            }
            engine = e
        }
        refs++
        return e
    }

    fun release() {
        if (--refs > 0) return
        teardown?.cancel()
        teardown = scope.launch {
            delay(TEARDOWN_DELAY_MS)
            if (refs == 0) destroy()
        }
    }

    private fun destroy() {
        val e = engine ?: return
        parked?.dispose()
        parked = null
        maps.values.forEach { e.destroy(it.texture) }
        maps.clear()
        blank?.let { e.destroy(it) }
        blank = null
        pores?.let { e.destroy(it) }
        pores = null
        bundles?.let { e.destroy(it) }
        bundles = null
        materials?.dispose()
        materials = null
        Engine.destroy(e)
        engine = null
    }

    fun materials(engine: Engine, bytes: BodyMaterialBytes): BodyMaterials =
        materials ?: BodyMaterials(engine, bytes).also { materials = it }

    /** A 1x1 texture for materials that have no normal map to sample. */
    fun blank(engine: Engine): Texture = blank ?: BodyTextures.solid(engine).also { blank = it }

    fun skinDetail(engine: Engine, bytes: BodyMaterialBytes): Texture = pores ?: BodyTextures.fromImage(engine, bytes.pores).also { pores = it }

    fun muscleBundles(engine: Engine, bytes: BodyMaterialBytes): Texture = bundles ?: BodyTextures.fromImage(engine, bytes.bundles).also { bundles = it }

    fun hasNormalMap(lod: Int): Boolean = maps.containsKey(lod)

    /**
     * The normal map of a level of detail, counted; give it back with [releaseNormalMap]. It is uploaded from [image] the first
     * time; null when there is neither a texture nor an image.
     */
    fun acquireNormalMap(engine: Engine, lod: Int, image: ImageBitmap?): Texture? {
        val shared = maps[lod] ?: image?.let { SharedTexture(BodyTextures.fromImage(engine, it), 0).also { s -> maps[lod] = s } } ?: return null
        shared.refs++
        return shared.texture
    }

    fun releaseNormalMap(lod: Int) {
        val shared = maps[lod] ?: return
        shared.refs--
    }

    /** Keeps the body of a view that went away on the GPU for the next one; the one kept before goes. */
    fun park(model: BodyGpuModel) {
        model.park()
        parked?.dispose()
        parked = model
    }

    /** The kept body if it is the model of [asset], for the caller to use from now on. */
    fun takeParked(asset: BodyAsset): BodyGpuModel? {
        val m = parked?.takeIf { it.asset.sameModel(asset) } ?: return null
        parked = null
        return m
    }

    private const val TEARDOWN_DELAY_MS = 60_000L
}

/** Holds a reference on the shared engine for as long as it is remembered. */
internal class BodyEngineLease : RememberObserver {
    val engine: Engine? = BodyGpuEngine.acquire()
    private var held = engine != null

    override fun onRemembered() {}

    override fun onForgotten() = drop()

    override fun onAbandoned() = drop()

    private fun drop() {
        if (held) {
            held = false
            BodyGpuEngine.release()
        }
    }
}

/** The shared Filament engine for this composition, or null when Filament is not available (the CPU renderer takes over). */
@Composable
internal fun rememberBodyEngine(): Engine? = remember { BodyEngineLease() }.engine
