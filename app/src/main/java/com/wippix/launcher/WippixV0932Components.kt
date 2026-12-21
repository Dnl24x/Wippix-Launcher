package com.wippix.launcher

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.BatteryManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backspace
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 1:1 iOS Liquid Glass Lock Screen PIN + Fingerprint Unlock Overlay.
 * Secondary lock screen convenience layer (not a replacement for Android system lock).
 */
@Composable
internal fun LockScreenPinOverlay(
    expectedPin: String,
    fingerprintEnabled: Boolean,
    onRequestFingerprint: () -> Unit,
    onUnlocked: () -> Unit,
    onCancel: () -> Unit
) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    var entered by remember { mutableStateOf("") }
    val shakeX = remember { Animatable(0f) }

    LaunchedEffect(fingerprintEnabled) {
        if (fingerprintEnabled) {
            delay(180L)
            onRequestFingerprint()
        }
    }

    fun pushDigit(d: String) {
        if (entered.length >= 4) return
        WippixHaptics.tick(view)
        val next = entered + d
        entered = next
        if (next.length == 4) {
            if (next == expectedPin) {
                WippixHaptics.confirm(view)
                onUnlocked()
            } else {
                WippixHaptics.longPress(view)
                scope.launch {
                    val offsets = listOf(-26f, 26f, -18f, 18f, -10f, 10f, 0f)
                    for (x in offsets) {
                        shakeX.animateTo(x, tween(42))
                    }
                    entered = ""
                }
            }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xB8050812))
            .clickable(enabled = true, onClick = {}),
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 34.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            Text(
                "Enter Passcode",
                color = Color.White,
                fontSize = 21.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = (-0.2).sp
            )
            // 4 iOS passcode dots with horizontal shake on wrong PIN
            Row(
                modifier = Modifier.graphicsLayer { translationX = shakeX.value },
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(4) { idx ->
                    val filled = idx < entered.length
                    Box(
                        Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(if (filled) Color.White else Color.Transparent)
                            .border(1.5.dp, Color.White, CircleShape)
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            val rows = listOf(
                listOf("1" to "", "2" to "ABC", "3" to "DEF"),
                listOf("4" to "GHI", "5" to "JKL", "6" to "MNO"),
                listOf("7" to "PQRS", "8" to "TUV", "9" to "WXYZ")
            )
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                rows.forEach { row ->
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        row.forEach { (num, letters) ->
                            LockPinKey(num = num, sub = letters) { pushDigit(num) }
                        }
                    }
                }
                // Bottom row: Fingerprint | 0 | Backspace/Cancel
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .size(74.dp)
                            .clip(CircleShape)
                            .clickable(enabled = fingerprintEnabled) {
                                WippixHaptics.tap(view)
                                onRequestFingerprint()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (fingerprintEnabled) {
                            Icon(Icons.Default.Fingerprint, "Fingerprint", tint = Color(0xFF7DD3FC), modifier = Modifier.size(34.dp))
                        } else {
                            Text("Cancel", color = Color(0xCCFFFFFF), fontSize = 14.sp, modifier = Modifier.clickable { onCancel() })
                        }
                    }
                    LockPinKey(num = "0", sub = "") { pushDigit("0") }
                    Box(
                        Modifier
                            .size(74.dp)
                            .clip(CircleShape)
                            .clickable {
                                WippixHaptics.tick(view)
                                if (entered.isNotEmpty()) entered = entered.dropLast(1) else onCancel()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (entered.isNotEmpty()) {
                            Icon(Icons.Default.Backspace, "Delete", tint = Color.White, modifier = Modifier.size(24.dp))
                        } else {
                            Text("Cancel", color = Color(0xCCFFFFFF), fontSize = 14.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LockPinKey(num: String, sub: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(74.dp)
            .clip(CircleShape)
            .background(Color(0x2AFFFFFF))
            .border(0.9.dp, Color(0x45FFFFFF), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(num, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Normal)
            if (sub.isNotBlank()) {
                Text(sub, color = Color(0xB8FFFFFF), fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
            }
        }
    }
}

/**
 * Interactive Liquid Glass Now Playing Card for the Wippix Lock Screen.
 */
@Composable
internal fun LockScreenNowPlayingCard(
    title: String,
    artist: String,
    mediaPackage: String,
    playing: Boolean,
    modifier: Modifier = Modifier
) {
    if (title.isBlank()) return
    val context = LocalContext.current
    val view = LocalView.current

    fun sendMedia(action: String) {
        WippixHaptics.tap(view)
        context.sendBroadcast(
            Intent(WippixNotificationListenerService.ACTION_MEDIA_CONTROL)
                .setPackage(context.packageName)
                .putExtra(WippixNotificationListenerService.EXTRA_MEDIA_PACKAGE, mediaPackage)
                .putExtra(WippixNotificationListenerService.EXTRA_MEDIA_ACTION, action)
        )
    }

    LiquidGlassPanel(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        dockStyle = true,
        cornerRadiusDp = 26f,
        frostStrength = 0.26f,
        refractionStrength = 1.22f
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Brush.linearGradient(listOf(Color(0xFFFF375F), Color(0xFF5E5CE6)))),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.MusicNote, null, tint = Color.White, modifier = Modifier.size(22.dp))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (artist.isNotBlank()) {
                        Text(artist, color = Color(0xBFFFFFFF), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (playing) {
                    val tState = remember { mutableLongStateOf(0L) }
                    LaunchedEffect(playing) {
                        val s = withFrameNanos { it }
                        var last = 0L
                        while (true) {
                            withFrameNanos { now ->
                                if (now - last >= 40_000_000L) {
                                    last = now
                                    tState.longValue = now - s
                                }
                            }
                        }
                    }
                    Canvas(Modifier.size(width = 18.dp, height = 14.dp)) {
                        val t = tState.longValue / 1_000_000_000f
                        val count = 4
                        val gap = 2.dp.toPx()
                        val w = (size.width - gap * (count - 1)) / count
                        for (i in 0 until count) {
                            val amp = 0.25f + 0.72f * (0.5f + 0.5f * sin(t * (5f + i) + i * 1.1f))
                            val h = (size.height * amp).coerceAtLeast(3.dp.toPx())
                            drawRoundRect(
                                Color(0xFF7DD3FC),
                                topLeft = Offset(i * (w + gap), (size.height - h) * 0.5f),
                                size = androidx.compose.ui.geometry.Size(w, h),
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(w / 2f)
                            )
                        }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.SkipPrevious, "Previous", tint = Color.White,
                    modifier = Modifier.size(30.dp).clickable { sendMedia("previous") }
                )
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color(0x28FFFFFF))
                        .clickable { sendMedia("play_pause") },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                        if (playing) "Pause" else "Play",
                        tint = Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Icon(
                    Icons.Default.SkipNext, "Next", tint = Color.White,
                    modifier = Modifier.size(30.dp).clickable { sendMedia("next") }
                )
            }
        }
    }
}

/**
 * Native Interactive Liquid Glass Widgets (Analog Clock + Live Battery Ring + Weather) for Today View / Home.
 */
@Composable
internal fun WippixNativeGlassWidgetsRow(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("wippix_settings", Context.MODE_PRIVATE) }
    val bm = remember(context) { context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager }
    val batteryPct = remember { runCatching { bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100) }.getOrDefault(82) }
    val weatherCity = remember { prefs.getString("weather_location", "Local").orEmpty().ifBlank { "Local" } }
    val weatherTemp = remember { prefs.getInt("weather_temp", 14) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(1000L)
        }
    }
    val cal = remember(nowMs) { Calendar.getInstance().apply { timeInMillis = nowMs } }

    Row(
        modifier = modifier.fillMaxWidth().height(136.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Live Analog Clock Liquid Glass Widget
        LiquidGlassPanel(
            modifier = Modifier.weight(1f).fillMaxSize(),
            shape = RoundedCornerShape(26.dp),
            dockStyle = true,
            cornerRadiusDp = 26f
        ) {
            Box(Modifier.fillMaxSize().padding(14.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(96.dp)) {
                    val r = size.minDimension * 0.48f
                    val c = Offset(size.width / 2f, size.height / 2f)
                    drawCircle(Color(0x22FFFFFF), radius = r, center = c)
                    drawCircle(Color(0x55FFFFFF), radius = r, center = c, style = Stroke(1.5.dp.toPx()))
                    for (i in 0 until 12) {
                        val a = (i * 30.0 - 90.0) * PI / 180.0
                        val inner = r * 0.80f
                        val outer = r * 0.92f
                        drawLine(
                            Color.White.copy(alpha = if (i % 3 == 0) 0.9f else 0.45f),
                            Offset(c.x + (cos(a) * inner).toFloat(), c.y + (sin(a) * inner).toFloat()),
                            Offset(c.x + (cos(a) * outer).toFloat(), c.y + (sin(a) * outer).toFloat()),
                            strokeWidth = if (i % 3 == 0) 2.dp.toPx() else 1.2.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                    val sec = cal.get(Calendar.SECOND)
                    val min = cal.get(Calendar.MINUTE) + sec / 60f
                    val hr = (cal.get(Calendar.HOUR) % 12) + min / 60f
                    fun hand(deg: Double, len: Float, color: Color, width: Float) {
                        val rad = (deg - 90.0) * PI / 180.0
                        drawLine(color, c, Offset(c.x + (cos(rad) * len).toFloat(), c.y + (sin(rad) * len).toFloat()), width, StrokeCap.Round)
                    }
                    hand(hr * 30.0, r * 0.48f, Color.White, 3.dp.toPx())
                    hand(min * 6.0, r * 0.70f, Color.White, 2.2.dp.toPx())
                    hand(sec * 6.0, r * 0.78f, Color(0xFFFF9F0A), 1.3.dp.toPx())
                    drawCircle(Color(0xFFFF9F0A), radius = 3.dp.toPx(), center = c)
                }
            }
        }

        // 2. Live Battery Ring + Weather Liquid Glass Widget
        LiquidGlassPanel(
            modifier = Modifier.weight(1f).fillMaxSize(),
            shape = RoundedCornerShape(26.dp),
            dockStyle = true,
            cornerRadiusDp = 26f
        ) {
            Column(
                Modifier.fillMaxSize().padding(14.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.WbSunny, null, tint = Color(0xFFFFD60A), modifier = Modifier.size(18.dp))
                    Text("$weatherTemp°", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
                Box(Modifier.size(58.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) {
                        val stroke = 5.5.dp.toPx()
                        drawArc(Color(0x30FFFFFF), 0f, 360f, false, style = Stroke(stroke, cap = StrokeCap.Round))
                        drawArc(
                            if (batteryPct <= 20) Color(0xFFFF3B30) else Color(0xFF34C759),
                            -90f,
                            (batteryPct / 100f) * 360f,
                            false,
                            style = Stroke(stroke, cap = StrokeCap.Round)
                        )
                    }
                    Text("$batteryPct%", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Text(weatherCity, color = Color(0xCCFFFFFF), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            }
        }
    }
}

/**
 * Detects installed 3rd-party Android Icon Packs (ADW / Nova / Apex standard theme intents).
 */
internal data class InstalledIconPack(val packageName: String, val label: String)

internal object WippixIconPackManager {
    fun listInstalledPacks(context: Context): List<InstalledIconPack> {
        val pm = context.packageManager
        val actions = listOf("org.adw.launcher.THEMES", "com.novalauncher.THEME")
        val seen = linkedMapOf<String, String>()
        actions.forEach { action ->
            runCatching {
                pm.queryIntentActivities(Intent(action), PackageManager.MATCH_DEFAULT_ONLY).forEach { ri ->
                    val pkg = ri.activityInfo?.packageName ?: return@forEach
                    if (pkg != context.packageName && pkg !in seen) {
                        seen[pkg] = ri.loadLabel(pm)?.toString()?.ifBlank { pkg } ?: pkg
                    }
                }
            }
        }
        return seen.entries.map { InstalledIconPack(it.key, it.value) }.sortedBy { it.label.lowercase() }
    }
}
