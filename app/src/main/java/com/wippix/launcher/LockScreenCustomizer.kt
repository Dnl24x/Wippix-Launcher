package com.wippix.launcher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.widget.Toast
import org.json.JSONArray
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class LockNotificationItem(val app: String, val title: String, val text: String, val packageName: String)

@Composable
internal fun LockScreenCustomizer(
    wallpaper: ImageBitmap?,
    onPickWallpaper: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("wippix_settings", Context.MODE_PRIVATE) }
    var clockStyle by remember { mutableStateOf(prefs.getString("lock_clock_style", "Classic") ?: "Classic") }
    var clockHeight by remember { mutableFloatStateOf(prefs.getFloat("lock_clock_height", 1f).coerceIn(0.75f, 1.35f)) }
    var clockSize by remember { mutableFloatStateOf(prefs.getFloat("lock_clock_size", 1f).coerceIn(0.8f, 1.3f)) }
    var clockColorName by remember { mutableStateOf(prefs.getString("lock_clock_color", "White") ?: "White") }
    var glassClock by remember { mutableStateOf(prefs.getBoolean("lock_clock_glass", true)) }
    var showWidgets by remember { mutableStateOf(prefs.getBoolean("lock_widgets_enabled", false)) }
    var selectedWidgets by remember {
        mutableStateOf(prefs.getStringSet("lock_widgets_selected", setOf("Weather", "Calendar"))?.toSet()
            ?: setOf("Weather", "Calendar"))
    }
    var showShortcuts by remember { mutableStateOf(prefs.getBoolean("lock_shortcuts_enabled", true)) }
    var showNotifications by remember { mutableStateOf(prefs.getBoolean("lock_notifications_enabled", true)) }
    var notificationStyle by remember { mutableStateOf(prefs.getString("lock_notification_style", "Stack") ?: "Stack") }
    var leftShortcut by remember { mutableStateOf(prefs.getString("lock_left_shortcut", "Flashlight") ?: "Flashlight") }
    var rightShortcut by remember { mutableStateOf(prefs.getString("lock_right_shortcut", "Camera") ?: "Camera") }
    var showFullPreview by remember { mutableStateOf(false) }
    var currentTime by remember { mutableStateOf(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())) }
    var currentDate by remember { mutableStateOf(SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date())) }
    var batteryPercent by remember { mutableStateOf(0) }
    var realNotifications by remember { mutableStateOf(emptyList<LockNotificationItem>()) }
    var notificationAccessEnabled by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            val now = Date()
            currentTime = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)
            currentDate = SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(now)
            val battery = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            batteryPercent = battery?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.coerceIn(0, 100) ?: 0
            val enabledListeners = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty()
            notificationAccessEnabled = enabledListeners.contains(
                ComponentName(context, WippixNotificationListenerService::class.java).flattenToString()
            )
            val history = runCatching { JSONArray(prefs.getString("notification_history", "[]")) }.getOrDefault(JSONArray())
            realNotifications = (0 until history.length()).mapNotNull { index ->
                val item = history.optJSONObject(index) ?: return@mapNotNull null
                val title = item.optString("title").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                LockNotificationItem(
                    app = item.optString("app", "Notification"),
                    title = title,
                    text = item.optString("text"),
                    packageName = item.optString("package")
                )
            }.takeLast(30).reversed()
            delay(1500)
        }
    }

    val date = currentDate
    val clockColor = when (clockColorName) {
        "Ice" -> Color(0xFFD7EEFF)
        "Violet" -> Color(0xFFE3D8FF)
        "Mint" -> Color(0xFFD2F8E8)
        "Amber" -> Color(0xFFFFE8C2)
        else -> Color.White
    }

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(13.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LiquidGlassPanel(
                    Modifier.size(38.dp).clickable(onClick = onBack),
                    CircleShape, dockStyle = true
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("‹", color = Color.White, fontSize = 27.sp)
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("WIPPIX", color = Color(0xDDEEF2F8), fontSize = 9.sp,
                        fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                    Text("Lock Screen", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                }
            }

            LockScreenFace(
                wallpaper = wallpaper, time = currentTime, date = date, clockStyle = clockStyle,
                clockSize = clockSize, clockHeight = clockHeight, clockColor = clockColor,
                glassClock = glassClock, showWidgets = showWidgets, selectedWidgets = selectedWidgets,
                batteryPercent = batteryPercent, notifications = realNotifications,
                showShortcuts = showShortcuts, showNotifications = showNotifications,
                notificationStyle = notificationStyle, leftShortcut = leftShortcut,
                rightShortcut = rightShortcut, modifier = Modifier.fillMaxWidth().height(430.dp)
                    .clip(RoundedCornerShape(28.dp))
            )

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LockActionButton("Preview Lock Screen", Modifier.weight(1f)) { showFullPreview = true }
                LockActionButton("Choose Photo", Modifier.weight(1f), onClick = onPickWallpaper)
            }

            LockSectionTitle("CLOCK")
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                listOf("Classic", "Rounded", "Serif", "Thin", "Bold").forEach { style ->
                    LockChoice(style, clockStyle == style, Modifier.weight(1f)) {
                        clockStyle = style
                        prefs.edit().putString("lock_clock_style", style).apply()
                    }
                }
            }
            LockSlider("Clock size", clockSize, 0.8f..1.3f) {
                clockSize = it
                prefs.edit().putFloat("lock_clock_size", it).apply()
            }
            LockSlider("Clock height", clockHeight, 0.75f..1.35f) {
                clockHeight = it
                prefs.edit().putFloat("lock_clock_height", it).apply()
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text("Colour", color = Color.White, fontSize = 13.sp)
                listOf("White", "Ice", "Violet", "Mint", "Amber").forEach { name ->
                    val color = when (name) {
                        "Ice" -> Color(0xFFD7EEFF)
                        "Violet" -> Color(0xFFE3D8FF)
                        "Mint" -> Color(0xFFD2F8E8)
                        "Amber" -> Color(0xFFFFE8C2)
                        else -> Color.White
                    }
                    Box(Modifier.size(27.dp).clip(CircleShape).background(color)
                        .then(if (clockColorName == name) Modifier.border(2.dp, Color(0xFF4C9CFF), CircleShape) else Modifier)
                        .clickable {
                            clockColorName = name
                            prefs.edit().putString("lock_clock_color", name).apply()
                        })
                }
            }
            LockToggle("Liquid Glass clock", "Subtle translucent glass behind the time", glassClock) {
                glassClock = it
                prefs.edit().putBoolean("lock_clock_glass", it).apply()
            }

            LockSectionTitle("WIDGETS")
            LockToggle("Show widgets", "Display compact information beneath the clock", showWidgets) {
                showWidgets = it
                prefs.edit().putBoolean("lock_widgets_enabled", it).apply()
            }
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                listOf("Weather", "Calendar", "Battery", "Activity").forEach { widget ->
                    LockChoice(widget, widget in selectedWidgets, Modifier.weight(1f)) {
                        selectedWidgets = if (widget in selectedWidgets) selectedWidgets - widget else selectedWidgets + widget
                        prefs.edit().putStringSet("lock_widgets_selected", selectedWidgets).apply()
                    }
                }
            }

            LockSectionTitle("NOTIFICATIONS")
            if (!notificationAccessEnabled) {
                LockActionButton("Enable Notification Access", Modifier.fillMaxWidth()) {
                    runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                }
            }
            LockToggle("Show notification preview", "Display real notifications when Wippix notification access is enabled", showNotifications) {
                showNotifications = it
                prefs.edit().putBoolean("lock_notifications_enabled", it).apply()
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Stack", "List", "Count").forEach { style ->
                    LockChoice(style, notificationStyle == style, Modifier.weight(1f)) {
                        notificationStyle = style
                        prefs.edit().putString("lock_notification_style", style).apply()
                    }
                }
            }

            LockSectionTitle("BOTTOM CONTROLS")
            LockToggle("Show quick controls", "Choose which controls appear in the bottom corners", showShortcuts) {
                showShortcuts = it
                prefs.edit().putBoolean("lock_shortcuts_enabled", it).apply()
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LockCycleChoice("Left", leftShortcut, Modifier.weight(1f)) {
                    leftShortcut = nextShortcut(leftShortcut)
                    prefs.edit().putString("lock_left_shortcut", leftShortcut).apply()
                }
                LockCycleChoice("Right", rightShortcut, Modifier.weight(1f)) {
                    rightShortcut = nextShortcut(rightShortcut)
                    prefs.edit().putString("lock_right_shortcut", rightShortcut).apply()
                }
            }

            Text("Wippix lock-screen preview and customization. Android still controls the secure device lock screen; this screen does not replace your PIN or fingerprint lock.",
                color = Color(0xDDEEF2F8), fontSize = 10.sp, lineHeight = 15.sp)
        }

        if (showFullPreview) {
            Box(
                Modifier.fillMaxSize().background(Color.Black)
                    .pointerInput(Unit) {
                        var dragDistance = 0f
                        detectVerticalDragGestures(
                            onVerticalDrag = { _, amount -> dragDistance += amount },
                            onDragEnd = {
                                if (dragDistance < -85f) showFullPreview = false
                                dragDistance = 0f
                            },
                            onDragCancel = { dragDistance = 0f }
                        )
                    }
            ) {
                LockScreenFace(
                    wallpaper = wallpaper, time = currentTime, date = date, clockStyle = clockStyle,
                    clockSize = clockSize, clockHeight = clockHeight, clockColor = clockColor,
                    glassClock = glassClock, showWidgets = showWidgets, selectedWidgets = selectedWidgets,
                    batteryPercent = batteryPercent, notifications = realNotifications,
                    showShortcuts = showShortcuts, showNotifications = showNotifications,
                    notificationStyle = notificationStyle, leftShortcut = leftShortcut,
                    rightShortcut = rightShortcut, modifier = Modifier.fillMaxSize(), fullScreen = true
                )
                Text("Swipe up to return", modifier = Modifier.align(Alignment.BottomCenter)
                    .padding(bottom = 25.dp).clip(RoundedCornerShape(30.dp))
                    .background(Color(0x33202020)).padding(horizontal = 18.dp, vertical = 9.dp)
                    .clickable { showFullPreview = false },
                    color = Color.White, fontSize = 12.sp)
                Text("×", modifier = Modifier.align(Alignment.TopEnd).padding(20.dp)
                    .size(36.dp).clip(CircleShape).background(Color(0x33000000))
                    .clickable { showFullPreview = false }, color = Color.White,
                    fontSize = 25.sp, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun LockScreenFace(
    wallpaper: ImageBitmap?,
    time: String,
    date: String,
    clockStyle: String,
    clockSize: Float,
    clockHeight: Float,
    clockColor: Color,
    glassClock: Boolean,
    showWidgets: Boolean,
    selectedWidgets: Set<String>,
    batteryPercent: Int,
    notifications: List<LockNotificationItem>,
    showShortcuts: Boolean,
    showNotifications: Boolean,
    notificationStyle: String,
    leftShortcut: String,
    rightShortcut: String,
    modifier: Modifier,
    fullScreen: Boolean = false
) {
    Box(modifier.border(1.dp, Color(0x66FFFFFF), RoundedCornerShape(if (fullScreen) 0.dp else 28.dp))) {
        if (wallpaper != null) {
            Image(wallpaper, contentDescription = null, modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop)
        } else {
            Box(Modifier.fillMaxSize().background(Brush.linearGradient(
                listOf(Color(0xFF426B99), Color(0xFF101B2C), Color(0xFF293F5D))
            )))
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            listOf(Color(0x22000000), Color(0x08000000), Color(0x66000000))
        )))
        Column(
            Modifier.align(Alignment.TopCenter).fillMaxWidth()
                .padding(horizontal = 22.dp).padding(top = if (fullScreen) 86.dp else 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (fullScreen) 8.dp else 4.dp)
        ) {
            Text("◈", color = Color(0xDDEEF2F8), fontSize = if (fullScreen) 19.sp else 13.sp)
            Text(date, color = clockColor.copy(alpha = 0.94f),
                fontSize = if (fullScreen) 17.sp else 12.sp, fontWeight = FontWeight.Medium)
            if (glassClock) {
                LiquidGlassPanel(
                    Modifier.width(if (fullScreen) 300.dp else 260.dp)
                        .height((if (fullScreen) 132 else 90).dp * clockHeight),
                    RoundedCornerShape(26.dp), dockStyle = true
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(time, color = clockColor,
                            fontSize = ((if (fullScreen) 100f else 67f) * clockSize).sp,
                            fontWeight = when (clockStyle) {
                                "Thin" -> FontWeight.Light
                                "Bold" -> FontWeight.Bold
                                else -> FontWeight.Normal
                            },
                            fontFamily = when (clockStyle) {
                                "Serif" -> FontFamily.Serif
                                "Rounded" -> FontFamily.SansSerif
                                else -> FontFamily.Default
                            },
                            letterSpacing = (-3).sp, maxLines = 1)
                    }
                }
            } else {
                Box(Modifier.width(if (fullScreen) 300.dp else 260.dp)
                    .height((if (fullScreen) 132 else 90).dp * clockHeight),
                    contentAlignment = Alignment.Center) {
                    Text(time, color = clockColor,
                        fontSize = ((if (fullScreen) 100f else 67f) * clockSize).sp,
                        fontWeight = when (clockStyle) {
                            "Thin" -> FontWeight.Light
                            "Bold" -> FontWeight.Bold
                            else -> FontWeight.Normal
                        },
                        fontFamily = when (clockStyle) {
                            "Serif" -> FontFamily.Serif
                            "Rounded" -> FontFamily.SansSerif
                            else -> FontFamily.Default
                        },
                        letterSpacing = (-3).sp, maxLines = 1)
                }
            }
            if (showWidgets && selectedWidgets.isNotEmpty()) {
                val orderedWidgets = listOf("Weather", "Calendar", "Battery", "Activity")
                    .filter { it in selectedWidgets }
                val visibleWidgets = orderedWidgets.take(if (fullScreen) 3 else 2)
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    visibleWidgets.forEach { widget ->
                        LockWidgetChip(if (widget == "Battery") "Battery $batteryPercent%" else widget, fullScreen)
                    }
                    val hiddenWidgetCount = orderedWidgets.size - visibleWidgets.size
                    if (hiddenWidgetCount > 0) {
                        Text("+$hiddenWidgetCount", color = Color.White,
                            fontSize = if (fullScreen) 12.sp else 9.sp)
                    }
                }
            }
            if (showNotifications) {
                val notificationGroups = notifications.groupBy { item ->
                    item.packageName.ifBlank { item.app }
                }.values.toList()
                var expandedGroups by remember { mutableStateOf(emptySet<String>()) }
                Column(
                    Modifier.fillMaxWidth().padding(top = if (fullScreen) 18.dp else 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (notifications.isEmpty()) {
                        LockNotificationCard("No notifications", "New notifications will appear here", fullScreen)
                    } else if (notificationStyle == "Count") {
                        LockNotificationCard(
                            "${notifications.size} notifications",
                            "From ${notificationGroups.size} apps",
                            fullScreen
                        )
                    } else {
                        val visibleGroupLimit = if (fullScreen) 5 else 2
                        val visibleGroups = notificationGroups.take(visibleGroupLimit)
                        visibleGroups.forEach { group ->
                            val appName = group.first().app
                            val groupKey = group.first().packageName.ifBlank { appName }
                            LockNotificationGroupCard(
                                appName = appName,
                                notifications = group,
                                expanded = groupKey in expandedGroups,
                                stacked = notificationStyle == "Stack",
                                maxExpandedItems = if (fullScreen) 6 else 2,
                                fullScreen = fullScreen,
                                onToggle = {
                                    expandedGroups = if (groupKey in expandedGroups) {
                                        expandedGroups - groupKey
                                    } else {
                                        expandedGroups + groupKey
                                    }
                                }
                            )
                        }
                        val hiddenNotificationCount = notifications.size - visibleGroups.sumOf { it.size }
                        if (hiddenNotificationCount > 0) {
                            Text("$hiddenNotificationCount more notifications in Notification Centre",
                                color = Color(0xDDEEF2F8), fontSize = if (fullScreen) 11.sp else 9.sp,
                                modifier = Modifier.padding(start = 4.dp))
                        }
                    }
                }
            }
        }
        if (showShortcuts) {
            Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .padding(horizontal = 25.dp, vertical = if (fullScreen) 48.dp else 15.dp),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                LockShortcut(leftShortcut, fullScreen)
                LockShortcut(rightShortcut, fullScreen)
            }
        }
        if (fullScreen) {
            Text("Swipe up to unlock", modifier = Modifier.align(Alignment.BottomCenter)
                .padding(bottom = 14.dp), color = Color(0xDDEEF2F8), fontSize = 11.sp)
        }
    }
}

private fun nextShortcut(current: String): String {
    val options = listOf("Flashlight", "Camera", "Timer", "Voice Memos")
    return options[(options.indexOf(current).coerceAtLeast(0) + 1) % options.size]
}

@Composable
private fun LockSectionTitle(label: String) {
    Text(label, color = Color(0xDDEEF2F8), fontSize = 10.sp,
        fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
}

@Composable
private fun LockWidgetChip(label: String, fullScreen: Boolean = false) {
    LiquidGlassPanel(
        Modifier.widthIn(min = 62.dp, max = 96.dp).height(if (fullScreen) 38.dp else 30.dp),
        RoundedCornerShape(14.dp), dockStyle = true
    ) {
        Box(Modifier.padding(horizontal = if (fullScreen) 14.dp else 10.dp,
            vertical = if (fullScreen) 10.dp else 7.dp)) {
            Text(label, color = Color.White, fontSize = if (fullScreen) 12.sp else 9.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun LockNotificationCard(title: String, message: String, fullScreen: Boolean) {
    LiquidGlassPanel(
        Modifier.fillMaxWidth().height(if (fullScreen) 76.dp else 62.dp),
        RoundedCornerShape(18.dp), dockStyle = true
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = if (fullScreen) 13.dp else 9.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, color = Color.White, fontSize = if (fullScreen) 12.sp else 10.sp,
                fontWeight = FontWeight.SemiBold)
            Text(message, color = Color(0xE6FFFFFF), fontSize = if (fullScreen) 11.sp else 9.sp)
        }
    }
}

@Composable
private fun LockNotificationGroupCard(
    appName: String,
    notifications: List<LockNotificationItem>,
    expanded: Boolean,
    stacked: Boolean,
    maxExpandedItems: Int,
    fullScreen: Boolean,
    onToggle: () -> Unit
) {
    val shape = RoundedCornerShape(if (fullScreen) 21.dp else 17.dp)
    Box(Modifier.fillMaxWidth().padding(bottom = if (stacked && notifications.size > 1) 4.dp else 0.dp)) {
        if (stacked && notifications.size > 1) {
            LiquidGlassPanel(
                Modifier.fillMaxWidth().padding(horizontal = 5.dp).offset(y = 5.dp)
                    .height(if (fullScreen) 66.dp else 54.dp),
                RoundedCornerShape(if (fullScreen) 19.dp else 15.dp),
                dockStyle = true
            ) { }
            LiquidGlassPanel(
                Modifier.fillMaxWidth().padding(horizontal = 2.dp).offset(y = 2.dp)
                    .height(if (fullScreen) 66.dp else 54.dp),
                RoundedCornerShape(if (fullScreen) 20.dp else 16.dp),
                dockStyle = true
            ) { }
        }
        LiquidGlassPanel(
            Modifier.fillMaxWidth().animateContentSize(animationSpec = tween(260)),
            shape,
            dockStyle = true
        ) {
            Column(Modifier.fillMaxWidth().padding(
                horizontal = if (fullScreen) 16.dp else 13.dp,
                vertical = if (fullScreen) 12.dp else 9.dp
            )) {
                Row(
                    Modifier.fillMaxWidth().clickable(onClick = onToggle),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        Modifier.size(if (fullScreen) 27.dp else 23.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0x33FFFFFF)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(appName.take(1).uppercase(), color = Color.White,
                            fontSize = if (fullScreen) 13.sp else 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(appName, color = Color.White, fontSize = if (fullScreen) 12.sp else 10.sp,
                        fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f),
                        maxLines = 1)
                    if (notifications.size > 1) {
                        Text(notifications.size.toString(), color = Color(0xDFFFFFFF),
                            fontSize = if (fullScreen) 11.sp else 9.sp)
                    }
                    Text(if (expanded) "⌃" else "⌄", color = Color(0xEFFFFFFF),
                        fontSize = if (fullScreen) 17.sp else 15.sp)
                }
                val latest = notifications.first()
                Column(Modifier.padding(top = 5.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(latest.title, color = Color.White,
                        fontSize = if (fullScreen) 12.sp else 10.sp,
                        fontWeight = FontWeight.Medium, maxLines = if (expanded) 2 else 1)
                    if (latest.text.isNotBlank()) {
                        Text(latest.text, color = Color(0xE6FFFFFF),
                            fontSize = if (fullScreen) 11.sp else 9.sp,
                            maxLines = if (expanded) 3 else 2)
                    }
                }
                AnimatedVisibility(
                    visible = expanded,
                    enter = fadeIn(tween(180)) + expandVertically(tween(240)),
                    exit = shrinkVertically(tween(180)) + fadeOut(tween(130))
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(top = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val olderNotifications = notifications.drop(1)
                        olderNotifications.take(maxExpandedItems).forEach { item ->
                            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x33FFFFFF)))
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(item.title, color = Color.White,
                                    fontSize = if (fullScreen) 11.sp else 9.sp,
                                    fontWeight = FontWeight.Medium, maxLines = 2)
                                if (item.text.isNotBlank()) {
                                    Text(item.text, color = Color(0xDFFFFFFF),
                                        fontSize = if (fullScreen) 10.sp else 8.sp, maxLines = 3)
                                }
                            }
                        }
                        if (olderNotifications.size > maxExpandedItems) {
                            Text("${olderNotifications.size - maxExpandedItems} older notifications hidden",
                                color = Color(0xBBDDEEFF), fontSize = if (fullScreen) 10.sp else 8.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LockShortcut(label: String, fullScreen: Boolean = false) {
    val context = LocalContext.current
    LiquidGlassPanel(
        Modifier.size(if (fullScreen) 54.dp else 42.dp).clickable {
            val intent = when (label) {
                "Camera" -> Intent(MediaStore.ACTION_IMAGE_CAPTURE)
                "Timer" -> Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, 60)
                    .putExtra(AlarmClock.EXTRA_MESSAGE, "Wippix timer").putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                "Voice Memos" -> Intent(MediaStore.Audio.Media.RECORD_SOUND_ACTION)
                else -> null
            }
            if (intent != null) runCatching { context.startActivity(intent) }
            else Toast.makeText(context, "Use Android Quick Settings for the flashlight", Toast.LENGTH_SHORT).show()
        }, CircleShape, dockStyle = true
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(when (label) {
                "Flashlight" -> "◉"
                "Camera" -> "⌁"
                "Timer" -> "◷"
                else -> "◌"
            }, color = Color.White, fontSize = if (fullScreen) 22.sp else 18.sp)
        }
    }
}

@Composable
private fun LockActionButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    LiquidGlassPanel(modifier.clickable(onClick = onClick), RoundedCornerShape(15.dp), dockStyle = true) {
        Box(Modifier.fillMaxWidth().padding(vertical = 13.dp), contentAlignment = Alignment.Center) {
            Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun LockChoice(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    LiquidGlassPanel(modifier.clickable(onClick = onClick), RoundedCornerShape(12.dp), dockStyle = true) {
        Box(Modifier.fillMaxWidth()
            .background(if (selected) Color(0x383B8EFF) else Color.Transparent)
            .padding(horizontal = 6.dp, vertical = 11.dp), contentAlignment = Alignment.Center) {
            Text(label, color = Color.White, fontSize = 10.sp, maxLines = 1,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
        }
    }
}

@Composable
private fun LockCycleChoice(label: String, value: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    LiquidGlassPanel(modifier.clickable(onClick = onClick), RoundedCornerShape(14.dp), dockStyle = true) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(label, color = Color(0xBBDDEEFF), fontSize = 10.sp)
            Text(value, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text("Tap to change", color = Color(0xBBDDEEFF), fontSize = 9.sp)
        }
    }
}

@Composable
private fun LockSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    LiquidGlassPanel(Modifier.fillMaxWidth(), RoundedCornerShape(16.dp), dockStyle = true) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Text((value * 100).toInt().toString() + "%", color = Color(0xDDEEF2F8), fontSize = 11.sp)
            }
            Slider(
                value = value,
                onValueChange = onChange,
                valueRange = range,
                colors = androidx.compose.material3.SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = Color(0xFF007AFF),
                    inactiveTrackColor = Color(0x38FFFFFF)
                )
            )
        }
    }
}

@Composable
private fun LockToggle(label: String, description: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    LiquidGlassPanel(Modifier.fillMaxWidth(), RoundedCornerShape(16.dp), dockStyle = true) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text(description, color = Color(0xDDEEF2F8), fontSize = 10.sp, lineHeight = 14.sp)
            }
            IOSSettingsSwitch(checked = checked, onCheckedChange = onChange)
        }
    }
}
