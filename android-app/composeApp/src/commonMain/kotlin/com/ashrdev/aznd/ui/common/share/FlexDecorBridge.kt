package com.ashrdev.aznd.ui.common.share

import androidx.compose.ui.graphics.Canvas
import com.ashrdev.aznd.platform.restoreToCount
import com.ashrdev.aznd.platform.saveForRestore
import com.ashrdev.aznd.ui.decor.Decor
import com.ashrdev.aznd.ui.decor.DecorEnv
import com.ashrdev.aznd.ui.decor.DecorLayer
import com.ashrdev.aznd.ui.decor.DecorRender
import com.ashrdev.aznd.ui.decor.DecorRole
import com.ashrdev.aznd.ui.decor.DecorScreens
import com.ashrdev.aznd.ui.decor.DecorStore
import com.ashrdev.aznd.ui.decor.DecorTypes
import kotlin.concurrent.Volatile

/**
 * Flex on the shared decor engine: a poster style names a [Decor] ([FlexPosterStyle.decorId]); the poster is the screen
 * [DecorScreens.FLEX_POSTER] and each card type is an element type ("flex.<TYPE>"), so the decorations are drawn by
 * the same code as the app's, with the poster's own colours standing in for the theme roles.
 */
internal object FlexDecorBridge {
    /** Called when a decor is saved: posters that use it are drawn again with the new decorations. */
    fun changed() = FlexPosterStyleRuntime.invalidate(null)

    /** A decor being edited: posters drawn for a preview use it instead of the saved one of the same id. */
    @Volatile var draft: Decor? = null

    fun decorOf(id: String?): Decor? = (draft?.takeIf { it.id == id } ?: DecorStore.byId(id))?.takeIf { it.decorations.isNotEmpty() }

    /** The poster's colours as the theme roles of the engine. */
    fun env(theme: FlexThemeColors, face: FlexTypeface?): DecorEnv = DecorEnv({ role ->
        when (role) {
            DecorRole.PRIMARY, DecorRole.TERTIARY, DecorRole.HIGHLIGHT -> theme.accent
            DecorRole.SECONDARY -> (theme.text and 0xFFFFFF) or (0xB0 shl 24)
            DecorRole.TEXT -> theme.text
            DecorRole.SURFACE -> theme.panel
            DecorRole.OUTLINE -> (theme.text and 0xFFFFFF) or (0x80 shl 24)
            DecorRole.ERROR -> 0xFFE5484D.toInt()
        }
    }, face, 1080f / 420f)

    /** Draws the decor's decorations of the poster and of every card shown: [front] true over the content, false under it. */
    fun draw(canvas: Canvas, decor: Decor, front: Boolean, spec: FlexSpec, plan: FlexPlan, poses: FlexPoses?, env: DecorEnv) {
        val layer = if (front) DecorLayer.FRONT else DecorLayer.BEHIND
        val screen = DecorScreens.FLEX_POSTER
        val poster = decor.forElement(screen, DecorTypes.POSTER).filter { it.layer == layer }
        if (poster.isNotEmpty()) DecorRender.draw(canvas, env, poster, plan.width, plan.height, spec.style.cardRadius.toFloat())
        for (box in plan.boxes) {
            val b = spec.blocks.firstOrNull { it.id == box.id } ?: continue
            if (box.id == poses?.heldId) continue
            val list = decor.forElement(screen, DecorTypes.flexKey(b.type)).filter { it.layer == layer }
            if (list.isEmpty()) continue
            val o = poses?.offsets?.get(box.id)
            val sv = canvas.saveForRestore()
            canvas.translate(box.left + (o?.dx ?: 0f), box.top + (o?.dy ?: 0f))
            DecorRender.draw(canvas, env, list, box.width, box.height, spec.style.panelRadius.toFloat())
            canvas.restoreToCount(sv)
        }
    }
}
