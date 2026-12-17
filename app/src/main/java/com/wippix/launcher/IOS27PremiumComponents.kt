package com.wippix.launcher

import android.content.Context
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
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
 * Global Crash Guard for Wippix Launcher 0.9.18.0+.
 * Captures uncaught exceptions synchronously into wippix_settings so Daniel can inspect
 * the exact stack trace inside Settings -> Diagnostics instead of guessing why a crash happened.
 */
object WippixCrashGuard {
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
 * Authentic iOS 27 Liquid Glass Morphing Slider.
 * At rest, displays a sleek iOS pill thumb. The instant you press or drag, the thumb springs
 * into a translucent, specular-rimmed Liquid Glass droplet capsule that refracts the track beneath it.
 */
@Composable
fun IOS27LiquidSlider(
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

    // Spring-animated Liquid Glass droplet morph on touch/drag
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
        // Track bar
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
            // Subtle specular highlight along top of track when dragging
            if (glassMorph > 0.05f) {
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.30f * glassMorph),
                    topLeft = Offset(2f, 1f),
                    size = Size((activeW - 4f).coerceAtLeast(0f), (size.height * 0.32f).coerceAtLeast(1f)),
                    cornerRadius = CornerRadius(r, r)
                )
            }
        }

        // Liquid Glass Droplet Thumb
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
                        // Active Liquid Glass droplet: crystal-clear refracting core with bright top & cool bottom rim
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
            // Top-left liquid caustic specular glint visible while morphing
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
 * Pops in with spring bounce when the charger is connected, shows animated green ring + live %,
 * and fades out cleanly after a few seconds or on tap.
 */
@Composable
fun WippixChargingBurstOverlay(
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
                    // Ambient emerald radial bloom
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
                    // Frosted obsidian disc
                    Box(
                        modifier = Modifier
                            .size(152.dp)
                            .clip(CircleShape)
                            .background(Color(0xD80A0F0D))
                            .border(1.dp, Color(0x38FFFFFF), CircleShape)
                    )
                    // Glowing green Liquid Glass progress ring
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
                    // Center bolt + percentage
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
 * Pure OLED Black iOS StandBy / CometOS Charging Screen.
 * Shown while charging on Lock Screen (when enabled): giant glowing stretched time,
 * date, live emerald battery arc ring, and tap/swipe up to wake back to Lock Screen.
 */
@Composable
fun WippixStandByChargingScreen(
    timeLine: String,
    dateLine: String,
    batteryPct: Int,
    clockStretchY: Float = 1.35f,
    clockFontFamily: FontFamily = FontFamily.SansSerif,
    onWake: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pulse = rememberInfiniteTransition(label = "standby-pulse")
    val ambientAlpha by pulse.animateFloat(
        initialValue = 0.16f,
        targetValue = 0.30f,
        animationSpec = infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "standby-ambient"
    )
    val clampedStretch = clockStretchY.coerceIn(1f, 1.85f)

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
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Subtle OLED-safe emerald charging aura at bottom center
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .offset(y = 60.dp)
                .size(280.dp)
                .background(
                    Brush.radialGradient(
                        0f to Color(0xFF30D158).copy(alpha = ambientAlpha),
                        0.6f to Color(0xFF0A84FF).copy(alpha = ambientAlpha * 0.35f),
                        1f to Color.Transparent
                    ),
                    CircleShape
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top date & charging status
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 24.dp)
            ) {
                Text(
                    text = dateLine.uppercase(Locale.getDefault()),
                    color = Color(0xAAFFFFFF),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 2.sp
                )
                // Giant stretched glowing OLED clock
                Spacer(Modifier.height(10.dp))
                Text(
                    text = timeLine,
                    color = Color(0xF5FFFFFF),
                    fontSize = 92.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = clockFontFamily,
                    letterSpacing = (-4).sp,
                    lineHeight = 96.sp,
                    style = TextStyle(
                        shadow = Shadow(
                            color = Color(0x6630D158),
                            offset = Offset(0f, 0f),
                            blurRadius = 24f
                        )
                    ),
                    modifier = Modifier.graphicsLayer {
                        scaleY = clampedStretch
                    }
                )
            }

            // Center-bottom emerald battery arc ring
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier.size(118.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val stroke = 7.dp.toPx()
                        val inset = stroke / 2f
                        val sz = Size(size.width - stroke, size.height - stroke)
                        drawArc(
                            color = Color(0x2830D158),
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = sz,
                            style = Stroke(stroke, cap = StrokeCap.Round)
                        )
                        drawArc(
                            brush = Brush.sweepGradient(
                                0f to Color(0xFF30D158),
                                0.6f to Color(0xFF7BFF9E),
                                1f to Color(0xFF34C759)
                            ),
                            startAngle = -90f,
                            sweepAngle = 360f * (batteryPct.coerceIn(1, 100) / 100f),
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = sz,
                            style = Stroke(stroke, cap = StrokeCap.Round)
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.Bolt,
                            contentDescription = null,
                            tint = Color(0xFF30D158),
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "$batteryPct%",
                            color = Color.White,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color(0x1EFFFFFF))
                        .border(0.8.dp, Color(0x38FFFFFF), CircleShape)
                        .padding(horizontal = 16.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = if (batteryPct >= 100) "Charged · Tap to wake" else "StandBy Charging · Tap to wake",
                        color = Color(0xCCFFFFFF),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}
