package com.wippix.launcher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.FilterQuality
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
    private var drawFailed = false

    override fun DrawScope.onDraw() {
        if (drawFailed) return
        val dstW = size.width.toInt().coerceAtLeast(1)
        val dstH = size.height.toInt().coerceAtLeast(1)
        // Cap rasterized bitmap dimensions at 384px for razor-sharp rendering on xxxhdpi displays
        val renderW = dstW.coerceIn(1, 384)
        val renderH = dstH.coerceIn(1, 384)
        val bitmap = if (cachedBitmap != null && cachedWidth == renderW && cachedHeight == renderH) {
            cachedBitmap
        } else {
            runCatching {
                val rendered = Bitmap.createBitmap(renderW, renderH, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(rendered)
                drawable.setBounds(0, 0, renderW, renderH)
                drawable.draw(canvas)
                rendered.asImageBitmap().also {
                    cachedBitmap = it
                    cachedWidth = renderW
                    cachedHeight = renderH
                }
            }.onFailure {
                drawFailed = true
            }.getOrNull()
        }
        if (bitmap != null) {
            runCatching {
                drawImage(bitmap, dstSize = IntSize(dstW, dstH), filterQuality = FilterQuality.High)
            }
        }
    }
}
