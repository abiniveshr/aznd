package com.ashrdev.aznd.ui.common.share

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.ashrdev.aznd.platform.Fs
import com.ashrdev.aznd.platform.androidAppServices
import com.ashrdev.aznd.platform.nowMillis
import com.ashrdev.aznd.ui.decor.DecorStore
import com.ashrdev.aznd.ui.decor.init

/** The store on Android: [context] gives the services and the decor store's full start-up. */
fun FlexPosterStyleStore(context: Context): FlexPosterStyleStore {
    val app = context.applicationContext
    FlexFonts.attach(app)
    return FlexPosterStyleStore(androidAppServices(app)) { DecorStore.init(app) }
}

    /**
     * Reads the picture at [uri], keeps its transparency, brings its longer side down to [FlexPosterStyleFiles.MAX_SIDE] and writes it
     * as a PNG into the folder of poster style [posterStyleId] (which may be a poster style that is not stored yet). Returns the file
     * name to put in [FlexElement.Image.path], or null when the picture cannot be read.
     */
    fun FlexPosterStyleFiles.importPng(context: Context, posterStyleId: String, uri: Uri): String? = runCatching {
        val resolver = context.applicationContext.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= FlexPosterStyleFiles.MAX_SIDE) sample *= 2
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return@runCatching null
        val longer = maxOf(decoded.width, decoded.height)
        val bmp = if (longer > FlexPosterStyleFiles.MAX_SIDE) {
            val k = FlexPosterStyleFiles.MAX_SIDE.toFloat() / longer
            Bitmap.createScaledBitmap(decoded, (decoded.width * k).toInt().coerceAtLeast(1), (decoded.height * k).toInt().coerceAtLeast(1), true)
        } else decoded
        val folder = dir(context.applicationContext.filesDir.path, posterStyleId)
        if (!java.io.File(folder).exists() && !Fs.mkdirs(folder)) return@runCatching null
        val name = "img_${nowMillis().toString(36)}_${(Math.random() * 1296).toInt().toString(36)}.png"
        java.io.FileOutputStream(java.io.File(folder, name)).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        if (bmp !== decoded) decoded.recycle()
        name
    }.getOrNull()
