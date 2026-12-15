package com.ashrdev.aznd.ui.common

import androidx.compose.runtime.Composable

/** The chosen file could not be opened. */
class DocumentOpenException(message: String) : Exception(message)

/** The platform's "save as" and "open" file dialogs for small JSON text files. */
class TextDocuments(
    /** Opens the save dialog with [suggestedName]; the chosen file arrives as `onSaveTarget`. */
    val saveAs: (suggestedName: String) -> Unit,
    /** Opens the file chooser; the chosen file arrives as `onOpenSource`. */
    val open: () -> Unit
)

/**
 * Save-as / open dialogs for JSON text files (UTF-8). When the person picks a file, [onSaveTarget] gets a function
 * that writes a text into it (replacing what was there; throws if it can't), or [onOpenSource] gets a function that
 * reads the whole file (throws [DocumentOpenException] if it can't be opened). Both do their file work off the main thread.
 */
@Composable
expect fun rememberTextDocuments(
    onSaveTarget: (write: suspend (String) -> Unit) -> Unit,
    onOpenSource: (read: suspend () -> String) -> Unit
): TextDocuments
