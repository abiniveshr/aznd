package com.ashrdev.aznd.ui.common.share

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import com.ashrdev.aznd.platform.androidAppServices

// Android-only entry points of the shared Flex code for callers that have a Context (background work, tests).

/** The preset store for an Android context: Flex is attached to the application first, as the screens do. */
fun FlexPresetStore(context: Context): FlexPresetStore {
    val app = context.applicationContext
    FlexFonts.attach(app)
    return FlexPresetStore(androidAppServices(app))
}

/** [styleEdLoadSample] for a caller with a context: it sets Flex up from it first. */
internal suspend fun styleEdLoadSample(context: Context): StyleEdSample {
    FlexFonts.attach(context)
    return styleEdLoadSample()
}

/** The rendered preview as an android bitmap. */
internal val StyleEdFrame.bitmap: Bitmap get() = image.asAndroidBitmap()
