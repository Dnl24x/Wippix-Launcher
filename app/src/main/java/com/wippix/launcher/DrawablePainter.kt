package com.wippix.launcher

import android.graphics.drawable.Drawable
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.asImageBitmap
import android.graphics.Bitmap
import android.graphics.Canvas

@Composable
fun rememberDrawablePainter(drawable: Drawable): Painter = androidx.compose.ui.graphics.painter.PainterWrapper(drawable)

private class PainterWrapper(private val drawable: Drawable) : Painter() {
    override val intrinsicSize = androidx.compose.ui.geometry.Size.Unspecified
    override fun DrawScope.onDraw() {
        val bitmap = Bitmap.createBitmap(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        drawImage(bitmap.asImageBitmap())
    }
}
