package com.ashrdev.aznd.ui.theme

import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.IntSize

data class BakeLayer(val layer: GradientLayer, val slot: Int)

data class BakeId(val patterns: List<PatternSpec>, val solid: Int?, val gradient: GradientSpec?, val layers: List<BakeLayer> = emptyList())

data class BakeSize(val width: Int, val height: Int, val density: Float)

val LocalFillField: ProvidableCompositionLocal<IntSize> = compositionLocalOf { IntSize.Zero }
