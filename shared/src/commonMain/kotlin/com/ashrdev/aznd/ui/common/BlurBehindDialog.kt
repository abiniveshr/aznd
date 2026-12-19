package com.ashrdev.aznd.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Blurs and dims whatever is behind the dialog this is placed in. The blur is done by the window
 * compositor (Android 12+, when the device allows it), so it costs nothing in Compose: no
 * re-drawing the page, no extra layers.
 *
 * [dim] is the darkness behind the dialog when the blur is on. Where blur isn't available the
 * normal dim is left exactly as it was, unless [dimWithoutBlur] is given: a blur hides the page's
 * text, a plain dim doesn't, so full-screen viewers pass a darker value to cover for it.
 */
@Composable
fun BlurBehindDialog(
    radius: Dp = 10.dp,
    dim: Float = 0.25f,
    dimWithoutBlur: Float? = null
) {
    BlurBehindEffect(radius, dim, dimWithoutBlur)
}
