package com.ashrdev.aznd.ui.common

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
actual fun rememberTextDocuments(
    onSaveTarget: (write: suspend (String) -> Unit) -> Unit,
    onOpenSource: (read: suspend () -> String) -> Unit
): TextDocuments {
    val context = LocalContext.current
    val saveTarget by rememberUpdatedState(onSaveTarget)
    val openSource by rememberUpdatedState(onOpenSource)
    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            saveTarget { text ->
                withContext(Dispatchers.IO) {
                    val stream = context.contentResolver.openOutputStream(uri, "wt") ?: throw IllegalStateException("Could not open the file")
                    stream.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                }
            }
        }
    }
    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            openSource {
                withContext(Dispatchers.IO) {
                    val stream = context.contentResolver.openInputStream(uri) ?: throw DocumentOpenException("Could not open the file.")
                    stream.use { String(it.readBytes(), Charsets.UTF_8) }
                }
            }
        }
    }
    return remember {
        TextDocuments(
            saveAs = { name -> saveLauncher.launch(name) },
            open = { openLauncher.launch(arrayOf("*/*")) }
        )
    }
}
