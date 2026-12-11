package com.ashrdev.aznd.ui.theme

import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.os.Build
import androidx.compose.ui.graphics.BlendMode

/*
 * Blend modes of fill layers for both drawing paths: android.graphics (bakes, Flex painter) and Compose (live surfaces).
 * The Porter-Duff set has multiply, screen, overlay, darken and lighten on every API level; the rest (soft light, hard light,
 * dodge, burn) needs API 29, and falls back to the nearest older mode below it.
 */

/** Sets [paint]'s blend to [blend]. */
fun applyBlend(paint: Paint, blend: FillBlend) {
    if (Build.VERSION.SDK_INT >= 29) {
        paint.blendMode = when (blend) {
            FillBlend.NORMAL -> android.graphics.BlendMode.SRC_OVER
            FillBlend.MULTIPLY -> android.graphics.BlendMode.MULTIPLY
            FillBlend.SCREEN -> android.graphics.BlendMode.SCREEN
            FillBlend.OVERLAY -> android.graphics.BlendMode.OVERLAY
            FillBlend.SOFT_LIGHT -> android.graphics.BlendMode.SOFT_LIGHT
            FillBlend.HARD_LIGHT -> android.graphics.BlendMode.HARD_LIGHT
            FillBlend.DARKEN -> android.graphics.BlendMode.DARKEN
            FillBlend.LIGHTEN -> android.graphics.BlendMode.LIGHTEN
            FillBlend.DODGE -> android.graphics.BlendMode.COLOR_DODGE
            FillBlend.BURN -> android.graphics.BlendMode.COLOR_BURN
        }
    } else {
        val mode = when (blend) {
            FillBlend.NORMAL -> PorterDuff.Mode.SRC_OVER
            FillBlend.MULTIPLY, FillBlend.BURN -> PorterDuff.Mode.MULTIPLY
            FillBlend.SCREEN, FillBlend.DODGE -> PorterDuff.Mode.SCREEN
            FillBlend.OVERLAY, FillBlend.SOFT_LIGHT, FillBlend.HARD_LIGHT -> PorterDuff.Mode.OVERLAY
            FillBlend.DARKEN -> PorterDuff.Mode.DARKEN
            FillBlend.LIGHTEN -> PorterDuff.Mode.LIGHTEN
        }
        paint.xfermode = if (mode == PorterDuff.Mode.SRC_OVER) null else PorterDuffXfermode(mode)
    }
}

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
