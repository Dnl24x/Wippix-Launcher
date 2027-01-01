package com.wippix.launcher

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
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
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.ProgressBar
import android.widget.Chronometer

/**
 * Animated Dynamic Island-style overlay. Notifications expand the black capsule
 * with the source app icon and content, then return it to its compact idle state.
 * The overlay is opt-in and never displays Wippix's own launcher notification.
 */
class WippixIslandOverlayService : AccessibilityService() {
    private lateinit var windowManager: WindowManager
    private var island: FrameLayout? = null
    private var params: WindowManager.LayoutParams? = null
    private var controlCentreHandle: View? = null
    private var notificationCentreHandle: View? = null
    private var globalStatusBarView: GlobalIOSStatusBarView? = null
    private var launcherInForeground = true
    private var receiverRegistered = false
    private var expanded = false
    private var islandMode = MODE_IDLE
    private var lastAutoExpandedTrackKey = ""
    private var lastNotificationKey = ""
    private var preset = PRESET_IPHONE_18_PRO
    private var idleWidthDp = IDLE_WIDTH
    private var idleHeightDp = IDLE_HEIGHT
    private var expandedWidthDp = EXPANDED_WIDTH
    private var expandedHeightDp = EXPANDED_HEIGHT
    private var cameraLensView: View? = null
    private var currentPackage = ""
    private var currentTitle = ""
    private var currentMessage = ""
    private var mediaPackage = ""
    private var mediaTitle = ""
    private var mediaArtist = ""
    private var mediaPlaying = false
    private var mediaIsMusic = false
    private var activityKind = "notification"
    private var activityProgress = 0
    private var activityProgressMax = 0
    private var activityIndeterminate = false
    private var activityHasProgress = false
    private var mediaControls: LinearLayout? = null
    private lateinit var expandedRowView: LinearLayout
    private lateinit var compactLiveRowView: LinearLayout
    private lateinit var compactLiveIcon: ImageView
    private lateinit var compactLiveIndicator: TextView
    private lateinit var activityProgressBar: ProgressBar
    private lateinit var activityChronometer: Chronometer
    private lateinit var playPauseButton: TextView
    private var chargingText = ""
    private var collapseRunnable: Runnable? = null
    private val handler = Handler(Looper.getMainLooper())
    private var sizeAnimator: ValueAnimator? = null
    private lateinit var appIcon: ImageView
    private lateinit var appName: TextView
    private lateinit var titleText: TextView
    private lateinit var messageText: TextView

    private val updates = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == ACTION_LOCK_SCREEN) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
                }
                return
            }
            if (intent?.action == ACTION_LAUNCHER_FOREGROUND) {
                launcherInForeground = true
                syncGlobalStatusBarVisibility()
                return
            }
            if (intent?.action == ACTION_LAUNCHER_BACKGROUND) {
                launcherInForeground = false
                syncGlobalStatusBarVisibility()
                return
            }
            if (intent?.action == Intent.ACTION_USER_PRESENT) {
                return
            }
            if (intent?.action == Intent.ACTION_POWER_CONNECTED) {
                val bm = getSystemService(Context.BATTERY_SERVICE) as? android.os.BatteryManager
                val pct = bm?.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY)?.coerceIn(0, 100) ?: -1
                chargingText = if (pct >= 0) "⚡ Charging · $pct%" else "⚡ Charging"
                updateGlobalStatusBar(pct, true)
                refreshIsland(true)
                return
            }
            if (intent?.action == Intent.ACTION_POWER_DISCONNECTED) {
                chargingText = ""
                val bm = getSystemService(Context.BATTERY_SERVICE) as? android.os.BatteryManager
                val pct = bm?.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY)?.coerceIn(0, 100) ?: -1
                updateGlobalStatusBar(pct, false)
                refreshIsland(false)
                return
            }
            if (intent?.action == Intent.ACTION_BATTERY_CHANGED) {
                val level = intent.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1)
                val scale = intent.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                val status = intent.getIntExtra(android.os.BatteryManager.EXTRA_STATUS, -1)
                val charging = status == android.os.BatteryManager.BATTERY_STATUS_CHARGING ||
                    status == android.os.BatteryManager.BATTERY_STATUS_FULL
                val pct = if (level >= 0) (level * 100) / scale else -1
                chargingText = if (charging && pct >= 0) "⚡ Charging · $pct%" else ""
                updateGlobalStatusBar(pct, charging)
            }
            if (intent?.action == Intent.ACTION_TIME_TICK) {
                updateGlobalStatusBar(-1, null)
            }
            if (intent?.action == ACTION_SETTINGS_UPDATED) {
                val prefs = getSharedPreferences("wippix_settings", MODE_PRIVATE)
                val enabled = prefs.getBoolean("dynamic_island_enabled", true)
                val ccAnywhere = prefs.getBoolean("control_centre_enabled", true) &&
                    prefs.getBoolean("control_centre_anywhere", true)
                val ncAnywhere = prefs.getBoolean("lock_screen_enabled", true) &&
                    prefs.getBoolean("control_centre_anywhere", true)
                val statusBarAnywhere = prefs.getBoolean("ios_status_bar_anywhere", false)
                if (statusBarAnywhere && globalStatusBarView == null) {
                    createGlobalStatusBar()
                    // Keep Dynamic Island and edge swipe handles layered ABOVE the global status bar
                    if (island != null) { removeIslandView(); createIsland() }
                    if (controlCentreHandle != null) { removeControlCentreHandle(); createControlCentreHandle() }
                    if (notificationCentreHandle != null) { removeNotificationCentreHandle(); createNotificationCentreHandle() }
                } else if (!statusBarAnywhere) {
                    removeGlobalStatusBar()
                } else {
                    updateGlobalStatusBar(-1, null)
                }
                if (ccAnywhere && controlCentreHandle == null) createControlCentreHandle()
                else if (!ccAnywhere) removeControlCentreHandle()
                if (ncAnywhere && notificationCentreHandle == null) createNotificationCentreHandle()
                else if (!ncAnywhere) removeNotificationCentreHandle()
                if (enabled && island == null) createIsland()
                if (!enabled) { removeIslandView(); return }
                applyLayoutSettings()
            }
            refreshIsland(intent?.action == WippixNotificationListenerService.ACTION_NOTIFICATION_UPDATED)
        }
    }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val filter = IntentFilter().apply {
            addAction(WippixNotificationListenerService.ACTION_NOTIFICATION_UPDATED)
            addAction(ACTION_SETTINGS_UPDATED)
            addAction(ACTION_LOCK_SCREEN)
            addAction(ACTION_LAUNCHER_FOREGROUND)
            addAction(ACTION_LAUNCHER_BACKGROUND)
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(updates, filter, Context.RECEIVER_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(updates, filter)
        }
        receiverRegistered = true
        val prefs = getSharedPreferences("wippix_settings", MODE_PRIVATE)
        if (prefs.getBoolean("ios_status_bar_anywhere", false)) {
            createGlobalStatusBar()
        }
        if (prefs.getBoolean("dynamic_island_enabled", true)) {
            createIsland()
            refreshIsland(false)
        }
        if (prefs.getBoolean("control_centre_enabled", true) && prefs.getBoolean("control_centre_anywhere", true)) {
            createControlCentreHandle()
        }
        if (prefs.getBoolean("lock_screen_enabled", true) && prefs.getBoolean("control_centre_anywhere", true)) {
            createNotificationCentreHandle()
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        val prefs = getSharedPreferences("wippix_settings", MODE_PRIVATE)
        if (prefs.getBoolean("ios_status_bar_anywhere", false) && globalStatusBarView == null) {
            createGlobalStatusBar()
        }
        if (prefs.getBoolean("dynamic_island_enabled", true) && island == null) {
            createIsland()
            refreshIsland(false)
        }
        if (prefs.getBoolean("control_centre_enabled", true) && prefs.getBoolean("control_centre_anywhere", true) && controlCentreHandle == null) {
            createControlCentreHandle()
        }
        if (prefs.getBoolean("lock_screen_enabled", true) && prefs.getBoolean("control_centre_anywhere", true) && notificationCentreHandle == null) {
            createNotificationCentreHandle()
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val pkg = event.packageName?.toString().orEmpty()
            val cls = event.className?.toString().orEmpty()
            // Ignore keyboards, system dialogs, permission prompts, toasts, and transient overlays
            // so the global status bar NEVER flashes a black bar on top of Wippix Home!
            val isTransient = pkg.isBlank() ||
                pkg == "android" ||
                pkg == "com.android.systemui" ||
                pkg.contains("inputmethod", ignoreCase = true) ||
                pkg.contains("keyboard", ignoreCase = true) ||
                pkg.contains("gboard", ignoreCase = true) ||
                pkg.contains("swiftkey", ignoreCase = true) ||
                pkg.contains("honeyboard", ignoreCase = true) ||
                pkg.contains("permissioncontroller", ignoreCase = true) ||
                cls.contains("PopupWindow", ignoreCase = true) ||
                cls.contains("Toast", ignoreCase = true) ||
                cls.contains("Dialog", ignoreCase = true)
            if (!isTransient) {
                val isLauncher = pkg == packageName
                if (launcherInForeground != isLauncher) {
                    launcherInForeground = isLauncher
                    syncGlobalStatusBarVisibility()
                }
            }
        }
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        syncGlobalStatusBarVisibility()
    }
    override fun onInterrupt() { }

    private fun createIsland() {
        val islandPrefs = getSharedPreferences("wippix_settings", MODE_PRIVATE)
        preset = islandPrefs.getString("dynamic_island_preset", PRESET_IPHONE_18_PRO).orEmpty().ifBlank { PRESET_IPHONE_18_PRO }
        val root = FrameLayout(this).apply {
            background = capsuleBackground(isExpanded = false)
            clipToOutline = true
            elevation = dp(12).toFloat()
            alpha = 1f
            scaleX = 1f
            scaleY = 1f
        }
        val expandedRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(6), dp(14), dp(6))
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
        expandedRow.addView(appIcon, LinearLayout.LayoutParams(dp(29), dp(29)))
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
            textSize = 11f
            typeface = Typeface.create("sans-serif-semibold", Typeface.NORMAL)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        messageText = TextView(this).apply {
            setTextColor(Color.rgb(205, 205, 210))
            textSize = 9f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        appName.visibility = View.GONE
        labels.addView(titleText)
        labels.addView(messageText)
        activityProgressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            progressTintList = android.content.res.ColorStateList.valueOf(Color.WHITE)
            progressBackgroundTintList = android.content.res.ColorStateList.valueOf(Color.rgb(65, 65, 70))
            visibility = View.GONE
        }
        labels.addView(activityProgressBar, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(3)
        ).apply { topMargin = dp(5) })
        activityChronometer = Chronometer(this).apply {
            setTextColor(Color.rgb(220, 220, 225))
            textSize = 10f
            visibility = View.GONE
        }
        labels.addView(activityChronometer)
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
            playPauseButton = buttonStyle("Ⅱ", "play_pause").apply {
                contentDescription = "Pause playback"
            }
            addView(playPauseButton, LinearLayout.LayoutParams(dp(25), dp(42)))
            addView(buttonStyle("›", "next"), LinearLayout.LayoutParams(dp(25), dp(42)))
        }
        expandedRow.addView(mediaControls, LinearLayout.LayoutParams(dp(78), dp(42)))
        expandedRowView = expandedRow
        root.addView(expandedRow, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
        ))
        // Authentic iOS widened compact Live Activity pill (music icon on left + waveform indicator on right)
        compactLiveRowView = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(4), dp(10), dp(4))
            visibility = View.GONE
            alpha = 0f
        }
        compactLiveIcon = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(10).toFloat()
                setColor(Color.rgb(44, 44, 50))
            }
            clipToOutline = true
        }
        compactLiveRowView.addView(compactLiveIcon, LinearLayout.LayoutParams(dp(20), dp(20)))
        compactLiveRowView.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        compactLiveIndicator = TextView(this).apply {
            text = "♫"
            setTextColor(Color.rgb(125, 211, 252))
            textSize = 12f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        compactLiveRowView.addView(compactLiveIndicator)
        root.addView(compactLiveRowView, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
        ))
        val topCatchlight = View(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(
                    Color.TRANSPARENT,
                    Color.argb(14, 220, 240, 255),
                    Color.argb(64, 255, 255, 255),
                    Color.argb(18, 190, 220, 255),
                    Color.TRANSPARENT
                )
            ).apply { cornerRadius = dp(1).toFloat() }
        }
        root.addView(topCatchlight, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, dp(1), Gravity.TOP
        ))
        // Clean sleek obsidian capsule (no distracting blue camera dot) + 1.8s activation glow ring
        cameraLensView = null
        val glowRing = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(40).toFloat()
                setColor(Color.TRANSPARENT)
                setStroke(dp(2), Color.argb(235, 110, 210, 255))
            }
            alpha = 0f
        }
        root.addView(
            glowRing,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        )
        glowRing.animate()
            .alpha(1f)
            .setDuration(260L)
            .withEndAction {
                glowRing.animate()
                    .alpha(0f)
                    .setStartDelay(1350L)
                    .setDuration(420L)
                    .start()
            }
            .start()
        var touchStartX = 0f
        var touchStartY = 0f
        root.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    touchStartX = event.rawX
                    touchStartY = event.rawY
                    v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(90L).start()
                    true
                }
                MotionEvent.ACTION_UP -> {
                    v.animate().scaleX(1f).scaleY(1f).setDuration(180L)
                        .setInterpolator(PathInterpolator(0.22f, 1.35f, 0.36f, 1f)).start()
                    val deltaX = event.rawX - touchStartX
                    val deltaY = event.rawY - touchStartY
                    val absX = kotlin.math.abs(deltaX)
                    val absY = kotlin.math.abs(deltaY)
                    if (absX > dp(28) && absX > absY) {
                        // 1:1 Apple Dynamic Island horizontal swipe: skip music track or dismiss alert!
                        if (mediaTitle.isNotBlank() && mediaPackage.isNotBlank()) {
                            val mediaAction = if (deltaX < 0f) "next" else "previous"
                            sendBroadcast(
                                Intent(WippixNotificationListenerService.ACTION_MEDIA_CONTROL)
                                    .setPackage(packageName)
                                    .putExtra(WippixNotificationListenerService.EXTRA_MEDIA_PACKAGE, mediaPackage)
                                    .putExtra(WippixNotificationListenerService.EXTRA_MEDIA_ACTION, mediaAction)
                            )
                            val nudge = if (deltaX < 0f) -dp(12).toFloat() else dp(12).toFloat()
                            v.animate().translationX(nudge).setDuration(90L).withEndAction {
                                v.animate().translationX(0f).setDuration(220L)
                                    .setInterpolator(PathInterpolator(0.22f, 1.25f, 0.36f, 1f)).start()
                            }.start()
                        } else {
                            collapseIsland()
                        }
                    } else if (absY > dp(24)) {
                        if (deltaY < 0f) collapseIsland() else if (!expanded) expandIsland()
                    } else if (!expanded) {
                        if (currentTitle.isNotBlank() || chargingText.isNotBlank() || mediaTitle.isNotBlank()) expandIsland()
                    } else {
                        openCurrentApp()
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    v.animate().scaleX(1f).scaleY(1f).translationX(0f).setDuration(140L).start()
                    true
                }
                else -> true
            }
        }
        island = root
        idleWidthDp = islandPrefs.getFloat("dynamic_island_width", IDLE_WIDTH.toFloat())
            .toInt().coerceIn(72, 180)
        idleHeightDp = islandPrefs.getFloat("dynamic_island_height", IDLE_HEIGHT.toFloat())
            .toInt().coerceIn(24, 46)
        expandedWidthDp = islandPrefs.getFloat("dynamic_island_expanded_width", EXPANDED_WIDTH.toFloat()).toInt().coerceIn(218, 420)
        expandedHeightDp = islandPrefs.getFloat("dynamic_island_expanded_height", EXPANDED_HEIGHT.toFloat()).toInt().coerceIn(48, 140)
        params = WindowManager.LayoutParams(
            dp(idleWidthDp), dp(idleHeightDp),
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = dp(islandPrefs.getFloat("dynamic_island_x", 0f))
            y = if (preset == PRESET_IPHONE_13_NOTCH) 0 else islandScreenY(islandPrefs.getFloat("dynamic_island_y", 8f))
        }
        runCatching { windowManager.addView(root, params) }.onFailure { island = null; params = null }
        root.alpha = 0f
        root.scaleX = 0.88f
        root.scaleY = 0.88f
        root.translationY = -dp(4).toFloat()
        root.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f)
            .setDuration(420L)
            .setInterpolator(PathInterpolator(0.16f, 1f, 0.3f, 1f))
            .start()
    }

    private fun capsuleBackground(isExpanded: Boolean = expanded) = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        if (preset == PRESET_IPHONE_13_NOTCH && !isExpanded) {
            val bottomR = dp(20).toFloat()
            cornerRadii = floatArrayOf(0f, 0f, 0f, 0f, bottomR, bottomR, bottomR, bottomR)
            setColor(Color.BLACK)
        } else {
            cornerRadius = dp(if (isExpanded) 34 else 40).toFloat()
            setColor(Color.BLACK)
            if (isExpanded) {
                setStroke(dp(1), Color.argb(30, 255, 255, 255))
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        applyLayoutSettings()
        refreshIsland(false)
        return START_STICKY
    }

    // Position is measured from the physical top edge of the display. Negative
    // values let the capsule sit partly above the screen so its centre can align
    // with the camera cutout instead of being forced below the status bar.
    private fun islandScreenY(offsetDp: Float): Int = dp(offsetDp.coerceIn(-48f, 100f))

    private fun applyLayoutSettings() {
        val prefs = getSharedPreferences("wippix_settings", MODE_PRIVATE)
        val nextPreset = prefs.getString("dynamic_island_preset", PRESET_IPHONE_18_PRO).orEmpty().ifBlank { PRESET_IPHONE_18_PRO }
        val nextIdleWidthDp = prefs.getFloat("dynamic_island_width", IDLE_WIDTH.toFloat()).toInt().coerceIn(72, 180)
        val nextIdleHeightDp = prefs.getFloat("dynamic_island_height", IDLE_HEIGHT.toFloat()).toInt().coerceIn(24, 46)
        val nextExpandedWidthDp = prefs.getFloat("dynamic_island_expanded_width", EXPANDED_WIDTH.toFloat()).toInt().coerceIn(218, 420)
        val nextExpandedHeightDp = prefs.getFloat("dynamic_island_expanded_height", EXPANDED_HEIGHT.toFloat()).toInt().coerceIn(48, 140)

        val sizeSettingsChanged =
            nextPreset != preset ||
            nextIdleWidthDp != idleWidthDp ||
            nextIdleHeightDp != idleHeightDp ||
            nextExpandedWidthDp != expandedWidthDp ||
            nextExpandedHeightDp != expandedHeightDp

        preset = nextPreset
        idleWidthDp = nextIdleWidthDp
        idleHeightDp = nextIdleHeightDp
        expandedWidthDp = nextExpandedWidthDp
        expandedHeightDp = nextExpandedHeightDp

        island?.background = capsuleBackground(isExpanded = expanded)
        cameraLensView?.visibility = if (expanded || preset == PRESET_IPHONE_13_NOTCH) View.GONE else View.VISIBLE

        val target = params ?: return
        target.x = dp(prefs.getFloat("dynamic_island_x", 0f))
        target.y = if (preset == PRESET_IPHONE_13_NOTCH) 0 else islandScreenY(prefs.getFloat("dynamic_island_y", 8f))
        runCatching { windowManager.updateViewLayout(island, target) }

        // Moving the island only changes x/y. Resize only when one of the saved
        // size controls changed, preserving any animation already in progress.
        if (sizeSettingsChanged) {
            val targetWidth = if (expanded) maxOf(idleWidthDp, expandedWidthDp) else idleWidthDp
            val targetHeight = if (expanded) maxOf(idleHeightDp, expandedHeightDp) else idleHeightDp
            animateSize(target.width, dp(targetWidth), target.height, dp(targetHeight), 300L)
        }
    }

    private fun refreshIsland(fromNotification: Boolean) {
        val root = island ?: return
        val prefs = getSharedPreferences("wippix_settings", MODE_PRIVATE)
        if (!prefs.getBoolean("dynamic_island_enabled", true)) {
            removeIslandView()
            return
        }
        currentTitle = prefs.getString("island_notification_title", "").orEmpty()
        currentMessage = prefs.getString("island_notification_text", "").orEmpty()
        currentPackage = prefs.getString("island_notification_package", "").orEmpty()
        val notifKey = prefs.getString("island_notification_key", "").orEmpty()
        mediaPackage = prefs.getString("island_media_package", "").orEmpty()
        mediaTitle = prefs.getString("island_media_title", "").orEmpty()
        mediaArtist = prefs.getString("island_media_artist", "").orEmpty()
        mediaPlaying = prefs.getBoolean("island_media_playing", false)
        mediaIsMusic = prefs.getBoolean("island_media_is_music", false)
        activityKind = prefs.getString("island_activity_kind", "notification").orEmpty()
        activityProgress = prefs.getInt("island_activity_progress", 0)
        activityProgressMax = prefs.getInt("island_activity_progress_max", 0)
        activityIndeterminate = prefs.getBoolean("island_activity_indeterminate", false)
        activityHasProgress = prefs.getBoolean("island_activity_has_progress", false)
        val hasNotification = currentTitle.isNotBlank() && currentPackage.isNotBlank()
        val isNewNotification = fromNotification && hasNotification && notifKey.isNotBlank() && notifKey != lastNotificationKey
        if (isNewNotification) lastNotificationKey = notifKey
        val hasMusic = mediaIsMusic && mediaTitle.isNotBlank() && mediaPackage.isNotBlank()
        val isBigLiveTask = activityKind == "download" || activityKind == "timer" || activityKind == "navigation" || activityKind == "delivery"

        if (hasMusic) {
            compactLiveIcon.setImageDrawable(runCatching { packageManager.getApplicationIcon(mediaPackage) }.getOrNull())
            compactLiveIndicator.text = if (mediaPlaying) "ılı" else "❚❚"
            compactLiveIndicator.setTextColor(if (mediaPlaying) Color.rgb(125, 211, 252) else Color.rgb(160, 164, 175))
        }

        if (isNewNotification || (hasNotification && isBigLiveTask)) {
            val appLabel = prefs.getString("island_notification_app", "").orEmpty()
            appName.text = when (activityKind) {
                "download" -> "DOWNLOADING"
                "timer" -> "TIMER"
                "navigation" -> "NAVIGATION"
                "delivery" -> "DELIVERY"
                else -> appLabel
            }
            appName.visibility = if (activityKind == "notification") View.GONE else View.VISIBLE
            titleText.text = currentTitle
            messageText.text = when {
                activityKind == "download" && activityProgressMax > 0 ->
                    "$currentMessage${if (currentMessage.isBlank()) "" else " · "}${(activityProgress * 100 / activityProgressMax).coerceIn(0, 100)}%"
                else -> currentMessage
            }
            messageText.visibility = if (messageText.text.isNullOrBlank()) View.GONE else View.VISIBLE
            activityProgressBar.visibility = if (activityKind == "download" && activityHasProgress) View.VISIBLE else View.GONE
            activityProgressBar.isIndeterminate = activityIndeterminate
            if (!activityIndeterminate && activityProgressMax > 0) {
                activityProgressBar.progress = (activityProgress * 100 / activityProgressMax).coerceIn(0, 100)
            }
            val showChronometer = activityKind == "timer" &&
                prefs.getBoolean("island_activity_chronometer", false)
            if (showChronometer) {
                val whenMillis = prefs.getLong("island_activity_when", 0L)
                val base = android.os.SystemClock.elapsedRealtime() + (whenMillis - System.currentTimeMillis())
                activityChronometer.base = base
                if (Build.VERSION.SDK_INT >= 24) {
                    activityChronometer.isCountDown = prefs.getBoolean("island_activity_countdown", false)
                }
                activityChronometer.visibility = View.VISIBLE
                activityChronometer.start()
            } else {
                activityChronometer.stop()
                activityChronometer.visibility = View.GONE
            }
            appIcon.setImageDrawable(runCatching { packageManager.getApplicationIcon(currentPackage) }.getOrNull())
            mediaControls?.visibility = View.GONE
            if (isBigLiveTask) {
                expandIsland(compactAlert = false, autoCollapseMs = 3200L)
            } else {
                // Smaller, sleeker Dynamic Island animation for regular notifications
                expandIsland(compactAlert = true, autoCollapseMs = COMPACT_ALERT_MS)
            }
            return
        }

        if (hasMusic) {
            activityProgressBar.visibility = View.VISIBLE
            activityProgressBar.isIndeterminate = false
            val savedMediaPct = prefs.getInt("island_media_progress", -1)
            activityProgressBar.progress = if (savedMediaPct in 0..100) savedMediaPct else if (mediaPlaying) 42 else 28
            activityChronometer.stop()
            activityChronometer.visibility = View.GONE
            currentPackage = mediaPackage
            appName.text = if (mediaArtist.isBlank()) "NOW PLAYING" else mediaArtist
            appName.visibility = View.VISIBLE
            titleText.text = mediaTitle
            messageText.text = if (mediaPlaying) "Now playing · Swipe to skip" else "Paused"
            messageText.visibility = View.VISIBLE
            appIcon.setImageDrawable(runCatching { packageManager.getApplicationIcon(mediaPackage) }.getOrNull())
            mediaControls?.visibility = View.VISIBLE
            playPauseButton.text = if (mediaPlaying) "Ⅱ" else "▶"
            playPauseButton.contentDescription = if (mediaPlaying) "Pause playback" else "Resume playback"

            val trackKey = "$mediaPackage|$mediaTitle"
            if (mediaPlaying && trackKey != lastAutoExpandedTrackKey) {
                // Big task (music started): expand briefly, then settle into widened music pill like iOS!
                lastAutoExpandedTrackKey = trackKey
                expandIsland(compactAlert = false, autoCollapseMs = MUSIC_PEEK_MS)
            } else if (islandMode == MODE_IDLE) {
                enterCompactLivePill()
            }
            return
        }

        if (chargingText.isNotBlank() && fromNotification) {
            activityProgressBar.visibility = View.GONE
            activityChronometer.stop()
            activityChronometer.visibility = View.GONE
            appName.visibility = View.GONE
            titleText.text = chargingText
            messageText.text = ""
            messageText.visibility = View.GONE
            appIcon.setImageResource(android.R.drawable.ic_lock_idle_charging)
            mediaControls?.visibility = View.GONE
            expandIsland(compactAlert = true, autoCollapseMs = COMPACT_ALERT_MS)
            return
        }

        // Nothing active: return to sleek idle pill
        lastAutoExpandedTrackKey = ""
        if (islandMode != MODE_IDLE) {
            collapseIsland(forceIdle = true)
        }
    }

    private fun expandIsland(compactAlert: Boolean = false, autoCollapseMs: Long = 0L) {
        val root = island ?: return
        val target = params ?: return
        collapseRunnable?.let(handler::removeCallbacks)
        collapseRunnable = null
        expanded = true
        islandMode = if (compactAlert) MODE_COMPACT_ALERT else MODE_EXPANDED
        root.background = capsuleBackground(isExpanded = !compactAlert)
        cameraLensView?.visibility = View.GONE
        compactLiveRowView.animate().cancel()
        compactLiveRowView.visibility = View.GONE
        compactLiveRowView.alpha = 0f

        expandedRowView.animate().cancel()
        expandedRowView.visibility = View.VISIBLE
        expandedRowView.alpha = 0f
        expandedRowView.translationY = dp(4).toFloat()

        val targetW = if (compactAlert) COMPACT_ALERT_WIDTH else expandedWidthDp
        val targetH = if (compactAlert) COMPACT_ALERT_HEIGHT else expandedHeightDp
        mediaControls?.visibility = if (!compactAlert && mediaIsMusic && mediaTitle.isNotBlank()) View.VISIBLE else View.GONE
        animateSize(target.width, dp(targetW), target.height, dp(targetH), if (compactAlert) 320L else 390L) {
            expandedRowView.animate().alpha(1f).translationY(0f)
                .setDuration(190L)
                .setInterpolator(PathInterpolator(0.2f, 0.8f, 0.2f, 1f))
                .start()
        }
        if (autoCollapseMs > 0L) {
            collapseRunnable = Runnable { collapseIsland(forceIdle = false) }
                .also { handler.postDelayed(it, autoCollapseMs) }
        }
    }

    private fun enterCompactLivePill() {
        val root = island ?: return
        val target = params ?: return
        collapseRunnable?.let(handler::removeCallbacks)
        collapseRunnable = null
        expanded = false
        islandMode = MODE_COMPACT_LIVE
        root.background = capsuleBackground(isExpanded = false)
        cameraLensView?.visibility = View.GONE
        expandedRowView.animate().cancel()
        expandedRowView.visibility = View.GONE
        expandedRowView.alpha = 0f

        compactLiveRowView.animate().cancel()
        compactLiveRowView.visibility = View.VISIBLE
        compactLiveRowView.alpha = 0f
        val liveWidth = (idleWidthDp + 64).coerceAtMost(210)
        val liveHeight = (idleHeightDp + 2).coerceAtMost(38)
        animateSize(target.width, dp(liveWidth), target.height, dp(liveHeight), 340L) {
            compactLiveRowView.animate().alpha(1f)
                .setDuration(170L)
                .setInterpolator(PathInterpolator(0.2f, 0.8f, 0.2f, 1f))
                .start()
        }
    }

    private fun collapseIsland(forceIdle: Boolean = false) {
        val root = island ?: return
        val target = params ?: return
        collapseRunnable?.let(handler::removeCallbacks)
        collapseRunnable = null
        // If music is still active and we aren't forcing full idle, settle into the widened iOS music pill!
        if (!forceIdle && mediaIsMusic && mediaTitle.isNotBlank() && mediaPackage.isNotBlank()) {
            enterCompactLivePill()
            return
        }
        if (!expanded && islandMode == MODE_IDLE) return
        expanded = false
        islandMode = MODE_IDLE
        root.background = capsuleBackground(isExpanded = false)
        cameraLensView?.visibility = if (preset == PRESET_IPHONE_13_NOTCH) View.GONE else View.VISIBLE
        expandedRowView.animate().alpha(0f).translationY(-dp(3).toFloat())
            .setDuration(150L)
            .setInterpolator(PathInterpolator(0.16f, 1f, 0.3f, 1f))
            .withEndAction {
                expandedRowView.visibility = View.GONE
                expandedRowView.translationY = 0f
            }.start()
        compactLiveRowView.animate().alpha(0f)
            .setDuration(130L)
            .withEndAction { compactLiveRowView.visibility = View.GONE }
            .start()
        animateSize(target.width, dp(idleWidthDp), target.height, dp(idleHeightDp), 330L)
    }

    private fun animateSize(fromW: Int, toW: Int, fromH: Int, toH: Int, duration: Long, end: (() -> Unit)? = null) {
        val target = params ?: return
        val expanding = (toW >= fromW && toH >= fromH)
        sizeAnimator?.cancel()
        val animator = ValueAnimator.ofFloat(0f, 1f).apply {
            this.duration = if (expanding) (duration + 45L).coerceIn(280L, 480L) else duration.coerceIn(220L, 360L)
            interpolator = if (expanding) {
                // 1:1 Apple Dynamic Island organic jelly-spring overshoot curve
                android.animation.TimeInterpolator { t ->
                    if (t <= 0f) 0f
                    else if (t >= 1f) 1f
                    else (1.0 - kotlin.math.exp(-7.8 * t) * kotlin.math.cos(9.2 * t)).toFloat()
                }
            } else {
                PathInterpolator(0.20f, 0.96f, 0.28f, 1f)
            }
            addUpdateListener { frame ->
                val progress = frame.animatedValue as Float
                target.width = (fromW + (toW - fromW) * progress).toInt().coerceAtLeast(dp(64))
                target.height = (fromH + (toH - fromH) * progress).toInt().coerceAtLeast(dp(22))
                runCatching { windowManager.updateViewLayout(island, target) }
            }
        }
        sizeAnimator = animator
        animator.addListener(object : AnimatorListenerAdapter() {
            private var cancelled = false
            override fun onAnimationCancel(animation: Animator) { cancelled = true }
            override fun onAnimationEnd(animation: Animator) {
                if (!cancelled && sizeAnimator === animator) {
                    target.width = toW
                    target.height = toH
                    runCatching { windowManager.updateViewLayout(island, target) }
                    sizeAnimator = null
                    end?.invoke()
                }
            }
        })
        animator.start()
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
        sizeAnimator?.cancel()
        sizeAnimator = null
        if (receiverRegistered) runCatching { unregisterReceiver(updates) }
        removeIslandView()
        removeControlCentreHandle()
        removeNotificationCentreHandle()
        removeGlobalStatusBar()
        super.onDestroy()
    }

    private fun createControlCentreHandle() {
        if (controlCentreHandle != null) return
        val swipeTriggerPx = dp(34).toFloat()
        var startY = 0f
        var triggered = false
        val handle = View(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            setOnTouchListener { _, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        startY = event.rawY
                        triggered = false
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (!triggered && (event.rawY - startY) >= swipeTriggerPx) {
                            triggered = true
                            runCatching {
                                val ccIntent = Intent(this@WippixIslandOverlayService, MainActivity::class.java).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                                    putExtra("open_control_centre", true)
                                }
                                startActivity(ccIntent)
                            }
                        }
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        triggered = false
                        true
                    }
                    else -> false
                }
            }
        }
        val handleParams = WindowManager.LayoutParams(
            dp(108),
            dp(28),
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = 0
            y = 0
            if (Build.VERSION.SDK_INT >= 28) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        runCatching {
            windowManager.addView(handle, handleParams)
            controlCentreHandle = handle
        }
    }

    private fun removeControlCentreHandle() {
        controlCentreHandle?.let { v -> runCatching { windowManager.removeView(v) } }
        controlCentreHandle = null
    }

    // Top-left edge pull-down in ANY app opens Wippix Lock Screen / Notification Centre!
    private fun createNotificationCentreHandle() {
        if (notificationCentreHandle != null) return
        val swipeTriggerPx = dp(34).toFloat()
        var startY = 0f
        var triggered = false
        val handle = View(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            setOnTouchListener { _, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        startY = event.rawY
                        triggered = false
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (!triggered && (event.rawY - startY) >= swipeTriggerPx) {
                            triggered = true
                            runCatching {
                                val ncIntent = Intent(this@WippixIslandOverlayService, MainActivity::class.java).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                                    putExtra("open_lock_screen", true)
                                }
                                startActivity(ncIntent)
                            }
                        }
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        triggered = false
                        true
                    }
                    else -> false
                }
            }
        }
        val handleParams = WindowManager.LayoutParams(
            dp(108),
            dp(28),
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = 0
            if (Build.VERSION.SDK_INT >= 28) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        runCatching {
            windowManager.addView(handle, handleParams)
            notificationCentreHandle = handle
        }
    }

    private fun removeNotificationCentreHandle() {
        notificationCentreHandle?.let { v -> runCatching { windowManager.removeView(v) } }
        notificationCentreHandle = null
    }

    private fun systemStatusBarHeightPx(): Int {
        val resId = resources.getIdentifier("status_bar_height", "dimen", "android")
        val h = if (resId > 0) resources.getDimensionPixelSize(resId) else dp(32)
        return h.coerceIn(dp(28), dp(46))
    }

    private fun syncGlobalStatusBarVisibility() {
        val bar = globalStatusBarView ?: return
        val isLandscape = resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        val shouldHide = launcherInForeground || isLandscape
        bar.visibility = if (shouldHide) View.GONE else View.VISIBLE
        if (!shouldHide) {
            updateGlobalStatusBar(-1, null)
        }
    }

    // Global iOS Status Bar Overlay (opaque over other apps so zero double-layer, auto-hidden on Wippix Home!)
    private fun createGlobalStatusBar() {
        if (globalStatusBarView != null) return
        val bar = GlobalIOSStatusBarView(this).apply {
            visibility = if (launcherInForeground) View.GONE else View.VISIBLE
        }
        val barParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            systemStatusBarHeightPx(),
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = 0
            y = 0
            if (Build.VERSION.SDK_INT >= 28) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        runCatching {
            windowManager.addView(bar, barParams)
            globalStatusBarView = bar
            updateGlobalStatusBar(-1, null)
        }
    }

    private fun updateGlobalStatusBar(batteryPctArg: Int, chargingArg: Boolean?) {
        val bar = globalStatusBarView ?: return
        val prefs = getSharedPreferences("wippix_settings", MODE_PRIVATE)
        val showPct = prefs.getBoolean("ios_show_battery_percentage", true)
        val timeStr = android.text.format.DateFormat.getTimeFormat(this).format(java.util.Date())
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
        val wifiOn = cm?.getNetworkCapabilities(cm.activeNetwork)
            ?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) == true
        val bm = getSystemService(Context.BATTERY_SERVICE) as? android.os.BatteryManager
        val pct = if (batteryPctArg in 0..100) batteryPctArg
            else bm?.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY)?.coerceIn(0, 100) ?: 80
        val charging = chargingArg ?: (bm?.isCharging == true)
        bar.updateState(timeStr, wifiOn, pct, charging, showPct)
    }

    private fun removeGlobalStatusBar() {
        globalStatusBarView?.let { v -> runCatching { windowManager.removeView(v) } }
        globalStatusBarView = null
    }

    private inner class GlobalIOSStatusBarView(context: Context) : View(context) {
        private var timeText = ""
        private var wifiConnected = false
        private var batteryPct = 80
        private var charging = false
        private var showPct = true

        private val timePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 13.5f * resources.displayMetrics.scaledDensity
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        }
        private val pctPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 9.2f * resources.displayMetrics.scaledDensity
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            textAlign = android.graphics.Paint.Align.CENTER
        }
        private val fillPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.FILL
        }
        private val strokePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.STROKE
            strokeCap = android.graphics.Paint.Cap.ROUND
        }
        private val rect = android.graphics.RectF()

        fun updateState(time: String, wifi: Boolean, pct: Int, isCharging: Boolean, showPercentage: Boolean) {
            timeText = time
            wifiConnected = wifi
            batteryPct = pct.coerceIn(0, 100)
            charging = isCharging
            showPct = showPercentage
            invalidate()
        }

        override fun onDraw(canvas: android.graphics.Canvas) {
            super.onDraw(canvas)
            // Solid black strip completely masks Android's system status bar so there is ZERO double-layering
            canvas.drawColor(Color.BLACK)

            val d = resources.displayMetrics.density
            val cy = height * 0.56f

            // Left: crisp iOS time
            val fm = timePaint.fontMetrics
            val textY = cy - (fm.ascent + fm.descent) / 2f
            canvas.drawText(timeText, 22f * d, textY, timePaint)

            // Right: iOS battery icon + optional 3-arc Wi-Fi + 4-bar cellular signal
            val rightPad = 18f * d
            val nubW = 1.6f * d
            val nubGap = 1.2f * d
            val bodyW = (if (showPct) 25f else 23f) * d
            val bodyH = 12.2f * d
            val batLeft = width - rightPad - nubW - nubGap - bodyW
            val batTop = cy - bodyH / 2f
            val cornerR = 3.5f * d

            // Translucent capsule base
            fillPaint.color = Color.argb(82, 255, 255, 255)
            rect.set(batLeft, batTop, batLeft + bodyW, batTop + bodyH)
            canvas.drawRoundRect(rect, cornerR, cornerR, fillPaint)

            // Proportional fill inside the battery capsule (green charging, red <=20%, white normal)
            val level = batteryPct / 100f
            val fillColor = when {
                charging -> Color.rgb(52, 199, 89)
                batteryPct <= 20 -> Color.rgb(255, 59, 48)
                else -> Color.WHITE
            }
            val pad = if (showPct) 0f else 1.8f * d
            val innerMaxW = (bodyW - pad * 2f).coerceAtLeast(1f)
            val fillW = (innerMaxW * level).coerceAtLeast(2.5f * d)
            fillPaint.color = fillColor
            rect.set(batLeft + pad, batTop + pad, batLeft + pad + fillW, batTop + bodyH - pad)
            canvas.drawRoundRect(rect, if (showPct) cornerR else 1.8f * d, if (showPct) cornerR else 1.8f * d, fillPaint)

            // Crisp battery outline
            val strokeW = 1.05f * d
            strokePaint.color = Color.argb(128, 255, 255, 255)
            strokePaint.strokeWidth = strokeW
            rect.set(batLeft + strokeW / 2f, batTop + strokeW / 2f, batLeft + bodyW - strokeW / 2f, batTop + bodyH - strokeW / 2f)
            canvas.drawRoundRect(rect, cornerR, cornerR, strokePaint)

            // Right battery terminal nub
            fillPaint.color = if (charging && batteryPct >= 98) Color.rgb(52, 199, 89) else Color.argb(145, 255, 255, 255)
            rect.set(batLeft + bodyW + nubGap, batTop + bodyH * 0.30f, batLeft + bodyW + nubGap + nubW, batTop + bodyH * 0.70f)
            canvas.drawRoundRect(rect, 1f * d, 1f * d, fillPaint)

            // Optional crisp percentage centered inside battery capsule
            if (showPct) {
                pctPaint.color = if (!charging && batteryPct > 55) Color.rgb(16, 18, 22) else Color.WHITE
                val pfm = pctPaint.fontMetrics
                val py = cy - (pfm.ascent + pfm.descent) / 2f
                canvas.drawText("$batteryPct", batLeft + bodyW / 2f, py, pctPaint)
            }

            var cursorX = batLeft - 6.5f * d

            // Crisp 3-arc Wi-Fi vector icon (auto-hides completely when Wi-Fi is OFF)
            if (wifiConnected) {
                val wifiW = 13.5f * d
                val wifiCx = cursorX - wifiW / 2f
                val dotY = cy + 3.6f * d
                fillPaint.color = Color.WHITE
                canvas.drawCircle(wifiCx, dotY, 1.35f * d, fillPaint)
                strokePaint.color = Color.WHITE
                strokePaint.strokeWidth = 1.45f * d
                val r1 = 4.2f * d
                rect.set(wifiCx - r1, dotY - r1, wifiCx + r1, dotY + r1)
                canvas.drawArc(rect, -135f, 90f, false, strokePaint)
                val r2 = 7.4f * d
                rect.set(wifiCx - r2, dotY - r2, wifiCx + r2, dotY + r2)
                canvas.drawArc(rect, -135f, 90f, false, strokePaint)
                cursorX -= (wifiW + 6f * d)
            }

            // Crisp 4-bar cellular signal
            val sigW = 15f * d
            val sigH = 10.5f * d
            val sigLeft = cursorX - sigW
            val sigBottom = cy + sigH / 2f
            val barGap = 1.5f * d
            val barW = (sigW - barGap * 3f) / 4f
            fillPaint.color = Color.WHITE
            for (i in 0..3) {
                val bh = sigH * (0.36f + 0.64f * (i + 1) / 4f)
                val bx = sigLeft + i * (barW + barGap)
                rect.set(bx, sigBottom - bh, bx + barW, sigBottom)
                canvas.drawRoundRect(rect, barW / 2f, barW / 2f, fillPaint)
            }
        }
    }

    private fun removeIslandView() {
        collapseRunnable?.let(handler::removeCallbacks)
        collapseRunnable = null
        sizeAnimator?.cancel()
        sizeAnimator = null
        island?.let { view -> runCatching { windowManager.removeView(view) } }
        island = null
        params = null
        expanded = false
    }

    companion object {
        const val ACTION_SETTINGS_UPDATED = "com.wippix.launcher.ISLAND_SETTINGS_UPDATED"
        const val ACTION_LOCK_SCREEN = "com.wippix.launcher.GLOBAL_LOCK_SCREEN"
        const val ACTION_LAUNCHER_FOREGROUND = "com.wippix.launcher.LAUNCHER_FOREGROUND"
        const val ACTION_LAUNCHER_BACKGROUND = "com.wippix.launcher.LAUNCHER_BACKGROUND"
        const val PRESET_IPHONE_18_PRO = "iphone_18_pro"
        const val PRESET_IPHONE_CLASSIC = "iphone_classic"
        const val PRESET_IPHONE_13_NOTCH = "iphone_13_notch"
        // Default: sleek iPhone 18 Pro Dynamic Island dimensions
        private const val MODE_IDLE = 0
        private const val MODE_COMPACT_LIVE = 1
        private const val MODE_COMPACT_ALERT = 2
        private const val MODE_EXPANDED = 3
        private const val IDLE_WIDTH = 96
        private const val IDLE_HEIGHT = 30
        private const val COMPACT_ALERT_WIDTH = 224
        private const val COMPACT_ALERT_HEIGHT = 46
        private const val EXPANDED_WIDTH = 304
        private const val EXPANDED_HEIGHT = 78
        private const val MUSIC_PEEK_MS = 2600L
        private const val COMPACT_ALERT_MS = 2800L
    }
}
