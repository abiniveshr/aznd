package com.ashrdev.aznd.ui.common

import androidx.compose.runtime.Composable

/** The two ways to get an image: [camera] takes a new photo, [files] picks one from storage. Both end in the crop screen. */
class ImageSources(val camera: () -> Unit, val files: () -> Unit)

/**
 * The platform's image sources (Android: camera and file-picker launchers, then the UCrop screen). The cropped image's
 * uri string goes to [onImagePicked].
 */
@Composable
expect fun rememberImageSources(
    aspect: Pair<Float, Float>?,
    outputWidth: Int,
    outputHeight: Int,
    onImagePicked: (String) -> Unit
): ImageSources
