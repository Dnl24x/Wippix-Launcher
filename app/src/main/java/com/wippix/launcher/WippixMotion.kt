package com.wippix.launcher

import android.app.Activity
import android.app.ActivityOptions
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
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
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.abs

internal object WippixHaptics {
    fun tick(view: View) {
        view.performHapticFeedback(
            HapticFeedbackConstants.CLOCK_TICK,
            HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING
        )
    }

    fun tap(view: View) {
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            HapticFeedbackConstants.KEYBOARD_PRESS
        } else {
            HapticFeedbackConstants.VIRTUAL_KEY
        }
        view.performHapticFeedback(code)
    }

    fun longPress(view: View) {
        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
    }

    fun confirm(view: View) {
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.CONTEXT_CLICK
        }
        view.performHapticFeedback(code)
    }

    fun reject(view: View) {
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.REJECT
        } else {
            HapticFeedbackConstants.LONG_PRESS
        }
        view.performHapticFeedback(code)
    }
}

internal object WippixSprings {
    /** Authentic iOS SpringBoard modal/sheet spring (crisp 120fps response, zero sluggishness). */
    fun <T> sheet(): SpringSpec<T> = spring(
        dampingRatio = 0.86f,
        stiffness = 395f
    )

    /** Snappy organic iOS morphing spring for Dynamic Island, folders, and interactive pops. */
    fun <T> bouncyPop(): SpringSpec<T> = spring(
        dampingRatio = 0.74f,
        stiffness = 480f
    )

    /** Tactile iOS app icon press/release spring. */
    fun <T> iconPress(): SpringSpec<T> = spring(
        dampingRatio = 0.72f,
        stiffness = 780f
    )

    /** Silky iOS Home Screen horizontal page snap with zero harsh slam. */
    fun <T> pageSnap(): SpringSpec<T> = spring(
        dampingRatio = 0.89f,
        stiffness = 440f
    )

    /** Fluid iOS pill morph spring (Page Dots <-> Search pill, Dynamic Island states). */
    fun <T> pillMorph(): SpringSpec<T> = spring(
        dampingRatio = 0.78f,
        stiffness = 460f
    )

    fun <T> gentle(): SpringSpec<T> = spring(
        dampingRatio = 0.92f,
        stiffness = 330f
    )

    /** Smooth, zero-jank spring for Control Centre pull-down and snap. */
    fun <T> controlCenter(): SpringSpec<T> = spring(
        dampingRatio = 0.85f,
        stiffness = 430f
    )

    /** Fluid page-turn spring for fullscreen SetupWizard transitions. */
    fun <T> setupPage(): SpringSpec<T> = spring(
        dampingRatio = 0.87f,
        stiffness = 385f
    )

    /** Smooth morphing spring for the redesigned Software Update screen. */
    fun <T> updateMorph(): SpringSpec<T> = spring(
        dampingRatio = 0.82f,
        stiffness = 340f
    )
}

internal val LocalWippixTilt = staticCompositionLocalOf<State<Offset>> {
    mutableStateOf(Offset.Zero)
}

internal val LocalWippixLiteMode = compositionLocalOf { false }

/**
 * Buttery 120fps iPhone Perspective Zoom device tilt state:
 * - Reads SENSOR_DELAY_GAME gravity/accelerometer into lightweight volatile targets
 * - Chases targets every display VSync via withFrameNanos exponential damping (zero sensor step jitter!)
 * - Automatically naps when stationary so zero VSync callbacks are wasted on a desk!
 * - Read only inside graphicsLayer / Canvas draw scopes (ZERO Compose recompositions!).
 */
@Composable
internal fun rememberDeviceTiltState(enabled: Boolean): State<Offset> {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val liteMode = LocalWippixLiteMode.current
    val active = enabled && !liteMode
    val tiltState = remember { mutableStateOf(Offset.Zero) }
    val targetRef = remember { floatArrayOf(0f, 0f) }

    DisposableEffect(context, lifecycleOwner, active) {
        if (!active) {
            targetRef[0] = 0f
            targetRef[1] = 0f
            tiltState.value = Offset.Zero
            return@DisposableEffect onDispose {}
        }

        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        if (sensorManager == null || sensor == null) {
            return@DisposableEffect onDispose {}
        }

        var baselineX: Float? = null
        var baselineY: Float? = null

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val gx = (event.values[0] / 9.81f).coerceIn(-1f, 1f)
                val gy = (event.values[1] / 9.81f).coerceIn(-1f, 1f)
                if (baselineX == null) {
                    baselineX = gx
                    baselineY = gy
                } else {
                    // Gently adapt resting angle so natural holding posture stays centered
                    baselineX = baselineX!! + (gx - baselineX!!) * 0.004f
                    baselineY = baselineY!! + (gy - baselineY!!) * 0.004f
                }
                targetRef[0] = ((gx - (baselineX ?: 0f)) * 1.65f).coerceIn(-1f, 1f)
                targetRef[1] = ((gy - (baselineY ?: 0f)) * 1.65f).coerceIn(-1f, 1f)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        val isBudget = WippixDeviceTier.isBudgetDevice(context)
        fun register() {
            val rate = if (isBudget) SensorManager.SENSOR_DELAY_UI else SensorManager.SENSOR_DELAY_GAME
            sensorManager.registerListener(listener, sensor, rate)
        }

        fun unregister() {
            sensorManager.unregisterListener(listener)
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> register()
                Lifecycle.Event.ON_PAUSE -> unregister()
                else -> Unit
            }
        }

        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            register()
        }

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            unregister()
        }
    }

    // 120fps VSync-locked damped chase with automatic stationary nap (zero idle battery/frame waste!)
    val isBudgetLoop = remember(context) { WippixDeviceTier.isBudgetDevice(context) }
    androidx.compose.runtime.LaunchedEffect(active, isBudgetLoop) {
        if (!active) return@LaunchedEffect
        var curX = 0f
        var curY = 0f
        var lastNanos = androidx.compose.runtime.withFrameNanos { it }
        val minStepNs = if (isBudgetLoop) 22_000_000L else 0L
        var lastEmitNs = 0L
        val deadband = if (isBudgetLoop) 0.0012f else 0.0005f
        var settledFrames = 0
        while (true) {
            if (settledFrames >= 12 &&
                abs(targetRef[0] - curX) <= deadband &&
                abs(targetRef[1] - curY) <= deadband
            ) {
                kotlinx.coroutines.delay(32L)
                lastNanos = System.nanoTime()
                continue
            }
            androidx.compose.runtime.withFrameNanos { now ->
                if (minStepNs > 0L && now - lastEmitNs < minStepNs) return@withFrameNanos
                val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                lastNanos = now
                val alpha = 1f - kotlin.math.exp(-11.2f * dt)
                val nextX = curX + (targetRef[0] - curX) * alpha
                val nextY = curY + (targetRef[1] - curY) * alpha
                if (abs(nextX - curX) > deadband || abs(nextY - curY) > deadband) {
                    settledFrames = 0
                    lastEmitNs = now
                    curX = nextX
                    curY = nextY
                    tiltState.value = Offset(curX, curY)
                } else {
                    settledFrames = (settledFrames + 1).coerceAtMost(20)
                }
            }
        }
    }

    return tiltState
}

internal fun launchAppFromBounds(activity: Activity, packageName: String, sourceBounds: Rect?) {
    runCatching {
        val launchIntent = activity.packageManager.getLaunchIntentForPackage(packageName) ?: return
        launchIntent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        val options = runCatching {
            if (sourceBounds != null && sourceBounds.width > 4f && sourceBounds.height > 4f) {
                ActivityOptions.makeClipRevealAnimation(
                    activity.window.decorView,
                    sourceBounds.left.toInt(),
                    sourceBounds.top.toInt(),
                    sourceBounds.width.toInt(),
                    sourceBounds.height.toInt()
                ).toBundle()
            } else {
                ActivityOptions.makeCustomAnimation(
                    activity,
                    android.R.anim.fade_in,
                    android.R.anim.fade_out
                ).toBundle()
            }
        }.getOrNull()
        if (options != null) {
            activity.startActivity(launchIntent, options)
        } else {
            activity.startActivity(launchIntent)
        }
    }
}

/**
 * Redesigned, ultra-smooth Software Update animation overlay for Wippix 0.9.17.1+.
 * Uses pure GPU-accelerated Canvas + graphicsLayer animations (zero blur lag, zero layout thrashing).
 * Drop into MainActivity.kt wherever the update progress/installing overlay is shown.
 */
@Composable
internal fun WippixUpdateOverlay(
    targetVersion: String,
    statusText: String,
    progress: Float, // 0f..1f (or < 0f for indeterminate pulse)
    subtitle: String = "Preparing your Wippix update..."
) {
    val infinite = rememberInfiniteTransition(label = "wippixUpdateAnim")
    val orbitAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orbitAngle"
    )
    val pulseScale by infinite.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = WippixSprings.updateMorph(),
        label = "updateProgress"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF04070F), Color(0xFF0A1428), Color(0xFF04070F))
                )
            )
            // Block all background clicks while updating
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = {}
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Glowing orbital progress ring + pulsing Wippix badge
            Box(
                modifier = Modifier.size(148.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokePx = 7.dp.toPx()
                    val inset = strokePx / 2f
                    val arcSize = Size(size.width - strokePx, size.height - strokePx)

                    // Subtle track
                    drawArc(
                        color = Color.White.copy(alpha = 0.10f),
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )

                    if (progress < 0f) {
                        // Indeterminate fluid liquid arc
                        rotate(orbitAngle) {
                            drawArc(
                                brush = Brush.sweepGradient(
                                    listOf(
                                        Color.Transparent,
                                        Color(0xFF4FACFE),
                                        Color(0xFF00F2FE),
                                        Color.White
                                    )
                                ),
                                startAngle = 0f,
                                sweepAngle = 140f,
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = arcSize,
                                style = Stroke(width = strokePx, cap = StrokeCap.Round)
                            )
                        }
                    } else {
                        // Determinate glowing progress arc
                        drawArc(
                            brush = Brush.sweepGradient(
                                listOf(Color(0xFF4FACFE), Color(0xFF00F2FE), Color(0xFF9B5DE5), Color(0xFF4FACFE))
                            ),
                            startAngle = -90f,
                            sweepAngle = (animatedProgress * 360f).coerceAtLeast(8f),
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(86.dp)
                        .graphicsLayer {
                            scaleX = pulseScale
                            scaleY = pulseScale
                        }
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF56CCF2), Color(0xFF2F80ED), Color(0xFF8E54E9))
                            )
                        )
                        .border(1.5.dp, Color.White.copy(alpha = 0.42f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "W",
                        color = Color.White,
                        fontSize = 38.sp,
                        fontWeight = FontWeight.Black
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.09f))
                        .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                        .padding(horizontal = 14.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "WIPPIX $targetVersion",
                        color = Color(0xFF66D1FF),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.6.sp
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                AnimatedContent(
                    targetState = statusText,
                    transitionSpec = {
                        (fadeIn(tween(220)) + scaleIn(initialScale = 0.94f)) togetherWith
                            (fadeOut(tween(160)) + scaleOut(targetScale = 1.04f))
                    },
                    label = "updateStatusMorph"
                ) { currentStatus ->
                    Text(
                        text = currentStatus,
                        color = Color.White,
                        fontSize = 23.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                }

                Text(
                    text = if (progress >= 0f) {
                        "$subtitle · ${(animatedProgress * 100).toInt()}%"
                    } else {
                        subtitle
                    },
                    color = Color.White.copy(alpha = 0.68f),
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
