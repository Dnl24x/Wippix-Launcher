package com.wippix.launcher

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.media.AudioManager
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import android.view.View
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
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
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.security.MessageDigest
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// ─────────────────────────────────────────────────────────────────────────────
// 1. ZERO-OVERHEAD 120Hz LIQUID GLASS SETTINGS CACHE
// Eliminates repeated SharedPreferences disk/map lookups inside scrolling LiquidGlassPanels.
// ─────────────────────────────────────────────────────────────────────────────
internal object WippixGlassSettingsCache {
    @Volatile
    private var initialized = false
    @Volatile
    var glassOpacity: Float = 0.88f
        private set
    @Volatile
    var glassTint: String = "clear"
        private set

    fun ensureLoaded(context: Context) {
        if (initialized) return
        val prefs = context.getSharedPreferences("wippix_settings", Context.MODE_PRIVATE)
        glassOpacity = prefs.getFloat("glass_opacity", 0.88f).coerceIn(0.35f, 1f)
        glassTint = prefs.getString("glass_tint", "clear").orEmpty().ifBlank { "clear" }
        initialized = true
    }

    fun update(opacity: Float? = null, tint: String? = null) {
        opacity?.let { glassOpacity = it.coerceIn(0.35f, 1f) }
        tint?.let { glassTint = it.ifBlank { "clear" } }
        initialized = true
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 2. INTERACTIVE "GEL GLASS" TOUCH PHYSICS
// Swells & squishes smoothly under the user's finger like a real liquid droplet at 120Hz.
// ─────────────────────────────────────────────────────────────────────────────
internal fun Modifier.gelGlassTouch(
    interactionSource: MutableInteractionSource? = null,
    swellX: Float = 1.045f,
    squishY: Float = 0.965f
): Modifier = composed {
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val reduceMotion = LocalWippixReduceMotion.current
    val sx by animateFloatAsState(
        targetValue = if (pressed && !reduceMotion) swellX else 1f,
        animationSpec = spring(dampingRatio = 0.56f, stiffness = 480f),
        label = "gel-sx"
    )
    val sy by animateFloatAsState(
        targetValue = if (pressed && !reduceMotion) squishY else 1f,
        animationSpec = spring(dampingRatio = 0.56f, stiffness = 480f),
        label = "gel-sy"
    )
    this.graphicsLayer {
        scaleX = sx
        scaleY = sy
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 3. TRUE ICON-ORIGIN APP OPEN ANIMATION (ZERO DOUBLE-FRAME FLASH)
// Launches apps smoothly expanding straight out of the icon's coordinates!
// ─────────────────────────────────────────────────────────────────────────────
internal fun launchAppWithIconOriginAnimation(
    context: Context,
    anchorView: View?,
    packageName: String
): Boolean {
    val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
    launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val options = if (anchorView != null && anchorView.width > 0 && anchorView.height > 0) {
        runCatching {
            val cx = anchorView.width / 2
            val cy = anchorView.height / 2
            val w = (anchorView.width * 0.25f).toInt().coerceAtLeast(48)
            val h = (anchorView.height * 0.25f).toInt().coerceAtLeast(48)
            ActivityOptions.makeClipRevealAnimation(anchorView, cx - w / 2, cy - h / 2, w, h).toBundle()
        }.getOrElse {
            runCatching {
                ActivityOptions.makeScaleUpAnimation(
                    anchorView,
                    anchorView.width / 2,
                    anchorView.height / 2,
                    64,
                    64
                ).toBundle()
            }.getOrNull()
        }
    } else null
    return runCatching {
        if (options != null) context.startActivity(launchIntent, options)
        else context.startActivity(launchIntent)
        true
    }.getOrDefault(false)
}

// ─────────────────────────────────────────────────────────────────────────────
// 4. 9 SELECTABLE FINGERPRINT UNLOCK ANIMATIONS
// ─────────────────────────────────────────────────────────────────────────────
internal data class WippixFingerprintStyle(
    val id: String,
    val label: String,
    val primary: Color,
    val secondary: Color
)

internal val WIPPIX_FINGERPRINT_STYLES = listOf(
    WippixFingerprintStyle("prism_pulse", "Prism Pulse", Color(0xFF38BDF8), Color(0xFFA855F7)),
    WippixFingerprintStyle("liquid_ring", "Liquid Ring", Color(0xFFFFFFFF), Color(0xFF7DD3FC)),
    WippixFingerprintStyle("aurora_wave", "Aurora Wave", Color(0xFF34D399), Color(0xFF38BDF8)),
    WippixFingerprintStyle("cyber_grid", "Cyber Grid", Color(0xFF22D3EE), Color(0xFF3B82F6)),
    WippixFingerprintStyle("starburst", "Starburst", Color(0xFFFDE047), Color(0xFFFB923C)),
    WippixFingerprintStyle("solar_flare", "Solar Flare", Color(0xFFFF6B35), Color(0xFFFF2D55)),
    WippixFingerprintStyle("emerald_glow", "Emerald Glow", Color(0xFF10B981), Color(0xFF6EE7B7)),
    WippixFingerprintStyle("sakura_bloom", "Sakura Bloom", Color(0xFFF472B6), Color(0xFFFBCFE8)),
    WippixFingerprintStyle("classic_touch", "Classic Touch", Color(0xFFE2E8F0), Color(0xFF94A3B8))
)

@Composable
internal fun WippixFingerprintRippleBadge(
    styleId: String,
    active: Boolean = true,
    modifier: Modifier = Modifier.size(64.dp)
) {
    val style = remember(styleId) {
        WIPPIX_FINGERPRINT_STYLES.firstOrNull { it.id == styleId } ?: WIPPIX_FINGERPRINT_STYLES.first()
    }
    val inf = rememberInfiniteTransition(label = "fp-anim")
    val phase by inf.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1700, easing = LinearEasing), RepeatMode.Restart),
        label = "fp-phase"
    )
    Canvas(modifier = modifier) {
        if (!active) return@Canvas
        val c = Offset(size.width * 0.5f, size.height * 0.5f)
        val maxR = size.minDimension * 0.48f
        // Expanding outer wave
        val waveR = maxR * (0.42f + phase * 0.58f)
        val waveAlpha = (1f - phase).coerceIn(0f, 1f) * 0.72f
        drawCircle(
            brush = Brush.radialGradient(
                listOf(style.primary.copy(alpha = waveAlpha * 0.45f), Color.Transparent),
                center = c,
                radius = waveR
            ),
            radius = waveR,
            center = c
        )
        drawCircle(
            brush = Brush.sweepGradient(listOf(style.primary, style.secondary, style.primary)),
            radius = waveR,
            center = c,
            alpha = waveAlpha,
            style = Stroke(width = 2.4.dp.toPx())
        )
        // Secondary style-specific flourish (Starburst rays / Cyber ticks / Liquid inner ring)
        when (style.id) {
            "starburst", "solar_flare" -> {
                val rays = 12
                for (i in 0 until rays) {
                    val ang = (i * (360f / rays) + phase * 45f) * (PI / 180.0)
                    val r0 = maxR * 0.52f
                    val r1 = maxR * (0.72f + 0.24f * sin(phase * PI).toFloat())
                    drawLine(
                        color = style.primary.copy(alpha = 0.65f),
                        start = Offset(c.x + cos(ang).toFloat() * r0, c.y + sin(ang).toFloat() * r0),
                        end = Offset(c.x + cos(ang).toFloat() * r1, c.y + sin(ang).toFloat() * r1),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }
            "cyber_grid" -> {
                drawCircle(
                    color = style.primary.copy(alpha = 0.55f),
                    radius = maxR * 0.68f,
                    center = c,
                    style = Stroke(width = 1.6.dp.toPx())
                )
            }
            else -> {
                drawCircle(
                    color = style.secondary.copy(alpha = 0.35f + 0.25f * sin(phase * PI).toFloat()),
                    radius = maxR * 0.62f,
                    center = c,
                    style = Stroke(width = 1.4.dp.toPx())
                )
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 5. CUSTOMIZABLE LOCK SCREEN BOTTOM CORNER SHORTCUTS (iOS 18/26/27 STYLE)
// ─────────────────────────────────────────────────────────────────────────────
internal data class WippixLockCornerShortcut(
    val id: String,
    val label: String,
    val icon: ImageVector
)

internal val WIPPIX_LOCK_CORNER_SHORTCUTS = listOf(
    WippixLockCornerShortcut("flashlight", "Flashlight", Icons.Default.FlashlightOn),
    WippixLockCornerShortcut("camera", "Camera", Icons.Default.CameraAlt),
    WippixLockCornerShortcut("wippix_ai", "Wippix AI", Icons.Default.AutoAwesome),
    WippixLockCornerShortcut("calculator", "Calculator", Icons.Default.Calculate),
    WippixLockCornerShortcut("timer", "Timer", Icons.Default.Timer),
    WippixLockCornerShortcut("music", "Music", Icons.Default.MusicNote),
    WippixLockCornerShortcut("notes", "Notes", Icons.Default.EditNote),
    WippixLockCornerShortcut("settings", "Settings", Icons.Default.Settings)
)

internal fun findLockCornerShortcut(id: String): WippixLockCornerShortcut =
    WIPPIX_LOCK_CORNER_SHORTCUTS.firstOrNull { it.id == id } ?: WIPPIX_LOCK_CORNER_SHORTCUTS.first()

internal fun triggerLockCornerShortcut(
    id: String,
    context: Context,
    onToggleTorch: () -> Unit,
    onOpenWippixAI: () -> Unit,
    onOpenSettings: () -> Unit
) {
    when (id) {
        "flashlight" -> onToggleTorch()
        "camera" -> runCatching {
            context.startActivity(
                Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
        "wippix_ai" -> onOpenWippixAI()
        "settings" -> onOpenSettings()
        "calculator" -> runCatching {
            context.startActivity(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALCULATOR).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
        "timer" -> runCatching {
            context.startActivity(
                Intent(android.provider.AlarmClock.ACTION_SHOW_TIMERS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
        "music" -> runCatching {
            context.startActivity(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MUSIC).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
        "notes" -> runCatching {
            context.startActivity(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 6. TRUE OLED ALWAYS-ON DISPLAY (AOD) WITH DOUBLE-TAP TO WAKE
// ─────────────────────────────────────────────────────────────────────────────
@Composable
internal fun WippixAlwaysOnDisplayOverlay(
    timeLine: String,
    dateLine: String,
    batteryPct: Int,
    unreadCount: Int,
    onWake: () -> Unit
) {
    val view = LocalView.current
    // Subtle burn-in protection drift
    val drift = rememberInfiniteTransition(label = "aod-drift")
    val shiftY by drift.animateFloat(
        initialValue = -6f,
        targetValue = 6f,
        animationSpec = infiniteRepeatable(tween(45_000, easing = LinearEasing), RepeatMode.Reverse),
        label = "aod-shift"
    )
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = {
                        WippixHaptics.confirm(view)
                        onWake()
                    }
                )
            }
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.offset(y = shiftY.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = dateLine,
                color = Color(0x88FFFFFF),
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = timeLine,
                color = Color(0xCCFFFFFF),
                fontSize = 84.sp,
                fontWeight = FontWeight.Thin,
                letterSpacing = (-2.5).sp
            )
            Spacer(Modifier.height(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("$batteryPct%", color = Color(0x70FFFFFF), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                if (unreadCount > 0) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Default.Notifications, null, tint = Color(0x80FFFFFF), modifier = Modifier.size(14.dp))
                        Text("$unreadCount", color = Color(0x80FFFFFF), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
            Spacer(Modifier.height(34.dp))
            Text(
                text = "Double-tap to wake",
                color = Color(0x45FFFFFF),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 7. CONTROL CENTRE LONG-PRESS FULL-SCREEN LIQUID GLASS MODULE EXPANSION
// ─────────────────────────────────────────────────────────────────────────────
@Composable
internal fun ControlCentreExpandedModuleOverlay(
    module: String?, // "brightness" or "volume"
    brightness: Float,
    volume: Float,
    darkTheme: Boolean,
    onBrightnessChange: (Float) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onToggleDarkTheme: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    AnimatedVisibility(
        visible = module != null,
        enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.86f, animationSpec = WippixSprings.sheet()),
        exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.90f, animationSpec = tween(150))
    ) {
        val activeModule = module ?: return@AnimatedVisibility
        val isBright = activeModule == "brightness"
        val currentVal = if (isBright) brightness else volume
        val accent = if (isBright) Color(0xFFFFD60A) else Color(0xFF0A84FF)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xA8050812))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 36.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(22.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        if (isBright) Icons.Default.WbSunny else Icons.Default.VolumeUp,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = if (isBright) "Display Brightness · ${(currentVal * 100).toInt()}%" else "Media Volume · ${(currentVal * 100).toInt()}%",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                // Giant Apple iOS expanded vertical Liquid Glass slider
                var dragValue by remember(activeModule, currentVal) { mutableFloatStateOf(currentVal) }
                LiquidGlassPanel(
                    modifier = Modifier
                        .width(122.dp)
                        .height(310.dp)
                        .pointerInput(activeModule) {
                            detectVerticalDragGestures { _, dragAmount ->
                                val delta = -dragAmount / size.height.toFloat().coerceAtLeast(1f)
                                dragValue = (dragValue + delta).coerceIn(0.02f, 1f)
                                if (isBright) onBrightnessChange(dragValue) else onVolumeChange(dragValue)
                            }
                        },
                    shape = RoundedCornerShape(38.dp),
                    cornerRadiusDp = 38f,
                    frostStrength = 0.34f
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(dragValue.coerceIn(0.04f, 1f))
                                .background(Color(0xE8FFFFFF))
                        )
                        Icon(
                            if (isBright) Icons.Default.Brightness6 else Icons.Default.VolumeUp,
                            contentDescription = null,
                            tint = if (dragValue > 0.22f) Color(0xFF1A1C22) else Color.White,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 24.dp)
                                .size(30.dp)
                        )
                    }
                }

                if (isBright) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.clickable {
                                WippixHaptics.confirm(view)
                                onToggleDarkTheme()
                            }
                        ) {
                            Box(
                                Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(if (darkTheme) Color.White else Color(0x38FFFFFF)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.DarkMode,
                                    null,
                                    tint = if (darkTheme) Color(0xFF111318) else Color.White,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Text(
                                if (darkTheme) "Dark Mode\nOn" else "Dark Mode\nOff",
                                color = Color.White,
                                fontSize = 11.5.sp,
                                textAlign = TextAlign.Center,
                                lineHeight = 14.sp
                            )
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.clickable {
                                WippixHaptics.tap(view)
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_DISPLAY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                            }
                        ) {
                            Box(
                                Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(Color(0x38FFFFFF)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.WbSunny, null, tint = Color(0xFFFFD60A), modifier = Modifier.size(26.dp))
                            }
                            Text(
                                "Display\nSettings",
                                color = Color.White,
                                fontSize = 11.5.sp,
                                textAlign = TextAlign.Center,
                                lineHeight = 14.sp
                            )
                        }
                    }
                } else {
                    val audio = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        listOf(
                            "Mute" to 0f,
                            "50%" to 0.5f,
                            "Max" to 1f
                        ).forEach { (lbl, target) ->
                            Box(
                                Modifier
                                    .clip(CircleShape)
                                    .background(Color(0x30FFFFFF))
                                    .border(0.8.dp, Color(0x55FFFFFF), CircleShape)
                                    .clickable {
                                        WippixHaptics.tap(view)
                                        dragValue = target
                                        onVolumeChange(target)
                                        if (audio != null) {
                                            val maxVol = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                            runCatching {
                                                audio.setStreamVolume(AudioManager.STREAM_MUSIC, (target * maxVol).toInt(), 0)
                                            }
                                        }
                                    }
                                    .padding(horizontal = 18.dp, vertical = 10.dp)
                            ) {
                                Text(lbl, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 8. PAIRED LOCK + HOME WALLPAPER COMBOS & SHA-256 UPDATE INTEGRITY
// ─────────────────────────────────────────────────────────────────────────────
internal data class WippixWallpaperCombo(
    val id: String,
    val title: String,
    val subtitle: String,
    val colors: IntArray
)

internal val WIPPIX_WALLPAPER_COMBOS = listOf(
    WippixWallpaperCombo("midnight_aurora", "Midnight Aurora", "Deep indigo & emerald aurora", intArrayOf(0xFF060B1A.toInt(), 0xFF0F2948.toInt(), 0xFF165B6B.toInt(), 0xFF070D1C.toInt())),
    WippixWallpaperCombo("ocean_glass", "Ocean Glass", "Sculpted cyan & sapphire waves", intArrayOf(0xFF041428.toInt(), 0xFF0A3D6B.toInt(), 0xFF1E7BA8.toInt(), 0xFF092242.toInt())),
    WippixWallpaperCombo("obsidian_pro", "Obsidian Pro", "Titanium graphite & silver sheen", intArrayOf(0xFF090B10.toInt(), 0xFF181D29.toInt(), 0xFF283042.toInt(), 0xFF0B0E14.toInt())),
    WippixWallpaperCombo("alpine_dusk", "Alpine Dusk", "Violet twilight & warm horizon", intArrayOf(0xFF130B29.toInt(), 0xFF2E1A54.toInt(), 0xFF7B3368.toInt(), 0xFF19122B.toInt()))
)

internal fun generateWallpaperComboBitmap(comboId: String): Bitmap {
    val combo = WIPPIX_WALLPAPER_COMBOS.firstOrNull { it.id == comboId } ?: WIPPIX_WALLPAPER_COMBOS.first()
    val w = 1080
    val h = 2340
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f, 0f, w.toFloat(), h.toFloat(),
            combo.colors,
            floatArrayOf(0f, 0.36f, 0.72f, 1f),
            Shader.TileMode.CLAMP
        )
    }
    canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

    // Luminous 3D light orbs so real-time Snell Liquid Glass visibly refracts light across the screen!
    val orb1 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            w * 0.28f, h * 0.30f, w * 0.72f,
            intArrayOf(0x78FFFFFF, 0x267DD3FC, 0x00000000),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
    }
    val orb2 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            w * 0.78f, h * 0.68f, w * 0.68f,
            intArrayOf(0x66A5B4FC, 0x24F472B6, 0x00000000),
            floatArrayOf(0f, 0.50f, 1f),
            Shader.TileMode.CLAMP
        )
    }
    canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), orb1)
    canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), orb2)
    return bmp
}

internal fun computeFileSha256(file: File): String = runCatching {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buf = ByteArray(8192)
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            digest.update(buf, 0, read)
        }
    }
    digest.digest().joinToString("") { "%02x".format(it) }
}.getOrDefault("")
