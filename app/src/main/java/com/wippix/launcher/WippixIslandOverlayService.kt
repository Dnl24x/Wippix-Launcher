package com.wippix.launcher

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView

/**
 * Displays the Wippix Dynamic Island above other apps when the launcher is not
 * in the foreground. Requires the user to explicitly grant overlay permission.
 */
class WippixIslandOverlayService : Service() {
    private lateinit var windowManager: WindowManager
    private var pill: TextView? = null
    private var params: WindowManager.LayoutParams? = null
    private var receiverRegistered = false
    private var chargingText = ""

    private val updates = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_BATTERY_CHANGED) {
                val level = intent.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1)
                val scale = intent.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                val status = intent.getIntExtra(android.os.BatteryManager.EXTRA_STATUS, -1)
                val charging = status == android.os.BatteryManager.BATTERY_STATUS_CHARGING ||
                    status == android.os.BatteryManager.BATTERY_STATUS_FULL
                chargingText = if (charging && level >= 0) "Charging · ${(level * 100) / scale}%" else ""
            }
            refreshPill()
        }
    }

    override fun onCreate() {
        super.onCreate()
        if (!android.provider.Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val view = TextView(this).apply {
            gravity = Gravity.CENTER
            setTextColor(android.graphics.Color.WHITE)
            textSize = 10f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(dp(13), dp(3), dp(13), dp(3))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(40).toFloat()
                setColor(android.graphics.Color.BLACK)
                setStroke(dp(1), android.graphics.Color.rgb(38, 40, 45))
            }
            elevation = dp(8).toFloat()
        }
        view.setOnClickListener {
            val sourcePackage = getSharedPreferences("wippix_settings", MODE_PRIVATE)
                .getString("island_notification_package", null)
            if (!sourcePackage.isNullOrBlank()) {
                runCatching {
                    packageManager.getLaunchIntentForPackage(sourcePackage)?.let { launchIntent ->
                        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        startActivity(launchIntent)
                    }
                }
            }
        }
        pill = view
        params = WindowManager.LayoutParams(
            dp(112),
            dp(31),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(5)
        }
        runCatching { windowManager.addView(view, params) }.onFailure { stopSelf() }
        val filter = IntentFilter().apply {
            addAction(WippixNotificationListenerService.ACTION_NOTIFICATION_UPDATED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(updates, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(updates, filter)
        }
        receiverRegistered = true
        refreshPill()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        refreshPill()
        return START_STICKY
    }

    private fun refreshPill() {
        val view = pill ?: return
        val prefs = getSharedPreferences("wippix_settings", MODE_PRIVATE)
        val enabled = prefs.getBoolean("dynamic_island_enabled", true)
        if (!enabled) {
            stopSelf()
            return
        }
        val title = prefs.getString("island_notification_title", "").orEmpty()
        val message = prefs.getString("island_notification_text", "").orEmpty()
        val active = title.isNotBlank() || chargingText.isNotBlank()
        view.text = when {
            title.isNotBlank() && message.isNotBlank() -> "$title  ·  $message"
            title.isNotBlank() -> title
            chargingText.isNotBlank() -> chargingText
            else -> ""
        }
        val target = params ?: return
        target.width = dp(if (active) 190 else 112)
        target.height = dp(if (active) 43 else 31)
        runCatching { windowManager.updateViewLayout(view, target) }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        if (receiverRegistered) runCatching { unregisterReceiver(updates) }
        pill?.let { view -> runCatching { windowManager.removeView(view) } }
        pill = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
