package com.wippix.launcher

import android.content.Context
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Global Crash Guard for Wippix Launcher 0.9.18.2+.
 * Captures uncaught exceptions synchronously into wippix_settings so Daniel can inspect
 * the exact stack trace inside Settings -> Diagnostics instead of guessing why a crash happened.
 */
internal object WippixCrashGuard {
    private const val PREFS_NAME = "wippix_settings"
    private const val KEY_CRASH_LOG = "last_crash_log"
    private const val KEY_CRASH_TIME = "last_crash_time"
    @Volatile
    private var installed = false

    fun install(context: Context) {
        if (installed) return
        installed = true
        val appCtx = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val sw = StringWriter()
                throwable.printStackTrace(PrintWriter(sw))
                val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
                val summary = buildString {
                    append("Time: ").append(timestamp).append('\n')
                    append("Thread: ").append(thread.name).append('\n')
                    append("Error: ").append(throwable.javaClass.simpleName)
                    if (!throwable.message.isNullOrBlank()) {
                        append(" — ").append(throwable.message)
                    }
                    append("\n\n")
                    append(sw.toString().take(5500))
                }
                appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_CRASH_LOG, summary)
                    .putString(KEY_CRASH_TIME, timestamp)
                    .commit()
            } catch (_: Throwable) {
                // Never throw inside the crash handler
            } finally {
                previous?.uncaughtException(thread, throwable)
            }
        }
    }

    fun getLastCrash(context: Context): String =
        runCatching {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_CRASH_LOG, "").orEmpty()
        }.getOrDefault("")

    fun getLastCrashTime(context: Context): String =
        runCatching {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_CRASH_TIME, "").orEmpty()
        }.getOrDefault("")

    fun clearLastCrash(context: Context) {
        runCatching {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .remove(KEY_CRASH_LOG)
                .remove(KEY_CRASH_TIME)
                .apply()
        }
    }
}

/**
 * Builds a 1:1 Apple iOS 26/27 uniform-stroke glyph outline for a single digit (0-9).
 * - Closed bowls (0, 6, 8, 9) explicitly carve their inner holes with Path.Op.DIFFERENCE so
 *   circles inside 0/6/8/9 NEVER fill in.
 * - Multi-segment digits (1, 2, 3, 4, 5, 7) merge individual smooth segments via Path.Op.UNION
 *   so Paint.getFillPath() NEVER leaves overlapping corner boxes in Glass mode!
 */
private fun buildAppleUnifiedDigitOutline(
    digit: Char,
    l: Float,
    t: Float,
    r: Float,
    b: Float,
    strokePaint: Paint,
    serif: Boolean
): Path {
    val sw = strokePaint.strokeWidth
    val halfSw = sw * 0.5f
    val w = (r - l).coerceAtLeast(1f)
    val h = (b - t).coerceAtLeast(1f)
    val rad = (w * 0.47f).coerceAtMost(h * 0.22f)

    fun strokeToFill(p: Path): Path = Path().apply { strokePaint.getFillPath(p, this) }
    fun unionPaths(vararg shapes: Path): Path {
        var acc = Path(shapes[0])
        for (i in 1 until shapes.size) {
            val merged = Path()
            merged.op(acc, shapes[i], Path.Op.UNION)
            acc = merged
        }
        return acc
    }
    fun hollowRing(rl: Float, rt: Float, rr: Float, rb: Float, rRad: Float): Path {
        val outer = Path().apply {
            addRoundRect(RectF(rl - halfSw, rt - halfSw, rr + halfSw, rb + halfSw), rRad + halfSw, rRad + halfSw, Path.Direction.CW)
        }
        val innerL = rl + halfSw
        val innerT = rt + halfSw
        val innerR = rr - halfSw
        val innerB = rb - halfSw
        if (innerR <= innerL + 2f || innerB <= innerT + 2f) return outer
        val innerRad = (rRad - halfSw).coerceAtLeast(2f)
        val hole = Path().apply {
            addRoundRect(RectF(innerL, innerT, innerR, innerB), innerRad, innerRad, Path.Direction.CW)
        }
        return Path().apply { op(outer, hole, Path.Op.DIFFERENCE) }
    }
    fun unionStrokes(vararg strokes: Path): Path = unionPaths(*strokes.map { strokeToFill(it) }.toTypedArray())

    return when (digit) {
        '0' -> hollowRing(l, t, r, b, rad)
        '1' -> {
            val stemX = l + w * 0.60f
            val stem = Path().apply { moveTo(stemX, t); lineTo(stemX, b) }
            val flag = Path().apply { moveTo(l + w * 0.14f, t + h * 0.11f); lineTo(stemX, t) }
            if (serif) {
                val base = Path().apply { moveTo(l + w * 0.16f, b); lineTo(r - w * 0.04f, b) }
                unionStrokes(stem, flag, base)
            } else unionStrokes(stem, flag)
        }
        '2' -> {
            val topArcH = (rad * 2.0f).coerceAtMost(h * 0.38f)
            val arch = Path().apply {
                moveTo(l, t + topArcH * 0.50f)
                arcTo(RectF(l, t, r, t + topArcH), 180f, 180f, false)
                cubicTo(r, t + topArcH * 0.90f, l + w * 0.04f, b - h * 0.16f, l, b)
            }
            val base = Path().apply { moveTo(l, b); lineTo(r, b) }
            unionStrokes(arch, base)
        }
        '3' -> {
            val waistY = t + h * 0.48f
            val arcR = (w * 0.47f).coerceAtMost(h * 0.20f)
            val topPart = Path().apply {
                moveTo(l + w * 0.04f, t + arcR * 0.92f)
                arcTo(RectF(l, t, r, t + arcR * 2f), 185f, 175f, false)
                lineTo(r, waistY - arcR * 0.92f)
                arcTo(RectF(l + w * 0.12f, waistY - arcR * 1.85f, r, waistY), 0f, 90f, false)
                lineTo(l + w * 0.42f, waistY)
            }
            val botPart = Path().apply {
                moveTo(l + w * 0.42f, waistY)
                lineTo(r - arcR * 0.92f, waistY)
                arcTo(RectF(l + w * 0.12f, waistY, r, waistY + arcR * 1.85f), 270f, 90f, false)
                lineTo(r, b - arcR)
                arcTo(RectF(l, b - arcR * 2f, r, b), 0f, 175f, false)
            }
            unionStrokes(topPart, botPart)
        }
        '4' -> {
            val stemX = l + w * 0.74f
            val barY = t + h * 0.69f
            val diag = Path().apply { moveTo(stemX, t); lineTo(l, barY) }
            val bar = Path().apply { moveTo(l, barY); lineTo(r, barY) }
            val stem = Path().apply { moveTo(stemX, t); lineTo(stemX, b) }
            unionStrokes(diag, bar, stem)
        }
        '5' -> {
            val midY = t + h * 0.43f
            val arcR = (w * 0.47f).coerceAtMost((b - midY) * 0.42f)
            val topBar = Path().apply { moveTo(r - w * 0.02f, t); lineTo(l + w * 0.04f, t) }
            val leftStem = Path().apply { moveTo(l + w * 0.04f, t); lineTo(l + w * 0.02f, midY + arcR * 0.35f) }
            val bowl = Path().apply {
                moveTo(l + w * 0.02f, midY + arcR * 0.35f)
                arcTo(RectF(l, midY, r, midY + arcR * 2f), 205f, 155f, false)
                lineTo(r, b - arcR)
                arcTo(RectF(l, b - arcR * 2f, r, b), 0f, 175f, false)
            }
            unionStrokes(topBar, leftStem, bowl)
        }
        '6' -> {
            val botTop = t + h * 0.43f
            val botRad = (w * 0.47f).coerceAtMost((b - botTop) * 0.44f)
            val ring = hollowRing(l, botTop, r, b, botRad)
            val stem = strokeToFill(Path().apply {
                moveTo(l, botTop + botRad)
                lineTo(l, t + rad)
                arcTo(RectF(l, t, r, t + rad * 2f), 180f, 152f, false)
            })
            val merged = unionPaths(ring, stem)
            // Guarantee inner bowl stays 100% hollow
            val innerL = l + halfSw; val innerT = botTop + halfSw; val innerR = r - halfSw; val innerB = b - halfSw
            if (innerR > innerL + 2f && innerB > innerT + 2f) {
                val hole = Path().apply { addRoundRect(RectF(innerL, innerT, innerR, innerB), (botRad - halfSw).coerceAtLeast(2f), (botRad - halfSw).coerceAtLeast(2f), Path.Direction.CW) }
                Path().apply { op(merged, hole, Path.Op.DIFFERENCE) }
            } else merged
        }
        '7' -> {
            val topBar = Path().apply { moveTo(l, t); lineTo(r, t) }
            val leg = Path().apply {
                moveTo(r, t)
                cubicTo(r - w * 0.04f, t + h * 0.22f, l + w * 0.42f, t + h * 0.58f, l + w * 0.26f, b)
            }
            unionStrokes(topBar, leg)
        }
        '8' -> {
            val splitY = t + h * 0.47f
            val topRad = (w * 0.45f).coerceAtMost((splitY - t) * 0.45f)
            val botRad = (w * 0.47f).coerceAtMost((b - splitY) * 0.45f)
            val topRing = hollowRing(l + w * 0.03f, t, r - w * 0.03f, splitY, topRad)
            val botRing = hollowRing(l, splitY, r, b, botRad)
            unionPaths(topRing, botRing)
        }
        '9' -> {
            val topBot = t + h * 0.56f
            val topRad = (w * 0.47f).coerceAtMost((topBot - t) * 0.44f)
            val ring = hollowRing(l, t, r, topBot, topRad)
            val stem = strokeToFill(Path().apply {
                moveTo(r, topBot - topRad)
                lineTo(r, b - rad)
                arcTo(RectF(l, b - rad * 2f, r, b), 0f, 155f, false)
            })
            val merged = unionPaths(ring, stem)
            // Guarantee inner bowl stays 100% hollow
            val innerL = l + halfSw; val innerT = t + halfSw; val innerR = r - halfSw; val innerB = topBot - halfSw
            if (innerR > innerL + 2f && innerB > innerT + 2f) {
                val hole = Path().apply { addRoundRect(RectF(innerL, innerT, innerR, innerB), (topRad - halfSw).coerceAtLeast(2f), (topRad - halfSw).coerceAtLeast(2f), Path.Direction.CW) }
                Path().apply { op(merged, hole, Path.Op.DIFFERENCE) }
            } else merged
        }
        else -> hollowRing(l, t, r, b, rad)
    }
}

@Composable
internal fun IOS27LiquidGlassClock(
    timeText: String,
    stretchY: Float = 1.52f,
    widthScale: Float = 0.94f,
    weightFraction: Float = 0.58f,
    fontStyle: String = "Classic",
    tintColor: Color = Color(0xFFFFFFFF),
    opacity: Float = 0.88f,
    isGlass: Boolean = true,
    clockMaterial: String = if (isGlass) "Liquid Glass" else "Classic",
    modifier: Modifier = Modifier
) {
    val clampedStretch = stretchY.coerceIn(1.0f, 2.85f)
    val clampedWidth = widthScale.coerceIn(0.76f, 1.06f)
    val clampedWeight = weightFraction.coerceIn(0f, 1f)
    val clampedOpacity = opacity.coerceIn(0.20f, 1.0f)
    val clockHeightDp = (98f * clampedStretch).dp
    val tiltState = LocalWippixTilt.current
    val resolvedMaterial = when {
        clockMaterial == "Frosted" -> "Frosted"
        clockMaterial == "Classic" || !isGlass -> "Classic"
        else -> "Liquid Glass"
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(clockHeightDp)
    ) {
        val tilt = tiltState.value
        val parts = timeText.split(":")
        val leftText = parts.getOrNull(0).orEmpty().ifBlank { "9" }
        val rightText = parts.getOrNull(1).orEmpty().ifBlank { "41" }
        val w = size.width
        val h = size.height

        val isSerif = fontStyle == "Serif" || fontStyle == "Editorial"
        val isCondensed = fontStyle == "Condensed" || fontStyle == "Stencil"
        val styleWidthMult = if (isCondensed) 0.88f else 1.0f
        val styleWeightOffset = when (fontStyle) {
            "Condensed" -> -0.14f
            "Stencil" -> 0.08f
            "Rounded" -> 0.04f
            else -> 0f
        }
        val effWeight = (clampedWeight + styleWeightOffset).coerceIn(0.08f, 1.0f)

        val totalDigits = (leftText.length + rightText.length).coerceAtLeast(3)
        val usableW = w * (0.88f * clampedWidth * styleWidthMult).coerceIn(0.60f, 0.94f)
        val digitGap = (usableW * 0.036f).coerceIn(8f, 22f)
        val colonGap = (usableW * 0.148f).coerceIn(34f, 68f)
        // True uniform Apple iOS 27 stroke thickness (horizontal == vertical at ANY height!)
        val strokeW = (usableW * (0.028f + effWeight * 0.056f)).coerceIn(13f, usableW * 0.092f)
        val digitW = ((usableW - colonGap - digitGap * (totalDigits - 2).coerceAtLeast(1)) / totalDigits)
            .coerceIn(strokeW * 2.05f, usableW * 0.24f)

        val leftBlockW = leftText.length * digitW + (leftText.length - 1).coerceAtLeast(0) * digitGap
        val rightBlockW = rightText.length * digitW + (rightText.length - 1).coerceAtLeast(0) * digitGap
        val totalW = leftBlockW + colonGap + rightBlockW
        val startX = (w - totalW) * 0.5f
        val colonCx = startX + leftBlockW + colonGap * 0.5f
        val topY = h * 0.04f
        val botY = h * 0.96f
        val centerY = h * 0.5f
        val dotR = (strokeW * 0.38f).coerceIn(7.5f, 17.5f)
        val dotSpread = ((botY - topY) * 0.165f).coerceIn(dotR * 2.6f, h * 0.23f)

        val pad = strokeW * 0.52f
        val digitTop = topY + pad
        val digitBot = botY - pad

        // Crisp Apple flat terminals (BUTT cap) + smooth rounded corners (ROUND join) — exact 09:37 silhouette!
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = strokeW
            strokeCap = if (fontStyle == "Rounded") Paint.Cap.ROUND else Paint.Cap.BUTT
            strokeJoin = Paint.Join.ROUND
        }

        val fullPath = Path()
        fun appendDigits(text: String, originX: Float) {
            var cx = originX
            text.forEach { ch ->
                val unified = buildAppleUnifiedDigitOutline(
                    digit = ch,
                    l = cx + pad * 0.5f,
                    t = digitTop,
                    r = cx + digitW - pad * 0.5f,
                    b = digitBot,
                    strokePaint = strokePaint,
                    serif = isSerif
                )
                fullPath.addPath(unified)
                cx += digitW + digitGap
            }
        }
        appendDigits(leftText, startX)
        appendDigits(rightText, startX + leftBlockW + colonGap)

        val baseArgb = tintColor.toArgb()
        val r = android.graphics.Color.red(baseArgb)
        val g = android.graphics.Color.green(baseArgb)
        val b = android.graphics.Color.blue(baseArgb)
        fun argb(a: Float, rr: Int = r, gg: Int = g, bb: Int = b): Int =
            android.graphics.Color.argb((a.coerceIn(0f, 1f) * 255f).roundToInt(), rr, gg, bb)

        val hiR = ((r * 0.22f) + 255f * 0.78f).roundToInt().coerceIn(0, 255)
        val hiG = ((g * 0.22f) + 255f * 0.78f).roundToInt().coerceIn(0, 255)
        val hiB = ((b * 0.22f) + 255f * 0.78f).roundToInt().coerceIn(0, 255)
        val sheenShiftX = tilt.x * totalW * 0.22f
        val sheenShiftY = tilt.y * (botY - topY) * 0.14f

        drawIntoCanvas { canvas ->
            val nc = canvas.nativeCanvas

            if (resolvedMaterial == "Liquid Glass" || resolvedMaterial == "Frosted") {
                val isFrosted = resolvedMaterial == "Frosted"
                // 1. Soft diffused drop shadow so carved crystal lifts cleanly off any wallpaper
                val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    color = argb(0.08f, 0, 0, 0)
                    setShadowLayer(if (isFrosted) 26f else 22f, 0f, 8f, argb(0.36f, 0, 0, 0))
                }
                nc.drawPath(fullPath, shadowPaint)

                // 2. Translucent crystal (Liquid Glass) OR luminous milky glass (Frosted)
                val glassFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    shader = LinearGradient(
                        startX + sheenShiftX,
                        topY + sheenShiftY,
                        startX + totalW * 0.45f + sheenShiftX,
                        botY + sheenShiftY,
                        if (isFrosted) {
                            intArrayOf(
                                argb(0.76f * clampedOpacity, hiR, hiG, hiB),
                                argb(0.56f * clampedOpacity, r, g, b),
                                argb(0.68f * clampedOpacity, hiR, hiG, hiB),
                                argb(0.58f * clampedOpacity, r, g, b)
                            )
                        } else {
                            intArrayOf(
                                argb(0.50f * clampedOpacity, hiR, hiG, hiB),
                                argb(0.24f * clampedOpacity, r, g, b),
                                argb(0.38f * clampedOpacity, hiR, hiG, hiB),
                                argb(0.28f * clampedOpacity, r, g, b)
                            )
                        },
                        floatArrayOf(0f, 0.34f, 0.70f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                nc.drawPath(fullPath, glassFill)

                // 3. Clipped inner frosted bevel glow (true 3D carved Apple glass thickness!)
                nc.save()
                nc.clipPath(fullPath)
                val innerBevel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = (w * if (isFrosted) 0.020f else 0.015f).coerceIn(6.0f, 16.0f)
                    strokeJoin = Paint.Join.ROUND
                    shader = LinearGradient(
                        startX + sheenShiftX, topY, startX + totalW * 0.5f, botY,
                        intArrayOf(
                            argb((if (isFrosted) 0.68f else 0.56f) * clampedOpacity, 255, 255, 255),
                            argb(0.22f * clampedOpacity, hiR, hiG, hiB),
                            argb(0.48f * clampedOpacity, 255, 255, 255)
                        ),
                        floatArrayOf(0f, 0.5f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                nc.drawPath(fullPath, innerBevel)
                nc.restore()

                // 4. Razor-sharp single-contour Apple specular rim
                val crispRim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = (w * 0.0038f).coerceIn(1.8f, 2.8f)
                    strokeJoin = Paint.Join.ROUND
                    shader = LinearGradient(
                        startX + sheenShiftX,
                        topY,
                        startX + totalW * 0.80f + sheenShiftX,
                        botY,
                        intArrayOf(
                            argb(0.96f * clampedOpacity, 255, 255, 255),
                            argb(0.58f * clampedOpacity, hiR, hiG, hiB),
                            argb(0.90f * clampedOpacity, 255, 255, 255)
                        ),
                        floatArrayOf(0f, 0.50f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                nc.drawPath(fullPath, crispRim)
            } else {
                // Genuinely opaque, crisp Classic Solid mode
                val solidPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    color = argb(clampedOpacity.coerceIn(0.40f, 1.0f), r, g, b)
                    setShadowLayer(16f, 0f, 6f, argb(0.38f, 0, 0, 0))
                }
                nc.drawPath(fullPath, solidPaint)
            }

            // 5. Perfectly circular sculpted Apple Liquid Glass colon spheres ':'
            val dotRim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.8f
                color = argb(0.92f * clampedOpacity, 255, 255, 255)
            }
            listOf(centerY - dotSpread, centerY + dotSpread).forEach { dy ->
                if (isGlass) {
                    val dotFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.FILL
                        setShadowLayer(10f, 0f, 4f, argb(0.28f, 0, 0, 0))
                        shader = LinearGradient(
                            colonCx - dotR, dy - dotR, colonCx + dotR, dy + dotR,
                            intArrayOf(
                                argb(0.48f * clampedOpacity, hiR, hiG, hiB),
                                argb(0.22f * clampedOpacity, r, g, b)
                            ),
                            floatArrayOf(0f, 1f),
                            Shader.TileMode.CLAMP
                        )
                    }
                    nc.drawCircle(colonCx, dy, dotR, dotFill)
                    nc.drawCircle(colonCx, dy, dotR, dotRim)
                } else {
                    val solidDot = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.FILL
                        setShadowLayer(10f, 0f, 4f, argb(0.38f, 0, 0, 0))
                        color = argb(clampedOpacity.coerceIn(0.40f, 1.0f), r, g, b)
                    }
                    nc.drawCircle(colonCx, dy, dotR, solidDot)
                }
            }
        }
    }
}

/**
 * Authentic iOS 27 Liquid Glass Morphing Slider.
 */
@Composable
internal fun IOS27LiquidSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    onValueChangeFinished: (() -> Unit)? = null,
    accentColor: Color = Color(0xFF0A84FF),
    darkTrack: Boolean = LocalWippixSettingsDark.current
) {
    val view = LocalView.current
    val density = LocalDensity.current
    var isDragging by remember { mutableStateOf(false) }
    var trackWidthPx by remember { mutableFloatStateOf(1f) }
    var lastHapticBucket by remember { mutableIntStateOf(-1) }

    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)

    val thumbWidth by animateDpAsState(
        targetValue = if (isDragging) 42.dp else 28.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "ios27-slider-w"
    )
    val thumbHeight by animateDpAsState(
        targetValue = if (isDragging) 28.dp else 20.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "ios27-slider-h"
    )
    val trackHeight by animateDpAsState(
        targetValue = if (isDragging) 9.dp else 6.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "ios27-slider-track-h"
    )
    val glassMorph by animateFloatAsState(
        targetValue = if (isDragging) 1f else 0f,
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "ios27-slider-morph"
    )

    fun updateFromPx(xPx: Float) {
        val w = trackWidthPx.coerceAtLeast(1f)
        val newFrac = (xPx / w).coerceIn(0f, 1f)
        val newVal = valueRange.start + newFrac * span
        val bucket = (newFrac * 14f).roundToInt()
        if (bucket != lastHapticBucket) {
            lastHapticBucket = bucket
            WippixHaptics.tick(view)
        }
        onValueChange(newVal)
    }

    val inactiveTrackColor = if (darkTrack) Color(0x38FFFFFF) else Color(0x28000000)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(38.dp)
            .onSizeChanged { trackWidthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(valueRange) {
                detectTapGestures(
                    onPress = { offset ->
                        isDragging = true
                        updateFromPx(offset.x)
                        tryAwaitRelease()
                        isDragging = false
                        onValueChangeFinished?.invoke()
                    }
                )
            }
            .pointerInput(valueRange) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        updateFromPx(offset.x)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        updateFromPx(change.position.x)
                    },
                    onDragEnd = {
                        isDragging = false
                        onValueChangeFinished?.invoke()
                    },
                    onDragCancel = {
                        isDragging = false
                        onValueChangeFinished?.invoke()
                    }
                )
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(trackHeight)
        ) {
            val r = size.height / 2f
            drawRoundRect(
                color = inactiveTrackColor,
                cornerRadius = CornerRadius(r, r)
            )
            val activeW = (size.width * fraction).coerceAtLeast(size.height.coerceAtMost(size.width))
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        accentColor.copy(alpha = 0.85f),
                        accentColor,
                        Color.White.copy(alpha = 0.35f * glassMorph + 0.10f)
                    ),
                    endX = activeW.coerceAtLeast(1f)
                ),
                size = Size(activeW, size.height),
                cornerRadius = CornerRadius(r, r)
            )
            if (glassMorph > 0.05f) {
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.30f * glassMorph),
                    topLeft = Offset(2f, 1f),
                    size = Size((activeW - 4f).coerceAtLeast(0f), (size.height * 0.32f).coerceAtLeast(1f)),
                    cornerRadius = CornerRadius(r, r)
                )
            }
        }

        val thumbWPx = with(density) { thumbWidth.toPx() }
        val usableW = (trackWidthPx - thumbWPx).coerceAtLeast(0f)
        val thumbOffsetX = (usableW * fraction).roundToInt()

        Box(
            modifier = Modifier
                .offset { IntOffset(thumbOffsetX, 0) }
                .width(thumbWidth)
                .height(thumbHeight)
                .shadow(
                    elevation = if (isDragging) 12.dp else 4.dp,
                    shape = CircleShape,
                    ambientColor = accentColor.copy(alpha = 0.45f),
                    spotColor = Color.Black.copy(alpha = 0.40f)
                )
                .clip(CircleShape)
                .background(
                    if (glassMorph > 0.15f) {
                        Brush.verticalGradient(
                            0f to Color.White.copy(alpha = 0.82f - 0.32f * glassMorph),
                            0.45f to Color.White.copy(alpha = 0.24f),
                            0.85f to accentColor.copy(alpha = 0.22f * glassMorph),
                            1f to Color.White.copy(alpha = 0.58f)
                        )
                    } else {
                        Brush.verticalGradient(
                            0f to Color.White,
                            1f to Color(0xFFF0F4FA)
                        )
                    }
                )
                .border(
                    width = if (isDragging) 1.35.dp else 0.75.dp,
                    brush = Brush.verticalGradient(
                        0f to Color.White.copy(alpha = 0.95f),
                        0.5f to Color.White.copy(alpha = if (isDragging) 0.42f else 0.22f),
                        1f to if (isDragging) Color(0xCCFFFFFF) else Color(0x30000000)
                    ),
                    shape = CircleShape
                )
        ) {
            if (glassMorph > 0.1f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 3.dp)
                        .width(thumbWidth * 0.54f)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = 0.78f * glassMorph),
                                    Color.Transparent
                                )
                            )
                        )
                )
            }
        }
    }
}

/**
 * iOS MagSafe-style Liquid Glass Charging Ring Burst Animation.
 */
@Composable
internal fun WippixChargingBurstOverlay(
    visible: Boolean,
    batteryPct: Int,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ringSweep by animateFloatAsState(
        targetValue = if (visible) (batteryPct.coerceIn(2, 100) / 100f) * 360f else 0f,
        animationSpec = tween(durationMillis = 850, easing = FastOutSlowInEasing),
        label = "charging-burst-sweep"
    )
    val pulse = rememberInfiniteTransition(label = "charging-burst-pulse")
    val glowScale by pulse.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "charging-glow-scale"
    )

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(220)) + scaleIn(initialScale = 0.72f, animationSpec = spring(dampingRatio = 0.72f, stiffness = 360f)),
        exit = fadeOut(tween(280)) + scaleOut(targetScale = 0.88f, animationSpec = tween(260)),
        modifier = modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0x96000000))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                ),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Box(
                    modifier = Modifier.size(196.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(196.dp)
                            .graphicsLayer {
                                scaleX = glowScale
                                scaleY = glowScale
                            }
                            .background(
                                Brush.radialGradient(
                                    0f to Color(0x5234C759),
                                    0.65f to Color(0x1E34C759),
                                    1f to Color.Transparent
                                ),
                                CircleShape
                            )
                    )
                    Box(
                        modifier = Modifier
                            .size(152.dp)
                            .clip(CircleShape)
                            .background(Color(0xD80A0F0D))
                            .border(1.dp, Color(0x38FFFFFF), CircleShape)
                    )
                    Canvas(modifier = Modifier.size(156.dp)) {
                        val strokeW = 10.dp.toPx()
                        val inset = strokeW / 2f
                        val arcSize = Size(size.width - strokeW, size.height - strokeW)
                        drawArc(
                            color = Color(0x2E34C759),
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width = strokeW, cap = StrokeCap.Round)
                        )
                        drawArc(
                            brush = Brush.sweepGradient(
                                0f to Color(0xFF30D158),
                                0.5f to Color(0xFF6BFF95),
                                1f to Color(0xFF34C759)
                            ),
                            startAngle = -90f,
                            sweepAngle = ringSweep,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width = strokeW, cap = StrokeCap.Round)
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.Bolt,
                            contentDescription = "Charging",
                            tint = Color(0xFF30D158),
                            modifier = Modifier.size(34.dp)
                        )
                        Text(
                            text = "$batteryPct%",
                            color = Color.White,
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-1).sp
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color(0x3030D158))
                        .border(1.dp, Color(0x6630D158), CircleShape)
                        .padding(horizontal = 18.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = if (batteryPct >= 100) "Fully Charged" else "Charging · $batteryPct%",
                        color = Color(0xFF7BFF9E),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

/**
 * Flagship Pure OLED Black iOS StandBy / CometOS Charging Screen:
 * - Spring entrance & gentle OLED ambient breathing glow (clear of Dynamic Island!)
 * - Sculptural luminous Liquid Glass StandBy Clock centered cleanly in the upper-middle
 * - Dual OLED StandBy Glass Widgets: animated rotating charging energy ring + live charging readout
 */
@Composable
internal fun WippixStandByChargingScreen(
    timeLine: String,
    dateLine: String,
    batteryPct: Int,
    clockStretchY: Float = 1.48f,
    clockFontFamily: FontFamily = FontFamily.SansSerif,
    clockFontStyle: String = "Classic",
    onWake: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalWippixReduceMotion.current
    val entrance = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) {
        entrance.snapTo(0f)
        entrance.animateTo(1f, animationSpec = WippixSprings.sheet())
    }

    val pulse = rememberInfiniteTransition(label = "standby-pulse-v2")
    val ambientAlpha by pulse.animateFloat(
        initialValue = 0.14f,
        targetValue = 0.28f,
        animationSpec = infiniteRepeatable(tween(2600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "standby-ambient"
    )
    val energySpin by pulse.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(3400, easing = androidx.compose.animation.core.LinearEasing)),
        label = "standby-energy-spin"
    )
    val boltPulse by pulse.animateFloat(
        initialValue = 0.90f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "standby-bolt"
    )
    val animatedBatterySweep by animateFloatAsState(
        targetValue = (batteryPct.coerceIn(1, 100) / 100f) * 360f,
        animationSpec = WippixSprings.sheet(),
        label = "standby-battery-sweep"
    )

    val isFull = batteryPct >= 100
    val accentPrimary = if (isFull) Color(0xFF34C759) else Color(0xFF30D158)
    val accentSecondary = if (isFull) Color(0xFF64D2FF) else Color(0xFF5CE1E6)
    val remainingMins = remember(batteryPct) { ((100 - batteryPct.coerceIn(0, 100)) * 0.75f).roundToInt().coerceAtLeast(1) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(onWake) {
                detectTapGestures(onTap = { onWake() })
            }
            .pointerInput(onWake) {
                var drag = 0f
                detectVerticalDragGestures(
                    onVerticalDrag = { change, amount -> drag += amount; change.consume() },
                    onDragEnd = { if (drag < -42.dp.toPx()) onWake(); drag = 0f },
                    onDragCancel = { drag = 0f }
                )
            }
            .navigationBarsPadding()
    ) {
        // Subtle OLED breathing emerald-cyan halo behind the center-lower charging cluster
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .offset(y = 90.dp)
                .size(340.dp)
                .background(
                    Brush.radialGradient(
                        0f to accentPrimary.copy(alpha = if (reduceMotion) 0.18f else ambientAlpha),
                        0.55f to accentSecondary.copy(alpha = (if (reduceMotion) 0.18f else ambientAlpha) * 0.32f),
                        1f to Color.Transparent
                    ),
                    CircleShape
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = entrance.value.coerceIn(0f, 1.05f)
                    alpha = p.coerceIn(0f, 1f)
                    val s = 0.93f + 0.07f * p
                    scaleX = s
                    scaleY = s
                    translationY = (1f - p) * 28.dp.toPx()
                }
                // Generous top clearance so StandBy NEVER collides with Dynamic Island!
                .padding(start = 22.dp, end = 22.dp, top = 64.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Date + Live Charging Status Pill
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(accentPrimary.copy(alpha = 0.16f))
                        .border(0.8.dp, accentPrimary.copy(alpha = 0.45f), CircleShape)
                        .padding(horizontal = 14.dp, vertical = 5.dp)
                ) {
                    Box(
                        Modifier
                            .size(7.dp)
                            .graphicsLayer {
                                val s = if (reduceMotion) 1f else boltPulse
                                scaleX = s; scaleY = s
                            }
                            .clip(CircleShape)
                            .background(accentPrimary)
                    )
                    Text(
                        text = if (isFull) "FULLY CHARGED" else "STANDBY · FAST CHARGING",
                        color = Color(0xFFD8FFE3),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.4.sp
                    )
                }

                Text(
                    text = dateLine.uppercase(Locale.getDefault()),
                    color = Color(0xCCFFFFFF),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 2.2.sp
                )
            }

            // Centerpiece Luminous StandBy Clock
            IOS27LiquidGlassClock(
                timeText = timeLine,
                stretchY = clockStretchY.coerceIn(1.22f, 1.85f),
                weightFraction = 0.64f,
                fontStyle = clockFontStyle,
                tintColor = Color(0xFFE8FFF0),
                opacity = 0.94f,
                isGlass = true
            )

            // Dual OLED StandBy Widget Cards (Animated Energy Ring + Live Charging Details)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left Card: Rotating Emerald-Cyan Energy Ring
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(144.dp)
                        .clip(RoundedCornerShape(28.dp))
                        .background(Color(0xFF0E131B))
                        .border(0.9.dp, Color(0x28FFFFFF), RoundedCornerShape(28.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Box(Modifier.size(106.dp), contentAlignment = Alignment.Center) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val stroke = 7.5.dp.toPx()
                            val inset = stroke / 2f
                            val sz = Size(size.width - stroke, size.height - stroke)
                            drawArc(
                                color = Color(0x2230D158),
                                startAngle = -90f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = sz,
                                style = Stroke(stroke, cap = StrokeCap.Round)
                            )
                            drawArc(
                                brush = Brush.sweepGradient(
                                    0f to accentPrimary,
                                    0.55f to accentSecondary,
                                    1f to accentPrimary
                                ),
                                startAngle = -90f,
                                sweepAngle = animatedBatterySweep,
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = sz,
                                style = Stroke(stroke, cap = StrokeCap.Round)
                            )
                            // Live rotating energy comet head
                            if (!isFull && !reduceMotion) {
                                drawArc(
                                    color = Color(0x88FFFFFF),
                                    startAngle = energySpin - 90f,
                                    sweepAngle = 28f,
                                    useCenter = false,
                                    topLeft = Offset(inset, inset),
                                    size = sz,
                                    style = Stroke(stroke * 0.45f, cap = StrokeCap.Round)
                                )
                            }
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Default.Bolt,
                                contentDescription = null,
                                tint = accentPrimary,
                                modifier = Modifier
                                    .size(20.dp)
                                    .graphicsLayer {
                                        val s = if (reduceMotion) 1f else boltPulse
                                        scaleX = s; scaleY = s
                                    }
                            )
                            Text(
                                text = "$batteryPct%",
                                color = Color.White,
                                fontSize = 23.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Right Card: Live Charging Status & Estimate
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .height(144.dp)
                        .clip(RoundedCornerShape(28.dp))
                        .background(Color(0xFF0E131B))
                        .border(0.9.dp, Color(0x28FFFFFF), RoundedCornerShape(28.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "POWER",
                        color = accentPrimary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.4.sp
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = if (isFull) "100% Full" else "~$remainingMins min",
                            color = Color.White,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isFull) "Optimized battery" else "Until full charge",
                            color = Color(0x99FFFFFF),
                            fontSize = 11.5.sp
                        )
                    }
                    // Sleek mini energy progress pill
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(Color(0x22FFFFFF))
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth((batteryPct.coerceIn(5, 100) / 100f))
                                .height(6.dp)
                                .clip(CircleShape)
                                .background(Brush.horizontalGradient(listOf(accentPrimary, accentSecondary)))
                        )
                    }
                }
            }

            // Bottom subtle wake hint
            Text(
                text = "Tap or swipe up to wake",
                color = Color(0x88FFFFFF),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.4.sp
            )
        }
    }
}
