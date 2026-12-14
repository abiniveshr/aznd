package com.ashrdev.aznd.ui.decor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.graphics.asImageBitmap
import com.ashrdev.aznd.platform.androidAssetPath
import com.ashrdev.aznd.platform.settingsFactory
import kotlin.math.max

/** Android start-up for [DecorStore]: the picture cache and picker permissions first, then the saved decors (once). */
fun DecorStore.init(context: Context) {
    if (initialized) return
    val app = context.applicationContext
    DecorImages.init(app)
    decorChangeListener = { com.ashrdev.aznd.ui.common.share.FlexDecorBridge.changed() }
    init(app.settingsFactory)
}

/** Lets [DecorImages] load "asset:name", "res:name" and content uris through [context]. */
fun DecorImages.init(context: Context) {
    val c = context.applicationContext
    loader = { ref -> decodeDecorImage(c, ref)?.asImageBitmap() }
}

private fun decodeDecorImage(c: Context, ref: String): Bitmap? {
    val opts = BitmapFactory.Options().apply { inSampleSize = 1 }
    fun open(): java.io.InputStream? = when {
        ref.startsWith("asset:") -> c.assets.open(androidAssetPath(ref.removePrefix("asset:")))
        ref.startsWith("res:") -> {
            val id = c.resources.getIdentifier(ref.removePrefix("res:"), "drawable", c.packageName)
            if (id == 0) null else c.resources.openRawResource(id)
        }
        else -> c.contentResolver.openInputStream(Uri.parse(ref))
    }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    open()?.use { BitmapFactory.decodeStream(it, null, bounds) }
    while (max(bounds.outWidth, bounds.outHeight) / opts.inSampleSize > 1024) opts.inSampleSize *= 2
    return open()?.use { BitmapFactory.decodeStream(it, null, opts) }
}
