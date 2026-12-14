package com.ashrdev.aznd.ui.common.share

import androidx.compose.ui.graphics.ImageBitmap
import android.content.Context
import android.content.res.AssetManager
import android.graphics.Typeface
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.ashrdev.aznd.platform.androidAppServices
import com.ashrdev.aznd.platform.androidAssetPath
import com.ashrdev.aznd.ui.decor.DecorStore
import com.ashrdev.aznd.ui.decor.init
import java.util.concurrent.ConcurrentHashMap

// Android typefaces for FlexFont.

/** Loads and caches the bundled fonts. [attach] is called once with any context before a card is drawn. */
actual object FlexFonts {
    @Volatile
    private var assets: AssetManager? = null
    private val cache = ConcurrentHashMap<String, Typeface>()
    private val system = ConcurrentHashMap<Int, Typeface>()

    /** The application context of the last [attach]: lets the content loader reach the app's data without a screen handing it over. */
    @Volatile
    internal var appContext: Context? = null
        private set

    fun attach(context: Context) {
        val app = context.applicationContext
        // The last attach wins, as appContext always did: services follow the current application.
        if (FlexEnv.services == null || appContext !== app) FlexEnv.services = androidAppServices(app)
        appContext = app
        FlexEnv.ensureDecor = { DecorStore.init(app) }
        if (assets == null) assets = app.assets
    }

    private fun systemFace(font: FlexFont, bold: Boolean): Typeface = when (font) {
        FlexFont.SANS -> Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
        FlexFont.CONDENSED -> Typeface.create("sans-serif-condensed", if (bold) Typeface.BOLD else Typeface.NORMAL)
        FlexFont.SERIF -> Typeface.create("serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
        FlexFont.MONO -> Typeface.create("monospace", if (bold) Typeface.BOLD else Typeface.NORMAL)
        FlexFont.HEAVY -> Typeface.create(if (bold) "sans-serif-black" else "sans-serif-medium", Typeface.NORMAL)
        FlexFont.LIGHT -> Typeface.create(if (bold) "sans-serif-medium" else "sans-serif-light", Typeface.NORMAL)
        else -> load(font, bold) ?: systemFace(FlexFont.SANS, bold)
    }

    /** [FlexFont.face] with the system faces kept too, so a draw does not build them again. */
    internal actual fun face(font: FlexFont, bold: Boolean): FlexTypeface {
        if (font.asset == null) return system.getOrPut(font.ordinal * 2 + (if (bold) 1 else 0)) { systemFace(font, bold) }
        return load(font, bold) ?: face(FlexFont.SANS, bold)
    }

    internal actual fun load(font: FlexFont, bold: Boolean): FlexTypeface? {
        val am = assets ?: return null
        val path = androidAssetPath((if (bold) font.boldAsset else null) ?: font.asset ?: return null)
        val key = "$path|$bold"
        cache[key]?.let { return it }
        val face = runCatching {
            if (font.variable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Typeface.Builder(am, path)
                    .setFontVariationSettings(if (bold) "'wght' 700" else "'wght' 400")
                    .build()
            } else {
                Typeface.createFromAsset(am, path)
            }
        }.getOrNull() ?: return null
        cache[key] = face
        return face
    }
}

@Composable
actual fun rememberFlexEnv() {
    val context = LocalContext.current
    remember(context) { FlexFonts.attach(context) }
}

/** [FlexSampleContent.load] for callers that have a context: it sets Flex up from it first. */
suspend fun FlexSampleContent.load(context: Context): FlexContent {
    FlexFonts.attach(context)
    return load()
}

/** [FlexBitmaps.load] for callers that have a [Context] (the photo loader needs the app attached first). */
internal fun FlexBitmaps.load(context: Context, uri: String, maxDimension: Int): ImageBitmap? {
    FlexFonts.attach(context)
    return load(uri, maxDimension)
}
