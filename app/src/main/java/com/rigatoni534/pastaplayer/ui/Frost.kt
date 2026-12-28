package com.rigatoni534.pastaplayer.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.vibrancy

/*
 * Frosted glass for the usual Material look: what floats over something (the mini player, the bars,
 * the player's controls) shows it through, blurred. Unlike liquid glass, it neither bends nor shines.
 */

/** Whether things may be frosted. Not in Faithful Expressive, which is Material by the book. */
val LocalFrost = compositionLocalOf { false }

/** How much of its own colour a frosted surface keeps. */
const val FrostTint = 0.64f

private val FrostLook = GlassStyle(bend = 0f, highlights = false)

/**
 * What's under something frosted, to be recorded with `layerBackdrop`, or null where nothing's to be frosted: liquid
 * glass has its own ways, and phones before Android 12 can't blur.
 */
@Composable
fun rememberFrost(): LayerBackdrop? =
    if (LocalFrost.current && LocalLiquidGlass.current == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) rememberLayerBackdrop() else null

/** A surface of [color] in [shape], frosted over [under]. Without that it's just [color], [plain] strong. */
fun Modifier.frosted(under: Backdrop?, shape: Shape, color: Color, plain: Float = 1f, blur: Dp = 22.dp): Modifier {
    if (under == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return background(color.copy(alpha = color.alpha * plain), shape)
    val tint = color.copy(alpha = color.alpha * FrostTint)
    quickGlass(under, shape, tint, blur, 0.dp, FrostLook, null, null)?.let { return it }
    return drawBackdrop(
        backdrop = under,
        shape = { shape },
        effects = {
            vibrancy()
            blur(blur.toPx())
            // Nothing's past the edges of the screen: with that blurred in, a bar there would be see-through.
            padding = 0f
        },
        highlight = null,
        shadow = null,
        onDrawSurface = { drawRect(tint) },
    )
}
