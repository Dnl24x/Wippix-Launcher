package com.wippix.launcher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.IntSize

@Composable
fun rememberDrawablePainter(drawable: Drawable): Painter = remember(drawable) {
    DrawablePainter(drawable)
}

private class DrawablePainter(private val drawable: Drawable) : Painter() {
    override val intrinsicSize: Size = Size.Unspecified
    private var cachedBitmap: ImageBitmap? = null
    private var cachedWidth = 0
    private var cachedHeight = 0

    override fun DrawScope.onDraw() {
        val width = size.width.toInt().coerceAtLeast(1)
        val height = size.height.toInt().coerceAtLeast(1)
        val bitmap = if (cachedBitmap != null && cachedWidth == width && cachedHeight == height) {
            cachedBitmap!!
        } else {
            val rendered = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(rendered)
            drawable.setBounds(0, 0, width, height)
            drawable.draw(canvas)
            rendered.asImageBitmap().also {
                cachedBitmap = it
                cachedWidth = width
                cachedHeight = height
            }
        }
        drawImage(bitmap, dstSize = IntSize(width, height))
    }
}
