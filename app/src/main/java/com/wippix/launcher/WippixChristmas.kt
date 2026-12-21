package com.wippix.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

internal object WippixChristmasPrefs {
    const val KEY_ENABLED = "christmas_mode_enabled"
    const val KEY_SNOW = "christmas_snow_enabled"
    const val KEY_LIGHTS = "christmas_lights_enabled"

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences("wippix_settings", Context.MODE_PRIVATE)
            .getBoolean(KEY_ENABLED, true)

    fun isSnowEnabled(context: Context): Boolean {
        val sp = context.getSharedPreferences("wippix_settings", Context.MODE_PRIVATE)
        return sp.getBoolean(KEY_ENABLED, true) && sp.getBoolean(KEY_SNOW, true)
    }

    fun isLightsEnabled(context: Context): Boolean {
        val sp = context.getSharedPreferences("wippix_settings", Context.MODE_PRIVATE)
        return sp.getBoolean(KEY_ENABLED, true) && sp.getBoolean(KEY_LIGHTS, true)
    }
}

internal fun christmasCountdownLabel(): String {
    val cal = Calendar.getInstance()
    val month = cal.get(Calendar.MONTH)
    val day = cal.get(Calendar.DAY_OF_MONTH)
    return when {
        month == Calendar.DECEMBER && day == 25 -> "Merry Christmas"
        month == Calendar.DECEMBER && day == 24 -> "Christmas Eve"
        month == Calendar.DECEMBER && day < 24 -> "${25 - day}d to Christmas"
        else -> "Winter Edition"
    }
}

private data class SnowflakeParticle(
    val xFrac: Float,
    val yOffset: Float,
    val speed: Float,
    val radiusDp: Float,
    val alpha: Float,
    val driftAmp: Float,
    val driftFreq: Float,
    val phase: Float
)

/**
 * Silky 60/120fps GPU-drawn snowfall overlay.
 * Reads frameTime ONLY inside Canvas draw scope so Compose never recomposes during animation.
 */
@Composable
internal fun WippixChristmasSnowOverlay(
    enabled: Boolean,
    modifier: Modifier = Modifier,
    flakeCount: Int = 48
) {
    if (!enabled) return
    val reduceMotion = LocalWippixReduceMotion.current
    if (reduceMotion) return
    val context = androidx.compose.ui.platform.LocalContext.current
    val isBudget = remember(context) { WippixDeviceTier.isBudgetDevice(context) }
    val effectiveCount = remember(flakeCount, isBudget) {
        if (isBudget) (flakeCount / 3).coerceIn(12, 18) else flakeCount.coerceAtMost(36)
    }

    val flakes = remember(effectiveCount) {
        val rng = Random(20261225)
        List(effectiveCount) { i ->
            val depth = i.toFloat() / effectiveCount.coerceAtLeast(1)
            SnowflakeParticle(
                xFrac = rng.nextFloat(),
                yOffset = rng.nextFloat(),
                speed = 0.032f + depth * 0.058f,
                radiusDp = 1.1f + depth * 2.4f,
                alpha = 0.24f + depth * 0.54f,
                driftAmp = 8f + depth * 16f,
                driftFreq = 0.5f + rng.nextFloat() * 0.9f,
                phase = rng.nextFloat() * (2f * PI.toFloat())
            )
        }
    }
    val frameTimeNanos = remember { mutableLongStateOf(0L) }
    LaunchedEffect(enabled, isBudget) {
        val start = withFrameNanos { it }
        var lastEmit = 0L
        val minStepNs = if (isBudget) 33_000_000L else 16_000_000L // 30fps on budget, 60fps on flagship
        while (true) {
            withFrameNanos { now ->
                if (now - lastEmit >= minStepNs) {
                    lastEmit = now
                    frameTimeNanos.longValue = now - start
                }
            }
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val tSec = frameTimeNanos.longValue / 1_000_000_000f
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas
        val dpToPx = density
        for (i in flakes.indices) {
            val f = flakes[i]
            val yFrac = (f.yOffset + tSec * f.speed) % 1.08f - 0.04f
            val xPx = ((f.xFrac * w) + sin(tSec * f.driftFreq + f.phase) * (f.driftAmp * dpToPx) + w) % w
            val yPx = yFrac * h
            val rPx = f.radiusDp * dpToPx
            val center = Offset(xPx, yPx)
            if (!isBudget) {
                drawCircle(
                    color = Color(0xFFE8F6FF).copy(alpha = f.alpha * 0.25f),
                    radius = rPx * 2.0f,
                    center = center
                )
            }
            drawCircle(
                color = Color.White.copy(alpha = f.alpha),
                radius = rPx,
                center = center
            )
        }
    }
}

/**
 * Tasteful, subtle frosted holiday bokeh garland along the top edge (zero per-frame Brush allocations!).
 */
@Composable
internal fun WippixChristmasLightsStrand(
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    if (!enabled) return
    val context = androidx.compose.ui.platform.LocalContext.current
    val isBudget = remember(context) { WippixDeviceTier.isBudgetDevice(context) }
    val colors = remember {
        listOf(
            Color(0xFFFFD166), // Warm gold
            Color(0xFF7DD3FC), // Ice cyan
            Color(0xFFFF6B6B), // Holiday ruby
            Color(0xFF6EE7B7), // Pine emerald
            Color(0xFFFFE8A3)  // Champagne
        )
    }
    val frameTimeNanos = remember { mutableLongStateOf(0L) }
    LaunchedEffect(enabled, isBudget) {
        val start = withFrameNanos { it }
        var lastEmit = 0L
        val minStepNs = if (isBudget) 66_000_000L else 33_000_000L
        while (true) {
            withFrameNanos { now ->
                if (now - lastEmit >= minStepNs) {
                    lastEmit = now
                    frameTimeNanos.longValue = now - start
                }
            }
        }
    }
    Canvas(modifier = modifier.fillMaxWidth().height(26.dp)) {
        val tSec = frameTimeNanos.longValue / 1_000_000_000f
        val count = if (isBudget) 7 else 11
        val step = size.width / (count + 1)
        val dpToPx = density
        for (i in 0 until count) {
            val cx = step * (i + 1)
            val cy = 5f * dpToPx + sin(i * 0.9f) * 3f * dpToPx
            val twinkle = 0.55f + 0.45f * cos(tSec * 1.6f + i * 1.15f)
            val col = colors[i % colors.size]
            val center = Offset(cx, cy)
            drawCircle(
                color = col.copy(alpha = 0.14f * twinkle),
                radius = 12f * dpToPx,
                center = center
            )
            drawCircle(
                color = col.copy(alpha = 0.34f * twinkle),
                radius = 6f * dpToPx,
                center = center
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.85f * twinkle),
                radius = 2f * dpToPx,
                center = center
            )
        }
    }
}

/**
 * Crisp vector Santa / Christmas hat perched on top of the Wippix logo in Settings.
 */
@Composable
internal fun WippixChristmasHat(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cone = androidx.compose.ui.graphics.Path().apply {
            moveTo(w * 0.16f, h * 0.76f)
            cubicTo(w * 0.24f, h * 0.28f, w * 0.58f, h * 0.10f, w * 0.88f, h * 0.24f)
            cubicTo(w * 0.74f, h * 0.38f, w * 0.68f, h * 0.56f, w * 0.72f, h * 0.76f)
            close()
        }
        drawPath(
            path = cone,
            brush = Brush.linearGradient(listOf(Color(0xFFF43F5E), Color(0xFFBE123C)))
        )
        // Fluffy white brim
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(w * 0.08f, h * 0.68f),
            size = androidx.compose.ui.geometry.Size(w * 0.68f, h * 0.22f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(h * 0.11f, h * 0.11f)
        )
        // Soft pom-pom at tip
        drawCircle(
            color = Color.White,
            radius = w * 0.12f,
            center = Offset(w * 0.88f, h * 0.25f)
        )
    }
}

/**
 * Generates a rich, high-resolution Christmas Winter Aurora wallpaper (midnight sky,
 * emerald & sapphire aurora ribbons, twinkling starlight, and snow-dusted alpine pines)
 * designed to showcase Wippix's real-time 120fps Liquid Glass refraction.
 */
internal fun generateChristmasWallpaperBitmap(width: Int = 1080, height: Int = 2400): Bitmap {
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val c = AndroidCanvas(bmp)
    val w = width.toFloat()
    val h = height.toFloat()

    // 1. Deep Arctic night sky gradient
    val skyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f, 0f, 0f, h,
            intArrayOf(
                android.graphics.Color.rgb(6, 15, 34),
                android.graphics.Color.rgb(11, 31, 61),
                android.graphics.Color.rgb(15, 52, 76),
                android.graphics.Color.rgb(12, 26, 46),
                android.graphics.Color.rgb(7, 13, 24)
            ),
            floatArrayOf(0f, 0.28f, 0.56f, 0.82f, 1f),
            Shader.TileMode.CLAMP
        )
    }
    c.drawRect(0f, 0f, w, h, skyPaint)

    // 2. Luminous northern aurora blooms (emerald, ice cyan, warm holiday crimson/gold shimmer)
    fun drawBloom(cx: Float, cy: Float, r: Float, color: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(cx, cy, r, intArrayOf(color, android.graphics.Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
        }
        c.drawCircle(cx, cy, r, p)
    }
    drawBloom(w * 0.24f, h * 0.26f, w * 0.82f, android.graphics.Color.argb(150, 32, 224, 178))
    drawBloom(w * 0.78f, h * 0.36f, w * 0.76f, android.graphics.Color.argb(135, 56, 189, 248))
    drawBloom(w * 0.52f, h * 0.18f, w * 0.62f, android.graphics.Color.argb(95, 167, 139, 250))
    drawBloom(w * 0.30f, h * 0.62f, w * 0.70f, android.graphics.Color.argb(85, 251, 191, 36))
    drawBloom(w * 0.74f, h * 0.70f, w * 0.65f, android.graphics.Color.argb(95, 244, 63, 94))

    // 3. Soft diagonal aurora ribbons
    val ribbonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        shader = LinearGradient(
            0f, h * 0.15f, w, h * 0.58f,
            intArrayOf(
                android.graphics.Color.argb(0, 45, 212, 191),
                android.graphics.Color.argb(95, 94, 234, 212),
                android.graphics.Color.argb(80, 125, 211, 252),
                android.graphics.Color.argb(0, 167, 139, 250)
            ),
            floatArrayOf(0f, 0.35f, 0.68f, 1f),
            Shader.TileMode.CLAMP
        )
    }
    val ribbon = Path().apply {
        moveTo(0f, h * 0.34f)
        cubicTo(w * 0.30f, h * 0.16f, w * 0.68f, h * 0.44f, w, h * 0.24f)
        lineTo(w, h * 0.44f)
        cubicTo(w * 0.66f, h * 0.62f, w * 0.32f, h * 0.36f, 0f, h * 0.52f)
        close()
    }
    c.drawPath(ribbon, ribbonPaint)

    // 4. Crisp starlight + subtle bokeh snow glints
    val rng = Random(12252026)
    val starPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    repeat(130) {
        val sx = rng.nextFloat() * w
        val sy = rng.nextFloat() * h * 0.72f
        val sr = 1.0f + rng.nextFloat() * 2.4f
        starPaint.color = android.graphics.Color.argb((110 + rng.nextInt(145)), 245, 250, 255)
        c.drawCircle(sx, sy, sr, starPaint)
    }

    // 5. Distant moonlit alpine ridge
    val ridgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f, h * 0.72f, 0f, h,
            intArrayOf(android.graphics.Color.rgb(22, 44, 72), android.graphics.Color.rgb(9, 17, 30)),
            null, Shader.TileMode.CLAMP
        )
    }
    val ridge = Path().apply {
        moveTo(0f, h * 0.80f)
        lineTo(w * 0.22f, h * 0.74f)
        lineTo(w * 0.48f, h * 0.79f)
        lineTo(w * 0.76f, h * 0.72f)
        lineTo(w, h * 0.78f)
        lineTo(w, h)
        lineTo(0f, h)
        close()
    }
    c.drawPath(ridge, ridgePaint)

    // 6. Foreground snow-dusted evergreen silhouettes
    val treePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(8, 16, 28)
    }
    val treePositions = listOf(0.06f to 0.16f, 0.16f to 0.21f, 0.28f to 0.14f, 0.74f to 0.15f, 0.86f to 0.22f, 0.96f to 0.17f)
    for ((txFrac, thFrac) in treePositions) {
        val cx = w * txFrac
        val baseY = h * 0.96f
        val treeH = h * thFrac
        val treeW = treeH * 0.34f
        val treePath = Path().apply {
            moveTo(cx, baseY - treeH)
            lineTo(cx - treeW * 0.55f, baseY - treeH * 0.55f)
            lineTo(cx - treeW * 0.25f, baseY - treeH * 0.55f)
            lineTo(cx - treeW * 0.82f, baseY - treeH * 0.22f)
            lineTo(cx - treeW * 0.40f, baseY - treeH * 0.22f)
            lineTo(cx - treeW, baseY)
            lineTo(cx + treeW, baseY)
            lineTo(cx + treeW * 0.40f, baseY - treeH * 0.22f)
            lineTo(cx + treeW * 0.82f, baseY - treeH * 0.22f)
            lineTo(cx + treeW * 0.25f, baseY - treeH * 0.55f)
            lineTo(cx + treeW * 0.55f, baseY - treeH * 0.55f)
            close()
        }
        c.drawPath(treePath, treePaint)
    }

    // 7. Gentle snow ground glow
    val snowGround = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f, h * 0.88f, 0f, h,
            intArrayOf(android.graphics.Color.argb(0, 210, 232, 255), android.graphics.Color.argb(120, 170, 206, 240)),
            null, Shader.TileMode.CLAMP
        )
    }
    c.drawRect(0f, h * 0.88f, w, h, snowGround)
    return bmp
}
