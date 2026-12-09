package com.wippix.launcher

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Animated Dynamic Island-style overlay. Notifications expand the black capsule
 * with the source app icon and content, then return it to its compact idle state.
 * The overlay is opt-in and never displays Wippix's own launcher notification.
 */
class WippixIslandOverlayService : Service() {
    private lateinit var windowManager: WindowManager
    private var island: FrameLayout? = null
    private var params: WindowManager.LayoutParams? = null
    private var receiverRegistered = false
    private var expanded = false
    private var idleWidthDp = IDLE_WIDTH
    private var idleHeightDp = IDLE_HEIGHT
    private var currentPackage = ""
    private var currentTitle = ""
    private var currentMessage = ""
    private var mediaPackage = ""
    private var mediaTitle = ""
    private var mediaArtist = ""
    private var mediaPlaying = false
    private var mediaControls: LinearLayout? = null
    private var chargingText = ""
    private var collapseRunnable: Runnable? = null
    private val handler = Handler(Looper.getMainLooper())
    private var widthAnimator: ValueAnimator? = null
    private var heightAnimator: ValueAnimator? = null
    private lateinit var appIcon: ImageView
    private lateinit var appName: TextView
    private lateinit var titleText: TextView
    private lateinit var messageText: TextView
    private lateinit var compactDot: View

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
            if (intent?.action == ACTION_SETTINGS_UPDATED) applyLayoutSettings()
            refreshIsland(intent?.action == WippixNotificationListenerService.ACTION_NOTIFICATION_UPDATED)
        }
    }

    override fun onCreate() {
        super.onCreate()
        if (!android.provider.Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        createIsland()
        val filter = IntentFilter().apply {
            addAction(WippixNotificationListenerService.ACTION_NOTIFICATION_UPDATED)
            addAction(ACTION_SETTINGS_UPDATED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(updates, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(updates, filter)
        }
        receiverRegistered = true
        refreshIsland(false)
    }

    private fun createIsland() {
        val root = FrameLayout(this).apply {
            background = capsuleBackground()
            clipToOutline = true
            elevation = dp(12).toFloat()
            alpha = 1f
            scaleX = 1f
            scaleY = 1f
        }
        compactDot = FrameLayout(this).apply {
            visibility = View.GONE
            val lens = View(this@WippixIslandOverlayService).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.rgb(12, 13, 16))
                    setStroke(dp(1), Color.rgb(66, 70, 78))
                }
            }
            addView(lens, FrameLayout.LayoutParams(dp(9), dp(9), Gravity.CENTER))
            val glint = View(this@WippixIslandOverlayService).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.rgb(92, 99, 112))
                }
            }
            addView(glint, FrameLayout.LayoutParams(dp(2), dp(2), Gravity.CENTER))
        }
        val expandedRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(13), dp(9), dp(15), dp(9))
            visibility = View.GONE
            alpha = 0f
        }
        appIcon = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(9).toFloat()
                setColor(Color.rgb(48, 48, 52))
            }
            clipToOutline = true
        }
        expandedRow.addView(appIcon, LinearLayout.LayoutParams(dp(34), dp(34)))
        val labels = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), 0, 0, 0)
        }
        appName = TextView(this).apply {
            setTextColor(Color.rgb(170, 170, 176))
            textSize = 10f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            maxLines = 1
        }
        titleText = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 13f
            typeface = Typeface.create("sans-serif-semibold", Typeface.NORMAL)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        messageText = TextView(this).apply {
            setTextColor(Color.rgb(205, 205, 210))
            textSize = 11f
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        labels.addView(appName)
        labels.addView(titleText)
        labels.addView(messageText)
        expandedRow.addView(labels, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        mediaControls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            visibility = View.GONE
            val buttonStyle = { symbol: String, action: String ->
                TextView(this@WippixIslandOverlayService).apply {
                    text = symbol
                    setTextColor(Color.WHITE)
                    textSize = 18f
                    gravity = Gravity.CENTER
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    isClickable = true
                    isFocusable = true
                    setOnClickListener {
                        sendBroadcast(Intent(WippixNotificationListenerService.ACTION_MEDIA_CONTROL)
                            .setPackage(packageName)
                            .putExtra(WippixNotificationListenerService.EXTRA_MEDIA_PACKAGE, mediaPackage)
                            .putExtra(WippixNotificationListenerService.EXTRA_MEDIA_ACTION, action))
                    }
                }
            }
            addView(buttonStyle("‹", "previous"), LinearLayout.LayoutParams(dp(25), dp(42)))
            addView(buttonStyle("Ⅱ", "play_pause"), LinearLayout.LayoutParams(dp(25), dp(42)))
            addView(buttonStyle("›", "next"), LinearLayout.LayoutParams(dp(25), dp(42)))
        }
        expandedRow.addView(mediaControls, LinearLayout.LayoutParams(dp(78), dp(42)))
        root.addView(expandedRow, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
        ))
        root.addView(compactDot, FrameLayout.LayoutParams(dp(18), dp(18),
            Gravity.CENTER_VERTICAL or Gravity.END).apply { marginEnd = dp(12) })
        var touchStartY = 0f
        root.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    touchStartY = event.rawY
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val deltaY = event.rawY - touchStartY
                    if (kotlin.math.abs(deltaY) > dp(24)) {
                        if (deltaY < 0f) collapseIsland() else if (!expanded) expandIsland()
                    } else if (!expanded) {
                        if (currentTitle.isNotBlank() || chargingText.isNotBlank() || mediaTitle.isNotBlank()) expandIsland()
                    } else {
                        openCurrentApp()
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> true
                else -> true
            }
        }
        island = root
        val islandPrefs = getSharedPreferences("wippix_settings", MODE_PRIVATE)
        idleWidthDp = islandPrefs.getFloat("dynamic_island_width", IDLE_WIDTH.toFloat())
            .toInt().coerceIn(112, 160)
        idleHeightDp = islandPrefs.getFloat("dynamic_island_height", IDLE_HEIGHT.toFloat())
            .toInt().coerceIn(30, 46)
        params = WindowManager.LayoutParams(
            dp(idleWidthDp), dp(idleHeightDp),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = dp(islandPrefs.getFloat("dynamic_island_x", 0f))
            y = statusBarHeightPx() + dp(islandPrefs.getFloat("dynamic_island_y", 0f))
        }
        runCatching { windowManager.addView(root, params) }.onFailure { stopSelf() }
        root.alpha = 0f
        root.scaleX = 0.88f
        root.scaleY = 0.88f
        root.animate().alpha(1f).scaleX(1f).scaleY(1f)
            .setDuration(360L).setInterpolator(android.view.animation.DecelerateInterpolator(1.5f)).start()
    }

    private fun capsuleBackground() = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(40).toFloat()
        setColor(Color.BLACK)
        setStroke(dp(1), Color.rgb(27, 28, 32))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        applyLayoutSettings()
        refreshIsland(false)
        return START_STICKY
    }

    private fun statusBarHeightPx(): Int {
        val resourceId = resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (resourceId > 0) resources.getDimensionPixelSize(resourceId) else dp(24)
    }

    private fun applyLayoutSettings() {
        val prefs = getSharedPreferences("wippix_settings", MODE_PRIVATE)
        idleWidthDp = prefs.getFloat("dynamic_island_width", IDLE_WIDTH.toFloat()).toInt().coerceIn(112, 160)
        idleHeightDp = prefs.getFloat("dynamic_island_height", IDLE_HEIGHT.toFloat()).toInt().coerceIn(30, 46)
        val target = params ?: return
        target.x = dp(prefs.getFloat("dynamic_island_x", 0f))
        target.y = statusBarHeightPx() + dp(prefs.getFloat("dynamic_island_y", 0f))
        runCatching { windowManager.updateViewLayout(island, target) }
        val targetWidth = if (expanded) maxOf(idleWidthDp, EXPANDED_WIDTH) else idleWidthDp
        val targetHeight = if (expanded) maxOf(idleHeightDp, EXPANDED_HEIGHT) else idleHeightDp
        animateSize(target.width, dp(targetWidth), target.height, dp(targetHeight), 300L)
    }

    private fun refreshIsland(fromNotification: Boolean) {
        val root = island ?: return
        val prefs = getSharedPreferences("wippix_settings", MODE_PRIVATE)
        if (!prefs.getBoolean("dynamic_island_enabled", true)) {
            stopSelf()
            return
        }
        currentTitle = prefs.getString("island_notification_title", "").orEmpty()
        currentMessage = prefs.getString("island_notification_text", "").orEmpty()
        currentPackage = prefs.getString("island_notification_package", "").orEmpty()
        mediaPackage = prefs.getString("island_media_package", "").orEmpty()
        mediaTitle = prefs.getString("island_media_title", "").orEmpty()
        mediaArtist = prefs.getString("island_media_artist", "").orEmpty()
        mediaPlaying = prefs.getBoolean("island_media_playing", false)
        val hasNotification = currentTitle.isNotBlank() && currentPackage.isNotBlank()
        val hasMedia = mediaTitle.isNotBlank() && mediaPackage.isNotBlank()
        val shouldExpand = hasNotification || chargingText.isNotBlank()

        if (hasNotification) {
            appName.text = prefs.getString("island_notification_app", "").orEmpty()
            titleText.text = currentTitle
            messageText.text = currentMessage
            messageText.visibility = if (currentMessage.isBlank()) View.GONE else View.VISIBLE
            appIcon.setImageDrawable(runCatching { packageManager.getApplicationIcon(currentPackage) }.getOrNull())
        } else if (hasMedia) {
            currentPackage = mediaPackage
            appName.text = if (mediaArtist.isBlank()) "NOW PLAYING" else mediaArtist
            titleText.text = mediaTitle
            messageText.text = if (mediaPlaying) "Now playing" else "Paused"
            messageText.visibility = View.VISIBLE
            appIcon.setImageDrawable(runCatching { packageManager.getApplicationIcon(mediaPackage) }.getOrNull())
        } else if (chargingText.isNotBlank()) {
            appName.text = "BATTERY"
            titleText.text = chargingText
            messageText.text = ""
            messageText.visibility = View.GONE
            appIcon.setImageResource(android.R.drawable.ic_lock_idle_charging)
        }
        mediaControls?.visibility = if (hasMedia && !hasNotification) View.VISIBLE else View.GONE

        if (fromNotification && hasNotification) {
            expandIsland()
        } else if (shouldExpand && !expanded) {
            expandIsland()
        } else if (!shouldExpand && expanded) {
            collapseIsland()
        }
        compactDot.visibility = if (expanded) View.GONE else View.VISIBLE
        compactDot.alpha = if (hasMedia && mediaPlaying) 1f else 0.78f
        compactDot.scaleX = if (hasMedia && mediaPlaying) 1.08f else 1f
        compactDot.scaleY = if (hasMedia && mediaPlaying) 1.08f else 1f
    }

    private fun expandIsland() {
        val root = island ?: return
        val target = params ?: return
        collapseRunnable?.let(handler::removeCallbacks)
        expanded = true
        compactDot.visibility = View.GONE
        val row = root.getChildAt(0)
        row.visibility = View.VISIBLE
        val startWidth = target.width
        val startHeight = target.height
        mediaControls?.visibility = if (mediaTitle.isNotBlank() && currentTitle.isBlank()) View.VISIBLE else View.GONE
        animateSize(startWidth, dp(EXPANDED_WIDTH), startHeight, dp(EXPANDED_HEIGHT), 440L) {
            row.animate().alpha(1f).setDuration(190)
                .setInterpolator(android.view.animation.DecelerateInterpolator()).start()
        }
        root.animate().scaleX(1f).scaleY(1f).setDuration(220)
            .setInterpolator(OvershootInterpolator(0.35f)).start()
        if (currentTitle.isNotBlank()) {
            collapseRunnable = Runnable { collapseIsland() }.also { handler.postDelayed(it, NOTIFICATION_DISPLAY_MS) }
        }
    }

    private fun collapseIsland() {
        val root = island ?: return
        val target = params ?: return
        collapseRunnable?.let(handler::removeCallbacks)
        collapseRunnable = null
        if (!expanded) return
        expanded = false
        val row = root.getChildAt(0)
        row.animate().alpha(0f).setDuration(110).withEndAction {
            row.visibility = View.GONE
            compactDot.visibility = View.VISIBLE
        }.start()
        animateSize(target.width, dp(idleWidthDp), target.height, dp(idleHeightDp), 390L)
    }

    private fun animateSize(fromW: Int, toW: Int, fromH: Int, toH: Int, duration: Long, end: (() -> Unit)? = null) {
        val target = params ?: return
        widthAnimator?.cancel()
        heightAnimator?.cancel()
        val width = ValueAnimator.ofInt(fromW, toW).apply {
            this.duration = duration
            interpolator = OvershootInterpolator(0.82f)
            addUpdateListener {
                target.width = it.animatedValue as Int
                runCatching { windowManager.updateViewLayout(island, target) }
            }
        }
        val height = ValueAnimator.ofInt(fromH, toH).apply {
            this.duration = duration
            interpolator = android.view.animation.DecelerateInterpolator(1.6f)
            addUpdateListener {
                target.height = it.animatedValue as Int
                runCatching { windowManager.updateViewLayout(island, target) }
            }
        }
        widthAnimator = width
        heightAnimator = height
        width.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) { end?.invoke() }
        })
        width.start()
        height.start()
    }

    private fun openCurrentApp() {
        if (currentPackage.isBlank()) return
        runCatching {
            packageManager.getLaunchIntentForPackage(currentPackage)?.let { launchIntent ->
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(launchIntent)
            }
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    private fun dp(value: Float): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        collapseRunnable?.let(handler::removeCallbacks)
        widthAnimator?.cancel()
        heightAnimator?.cancel()
        if (receiverRegistered) runCatching { unregisterReceiver(updates) }
        island?.let { view -> runCatching { windowManager.removeView(view) } }
        island = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_SETTINGS_UPDATED = "com.wippix.launcher.ISLAND_SETTINGS_UPDATED"
        private const val IDLE_WIDTH = 126
        private const val IDLE_HEIGHT = 37
        private const val EXPANDED_WIDTH = 340
        private const val EXPANDED_HEIGHT = 94
        private const val NOTIFICATION_DISPLAY_MS = 5200L
    }
}
