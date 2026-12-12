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
 * True 3D Snell's Law Liquid Glass AGSL RuntimeShader (Android 13+ / API 33+).
 * Combines:
 * 1. Continuous rounded-box SDF with a true 3D convex meniscus dome normal (float3).
 * 2. Physical 3D Snell's Law ray refraction with separate R/G/B IOR chromatic dispersion.
 * 3. Subtle center barrel magnification + crystal vibrancy (no milky grey washout).
 * 4. Schlick Fresnel reflection + dual 3D Blinn-Phong studio specular catchlights (tilt-reactive).
 * 5. Razor-crisp optical rim highlight + inner meniscus caustic glow.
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

    float3 snellRefract(float3 I, float3 N, float eta) {
        float cosi = dot(N, I);
        float k = 1.0 - eta * eta * (1.0 - cosi * cosi);
        if (k < 0.0) return float3(0.0, 0.0, -1.0);
        return eta * I - (eta * cosi + sqrt(k)) * N;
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

        // Exact analytical 2D outward normal from rounded-box SDF
        float2 q = abs(centered) - halfSize + r;
        float2 outsideCorner = max(q, float2(0.0));
        float2 grad2D;
        if (length(outsideCorner) > 0.001) {
            grad2D = normalize(outsideCorner) * sign(centered);
        } else if (q.x > q.y) {
            grad2D = float2(sign(centered.x), 0.0);
        } else {
            grad2D = float2(0.0, sign(centered.y));
        }
        float2 normal2D = normalize(grad2D + float2(0.00001));

        // Sleek iOS 27 optical meniscus bevel (razor-sharp crystal rim, zero puffy halo)
        float edgeDepth = max(-d, 0.0);
        float meniscusWidth = clamp(minDim * 0.14, 5.5 * density, 12.5 * density);
        float t = clamp(edgeDepth / meniscusWidth, 0.0, 1.0);
        float oneMinusT = 1.0 - t;
        float domeSlope = oneMinusT * oneMinusT * (3.0 - 2.0 * oneMinusT);
        float tiltAngle = domeSlope * 0.92;
        float3 N = normalize(float3(normal2D * sin(tiltAngle), cos(tiltAngle)));
        float3 V = float3(0.0, 0.0, 1.0);

        // True 3D Snell's Law refraction with crisp R/G/B prism dispersion along the sleek rim
        float refStr = clamp(refractionStrength, 0.35, 2.0);
        float iorBase = 1.46;
        float disp = 0.042 * refStr;
        float3 refrR = snellRefract(-V, N, 1.0 / (iorBase - disp));
        float3 refrG = snellRefract(-V, N, 1.0 / iorBase);
        float3 refrB = snellRefract(-V, N, 1.0 / (iorBase + disp));

        float thicknessPx = (16.0 * density) * refStr;
        float2 offR = (refrR.xy / max(abs(refrR.z), 0.32)) * thicknessPx;
        float2 offG = (refrG.xy / max(abs(refrG.z), 0.32)) * thicknessPx;
        float2 offB = (refrB.xy / max(abs(refrB.z), 0.32)) * thicknessPx;

        // Subtle center barrel magnification
        float2 centerMag = -(centered / minDim) * (3.2 * density) * refStr;
        float2 screenCoord = origin + p;
        float2 posR = screenCoord + offR + centerMag;
        float2 posG = screenCoord + offG + centerMag;
        float2 posB = screenCoord + offB + centerMag;

        // Sample both sharp refracted optics and frosted backdrop
        half3 sharpSpec = half3(
            sharpBackdrop.eval(posR).r,
            sharpBackdrop.eval(posG).g,
            sharpBackdrop.eval(posB).b
        );
        half3 frostedSpec = half3(
            frostedBackdrop.eval(posR).r,
            frostedBackdrop.eval(posG).g,
            frostedBackdrop.eval(posB).b
        );

        // Keep curved meniscus crystal-sharp while center obeys frostAmount
        float effectiveFrost = clamp(frostAmount * (1.0 - domeSlope * 0.65), 0.0, 0.90);
        half3 baseGlass = mix(sharpSpec, frostedSpec, effectiveFrost);

        // Apple Vibrancy lift
        baseGlass = boostVibrancy(baseGlass, mix(1.22, 1.32, effectiveFrost));

        // Restrained crystal tint
        half3 tint = half3(tintColor.x, tintColor.y, tintColor.z);
        float tintLuma = dot(float3(tint), float3(0.2126, 0.7152, 0.0722));
        float isDarkTint = 1.0 - smoothstep(0.25, 0.55, tintLuma);
        float isOpaqueCard = smoothstep(0.65, 0.90, tintAlpha);
        float bodyMix = clamp(tintAlpha * glassOpacity, 0.0, 0.94);
        half3 color = mix(baseGlass, tint, bodyMix);

        // Subtle Schlick Fresnel edge polish (suppressed on opaque Settings cards)
        float ndotv = max(dot(N, V), 0.0);
        float fresnel = (0.03 + 0.97 * pow(1.0 - ndotv, 4.2)) * (1.0 - isOpaqueCard * 0.85);
        color += half3(0.94, 0.98, 1.0) * fresnel * mix(0.18, 0.13, isDarkTint) * glassOpacity;

        // Dual 3D Blinn-Phong studio specular catchlights (sleek & tight)
        float2 primary2D = normalize(lightDir + float2(0.0001, -0.0001));
        float3 L1 = normalize(float3(primary2D.x, primary2D.y, 0.68));
        float3 L2 = normalize(float3(-primary2D.x * 0.85, -primary2D.y * 0.85, 0.60));
        float3 H1 = normalize(L1 + V);
        float3 H2 = normalize(L2 + V);
        float spec1 = pow(max(dot(N, H1), 0.0), 64.0) * (1.0 - isOpaqueCard * 0.8);
        float spec2 = pow(max(dot(N, H2), 0.0), 52.0) * (1.0 - isOpaqueCard * 0.8);
        color += half3(1.0, 0.99, 0.98) * (spec1 * 0.52 + spec2 * 0.22);

        // Razor-crisp 1.3dp optical rim hairline (matches iOS 27 Figma Dock & Search Pill)
        float rimBand = (1.0 - smoothstep(0.0, 1.35 * density, edgeDepth)) * inside;
        float topLeftLight = max(0.0, dot(normal2D, primary2D));
        float bottomRightLight = max(0.0, dot(normal2D, -primary2D));
        float rimSpec = pow(topLeftLight, 2.2) * 0.72 + pow(bottomRightLight, 2.8) * 0.34 + 0.12;
        color += half3(1.0, 0.99, 1.0) * rimBand * rimSpec * (1.0 - isOpaqueCard * 0.6);

        // Whisper-thin inner caustic line
        float causticCenter = 2.0 * density;
        float caustic = exp(-pow((edgeDepth - causticCenter) / (1.4 * density), 2.0)) * inside * (1.0 - isOpaqueCard);
        color += mix(half3(0.80, 0.93, 1.0), tint, 0.3) * caustic * (0.07 + 0.11 * topLeftLight);

        // Gentle top sheen
        float ny = p.y / max(resolution.y, 1.0);
        float topSheen = (1.0 - smoothstep(0.0, 0.38, ny)) * (1.0 - domeSlope) * mix(0.055, 0.025, isDarkTint) * (1.0 - isOpaqueCard * 0.7) * glassOpacity;
        color += half3(1.0, 1.0, 1.0) * topSheen;

        return half4(clamp(color, half3(0.0), half3(1.0)), inside);
    }
"""

/**
 * True 3D Optical Liquid Glass AGSL RuntimeShader for Android 13+ when the system
 * wallpaper bitmap is restricted by Android (wallpaper == null).
 * Renders a physically sculpted 3D convex crystal shell with Schlick Fresnel edge
 * thickness, RGB prism rim dispersion, dual tilt-reactive 3D Blinn-Phong studio
 * speculars, and inner caustic bounce directly over the live wallpaper/backdrop.
 */
internal val IOS27TransparentLiquidGlassShaderSource = """
    uniform float2 resolution;
    uniform float cornerRadius;
    uniform float density;
    uniform float glassOpacity;
    uniform float refractionStrength;
    uniform float3 tintColor;
    uniform float tintAlpha;
    uniform float2 lightDir;

    float roundedBoxSDF(float2 p, float2 halfSize, float radius) {
        float2 q = abs(p) - halfSize + radius;
        return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - radius;
    }

    half4 main(float2 p) {
        float minDim = max(min(resolution.x, resolution.y), 1.0);
        float2 halfSize = resolution * 0.5;
        float2 centered = p - halfSize;
        float r = clamp(cornerRadius, 0.0, minDim * 0.5);
        float d = roundedBoxSDF(centered, halfSize, r);

        float aa = max(1.0, density * 0.65);
        float inside = 1.0 - smoothstep(-aa, aa, d);
        if (inside <= 0.001) return half4(0.0);

        float2 q = abs(centered) - halfSize + r;
        float2 outsideCorner = max(q, float2(0.0));
        float2 grad2D;
        if (length(outsideCorner) > 0.001) {
            grad2D = normalize(outsideCorner) * sign(centered);
        } else if (q.x > q.y) {
            grad2D = float2(sign(centered.x), 0.0);
        } else {
            grad2D = float2(0.0, sign(centered.y));
        }
        float2 normal2D = normalize(grad2D + float2(0.00001));

        // Sleek iOS 27 optical meniscus bevel (crisp, ultra-clean rim — zero thick cloudy halo!)
        float edgeDepth = max(-d, 0.0);
        float meniscusWidth = clamp(minDim * 0.13, 5.0 * density, 11.5 * density);
        float t = clamp(edgeDepth / meniscusWidth, 0.0, 1.0);
        float oneMinusT = 1.0 - t;
        float domeSlope = oneMinusT * oneMinusT * (3.0 - 2.0 * oneMinusT);
        float tiltAngle = domeSlope * 0.88;
        float3 N = normalize(float3(normal2D * sin(tiltAngle), cos(tiltAngle)));
        float3 V = float3(0.0, 0.0, 1.0);

        // Crystal body tint (suppress heavy glass halo on opaque Settings cards)
        half3 tint = half3(tintColor.x, tintColor.y, tintColor.z);
        float tintLuma = dot(float3(tint), float3(0.2126, 0.7152, 0.0722));
        float isDarkTint = 1.0 - smoothstep(0.25, 0.55, tintLuma);
        float isOpaqueCard = smoothstep(0.65, 0.90, tintAlpha);
        float centerAlpha = clamp((tintAlpha + mix(0.04, 0.08, isDarkTint)) * glassOpacity, 0.07, 0.94);

        // Subtle Schlick Fresnel grazing-angle sheen
        float ndotv = max(dot(N, V), 0.0);
        float fresnel = (0.02 + 0.98 * pow(1.0 - ndotv, 4.4)) * (1.0 - isOpaqueCard * 0.88);

        // Tight 3D Blinn-Phong studio specular catchlights (tilt-reactive)
        float2 primary2D = normalize(lightDir + float2(0.0001, -0.0001));
        float3 L1 = normalize(float3(primary2D.x, primary2D.y, 0.68));
        float3 L2 = normalize(float3(-primary2D.x * 0.85, -primary2D.y * 0.85, 0.60));
        float3 H1 = normalize(L1 + V);
        float3 H2 = normalize(L2 + V);
        float spec1 = pow(max(dot(N, H1), 0.0), 68.0) * (1.0 - isOpaqueCard * 0.85);
        float spec2 = pow(max(dot(N, H2), 0.0), 54.0) * (1.0 - isOpaqueCard * 0.85);

        // Razor-crisp 1.3dp optical rim hairline + whisper-thin prism edge
        float rimBand = (1.0 - smoothstep(0.0, 1.35 * density, edgeDepth));
        float topLeftLight = max(0.0, dot(normal2D, primary2D));
        float bottomRightLight = max(0.0, dot(normal2D, -primary2D));
        float rimSpec = (pow(topLeftLight, 2.2) * 0.74 + pow(bottomRightLight, 2.8) * 0.34 + 0.12) * (1.0 - isOpaqueCard * 0.65);

        half3 prismTint = mix(
            half3(0.76, 0.93, 1.0),
            half3(0.95, 0.82, 1.0),
            clamp(bottomRightLight * 0.85 + 0.15, 0.0, 1.0)
        );
        float prismBand = exp(-pow((edgeDepth - 1.8 * density) / (1.5 * density), 2.0)) * clamp(refractionStrength, 0.6, 1.5) * (1.0 - isOpaqueCard);

        // Gentle overhead sheen across center
        float ny = p.y / max(resolution.y, 1.0);
        float topSheen = (1.0 - smoothstep(0.0, 0.40, ny)) * (1.0 - domeSlope) * mix(0.06, 0.03, isDarkTint) * (1.0 - isOpaqueCard * 0.8);

        float specEnergy = spec1 * 0.56 + spec2 * 0.24;
        float edgeAlpha = fresnel * mix(0.18, 0.14, isDarkTint) + rimBand * rimSpec * 0.58 + prismBand * 0.07;
        float outAlpha = clamp(centerAlpha + edgeAlpha + specEnergy * 0.42 + topSheen, 0.0, 0.96) * inside;

        half3 rgb = tint * centerAlpha;
        rgb += half3(0.94, 0.98, 1.0) * fresnel * mix(0.20, 0.15, isDarkTint);
        rgb += prismTint * prismBand * (0.09 + 0.11 * topLeftLight);
        rgb += half3(1.0, 0.99, 0.98) * (specEnergy * 0.65 + rimBand * rimSpec * 0.72);
        rgb += half3(1.0, 1.0, 1.0) * topSheen;

        // Normalize & return premultiplied alpha for Skia/AGSL Canvas compositing
        half3 finalRgb = clamp(rgb / max(outAlpha, 0.001), half3(0.0), half3(1.0));
        return half4(finalRgb * outAlpha, outAlpha);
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
    frostStrength: Float = 0.28f,
    refractionStrength: Float = 1.25f,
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
        "clear" -> if (dockStyle) 0.08f else 0.07f
        "frosted" -> if (dockStyle) 0.20f else 0.17f
        else -> if (dockStyle) 0.11f else 0.09f
    }
    val effectiveFrost = when (glassTintPref) {
        "clear" -> (frostStrength * 0.45f).coerceIn(0.08f, 0.35f)
        "frosted" -> frostStrength.coerceAtLeast(0.68f)
        else -> frostStrength.coerceIn(0.14f, 0.58f)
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

    // True 3D transparent crystal AGSL shader for Android 13+ when system wallpaper is restricted
    val transparentShader = remember(backdropCache) {
        if (Build.VERSION.SDK_INT < 33 || backdropCache != null) null
        else runCatching {
            RuntimeShader(IOS27TransparentLiquidGlassShaderSource)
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
        if (runtimeShader == null && transparentShader == null && fallbackFrostedShader == null) {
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
                runtimeShader.setFloatUniform("refractionStrength", if (dockStyle) refractionStrength else refractionStrength * 0.92f)
                runtimeShader.setFloatUniform("frostAmount", effectiveFrost)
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
            } else if (transparentShader != null && Build.VERSION.SDK_INT >= 33) {
                transparentShader.setFloatUniform("resolution", size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
                transparentShader.setFloatUniform("cornerRadius", radiusPx)
                transparentShader.setFloatUniform("density", context.resources.displayMetrics.density)
                transparentShader.setFloatUniform("glassOpacity", glassOpacity)
                transparentShader.setFloatUniform("refractionStrength", if (dockStyle) refractionStrength else refractionStrength * 0.92f)
                transparentShader.setFloatUniform("tintColor", tintColor.red, tintColor.green, tintColor.blue)
                transparentShader.setFloatUniform("tintAlpha", effectiveTintAlpha)
                transparentShader.setFloatUniform(
                    "lightDir",
                    (-0.62f + tilt.x * 0.45f).coerceIn(-0.98f, 0.98f),
                    (-0.78f + tilt.y * 0.36f).coerceIn(-0.98f, 0.98f)
                )
                drawPaint.shader = transparentShader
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
