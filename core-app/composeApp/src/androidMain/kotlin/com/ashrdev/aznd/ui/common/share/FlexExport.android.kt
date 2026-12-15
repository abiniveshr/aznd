package com.ashrdev.aznd.ui.common.share

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.core.content.FileProvider
import com.ashrdev.aznd.ui.common.PhotoStore
import java.io.File

// The Android side of FlexExport: files as java.io.File, content uris through the FileProvider, the share sheet and the clipboard.

/** [FlexExport.write] for a caller with a context; returns the file. */
fun FlexExport.write(context: Context, bitmap: ImageBitmap, format: FlexImageFormat): File? {
    FlexFonts.attach(context)
    return write(bitmap, format)?.let(::File)
}

/** [FlexExport.newFile] for a caller with a context; returns the file. */
fun FlexExport.newFile(context: Context, extension: String): File? {
    FlexFonts.attach(context)
    return newFile(extension)?.let(::File)
}

/** A FileProvider uri for a file made by [write]. */
fun FlexExport.uriOf(context: Context, file: File): Uri = FileProvider.getUriForFile(context, PhotoStore.authority(context), file)

fun FlexExport.writePng(context: Context, bitmap: ImageBitmap): Uri? =
    write(context, bitmap, FlexImageFormat.PNG)?.let { runCatching { uriOf(context, it) }.getOrNull() }

fun FlexExport.share(context: Context, uri: Uri) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = context.contentResolver.getType(uri)
            ?: if (uri.toString().endsWith(".mp4")) "video/mp4" else "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri("", uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Share").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

/** Puts the picture at [uri] on the clipboard (as a content uri, so apps that take pictures can paste it). */
fun FlexExport.copyToClipboard(context: Context, uri: Uri) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newUri(context.contentResolver, "Poster", uri))
}
