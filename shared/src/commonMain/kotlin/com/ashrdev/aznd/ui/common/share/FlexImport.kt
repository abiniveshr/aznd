package com.ashrdev.aznd.ui.common.share

import androidx.compose.runtime.Composable

// Bringing a picture from the device into Flex without the crop screen (the decorations of a poster style).

/** The platform's "pick an image file" chooser (no crop); the chosen file's uri string goes to [onPicked]. Call the returned function to open it. */
@Composable
expect fun rememberFlexImagePicker(onPicked: (String) -> Unit): () -> Unit

/**
 * Reads the picture at [uri], keeps its transparency, brings its longer side down to [FlexPosterStyleFiles.MAX_SIDE] and writes it
 * as a PNG into the folder of poster style [posterStyleId] (which may be a poster style that is not stored yet). Returns the file
 * name to put in [FlexElement.Image.path], or null when the picture cannot be read. Call off the main thread.
 */
expect fun importFlexPosterStylePng(posterStyleId: String, uri: String): String?
