package com.ashrdev.aznd.ui.body3d.gpu

import io.github.erkko68.filament.Engine
import io.github.erkko68.filament.Entity
import io.github.erkko68.filament.EntityInstance
import io.github.erkko68.filament.IndirectLight
import io.github.erkko68.filament.LightManager
import io.github.erkko68.filament.Scene
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** Where the camera stands for one frame, in the body's object space (Z up, the body faces -Y). */
internal class BodyViewFrame(
    val eye: FloatArray,
    val target: FloatArray,
    val forward: FloatArray,
    val right: FloatArray,
    val up: FloatArray,
    val distance: Float,
    val near: Float,
    val far: Float,
    val tanHalfFov: Float
) {
    companion object {
        const val FOV_DEG = 30.0
        private const val FIT_PAD = 1.12f

        /**
         * The orbit camera of the body view: [yaw] and [pitch] in degrees (yaw 0 looks at the front, positive pitch looks
         * from above), [zoom] 1 fits the whole body of [bbox] (minX, minY, minZ, maxX, maxY, maxZ) into a view of
         * [width] x [height]. [focus] is the height it looks at, as a share of the body.
         */
        fun of(bbox: FloatArray, yaw: Float, pitch: Float, zoom: Float, width: Float, height: Float, focus: Float = 0.5f): BodyViewFrame {
            val bodyH = bbox[5] - bbox[2]
            val bodyW = max(bbox[3] - bbox[0], bbox[4] - bbox[1])
            val tanHalf = tan(FOV_DEG * 0.5 * PI / 180.0).toFloat()
            val w = max(width, 1f)
            val h = max(height, 1f)
            val visibleH = max(bodyH * FIT_PAD, bodyW * FIT_PAD * h / w) / zoom.coerceAtLeast(0.05f)
            val dist = visibleH * 0.5f / tanHalf
            val target = floatArrayOf((bbox[0] + bbox[3]) * 0.5f, (bbox[1] + bbox[4]) * 0.5f, bbox[2] + (bbox[5] - bbox[2]) * focus)
            val yr = yaw * (PI / 180.0).toFloat()
            val pr = pitch * (PI / 180.0).toFloat()
            val away = floatArrayOf(-sin(yr) * cos(pr), -cos(yr) * cos(pr), sin(pr))
            val eye = floatArrayOf(target[0] + away[0] * dist, target[1] + away[1] * dist, target[2] + away[2] * dist)
            val forward = floatArrayOf(-away[0], -away[1], -away[2])
            // right = forward x worldUp, up = right x forward
            var rx = forward[1]
            var ry = -forward[0]
            val rl = sqrt(rx * rx + ry * ry).coerceAtLeast(1e-6f)
            rx /= rl
            ry /= rl
            val right = floatArrayOf(rx, ry, 0f)
            val up = floatArrayOf(
                right[1] * forward[2] - right[2] * forward[1],
                right[2] * forward[0] - right[0] * forward[2],
                right[0] * forward[1] - right[1] * forward[0]
            )
            val radius = max(bodyH, bodyW) * 0.7f
            return BodyViewFrame(eye, target, forward, right, up, dist, max(0.05f, dist - radius), dist + radius, tanHalf)
        }
    }
}

/** Anything the stage draws next to the body: skin, clothes, hair. Attached to the stage's scene, detached before the engine goes. */
internal interface BodyStageLayer {
    fun attach(engine: Engine, scene: Scene)

    fun detach()
}

/**
 * The small world around the body: one key and one fill light that stay fixed to the viewer, a spherical-harmonics ambient
 * light, and the layers that put renderables into the scene. Shadows and an image-based light can be switched on here later
 * without touching the body. Main thread only.
 */
internal class BodyStage {
    private var engine: Engine? = null
    private var scene: Scene? = null
    private var key: Entity = 0
    private var fill: Entity = 0
    private var ambient: IndirectLight? = null
    private var ownsAmbient = false
    private val layers = ArrayList<BodyStageLayer>()

    /** Lets the key light cast shadows; the layers' renderables decide for themselves whether they take part. */
    var shadows = false
        set(value) {
            field = value
            val e = engine ?: return
            if (key != 0) e.lightManager.setShadowCaster(e.lightManager.getInstance(key), value)
        }

    fun attach(engine: Engine, scene: Scene) {
        this.engine = engine
        this.scene = scene
        key = light(engine, KEY_LUX)
        fill = light(engine, FILL_LUX)
        scene.addEntity(key)
        scene.addEntity(fill)
        useAmbient(IndirectLight.Builder().irradiance(3, STUDIO_SH).intensity(AMBIENT_LUX).build(engine), owned = true)
        shadows = shadows
        layers.forEach { it.attach(engine, scene) }
    }

    private fun light(engine: Engine, lux: Float): Entity {
        val e = engine.entityManager.create()
        LightManager.Builder(LightManager.Type.DIRECTIONAL).direction(0f, 0f, -1f).color(1f, 1f, 1f).intensity(lux)
            .castShadows(false).build(engine, e)
        return e
    }

    /** Replaces the ambient light, with an image-based one for example; with [owned] the stage destroys it when it is replaced. */
    fun useAmbient(light: IndirectLight, owned: Boolean) {
        val e = engine ?: return
        val s = scene ?: return
        val old = ambient
        s.indirectLight = light
        if (old != null && ownsAmbient) e.destroy(old)
        ambient = light
        ownsAmbient = owned
    }

    fun addLayer(layer: BodyStageLayer) {
        layers += layer
        val e = engine
        val s = scene
        if (e != null && s != null) layer.attach(e, s)
    }

    fun removeLayer(layer: BodyStageLayer) {
        if (layers.remove(layer) && engine != null) layer.detach()
    }

    /** Points the lights the way they have always been set up: relative to the viewer, not to the world. */
    fun aim(frame: BodyViewFrame) {
        val e = engine ?: return
        val lm = e.lightManager
        point(lm, lm.getInstance(key), frame, KEY_TO_LIGHT)
        point(lm, lm.getInstance(fill), frame, FILL_TO_LIGHT)
    }

    private fun point(lm: LightManager, light: EntityInstance, f: BodyViewFrame, toLight: FloatArray) {
        // view space: x right, y up, z towards the viewer; the light travels from the light to the body
        val ox = f.right[0] * toLight[0] + f.up[0] * toLight[1] - f.forward[0] * toLight[2]
        val oy = f.right[1] * toLight[0] + f.up[1] * toLight[1] - f.forward[1] * toLight[2]
        val oz = f.right[2] * toLight[0] + f.up[2] * toLight[1] - f.forward[2] * toLight[2]
        val w = FloatArray(3)
        toWorld(w, 0, -ox, -oy, -oz)
        lm.setDirection(light, w[0], w[1], w[2])
    }

    fun detach() {
        val e = engine ?: return
        val s = scene ?: return
        layers.forEach { it.detach() }
        s.remove(key)
        s.remove(fill)
        e.lightManager.destroy(key)
        e.lightManager.destroy(fill)
        e.entityManager.destroy(key)
        e.entityManager.destroy(fill)
        key = 0
        fill = 0
        val old = ambient
        if (old != null) {
            s.indirectLight = null
            if (ownsAmbient) e.destroy(old)
        }
        ambient = null
        engine = null
        scene = null
    }

    companion object {
        private fun unit(x: Float, y: Float, z: Float): FloatArray {
            val l = sqrt(x * x + y * y + z * z)
            return floatArrayOf(x / l, y / l, z / l)
        }

        val KEY_TO_LIGHT = unit(-0.5f, 0.6f, 0.65f)
        val FILL_TO_LIGHT = unit(0.7f, -0.1f, 0.4f)
        const val KEY_LUX = 80_000f
        const val FILL_LUX = 22_000f
        const val AMBIENT_LUX = 26_000f

        /** Soft studio ambient: a bright top and dim sides, the same for every channel. */
        private val STUDIO_SH: FloatArray = run {
            val sh = floatArrayOf(0.785451f, 0.402526f, 0.460539f, 0.0839773f, 0.0581439f, 0.205268f, 0.09268f, -0.0915337f, -0.00692572f)
            FloatArray(27) { sh[it / 3] }
        }
    }
}
