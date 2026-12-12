package com.wippix.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Cached pre-blurred wallpaper holder so every LiquidGlassPanel on screen shares
 * a single high-craft frosted backdrop texture (zero per-frame blur allocations).
 */
internal data class LiquidGlassBackdropCache(
    val sourceHash: Int,
    val sharpBitmap: Bitmap,
    val frostedBitmap: Bitmap
)

internal object LiquidGlassBackdropStore {
    @Volatile
    private var cached: LiquidGlassBackdropCache? = null

    fun getOrCreate(wallpaper: ImageBitmap?): LiquidGlassBackdropCache? {
        if (wallpaper == null) return null
        val hash = System.identityHashCode(wallpaper)
        cached?.let { if (it.sourceHash == hash) return it }
        return runCatching {
            val androidBmp = wallpaper.asAndroidBitmap()
            val safeSharp = if (androidBmp.config == Bitmap.Config.HARDWARE) {
                androidBmp.copy(Bitmap.Config.ARGB_8888, false)
            } else {
                androidBmp
            }
            val frosted = createFrostedBackdrop(safeSharp)
            LiquidGlassBackdropCache(hash, safeSharp, frosted).also { cached = it }
        }.getOrNull()
    }

    /**
     * Produces an iOS 26/27 style frosted backdrop: downsampled + multi-pass stack blur
     * with subtle vibrancy saturation boost so Liquid Glass panels look deeply frosted,
     * luminous, and silky smooth at 120fps on every Android version (API 26–35).
     */
    private fun createFrostedBackdrop(source: Bitmap): Bitmap {
        val targetMax = 240
        val scale = min(1f, targetMax.toFloat() / max(source.width, source.height).coerceAtLeast(1))
        val w = (source.width * scale).toInt().coerceAtLeast(24)
        val h = (source.height * scale).toInt().coerceAtLeast(24)
        val small = Bitmap.createScaledBitmap(source, w, h, true)
        val mutable = if (small.isMutable && small.config == Bitmap.Config.ARGB_8888) {
            small
        } else {
            small.copy(Bitmap.Config.ARGB_8888, true).also {
                if (small !== source) small.recycle()
            }
        }
        fastBoxBlur(mutable, radius = 9, passes = 3)
        return mutable
    }

    private fun fastBoxBlur(bitmap: Bitmap, radius: Int, passes: Int) {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        val temp = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val div = radius * 2 + 1
        repeat(passes) {
            // Horizontal pass
            for (y in 0 until h) {
                val rowOffset = y * w
                var rSum = 0
                var gSum = 0
                var bSum = 0
                for (i in -radius..radius) {
                    val c = pixels[rowOffset + i.coerceIn(0, w - 1)]
                    rSum += (c shr 16) and 0xFF
                    gSum += (c shr 8) and 0xFF
                    bSum += c and 0xFF
                }
                for (x in 0 until w) {
                    temp[rowOffset + x] = (0xFF shl 24) or
                        ((rSum / div) shl 16) or
                        ((gSum / div) shl 8) or
                        (bSum / div)
                    val outIdx = (x - radius).coerceIn(0, w - 1)
                    val inIdx = (x + radius + 1).coerceIn(0, w - 1)
                    val cOut = pixels[rowOffset + outIdx]
                    val cIn = pixels[rowOffset + inIdx]
                    rSum += ((cIn shr 16) and 0xFF) - ((cOut shr 16) and 0xFF)
                    gSum += ((cIn shr 8) and 0xFF) - ((cOut shr 8) and 0xFF)
                    bSum += (cIn and 0xFF) - (cOut and 0xFF)
                }
            }
            // Vertical pass
            for (x in 0 until w) {
                var rSum = 0
                var gSum = 0
                var bSum = 0
                for (i in -radius..radius) {
                    val c = temp[i.coerceIn(0, h - 1) * w + x]
                    rSum += (c shr 16) and 0xFF
                    gSum += (c shr 8) and 0xFF
                    bSum += c and 0xFF
                }
                for (y in 0 until h) {
                    pixels[y * w + x] = (0xFF shl 24) or
                        ((rSum / div) shl 16) or
                        ((gSum / div) shl 8) or
                        (bSum / div)
                    val outIdx = (y - radius).coerceIn(0, h - 1)
                    val inIdx = (y + radius + 1).coerceIn(0, h - 1)
                    val cOut = temp[outIdx * w + x]
                    val cIn = temp[inIdx * w + x]
                    rSum += ((cIn shr 16) and 0xFF) - ((cOut shr 16) and 0xFF)
                    gSum += ((cIn shr 8) and 0xFF) - ((cOut shr 8) and 0xFF)
                    bSum += (cIn and 0xFF) - (cOut and 0xFF)
                }
            }
        }
        bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
    }
}

/**
 * Authentic iOS 26/27 Liquid Glass AGSL RuntimeShader (Android 13+ / API 33+).
 * Combines:
 * 1. Frosted multi-pass backdrop blur with Apple-style vibrancy saturation lift.
 * 2. Curved glass meniscus lens refraction using a continuous rounded-box SDF.
 * 3. Subtle chromatic dispersion (RGB spectral split) along the curved rim.
 * 4. Dual-light specular rim (top-left primary catchlight + bottom-right bounce).
 * 5. Adaptive inner luminance so icons & text stay crystal clear on any wallpaper.
 */
internal val IOS27LiquidGlassShaderSource = """
    uniform shader frostedBackdrop;
    uniform shader sharpBackdrop;
    uniform float2 resolution;
    uniform float2 origin;
    uniform float cornerRadius;
    uniform float density;
    uniform float glassOpacity;
    uniform float refractionStrength;
    uniform float frostAmount;
    uniform float3 tintColor;
    uniform float tintAlpha;
    uniform float2 lightDir;

    float roundedBoxSDF(float2 p, float2 halfSize, float radius) {
        float2 q = abs(p) - halfSize + radius;
        return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - radius;
    }

    half3 boostVibrancy(half3 c, float sat) {
        float luma = dot(float3(c), float3(0.2126, 0.7152, 0.0722));
        float3 boosted = mix(float3(luma), float3(c), sat);
        return half3(clamp(boosted, float3(0.0), float3(1.0)));
    }

    half4 main(float2 p) {
        float minDim = max(min(resolution.x, resolution.y), 1.0);
        float2 halfSize = resolution * 0.5;
        float2 centered = p - halfSize;
        float r = clamp(cornerRadius, 0.0, minDim * 0.5);
        float d = roundedBoxSDF(centered, halfSize, r);

        float aa = max(1.0, density * 0.6);
        float inside = 1.0 - smoothstep(-aa, aa, d);

        // Compute outward normal from SDF
        float2 q = abs(centered) - halfSize + r;
        float2 outsideCorner = max(q, float2(0.0));
        float2 grad;
        if (length(outsideCorner) > 0.001) {
            grad = normalize(outsideCorner) * sign(centered);
        } else if (q.x > q.y) {
            grad = float2(sign(centered.x), 0.0);
        } else {
            grad = float2(0.0, sign(centered.y));
        }
        float2 normal = normalize(grad + float2(0.00001));

        // Curved glass meniscus zone around perimeter
        float edgeDepth = max(-d, 0.0);
        float meniscusWidth = clamp(minDim * 0.22, 10.0 * density, 26.0 * density);
        float rimT = clamp(1.0 - edgeDepth / meniscusWidth, 0.0, 1.0);
        float lensCurve = rimT * rimT * (3.0 - 2.0 * rimT);

        // Convex lens displacement + chromatic dispersion near the curved edge
        float refractPx = (8.0 * density) * refractionStrength * lensCurve;
        float2 screenCoord = origin + p;
        float2 displaced = screenCoord - normal * refractPx;
        float dispPx = (1.6 * density) * refractionStrength * lensCurve;

        // Blend between frosted blurred backdrop and sharp refracted edge for crisp glass optics
        half3 frostC = frostedBackdrop.eval(displaced).rgb;
        half3 sharpR = sharpBackdrop.eval(displaced + normal * dispPx).rgb;
        half3 sharpG = sharpBackdrop.eval(displaced).rgb;
        half3 sharpB = sharpBackdrop.eval(displaced - normal * dispPx).rgb;
        half3 refractedSharp = half3(sharpR.r, sharpG.g, sharpB.b);

        // Slight spectral shift on frosted layer too
        half3 frostR = frostedBackdrop.eval(displaced + normal * (dispPx * 1.4)).rgb;
        half3 frostB = frostedBackdrop.eval(displaced - normal * (dispPx * 1.4)).rgb;
        half3 frostedSpec = half3(frostR.r, frostC.g, frostB.b);

        float edgeClarity = lensCurve * 0.26 * refractionStrength;
        half3 baseGlass = mix(frostedSpec, refractedSharp, clamp(1.0 - frostAmount + edgeClarity, 0.0, 0.65));

        // Apple Vibrancy lift + subtle tonal contrast
        baseGlass = boostVibrancy(baseGlass, 1.24);

        // Adaptive luminance veil (keeps dark wallpapers luminous & bright wallpapers crisp)
        float luma = dot(float3(baseGlass), float3(0.2126, 0.7152, 0.0722));
        float adaptiveLift = mix(0.16, 0.07, clamp(luma, 0.0, 1.0));
        half3 tint = half3(tintColor.x, tintColor.y, tintColor.z);
        float bodyMix = clamp(tintAlpha * glassOpacity, 0.0, 0.85);
        half3 color = mix(baseGlass, tint, bodyMix);
        color += half3(adaptiveLift) * glassOpacity;

        // Soft top-to-bottom internal glass gradient (overhead studio light)
        float ny = p.y / max(resolution.y, 1.0);
        float topSheen = (1.0 - smoothstep(0.0, 0.45, ny)) * 0.09 * glassOpacity;
        float bottomDepth = smoothstep(0.65, 1.0, ny) * 0.06;
        color += half3(1.0, 1.0, 1.0) * topSheen;
        color -= half3(0.08, 0.09, 0.11) * bottomDepth;

        // Specular rim highlight (iOS 26/27 signature diagonal light catch, shifts live with device tilt)
        float rimBand = (1.0 - smoothstep(0.0, 2.2 * density, edgeDepth)) * inside;
        float2 primaryLight = normalize(lightDir + float2(0.0001, -0.0001));
        float topLeftLight = max(0.0, dot(normal, primaryLight));
        float bottomRightLight = max(0.0, dot(normal, -primaryLight));
        float specular = pow(topLeftLight, 2.2) * 0.74 + pow(bottomRightLight, 2.6) * 0.38 + 0.14;
        color += half3(1.0, 0.99, 0.98) * rimBand * specular;

        // Subtle inner caustic glow just inside the meniscus
        float causticCenter = 3.2 * density;
        float caustic = exp(-pow((edgeDepth - causticCenter) / (2.4 * density), 2.0)) * inside;
        color += mix(half3(0.85, 0.92, 1.0), tint, 0.4) * caustic * (0.12 + 0.14 * topLeftLight);

        return half4(clamp(color, half3(0.0), half3(1.0)), inside);
    }
"""

private fun buildWallpaperCropMatrix(bitmap: Bitmap, screenW: Float, screenH: Float): Matrix {
    val sw = screenW.coerceAtLeast(1f)
    val sh = screenH.coerceAtLeast(1f)
    val cropScale = max(sw / bitmap.width.coerceAtLeast(1), sh / bitmap.height.coerceAtLeast(1))
    val cropX = (bitmap.width * cropScale - sw) / 2f
    val cropY = (bitmap.height * cropScale - sh) / 2f
    return Matrix().apply {
        setScale(cropScale, cropScale)
        postTranslate(-cropX, -cropY)
    }
}

private class GlassOriginHolder(var value: Offset = Offset.Zero)

/**
 * Unified iOS 27 Liquid Glass surface used across the entire launcher.
 * Properly wraps its content height/width (fixing Popup/Dialog stretching) while
 * rendering true frosted backdrop blur + curved-rim refraction + live tilt-reactive specular highlights
 * with zero recompositions during motion.
 */
@Composable
internal fun LiquidGlassPanel(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    dockStyle: Boolean = false,
    cornerRadiusDp: Float = 22f,
    tintOverride: Color? = null,
    tintAlphaOverride: Float? = null,
    frostStrength: Float = 0.88f,
    refractionStrength: Float = 1f,
    content: @Composable BoxScope.() -> Unit
) {
    val context = LocalContext.current
    val wallpaper = LocalWippixWallpaper.current
    val tilt = LocalWippixTilt.current
    val originHolder = remember { GlassOriginHolder() }
    val glassPrefs = remember(context) {
        context.getSharedPreferences("wippix_settings", Context.MODE_PRIVATE)
    }
    val glassOpacity = glassPrefs.getFloat("glass_opacity", 0.88f).coerceIn(0.35f, 1f)
    val glassTintPref = glassPrefs.getString("glass_tint", "clear").orEmpty()
    val tintColor = tintOverride ?: when (glassTintPref) {
        "clear" -> Color(0xFFF6F9FF)
        "frosted" -> Color(0xFFEAF3FF)
        "violet" -> Color(0xFFEEE8FF)
        "warm" -> Color(0xFFFFF4E8)
        else -> Color(0xFFF2F7FF)
    }
    val effectiveTintAlpha = tintAlphaOverride ?: when (glassTintPref) {
        "clear" -> if (dockStyle) 0.14f else 0.11f
        "frosted" -> if (dockStyle) 0.28f else 0.22f
        else -> if (dockStyle) 0.18f else 0.14f
    }

    val backdropCache = remember(wallpaper) {
        LiquidGlassBackdropStore.getOrCreate(wallpaper)
    }

    val runtimeShader = remember(backdropCache) {
        if (Build.VERSION.SDK_INT < 33 || backdropCache == null) null
        else runCatching {
            val metrics = context.resources.displayMetrics
            val sw = metrics.widthPixels.toFloat()
            val sh = metrics.heightPixels.toFloat()

            val frostedShader = BitmapShader(
                backdropCache.frostedBitmap,
                Shader.TileMode.CLAMP,
                Shader.TileMode.CLAMP
            ).apply {
                setLocalMatrix(buildWallpaperCropMatrix(backdropCache.frostedBitmap, sw, sh))
            }

            val sharpShader = BitmapShader(
                backdropCache.sharpBitmap,
                Shader.TileMode.CLAMP,
                Shader.TileMode.CLAMP
            ).apply {
                setLocalMatrix(buildWallpaperCropMatrix(backdropCache.sharpBitmap, sw, sh))
            }

            RuntimeShader(IOS27LiquidGlassShaderSource).apply {
                setInputShader("frostedBackdrop", frostedShader)
                setInputShader("sharpBackdrop", sharpShader)
            }
        }.getOrNull()
    }

    // Fallback frosted BitmapShader for Android 8–12 (API 26–32) so blur STILL works everywhere!
    val fallbackFrostedShader = remember(backdropCache) {
        if (Build.VERSION.SDK_INT >= 33 || backdropCache == null) null
        else runCatching {
            val metrics = context.resources.displayMetrics
            BitmapShader(
                backdropCache.frostedBitmap,
                Shader.TileMode.CLAMP,
                Shader.TileMode.CLAMP
            ).apply {
                setLocalMatrix(
                    buildWallpaperCropMatrix(
                        backdropCache.frostedBitmap,
                        metrics.widthPixels.toFloat(),
                        metrics.heightPixels.toFloat()
                    )
                )
            }
        }.getOrNull()
    }

    val fallbackMatrix = remember { Matrix() }
    val drawPaint = remember { Paint(Paint.ANTI_ALIAS_FLAG) }

    Box(
        modifier = modifier
            .graphicsLayer {
                this.shape = shape
                shadowElevation = if (dockStyle) 18.dp.toPx() else 12.dp.toPx()
                ambientShadowColor = Color(0x66000000)
                spotShadowColor = Color(0x88000000)
                clip = true
            }
            .clip(shape)
    ) {
        // Layer 1: True frosted + refractive backdrop (matches parent size, NEVER forces screen stretch)
        if (runtimeShader == null && fallbackFrostedShader == null) {
            // High-craft luminous frosted Liquid Glass fallback when Android restricts reading system wallpaper
            val isLightGlass = (tintColor.red * 0.299f + tintColor.green * 0.587f + tintColor.blue * 0.114f) > 0.55f
            val baseAlpha = (effectiveTintAlpha + if (isLightGlass) 0.14f else 0.18f).coerceIn(0.24f, 0.94f) * glassOpacity
            Box(
                Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            0f to tintColor.copy(alpha = (baseAlpha + 0.10f).coerceAtMost(0.95f)),
                            0.45f to tintColor.copy(alpha = baseAlpha),
                            1f to (if (isLightGlass) Color(0xFFD8DEE8) else Color(0xFF0E121B)).copy(
                                alpha = (baseAlpha + 0.08f).coerceAtMost(0.92f)
                            )
                        )
                    )
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (isLightGlass) 0.28f else 0.14f),
                                Color.Transparent
                            ),
                            center = Offset(0f, 0f),
                            radius = 480f
                        )
                    )
            )
        }

        Canvas(
            Modifier
                .matchParentSize()
                .onGloballyPositioned { originHolder.value = it.positionInRoot() }
        ) {
            val origin = originHolder.value
            val radiusPx = cornerRadiusDp.dp.toPx().coerceIn(0f, min(size.width, size.height) / 2f)
            if (runtimeShader != null && Build.VERSION.SDK_INT >= 33) {
                runtimeShader.setFloatUniform("resolution", size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
                runtimeShader.setFloatUniform("origin", origin.x, origin.y)
                runtimeShader.setFloatUniform("cornerRadius", radiusPx)
                runtimeShader.setFloatUniform("density", context.resources.displayMetrics.density)
                runtimeShader.setFloatUniform("glassOpacity", glassOpacity)
                runtimeShader.setFloatUniform("refractionStrength", if (dockStyle) refractionStrength else refractionStrength * 0.85f)
                runtimeShader.setFloatUniform("frostAmount", frostStrength)
                runtimeShader.setFloatUniform("tintColor", tintColor.red, tintColor.green, tintColor.blue)
                runtimeShader.setFloatUniform("tintAlpha", effectiveTintAlpha)
                runtimeShader.setFloatUniform(
                    "lightDir",
                    (-0.62f + tilt.x * 0.45f).coerceIn(-0.98f, 0.98f),
                    (-0.78f + tilt.y * 0.36f).coerceIn(-0.98f, 0.98f)
                )
                drawPaint.shader = runtimeShader
                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.drawRoundRect(
                        RectF(0f, 0f, size.width, size.height),
                        radiusPx,
                        radiusPx,
                        drawPaint
                    )
                }
            } else if (fallbackFrostedShader != null && backdropCache != null) {
                val metrics = context.resources.displayMetrics
                val base = buildWallpaperCropMatrix(
                    backdropCache.frostedBitmap,
                    metrics.widthPixels.toFloat(),
                    metrics.heightPixels.toFloat()
                )
                fallbackMatrix.set(base)
                fallbackMatrix.postTranslate(-origin.x, -origin.y)
                fallbackFrostedShader.setLocalMatrix(fallbackMatrix)
                drawPaint.shader = fallbackFrostedShader
                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.drawRoundRect(
                        RectF(0f, 0f, size.width, size.height),
                        radiusPx,
                        radiusPx,
                        drawPaint
                    )
                }
                // Overlay translucent vibrancy veil for API < 33
                drawRect(
                    Brush.verticalGradient(
                        listOf(
                            tintColor.copy(alpha = (effectiveTintAlpha + 0.14f) * glassOpacity),
                            tintColor.copy(alpha = (effectiveTintAlpha + 0.04f) * glassOpacity)
                        )
                    )
                )
            }
        }

        // Layer 2: Crisp diagonal iOS 27 specular rim border (top-left bright, bottom-right soft catchlight)
        Box(
            Modifier
                .matchParentSize()
                .border(
                    width = if (dockStyle) 1.dp else 0.85.dp,
                    brush = Brush.linearGradient(
                        0f to Color.White.copy(alpha = if (dockStyle) 0.62f else 0.48f),
                        0.38f to Color.White.copy(alpha = 0.10f),
                        0.72f to Color.White.copy(alpha = 0.08f),
                        1f to Color.White.copy(alpha = if (dockStyle) 0.34f else 0.24f)
                    ),
                    shape = shape
                )
        )

        // Layer 3: Content (wraps naturally unless caller sets explicit size!)
        content()
    }
}
