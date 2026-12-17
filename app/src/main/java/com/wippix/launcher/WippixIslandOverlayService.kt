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
    private var receiverRegistered = false
    private var expanded = false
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
    private var activityKind = "notification"
    private var activityProgress = 0
    private var activityProgressMax = 0
    private var activityIndeterminate = false
    private var activityHasProgress = false
    private var mediaControls: LinearLayout? = null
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
            if (intent?.action == Intent.ACTION_USER_PRESENT) {
                val lockOnUnlock = getSharedPreferences("wippix_settings", MODE_PRIVATE)
                    .getBoolean("lock_screen_on_unlock", true)
                if (lockOnUnlock) {
                    runCatching {
                        val lockIntent = Intent(this@WippixIslandOverlayService, MainActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            putExtra("open_lock_screen", true)
                        }
                        startActivity(lockIntent)
                    }
                }
                return
            }
            if (intent?.action == Intent.ACTION_POWER_CONNECTED) {
                val bm = getSystemService(Context.BATTERY_SERVICE) as? android.os.BatteryManager
                val pct = bm?.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY)?.coerceIn(0, 100) ?: -1
                chargingText = if (pct >= 0) "⚡ Charging · $pct%" else "⚡ Charging"
                refreshIsland(true)
                return
            }
            if (intent?.action == Intent.ACTION_POWER_DISCONNECTED) {
                chargingText = ""
                refreshIsland(false)
                return
            }
            if (intent?.action == Intent.ACTION_BATTERY_CHANGED) {
                val level = intent.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1)
                val scale = intent.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                val status = intent.getIntExtra(android.os.BatteryManager.EXTRA_STATUS, -1)
                val charging = status == android.os.BatteryManager.BATTERY_STATUS_CHARGING ||
                    status == android.os.BatteryManager.BATTERY_STATUS_FULL
                chargingText = if (charging && level >= 0) "⚡ Charging · ${(level * 100) / scale}%" else ""
            }
            if (intent?.action == ACTION_SETTINGS_UPDATED) {
                val prefs = getSharedPreferences("wippix_settings", MODE_PRIVATE)
                val enabled = prefs.getBoolean("dynamic_island_enabled", true)
                val ccAnywhere = prefs.getBoolean("control_centre_enabled", true) &&
                    prefs.getBoolean("control_centre_anywhere", true)
                if (ccAnywhere && controlCentreHandle == null) createControlCentreHandle()
                else if (!ccAnywhere) removeControlCentreHandle()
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
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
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
        if (prefs.getBoolean("dynamic_island_enabled", true)) {
            createIsland()
            refreshIsland(false)
        }
        if (prefs.getBoolean("control_centre_enabled", true) && prefs.getBoolean("control_centre_anywhere", true)) {
            createControlCentreHandle()
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        val prefs = getSharedPreferences("wippix_settings", MODE_PRIVATE)
        if (prefs.getBoolean("dynamic_island_enabled", true) && island == null) {
            createIsland()
            refreshIsland(false)
        }
        if (prefs.getBoolean("control_centre_enabled", true) && prefs.getBoolean("control_centre_anywhere", true) && controlCentreHandle == null) {
            createControlCentreHandle()
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) { }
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
        root.addView(expandedRow, FrameLayout.LayoutParams(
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
            cornerRadius = dp(if (isExpanded) 32 else 40).toFloat()
            orientation = GradientDrawable.Orientation.TOP_BOTTOM
            setColors(intArrayOf(Color.rgb(4, 5, 7), Color.BLACK, Color.rgb(7, 8, 11)))
            setStroke(dp(1), Color.argb(120, 56, 60, 70))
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
        mediaPackage = prefs.getString("island_media_package", "").orEmpty()
        mediaTitle = prefs.getString("island_media_title", "").orEmpty()
        mediaArtist = prefs.getString("island_media_artist", "").orEmpty()
        mediaPlaying = prefs.getBoolean("island_media_playing", false)
        activityKind = prefs.getString("island_activity_kind", "notification").orEmpty()
        activityProgress = prefs.getInt("island_activity_progress", 0)
        activityProgressMax = prefs.getInt("island_activity_progress_max", 0)
        activityIndeterminate = prefs.getBoolean("island_activity_indeterminate", false)
        activityHasProgress = prefs.getBoolean("island_activity_has_progress", false)
        val hasNotification = currentTitle.isNotBlank() && currentPackage.isNotBlank()
        val hasMedia = mediaTitle.isNotBlank() && mediaPackage.isNotBlank()
        val showMediaFirst = hasMedia && activityKind == "notification"
        val shouldExpand = hasNotification || hasMedia || chargingText.isNotBlank()

        if (hasNotification && !showMediaFirst) {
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
        } else if (hasMedia) {
            activityProgressBar.visibility = View.GONE
            activityChronometer.stop()
            activityChronometer.visibility = View.GONE
            currentPackage = mediaPackage
            appName.text = if (mediaArtist.isBlank()) "NOW PLAYING" else mediaArtist
            appName.visibility = View.VISIBLE
            titleText.text = mediaTitle
            messageText.text = if (mediaPlaying) "Now playing" else "Paused"
            messageText.visibility = View.VISIBLE
            appIcon.setImageDrawable(runCatching { packageManager.getApplicationIcon(mediaPackage) }.getOrNull())
        } else if (chargingText.isNotBlank()) {
            activityProgressBar.visibility = View.GONE
            activityChronometer.stop()
            activityChronometer.visibility = View.GONE
            appName.text = "BATTERY"
            appName.visibility = View.VISIBLE
            titleText.text = chargingText
            messageText.text = ""
            messageText.visibility = View.GONE
            appIcon.setImageResource(android.R.drawable.ic_lock_idle_charging)
        }
        mediaControls?.visibility = if (hasMedia) View.VISIBLE else View.GONE
        playPauseButton.text = if (mediaPlaying) "Ⅱ" else "▶"
        playPauseButton.contentDescription = if (mediaPlaying) "Pause playback" else "Resume playback"

        if (fromNotification && hasNotification) {
            expandIsland()
        } else if (shouldExpand && !expanded) {
            expandIsland()
        } else if (!shouldExpand && expanded) {
            collapseIsland()
        }
    }

    private fun expandIsland() {
        val root = island ?: return
        val target = params ?: return
        collapseRunnable?.let(handler::removeCallbacks)
        expanded = true
        root.background = capsuleBackground(isExpanded = true)
        cameraLensView?.visibility = View.GONE
        val row = root.getChildAt(0)
        row.animate().cancel()
        row.visibility = View.VISIBLE
        row.alpha = 0f
        row.translationY = dp(5).toFloat()
        val startWidth = target.width
        val startHeight = target.height
        mediaControls?.visibility = if (mediaTitle.isNotBlank()) View.VISIBLE else View.GONE
        animateSize(startWidth, dp(expandedWidthDp), startHeight, dp(expandedHeightDp), 430L) {
            row.animate().alpha(1f).translationY(0f)
                .setDuration(230L)
                .setInterpolator(PathInterpolator(0.2f, 0.8f, 0.2f, 1f))
                .start()
        }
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
        root.background = capsuleBackground(isExpanded = false)
        cameraLensView?.visibility = if (preset == PRESET_IPHONE_13_NOTCH) View.GONE else View.VISIBLE
        val row = root.getChildAt(0)
        row.animate().alpha(0f).translationY(-dp(3).toFloat())
            .setDuration(165L)
            .setInterpolator(PathInterpolator(0.16f, 1f, 0.3f, 1f))
            .withEndAction {
                row.visibility = View.GONE
                row.translationY = 0f
            }.start()
        animateSize(target.width, dp(idleWidthDp), target.height, dp(idleHeightDp), 360L)
    }

    private fun animateSize(fromW: Int, toW: Int, fromH: Int, toH: Int, duration: Long, end: (() -> Unit)? = null) {
        val target = params ?: return
        sizeAnimator?.cancel()
        val animator = ValueAnimator.ofFloat(0f, 1f).apply {
            this.duration = duration
            interpolator = PathInterpolator(0.16f, 1f, 0.3f, 1f)
            addUpdateListener { frame ->
                val progress = frame.animatedValue as Float
                target.width = (fromW + (toW - fromW) * progress).toInt()
                target.height = (fromH + (toH - fromH) * progress).toInt()
                runCatching { windowManager.updateViewLayout(island, target) }
            }
        }
        sizeAnimator = animator
        animator.addListener(object : AnimatorListenerAdapter() {
            private var cancelled = false
            override fun onAnimationCancel(animation: Animator) { cancelled = true }
            override fun onAnimationEnd(animation: Animator) {
                if (!cancelled && sizeAnimator === animator) {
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
            dp(26),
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
        const val PRESET_IPHONE_18_PRO = "iphone_18_pro"
        const val PRESET_IPHONE_CLASSIC = "iphone_classic"
        const val PRESET_IPHONE_13_NOTCH = "iphone_13_notch"
        // Default: sleek iPhone 18 Pro Dynamic Island dimensions
        private const val IDLE_WIDTH = 96
        private const val IDLE_HEIGHT = 30
        private const val EXPANDED_WIDTH = 332
        private const val EXPANDED_HEIGHT = 88
        private const val NOTIFICATION_DISPLAY_MS = 5200L
    }
}
