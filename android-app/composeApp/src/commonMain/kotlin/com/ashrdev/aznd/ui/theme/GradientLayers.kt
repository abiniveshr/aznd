package com.ashrdev.aznd.ui.theme

import androidx.compose.ui.graphics.BlendMode

/*
 * Blend modes of fill layers for both drawing paths: android.graphics (bakes, Flex painter) and Compose (live surfaces).
 * The Porter-Duff set has multiply, screen, overlay, darken and lighten on every API level; the rest (soft light, hard light,
 * dodge, burn) needs API 29, and falls back to the nearest older mode below it.
 */

fun FillBlend.compose(): BlendMode = when (this) {
    FillBlend.NORMAL -> BlendMode.SrcOver
    FillBlend.MULTIPLY -> BlendMode.Multiply
    FillBlend.SCREEN -> BlendMode.Screen
    FillBlend.OVERLAY -> BlendMode.Overlay
    FillBlend.SOFT_LIGHT -> BlendMode.Softlight
    FillBlend.HARD_LIGHT -> BlendMode.Hardlight
    FillBlend.DARKEN -> BlendMode.Darken
    FillBlend.LIGHTEN -> BlendMode.Lighten
    FillBlend.DODGE -> BlendMode.ColorDodge
    FillBlend.BURN -> BlendMode.ColorBurn
}

/**
 * The blend a bake draws a layer with: [compose] where the extra modes (soft light, hard light, dodge, burn) draw as they
 * should (Android 10+, desktop), else the nearest of the older Porter-Duff modes below them.
 */
fun FillBlend.bake(): BlendMode = if (advancedBlendSupported) compose() else when (this) {
    FillBlend.BURN -> BlendMode.Multiply
    FillBlend.DODGE -> BlendMode.Screen
    FillBlend.SOFT_LIGHT, FillBlend.HARD_LIGHT -> BlendMode.Overlay
    else -> compose()
}
