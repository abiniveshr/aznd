package com.ashrdev.aznd.ui.dashboard

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.font.FontFamily
import com.ashrdev.aznd.ui.common.share.FlexBitmaps
import com.ashrdev.aznd.ui.common.share.FlexFont
import com.ashrdev.aznd.ui.common.share.rememberFlexEnv
import com.ashrdev.aznd.ui.theme.ScreenBakes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import com.ashrdev.aznd.ui.theme.ResolvedFill

/** One of Flex's bundled fonts as a Compose font (its regular face); null = the system font. */
@Composable
expect fun rememberDashFontFamily(font: FlexFont): FontFamily?

/**
 * Keeps the baked pictures of the dashboard's [background] and [tile] fills (patterns) ready while this is
 * in the composition; a null fill needs none.
 */
@Composable
fun DashBakesEffect(background: ResolvedFill?, tile: ResolvedFill?) {
    val owner = remember { Any() }
    val bgId = background?.let { ScreenBakes.idOf(it) }
    val tileId = tile?.let { ScreenBakes.idOf(it) }
    DisposableEffect(bgId, tileId) {
        ScreenBakes.require(owner, setOfNotNull(bgId, tileId))
        onDispose { ScreenBakes.release(owner) }
    }
}

/**
 * Loads the picture at a uri string down to [maxDimension] px and blurs it by [blur] (0..1): null when it can't be
 * read. Runs the work off the main thread.
 */
@Composable
fun rememberBlurredPhotoLoader(): suspend (uri: String, maxDimension: Int, blur: Float) -> ImageBitmap? {
    rememberFlexEnv()
    return { uri, maxDimension, blur ->
        withContext(Dispatchers.IO) {
            FlexBitmaps.load(uri, maxDimension)?.let { FlexBitmaps.blur(it, blur) }
        }
    }
}
