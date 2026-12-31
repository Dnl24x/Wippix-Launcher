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
 * Builds a 1:1 Apple iOS 26 / iOS 27 uniform-stroke geometric skeleton Path for a single digit (0-9).
 * Converted into a closed outline via Paint.getFillPath(...) so BOTH outer and inner contours receive
 * crisp crystal bevel catchlights and horizontal/vertical strokes stay 100% uniform at ANY stretch (1.0x..2.85x).
 */
private fun buildIOS27TallDigitPath(
    digit: Char,
    l: Float,
    t: Float,
    r: Float,
    b: Float,
    rounded: Boolean,
    serif: Boolean
): Path {
    val path = Path()
    val w = (r - l).coerceAtLeast(1f)
    val h = (b - t).coerceAtLeast(1f)
    val rad = (w * if (rounded) 0.49f else 0.45f).coerceAtMost(h * 0.22f)

    when (digit) {
        '0' -> {
            path.addRoundRect(RectF(l, t, r, b), rad, rad, Path.Direction.CW)
        }
        '1' -> {
            val stemX = l + w * 0.60f
            path.moveTo(l + w * 0.14f, t + h * 0.11f)
            path.lineTo(stemX, t)
            path.lineTo(stemX, b)
            if (serif) {
                path.moveTo(l + w * 0.18f, b)
                path.lineTo(r - w * 0.04f, b)
            }
        }
        '2' -> {
            val topArcH = (rad * 2.0f).coerceAtMost(h * 0.40f)
            val topOval = RectF(l, t, r, t + topArcH)
            path.moveTo(l, t + topArcH * 0.50f)
            path.arcTo(topOval, 180f, 180f, false)
            path.cubicTo(
                r, t + topArcH * 0.92f,
                l + w * 0.04f, b - h * 0.16f,
                l, b
            )
            path.lineTo(r, b)
        }
        '3' -> {
            // Exact iOS 27 '3': tall pill upper arch -> crisp inward waist -> tall pill lower bowl
            val waistY = t + h * 0.48f
            val arcR = (w * 0.48f).coerceAtMost(h * 0.20f)
            path.moveTo(l + w * 0.04f, t + arcR * 0.92f)
            path.arcTo(RectF(l, t, r, t + arcR * 2f), 185f, 175f, false)
            path.lineTo(r, waistY - arcR * 0.92f)
            path.arcTo(RectF(l + w * 0.12f, waistY - arcR * 1.85f, r, waistY), 0f, 90f, false)
            path.lineTo(l + w * 0.42f, waistY)
            path.lineTo(r - arcR * 0.92f, waistY)
            path.arcTo(RectF(l + w * 0.12f, waistY, r, waistY + arcR * 1.85f), 270f, 90f, false)
            path.lineTo(r, b - arcR)
            path.arcTo(RectF(l, b - arcR * 2f, r, b), 0f, 175f, false)
        }
        '4' -> {
            val stemX = l + w * 0.76f
            val barY = t + h * 0.70f
            path.moveTo(stemX, b)
            path.lineTo(stemX, t)
            path.lineTo(l, barY)
            path.lineTo(r, barY)
        }
        '5' -> {
            val midY = t + h * 0.44f
            val arcR = (w * 0.48f).coerceAtMost((b - midY) * 0.44f)
            path.moveTo(r - w * 0.02f, t)
            path.lineTo(l + w * 0.04f, t)
            path.lineTo(l + w * 0.02f, midY + arcR * 0.35f)
            path.arcTo(RectF(l, midY, r, midY + arcR * 2f), 205f, 155f, false)
            path.lineTo(r, b - arcR)
            path.arcTo(RectF(l, b - arcR * 2f, r, b), 0f, 175f, false)
        }
        '6' -> {
            val botTop = t + h * 0.43f
            val botRad = (w * 0.48f).coerceAtMost((b - botTop) * 0.44f)
            path.addRoundRect(RectF(l, botTop, r, b), botRad, botRad, Path.Direction.CW)
            path.moveTo(l, botTop + botRad)
            path.lineTo(l, t + rad)
            path.arcTo(RectF(l, t, r, t + rad * 2f), 180f, 150f, false)
        }
        '7' -> {
            // Exact iOS 27 '7': crisp flat top bar + sleek sweeping diagonal
            path.moveTo(l, t)
            path.lineTo(r, t)
            path.cubicTo(
                r - w * 0.04f, t + h * 0.22f,
                l + w * 0.42f, t + h * 0.58f,
                l + w * 0.26f, b
            )
        }
        '8' -> {
            val splitY = t + h * 0.47f
            val topRad = (w * 0.46f).coerceAtMost((splitY - t) * 0.46f)
            val botRad = (w * 0.48f).coerceAtMost((b - splitY) * 0.46f)
            path.addRoundRect(RectF(l + w * 0.03f, t, r - w * 0.03f, splitY), topRad, topRad, Path.Direction.CW)
            path.addRoundRect(RectF(l, splitY, r, b), botRad, botRad, Path.Direction.CW)
        }
        '9' -> {
            // Exact iOS 27 '9': tall sleek stadium upper bowl + straight right stem + rounded tail hook
            val topBot = t + h * 0.56f
            val topRad = (w * 0.48f).coerceAtMost((topBot - t) * 0.44f)
            path.addRoundRect(RectF(l, t, r, topBot), topRad, topRad, Path.Direction.CW)
            path.moveTo(r, topBot - topRad)
            path.lineTo(r, b - rad)
            path.arcTo(RectF(l, b - rad * 2f, r, b), 0f, 155f, false)
        }
        else -> {
            path.addRoundRect(RectF(l, t, r, b), rad, rad, Path.Direction.CW)
        }
    }
    return path
}

/**
 * 1:1 Apple iOS 26 / iOS 27 Lock Screen Liquid Glass Clock.
 * - Default ("Classic", "Rounded", "Condensed", "Tall"): true uniform-stroke geometric
 *   numerals converted via Paint.getFillPath() so every horizontal & vertical stroke stays
 *   100% uniform at ANY vertical stretch (1.0x -> 2.85x), with crystal-clear translucent
 *   glass interiors and razor-sharp luminous inner + outer specular rims.
 * - "Serif" & "Stencil": stylized editorial/stencil numerals with matching glass/solid shading.
 */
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
    modifier: Modifier = Modifier
) {
    val clampedStretch = stretchY.coerceIn(1.0f, 2.85f)
    val clampedWidth = widthScale.coerceIn(0.76f, 1.06f)
    val clampedWeight = weightFraction.coerceIn(0f, 1f)
    val clampedOpacity = opacity.coerceIn(0.20f, 1.0f)
    val clockHeightDp = (98f * clampedStretch).dp
    val tiltState = LocalWippixTilt.current

    // Compensate font weight upward as digits become taller/more condensed so vertical stems stay bold like Apple's 09:37
    val baseWt = 300f + clampedWeight * 480f
    val stretchBoost = (clampedStretch - 1f) * 125f
    val finalWeight = (baseWt + stretchBoost).roundToInt().coerceIn(300, 900)

    val finalTypeface = remember(fontStyle, finalWeight) {
        val base = when (fontStyle) {
            "Serif", "Editorial" -> android.graphics.Typeface.SERIF
            "Rounded" -> android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            "Stencil" -> android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.NORMAL)
            "Condensed", "Tall" -> android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.NORMAL)
            else -> android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.NORMAL)
        }
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            android.graphics.Typeface.create(base, finalWeight, false)
        } else {
            android.graphics.Typeface.create(base, if (finalWeight >= 550) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
        }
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

        // FULL-HEIGHT TrueType rendering + horizontal condensation (NEVER scaleY!):
        // Horizontal bars stay razor-slim & authentic while vertical stems stay bold and clean!
        val textSizePx = (h * 1.18f).coerceAtLeast(64f)
        val opticalSpacing = when (fontStyle) {
            "Serif", "Editorial" -> 0.01f
            "Condensed", "Tall", "Stencil" -> 0.0f
            else -> -0.02f
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            typeface = finalTypeface
            textSize = textSizePx
            letterSpacing = opticalSpacing
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                val wdth = (100f / clampedStretch.coerceAtLeast(1f)).roundToInt().coerceIn(55, 100)
                runCatching { fontVariationSettings = "'wght' $finalWeight, 'wdth' $wdth" }
            }
        }

        val leftNaturalW = textPaint.measureText(leftText).coerceAtLeast(1f)
        val rightNaturalW = textPaint.measureText(rightText).coerceAtLeast(1f)
        val styleWidthMult = if (fontStyle == "Condensed" || fontStyle == "Stencil") 0.90f else 1.0f
        val targetTotalW = w * (0.86f * clampedWidth * styleWidthMult).coerceIn(0.60f, 0.92f)
        val colonGap = (targetTotalW * 0.125f).coerceIn(28f, 58f)
        val naturalDigitsW = leftNaturalW + rightNaturalW
        val scaleX = ((targetTotalW - colonGap) / naturalDigitsW).coerceIn(0.32f, 1.02f)

        val leftScaledW = leftNaturalW * scaleX
        val rightScaledW = rightNaturalW * scaleX
        val totalW = leftScaledW + colonGap + rightScaledW
        val startX = (w - totalW) * 0.5f
        val colonCx = startX + leftScaledW + colonGap * 0.5f

        // Measure true visual glyph bounds so vertical centering is pixel-exact
        val sampleBounds = android.graphics.Rect()
        textPaint.getTextBounds("08", 0, 2, sampleBounds)
        val glyphVisualH = sampleBounds.height().toFloat().coerceAtLeast(textSizePx * 0.72f)
        val fitScaleY = ((h * 0.92f) / glyphVisualH).coerceIn(0.75f, 1.08f)
        val centerY = h * 0.5f
        val baselineY = centerY + (glyphVisualH * fitScaleY) * 0.5f
        val topY = centerY - (glyphVisualH * fitScaleY) * 0.5f
        val botY = centerY + (glyphVisualH * fitScaleY) * 0.5f

        val leftRaw = Path()
        val rightRaw = Path()
        textPaint.getTextPath(leftText, 0, leftText.length, 0f, 0f, leftRaw)
        textPaint.getTextPath(rightText, 0, rightText.length, 0f, 0f, rightRaw)

        val leftMatrix = android.graphics.Matrix().apply {
            postScale(scaleX, fitScaleY)
            postTranslate(startX, baselineY)
        }
        val rightMatrix = android.graphics.Matrix().apply {
            postScale(scaleX, fitScaleY)
            postTranslate(startX + leftScaledW + colonGap, baselineY)
        }
        val fullPath = Path().apply {
            addPath(leftRaw, leftMatrix)
            addPath(rightRaw, rightMatrix)
        }

        val dotR = (colonGap * (0.21f + clampedWeight * 0.08f)).coerceIn(7.0f, 16.0f)
        val dotSpread = ((botY - topY) * 0.165f).coerceIn(dotR * 2.5f, h * 0.22f)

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

            if (isGlass) {
                // 1. Soft diffused drop shadow so carved crystal lifts cleanly off any wallpaper
                val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    color = argb(0.08f, 0, 0, 0)
                    setShadowLayer(22f, 0f, 8f, argb(0.36f, 0, 0, 0))
                }
                nc.drawPath(fullPath, shadowPaint)

                // 2. Authentic Apple iOS 27 translucent crystal interior (clean TrueType contour, wallpaper shines through!)
                val glassFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    shader = LinearGradient(
                        startX + sheenShiftX,
                        topY + sheenShiftY,
                        startX + totalW * 0.45f + sheenShiftX,
                        botY + sheenShiftY,
                        intArrayOf(
                            argb(0.40f * clampedOpacity, hiR, hiG, hiB),
                            argb(0.16f * clampedOpacity, r, g, b),
                            argb(0.28f * clampedOpacity, hiR, hiG, hiB),
                            argb(0.20f * clampedOpacity, r, g, b)
                        ),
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
                    strokeWidth = (w * 0.012f).coerceIn(5.0f, 12.0f)
                    strokeJoin = Paint.Join.ROUND
                    shader = LinearGradient(
                        startX + sheenShiftX, topY, startX + totalW * 0.5f, botY,
                        intArrayOf(
                            argb(0.44f * clampedOpacity, 255, 255, 255),
                            argb(0.14f * clampedOpacity, hiR, hiG, hiB),
                            argb(0.36f * clampedOpacity, 255, 255, 255)
                        ),
                        floatArrayOf(0f, 0.5f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                nc.drawPath(fullPath, innerBevel)
                nc.restore()

                // 4. Razor-sharp single-contour Apple specular rim tracing BOTH outer & inner TrueType contours!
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
                // Genuinely opaque, crisp Solid mode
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
