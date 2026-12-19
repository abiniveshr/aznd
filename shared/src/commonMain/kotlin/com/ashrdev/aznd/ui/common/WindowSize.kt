package com.ashrdev.aznd.ui.common

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Material 3 window width breakpoints: Compact < 600dp, Medium < 840dp, Expanded >= 840dp. */
enum class WidthClass { Compact, Medium, Expanded }

/** The width class of the window (from [configuredScreenWidthDp], so it follows desktop resizes and Android multi-window). */
@Composable
fun windowWidthClass(): WidthClass = widthClassOf(configuredScreenWidthDp())

/** Smallest side of the window in dp at which a device counts as a large device (a tablet). */
const val LARGE_DEVICE_MIN_DP = 600

/**
 * Whether this is a large device: a desktop ([alwaysWideLayout]) or a tablet, i.e. the smaller side of the window
 * is at least [LARGE_DEVICE_MIN_DP]. It decides the richer dashboard defaults and the 12-column dashboard grid.
 */
@Composable
fun isLargeDevice(): Boolean =
    alwaysWideLayout || minOf(configuredScreenWidthDp(), configuredScreenHeightDp()) >= LARGE_DEVICE_MIN_DP

/** Maps a width in dp to its [WidthClass]. */
fun widthClassOf(widthDp: Int): WidthClass = when {
    widthDp < 600 -> WidthClass.Compact
    widthDp < 840 -> WidthClass.Medium
    else -> WidthClass.Expanded
}

/** Caps single-column list / form content at a readable 840dp and centres it; a no-op below that width. */
fun Modifier.readableWidth(): Modifier =
    this.fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = 840.dp)
