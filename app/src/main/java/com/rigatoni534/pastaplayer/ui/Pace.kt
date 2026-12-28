package com.rigatoni534.pastaplayer.ui

import androidx.compose.runtime.withFrameNanos
import com.rigatoni534.pastaplayer.Device
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntSize
import kotlin.math.ceil
import kotlin.math.roundToInt

/*
 * How things that never stop moving are drawn. A phone only redraws what has changed, so here it's
 * all as you'd expect. A PC draws the whole window again for every change: the PC version has its
 * own of this file, with fewer frames and more drawn ahead.
 */

/**
 * Calls [onFrame] with the time in nanoseconds, over and over until it's cancelled, for things that
 * keep moving by themselves. [smooth] is for what people follow closely, like the words of a song.
 */
@Suppress("UNUSED_PARAMETER")
suspend fun keepMoving(smooth: Boolean = false, onFrame: (Long) -> Unit): Nothing {
    while (true) withFrameNanos(onFrame)
}

/** Says a picture is finished and won't be drawn on again, so the graphics card can hold on to it. */
fun ImageBitmap.finished(): ImageBitmap = apply { prepareToDraw() }

/** Something that takes work to draw, but rarely changes. */
class Still {
    private var key: Any? = null
    private var size = IntSize.Zero
    private var kept: ImageBitmap? = null

    /**
     * Draws [block]. On a PC or a TV it's kept as a picture until [key] or the size changes, [scale]
     * times as sharp as the screen (soft things don't need all of it).
     */
    fun draw(scope: DrawScope, key: Any?, scale: Float = 1f, block: DrawScope.() -> Unit) {
        // A TV's graphics chip is nothing like a phone's: the player's background alone took half its frames.
        if (!Device.isTv) return scope.block()
        val full = IntSize(ceil(scope.size.width).toInt(), ceil(scope.size.height).toInt())
        if (full.width <= 0 || full.height <= 0) return
        val image = kept?.takeIf { size == full && this.key == key } ?: run {
            ImageBitmap((full.width * scale).roundToInt().coerceAtLeast(1), (full.height * scale).roundToInt().coerceAtLeast(1)).also {
                val canvas = Canvas(it)
                canvas.scale(it.width / full.width.toFloat(), it.height / full.height.toFloat())
                CanvasDrawScope().draw(scope, scope.layoutDirection, canvas, scope.size, block)
                kept = it
                size = full
                this.key = key
            }
        }
        scope.drawImage(image, dstSize = full, filterQuality = FilterQuality.Low)
    }
}

/** [path], in a square of [size] pixels, for drawing in many places and colours. */
@Suppress("UNUSED_PARAMETER")
class Stamp(private val path: Path, size: Float) {
    fun draw(scope: DrawScope, color: Color) = scope.drawPath(path, color)
}
