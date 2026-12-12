package com.ashrdev.aznd.ui.decor

import android.graphics.Typeface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.layout
import kotlin.math.max
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.ui.theme.LocalAzndStyle

/** The drawing environment of the current theme: colours per role, the theme's font. */
@Composable
fun rememberDecorEnv(): DecorEnv {
    val cs = MaterialTheme.colorScheme
    val st = LocalAzndStyle.current
    val ff = MaterialTheme.typography.bodyMedium.fontFamily
    val resolver = LocalFontFamilyResolver.current
    val tf = remember(ff, resolver) { runCatching { resolver.resolve(ff, FontWeight.Normal, FontStyle.Normal, FontSynthesis.All).value as? Typeface }.getOrNull() }
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    return remember(cs, st.highlight, st.outline, st.card, tf, density) {
        DecorEnv({ role ->
            when (role) {
                DecorRole.PRIMARY -> cs.primary
                DecorRole.SECONDARY -> cs.secondary
                DecorRole.TERTIARY -> cs.tertiary
                DecorRole.TEXT -> cs.onSurface
                DecorRole.SURFACE -> st.card
                DecorRole.HIGHLIGHT -> st.highlight
                DecorRole.OUTLINE -> st.outline
                DecorRole.ERROR -> cs.error
            }.toArgb()
        }, tf, density)
    }
}

/** The decor that applies now: a preview override, else the active one. */
@Composable
fun currentDecor(): Decor = LocalDecorOverride.current ?: DecorStore.active.collectAsState().value

/**
 * Marks a shared element as decoratable: draws the active decor's decorations for ([currentScreenId], [type]) over it (or, with
 * [behind], under its content) and records the pair for the editor's scope list. [corner] is the element's corner radius
 * (decorations clipped to the element follow it). Nothing is drawn and nothing is allocated while the decor has none for this element.
 * With [reserve] (bars) the element grows by whatever its decorations hang past its top or bottom edge, so they sit in a band of
 * their own and never cover the content next to the bar.
 */
@Composable
fun Modifier.decorated(type: String, corner: Dp = 0.dp, behind: Boolean = false, reserve: Boolean = false, vertical: Boolean = false): Modifier {
    val screen = currentScreenId()
    remember(screen, type) { DecorRegistry.record(screen, type) }
    val decor = currentDecor()
    val list = remember(decor, screen, type, behind) {
        decor.forElement(screen, type).filter { (it.layer == DecorLayer.BEHIND) == behind }
    }
    if (list.isEmpty()) return this
    val env = rememberDecorEnv()
    val version = if (list.any { it.kind == DecorKind.IMAGE }) DecorImages.version.collectAsState().value else 0
    val cornerPx = with(androidx.compose.ui.platform.LocalDensity.current) { corner.toPx() }
    if (vertical) return this.drawWithContent {
        drawContent()
        if (!behind) drawIntoCanvas {
            val c = it.nativeCanvas
            val sv = c.save()
            // A bar of (rail height) x (rail width): its x runs up the rail, its y runs right from the rail's left edge.
            c.translate(0f, size.height)
            c.rotate(-90f)
            DecorRender.draw(c, env, list, size.height, size.width, cornerPx)
            c.restoreToCount(sv)
        }
        version.hashCode()
    }
    val band = if (reserve && !behind) Modifier.layout { m, c ->
        val p = m.measure(c)
        var up = 0f; var down = 0f
        for (d in list) {
            if (d.clip) continue
            val b = DecorRender.boxOf(d, env, p.width.toFloat(), p.height.toFloat())
            up = max(up, -b[1]); down = max(down, b[1] + b[3] - p.height)
        }
        val u = up.roundToInt(); val dn = down.roundToInt()
        layout(p.width, (p.height + u + dn).coerceIn(c.minHeight, c.maxHeight)) { p.place(0, u) }
    } else Modifier
    return this.then(band).drawWithContent {
        if (behind) drawIntoCanvas { DecorRender.draw(it.nativeCanvas, env, list, size.width, size.height, cornerPx) }
        drawContent()
        if (!behind) drawIntoCanvas { DecorRender.draw(it.nativeCanvas, env, list, size.width, size.height, cornerPx) }
        version.hashCode()
    }
}

/** True when the current decor has decorations behind the content of this element (so a component can paint its own fill before them). */
@Composable
fun hasDecorBehind(type: String): Boolean {
    val screen = currentScreenId()
    val decor = currentDecor()
    return remember(decor, screen, type) { decor.hasBehind(screen, type) }
}
