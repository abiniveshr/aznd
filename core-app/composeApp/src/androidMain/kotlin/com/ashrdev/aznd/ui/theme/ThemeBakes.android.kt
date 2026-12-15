package com.ashrdev.aznd.ui.theme

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import android.view.View
import com.ashrdev.aznd.platform.androidAppServices
import com.ashrdev.aznd.platform.settingsFactory
import com.ashrdev.aznd.ui.common.share.FLEX_MENU_SCREENS
import com.ashrdev.aznd.ui.common.share.FlexPresetStore
import com.ashrdev.aznd.ui.common.share.FlexSpec
import com.ashrdev.aznd.ui.common.share.flexBuiltInBlueprint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What the bakes ask of Android. */
private class AndroidBakePlatform(private val app: Context) : BakePlatform {
    override fun systemDark(): Boolean {
        val ui = app.resources.configuration.uiMode
        return (ui and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    }

    override fun dynamicCardArgb(dark: Boolean): Int {
        val scheme = if (dark) dynamicDarkColorScheme(app) else dynamicLightColorScheme(app)
        return scheme.surfaceVariant.toArgb()
    }
}

private fun addFlexTiles(out: MutableCollection<PatternBake.TileKey>, spec: FlexSpec) {
    PatternBake.addTiles(out, spec.style.bgPatterns, false)
    PatternBake.addTiles(out, spec.style.panelFill.patterns, false)
}

/**
 * The bakes for Android: the shared [AppThemeBakes], with the Flex presets' pattern tiles counted as in use (so a sweep
 * keeps the tiles a Flex card draws with).
 */
fun androidThemeBakes(context: Context): ThemeBakes {
    val app = context.applicationContext
    PatternBake.otherTiles = { out ->
        // Every preset, which includes the ones assigned to screens (what sharing from a screen lists).
        val store = FlexPresetStore(app)
        for (preset in store.all()) {
            addFlexTiles(out, preset.spec)
            for (old in preset.history) addFlexTiles(out, old)
        }
        // A screen with nothing assigned: its built-in blueprint is still baked (the built-in preset can be assigned again).
        for (source in FLEX_MENU_SCREENS) if (store.flaggedFor(source).isEmpty()) addFlexTiles(out, flexBuiltInBlueprint(source))
    }
    return AppThemeBakes(androidAppServices(app).files, app.settingsFactory, AndroidBakePlatform(app))
}

private const val CAPTURE_SCALE = 0.25f
private const val BLUR_RADIUS = 6
private const val BLUR_PASSES = 3

@Composable
actual fun rememberBackdropCapture(): BackdropCapture {
    val view = LocalView.current
    return androidx.compose.runtime.remember(view) {
        object : BackdropCapture {
            override fun capture(): Any? = captureView(view)
            override suspend fun blur(shot: Any): ImageBitmap? =
                withContext(Dispatchers.Default) { boxBlur(shot as Bitmap, BLUR_RADIUS, BLUR_PASSES) }?.asImageBitmap()
        }
    }
}

private fun captureView(view: View): Bitmap? = try {
    val w = (view.width * CAPTURE_SCALE).toInt()
    val h = (view.height * CAPTURE_SCALE).toInt()
    if (w <= 0 || h <= 0) {
        null
    } else {
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        canvas.scale(CAPTURE_SCALE, CAPTURE_SCALE)
        view.draw(canvas)
        bitmap
    }
} catch (e: Throwable) {
    null
}

private fun boxBlur(src: Bitmap, radius: Int, passes: Int): Bitmap? = try {
    val w = src.width
    val h = src.height
    var a = IntArray(w * h)
    var b = IntArray(w * h)
    src.getPixels(a, 0, w, 0, 0, w, h)
    repeat(passes) {
        blurPass(a, b, w, h, radius, true)
        blurPass(b, a, w, h, radius, false)
    }
    Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { it.setPixels(a, 0, w, 0, 0, w, h) }
} catch (e: Throwable) {
    null
}

private fun blurPass(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int, horizontal: Boolean) {
    val n = if (horizontal) w else h
    val lines = if (horizontal) h else w
    val step = if (horizontal) 1 else w
    val span = 2 * r + 1
    for (line in 0 until lines) {
        val base = if (horizontal) line * w else line
        var sa = 0
        var sr = 0
        var sg = 0
        var sb = 0
        for (k in -r..r) {
            val p = src[base + k.coerceIn(0, n - 1) * step]
            sa += p ushr 24
            sr += (p shr 16) and 0xFF
            sg += (p shr 8) and 0xFF
            sb += p and 0xFF
        }
        for (i in 0 until n) {
            dst[base + i * step] = ((sa / span) shl 24) or ((sr / span) shl 16) or ((sg / span) shl 8) or (sb / span)
            val out = src[base + (i - r).coerceAtLeast(0) * step]
            val inn = src[base + (i + r + 1).coerceAtMost(n - 1) * step]
            sa += (inn ushr 24) - (out ushr 24)
            sr += ((inn shr 16) and 0xFF) - ((out shr 16) and 0xFF)
            sg += ((inn shr 8) and 0xFF) - ((out shr 8) and 0xFF)
            sb += (inn and 0xFF) - (out and 0xFF)
        }
    }
}
