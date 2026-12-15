package com.wippix.launcher

import android.app.Activity
import android.app.ActivityOptions
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import kotlin.math.roundToInt

/**
 * Tactile haptic engine tuned for flagship launcher feel (API 26–35 safe).
 */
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

/**
 * Unified 120Hz spring physics presets so every sheet, folder, icon, and page
 * moves with cohesive, interruptible momentum instead of rigid linear tweens.
 */
internal object WippixSprings {
    fun <T> sheet(): SpringSpec<T> = spring(
        dampingRatio = 0.84f,
        stiffness = 430f
    )

    fun <T> bouncyPop(): SpringSpec<T> = spring(
        dampingRatio = 0.70f,
        stiffness = 520f
    )

    fun <T> iconPress(): SpringSpec<T> = spring(
        dampingRatio = 0.66f,
        stiffness = 680f
    )

    fun <T> pageSnap(): SpringSpec<T> = spring(
        dampingRatio = 0.88f,
        stiffness = 560f
    )

    fun <T> gentle(): SpringSpec<T> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 340f
    )
}

/**
 * Normalized live device tilt (-1f..1f on X and Y) stored as a State<Offset> in a
 * staticCompositionLocalOf so reading .value inside graphicsLayer / Canvas DrawScope
 * causes ZERO recompositions on the UI thread!
 */
internal val LocalWippixTilt = staticCompositionLocalOf<State<Offset>> { mutableStateOf(Offset.Zero) }

/**
 * Performance Boost / Lite Mode flag for low-end devices or ultra-smooth scrolling.
 * Disables heavy per-pixel AGSL shaders, continuous blur, and tilt sensor overhead
 * while keeping crisp iOS 27 glass styling.
 */
internal val LocalWippixLiteMode = compositionLocalOf { false }

/**
 * Lifecycle-aware low-power gravity sensor stream that automatically unregisters
 * whenever the launcher goes into the background (zero battery drain).
 */
@Composable
internal fun rememberDeviceTiltState(enabled: Boolean): State<Offset> {
    val context = LocalContext.current
    val lifecycleOwner = context as? LifecycleOwner
    val tiltState = remember { mutableStateOf(Offset.Zero) }

    DisposableEffect(context, lifecycleOwner, enabled) {
        if (!enabled || lifecycleOwner == null) {
            tiltState.value = Offset.Zero
            return@DisposableEffect onDispose { }
        }
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (sensorManager == null || sensor == null) {
            return@DisposableEffect onDispose { }
        }

        var smoothX = 0f
        var smoothY = 0f
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val rawX = (event.values.getOrNull(0) ?: 0f) / 9.81f
                val rawY = ((event.values.getOrNull(1) ?: 0f) - 4.5f) / 9.81f
                val targetX = rawX.coerceIn(-1f, 1f)
                val targetY = rawY.coerceIn(-1f, 1f)
                // Low-pass filter for buttery 120Hz light glide without jitter
                smoothX += (targetX - smoothX) * 0.14f
                smoothY += (targetY - smoothY) * 0.14f
                val prev = tiltState.value
                if (kotlin.math.abs(smoothX - prev.x) > 0.012f || kotlin.math.abs(smoothY - prev.y) > 0.012f) {
                    tiltState.value = Offset(smoothX, smoothY)
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        var registered = false
        fun register() {
            if (!registered) {
                registered = sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
            }
        }
        fun unregister() {
            if (registered) {
                sensorManager.unregisterListener(listener)
                registered = false
            }
        }

        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            register()
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> register()
                Lifecycle.Event.ON_PAUSE -> unregister()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            unregister()
        }
    }
    return tiltState
}

/**
 * Launches an Android app with a native icon-origin clip-reveal animation so the
 * app window physically grows out of the exact icon the user tapped.
 */
internal fun launchAppFromBounds(
    activity: Activity,
    packageName: String,
    sourceBounds: Rect?
) {
    val launchIntent = activity.packageManager.getLaunchIntentForPackage(packageName) ?: return
    runCatching {
        val options = if (sourceBounds != null && sourceBounds.width > 4f && sourceBounds.height > 4f) {
            val decor = activity.window.decorView
            ActivityOptions.makeClipRevealAnimation(
                decor,
                sourceBounds.left.roundToInt(),
                sourceBounds.top.roundToInt(),
                sourceBounds.width.roundToInt().coerceAtLeast(1),
                sourceBounds.height.roundToInt().coerceAtLeast(1)
            ).toBundle()
        } else {
            ActivityOptions.makeCustomAnimation(
                activity,
                android.R.anim.fade_in,
                android.R.anim.fade_out
            ).toBundle()
        }
        activity.startActivity(launchIntent, options)
    }
}
