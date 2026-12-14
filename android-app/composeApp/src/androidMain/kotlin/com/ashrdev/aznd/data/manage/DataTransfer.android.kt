package com.ashrdev.aznd.data.manage

import android.content.ContentResolver
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Reading and writing an export file through an Android Uri.

suspend fun DataTransfer.write(resolver: ContentResolver, uri: Uri, text: String) = withContext(Dispatchers.IO) {
    val stream = resolver.openOutputStream(uri, "wt") ?: throw IllegalStateException("Could not open the file")
    stream.use { it.write(text.toByteArray(Charsets.UTF_8)) }
}

suspend fun DataTransfer.read(resolver: ContentResolver, uri: Uri): String = withContext(Dispatchers.IO) {
    val stream = resolver.openInputStream(uri) ?: throw ImportFormatException("Could not open the file.")
    stream.use { String(it.readBytes(), Charsets.UTF_8) }
}
