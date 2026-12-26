package com.wippix.launcher

import android.content.Context
import android.content.Intent
import android.content.res.XmlResourceParser
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

/**
 * Provides loaded 3rd-party Play Store icon pack bitmaps (packageName -> ImageBitmap)
 * to every IOS27AppIconTile across Home, Dock, Folders, App Library, and Spotlight.
 */
internal val LocalWippixIconPackBitmaps = compositionLocalOf<Map<String, ImageBitmap>> { emptyMap() }

/**
 * Real 3rd-Party Android Icon Pack Engine (ADW / Nova / Lawnchair appfilter.xml parser).
 * Parses res/xml/appfilter.xml or assets/appfilter.xml from the chosen icon pack package
 * and decodes crisp 144x144 bitmaps for every installed app.
 */
internal object WippixIconPackLoader {
    suspend fun loadPackBitmaps(
        context: Context,
        packPackageName: String,
        installedPackages: List<String>
    ): Map<String, ImageBitmap> = withContext(Dispatchers.IO) {
        if (packPackageName.isBlank() || installedPackages.isEmpty()) return@withContext emptyMap()
        val pm = context.packageManager
        val packRes = runCatching { pm.getResourcesForApplication(packPackageName) }.getOrNull()
            ?: return@withContext emptyMap()

        // Map packageName -> drawableName from appfilter.xml
        val pkgToDrawable = HashMap<String, String>(512)
        val installedSet = installedPackages.toHashSet()

        fun parsePullParser(parser: XmlPullParser) {
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && parser.name == "item") {
                    val comp = parser.getAttributeValue(null, "component").orEmpty()
                    val drawable = parser.getAttributeValue(null, "drawable").orEmpty()
                    if (comp.startsWith("ComponentInfo{") && drawable.isNotBlank()) {
                        val pkg = comp.removePrefix("ComponentInfo{").substringBefore('/')
                        if (pkg in installedSet && pkg !in pkgToDrawable) {
                            pkgToDrawable[pkg] = drawable
                        }
                    }
                }
                event = parser.next()
            }
        }

        // 1. Try res/xml/appfilter.xml
        runCatching {
            val xmlId = packRes.getIdentifier("appfilter", "xml", packPackageName)
            if (xmlId != 0) {
                val parser: XmlResourceParser = packRes.getXml(xmlId)
                try { parsePullParser(parser) } finally { parser.close() }
            }
        }
        // 2. Fallback to assets/appfilter.xml
        if (pkgToDrawable.isEmpty()) {
            runCatching {
                packRes.assets.open("appfilter.xml").use { stream ->
                    val factory = XmlPullParserFactory.newInstance()
                    val parser = factory.newPullParser()
                    parser.setInput(stream, "UTF-8")
                    parsePullParser(parser)
                }
            }
        }

        if (pkgToDrawable.isEmpty()) return@withContext emptyMap()

        val result = HashMap<String, ImageBitmap>(pkgToDrawable.size)
        val targetSize = 144
        for ((pkg, drawName) in pkgToDrawable) {
            runCatching {
                val resId = packRes.getIdentifier(drawName, "drawable", packPackageName)
                if (resId != 0) {
                    val d: Drawable? = packRes.getDrawable(resId, null)
                    if (d != null) {
                        val bmp = drawableToCrispBitmap(d, targetSize)
                        result[pkg] = bmp.asImageBitmap()
                    }
                }
            }
        }
        result
    }

    private fun drawableToCrispBitmap(drawable: Drawable, sizePx: Int): Bitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            val src = drawable.bitmap
            if (src.width in sizePx..(sizePx * 2) && src.height in sizePx..(sizePx * 2)) {
                return src
            }
            return Bitmap.createScaledBitmap(src, sizePx, sizePx, true)
        }
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, sizePx, sizePx)
        drawable.draw(canvas)
        return bmp
    }
}

/**
 * Built-in Dynamic Island Live Activity Countdown Timer controller!
 * Broadcasts real chronometer state to WippixIslandOverlayService so the timer ticks live in EVERY app.
 */
internal object WippixLiveTimerManager {
    fun startCountdown(context: Context, minutes: Int) {
        val targetMs = System.currentTimeMillis() + minutes * 60_000L
        val prefs = context.getSharedPreferences("wippix_settings", Context.MODE_PRIVATE)
        prefs.edit()
            .putString("island_notification_title", "$minutes Min Timer")
            .putString("island_notification_text", "Live Activity active")
            .putString("island_notification_app", "Timer")
            .putString("island_notification_package", context.packageName)
            .putString("island_notification_key", "wippix-timer-${targetMs}")
            .putString("island_activity_kind", "timer")
            .putBoolean("island_activity_chronometer", true)
            .putBoolean("island_activity_countdown", true)
            .putLong("island_activity_when", targetMs)
            .apply()
        context.sendBroadcast(
            Intent(WippixNotificationListenerService.ACTION_NOTIFICATION_UPDATED)
                .setPackage(context.packageName)
        )
    }

    fun stopTimer(context: Context) {
        val prefs = context.getSharedPreferences("wippix_settings", Context.MODE_PRIVATE)
        prefs.edit()
            .putString("island_notification_title", "")
            .putString("island_notification_text", "")
            .putString("island_activity_kind", "notification")
            .putBoolean("island_activity_chronometer", false)
            .putLong("island_activity_when", 0L)
            .apply()
        context.sendBroadcast(
            Intent(WippixNotificationListenerService.ACTION_NOTIFICATION_UPDATED)
                .setPackage(context.packageName)
        )
    }

    fun isTimerActive(context: Context): Boolean {
        val prefs = context.getSharedPreferences("wippix_settings", Context.MODE_PRIVATE)
        val whenMs = prefs.getLong("island_activity_when", 0L)
        return prefs.getString("island_activity_kind", "") == "timer" && whenMs > System.currentTimeMillis()
    }
}

/**
 * Compact Liquid Glass Live Activity Timer quick-launcher for Control Centre!
 */
@Composable
internal fun ControlCentreLiveTimerTile(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val view = LocalView.current
    var active by remember { mutableStateOf(WippixLiveTimerManager.isTimerActive(context)) }
    var expanded by remember { mutableStateOf(false) }

    LiquidGlassPanel(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        dockStyle = true,
        cornerRadiusDp = 24f,
        tintOverride = if (active) Color(0xFF1A2840) else Color(0xFF181C26),
        tintAlphaOverride = 0.56f,
        frostStrength = 0.28f
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                Modifier.fillMaxWidth().clickable {
                    WippixHaptics.tap(view)
                    expanded = !expanded
                },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(if (active) Color(0xFFFF9F0A) else Color(0x28FFFFFF)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Timer, contentDescription = "Live Timer", tint = Color.White, modifier = Modifier.size(19.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text("Dynamic Island Timer", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        if (active) "Live Activity running in Island" else "Tap to start a live countdown",
                        color = if (active) Color(0xFFFFD60A) else Color(0x99FFFFFF),
                        fontSize = 11.sp
                    )
                }
                if (active) {
                    Box(
                        Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(Color(0x33FF453A))
                            .clickable {
                                WippixHaptics.tap(view)
                                WippixLiveTimerManager.stopTimer(context)
                                active = false
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Close, "Stop Timer", tint = Color(0xFFFF6961), modifier = Modifier.size(16.dp))
                    }
                }
            }
            AnimatedVisibility(visible = expanded || !active, enter = fadeIn(), exit = fadeOut()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1, 3, 5, 10, 15).forEach { mins ->
                        Box(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0x24FFFFFF))
                                .border(0.6.dp, Color(0x38FFFFFF), RoundedCornerShape(12.dp))
                                .clickable {
                                    WippixHaptics.confirm(view)
                                    WippixLiveTimerManager.startCountdown(context, mins)
                                    active = true
                                    expanded = false
                                }
                                .padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("${mins}m", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Custom Home Gesture Actions (Double-Tap Empty Home & Two-Finger Pinch).
 */
internal object WippixHomeGestures {
    val options = listOf(
        "lock_screen" to "Lock Screen",
        "spotlight" to "Spotlight Search",
        "control_centre" to "Control Centre",
        "app_library" to "App Library",
        "wippix_ai" to "Wippix AI",
        "none" to "Off"
    )

    fun labelFor(key: String): String = options.firstOrNull { it.first == key }?.second ?: "Lock Screen"
}
