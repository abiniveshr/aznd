package com.ashrdev.aznd.ui.common.share

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.ashrdev.aznd.ui.decor.Decor

/** A small sample poster that wears [decor] ([FlexPosterSample] with its default poster style). */
@Composable
fun FlexPosterSampleHost(decor: Decor?, dark: Boolean, modifier: Modifier = Modifier) = FlexPosterSample(decor, dark, modifier)
